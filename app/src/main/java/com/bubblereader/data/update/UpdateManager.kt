package com.bubblereader.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.bubblereader.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class UpdateInfo(
    val tag: String,
    val version: String,
    val title: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String,
    val apkName: String,
    val sizeBytes: Long,
    val sha256Url: String?,
    val publishedAt: String,
)

sealed interface InstallResult {
    data object Started : InstallResult
    data object PermissionRequired : InstallResult
    data class Failed(val message: String) : InstallResult
}

/**
 * In-app updater: checks GitHub Releases of the project, downloads the signed APK with
 * progress and SHA-256 verification, then hands it to the system package installer.
 */
class UpdateManager(context: Context) {
    private val appContext = context.applicationContext
    private val updatesDir = File(appContext.filesDir, "updates").apply { mkdirs() }

    suspend fun checkLatest(currentVersion: String = BuildConfig.VERSION_NAME): UpdateInfo? =
        withContext(Dispatchers.IO) {
            val json = httpGetText(LATEST_RELEASE_URL)
            val obj = JSONObject(json)
            if (obj.optBoolean("draft", false)) return@withContext null
            val tag = obj.optString("tag_name").trim()
            val version = parseVersion(tag.ifBlank { obj.optString("name") }) ?: return@withContext null
            if (!isNewerVersion(version, currentVersion)) return@withContext null
            val assetsArray = obj.optJSONArray("assets") ?: return@withContext null
            val assets = ArrayList<Triple<String, String, Long>>(assetsArray.length())
            for (i in 0 until assetsArray.length()) {
                val asset = assetsArray.optJSONObject(i) ?: continue
                assets.add(
                    Triple(
                        asset.optString("name"),
                        asset.optString("browser_download_url"),
                        asset.optLong("size", 0L),
                    )
                )
            }
            val apk = assets.firstOrNull { it.first == "PanelReader-$version.apk" }
                ?: assets.firstOrNull { it.first.startsWith("PanelReader-") && it.first.endsWith(".apk") }
                ?: return@withContext null
            val checksum = assets.firstOrNull { it.first == "${apk.first}.sha256" }?.second
            UpdateInfo(
                tag = tag.ifBlank { "v$version" },
                version = version,
                title = optText(obj, "name").ifBlank { "Панель $version" },
                notes = optText(obj, "body").trim(),
                pageUrl = optText(obj, "html_url"),
                apkUrl = apk.second,
                apkName = apk.first,
                sizeBytes = apk.third,
                sha256Url = checksum,
                publishedAt = optText(obj, "published_at"),
            )
        }

    suspend fun downloadApk(
        info: UpdateInfo,
        onProgress: (Float) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val expectedHash = info.sha256Url?.let { url ->
            runCatching { parseSha256(httpGetText(url)) }.getOrNull()
        }
        val target = File(updatesDir, info.apkName)
        val tmp = File(updatesDir, "${info.apkName}.part")
        if (tmp.exists()) tmp.delete()
        val conn = openFollowingRedirects(info.apkUrl, readTimeoutMs = 30_000)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("Сервер обновлений ответил HTTP $code.")
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: info.sizeBytes
            val digest = MessageDigest.getInstance("SHA-256")
            var copied = 0L
            var lastReported = -1
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        copied += read
                        if (total > 0L) {
                            val percent = ((copied * 100L) / total).toInt().coerceIn(0, 100)
                            if (percent != lastReported) {
                                lastReported = percent
                                onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                    output.fd.sync()
                }
            }
            if (copied <= 0L) throw IOException("Скачанный файл обновления пуст.")
            if (expectedHash != null) {
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(expectedHash, ignoreCase = true)) {
                    throw IOException("Контрольная сумма APK не совпала — загрузка отменена.")
                }
            }
            onProgress(1f)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            // Keep only the freshly downloaded package in the updates folder.
            updatesDir.listFiles()?.forEach { file ->
                if (file.name != target.name) runCatching { file.delete() }
            }
            target
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    fun installApk(file: File): InstallResult {
        if (!file.exists() || file.length() <= 0L) {
            return InstallResult.Failed("Файл обновления не найден — скачайте его заново.")
        }
        if (!appContext.packageManager.canRequestPackageInstalls()) {
            runCatching {
                appContext.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${appContext.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return InstallResult.PermissionRequired
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            InstallResult.Started
        }.getOrElse { error ->
            InstallResult.Failed("Не удалось запустить установщик: ${error.message ?: "ошибка"}")
        }
    }

    private fun httpGetText(url: String): String {
        val conn = openFollowingRedirects(url)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("Сервер обновлений ответил HTTP $code.")
            return conn.inputStream.use { it.reader(Charsets.UTF_8).readText() }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun openFollowingRedirects(
        rawUrl: String,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 20_000,
    ): HttpURLConnection {
        var url = rawUrl
        var redirects = 0
        while (true) {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "PanelReader/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream, */*")
            }
            val code = conn.responseCode
            if (code in 300..399 && redirects < 6) {
                val location = conn.getHeaderField("Location")
                runCatching { conn.disconnect() }
                if (location.isNullOrBlank()) throw IOException("Пустой редирект сервера обновлений.")
                url = if (location.startsWith("http", ignoreCase = true)) {
                    location
                } else {
                    URL(URL(url), location).toString()
                }
                redirects++
                continue
            }
            return conn
        }
    }

    companion object {
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/RedBee0402/BubbleReader/releases/latest"

        /** Reads a string field, treating JSON null / missing / literal "null" as empty. */
        private fun optText(obj: JSONObject, key: String): String {
            if (obj.isNull(key)) return ""
            val value = obj.optString(key, "").trim()
            return if (value == "null") "" else value
        }

        /** Extracts a normalized numeric version ("3.3.0") from a tag or release name. */
        fun parseVersion(raw: String): String? {
            val match = Regex("""(\d+)(?:\.(\d+))?(?:\.(\d+))?""").find(raw.trim()) ?: return null
            val major = match.groupValues[1]
            val minor = match.groupValues[2].ifBlank { "0" }
            val patch = match.groupValues[3].ifBlank { "0" }
            return "$major.$minor.$patch"
        }

        fun compareVersions(a: String, b: String): Int {
            val left = parseVersion(a)?.split('.')?.map { it.toIntOrNull() ?: 0 } ?: listOf(0, 0, 0)
            val right = parseVersion(b)?.split('.')?.map { it.toIntOrNull() ?: 0 } ?: listOf(0, 0, 0)
            for (i in 0 until maxOf(left.size, right.size)) {
                val diff = (left.getOrElse(i) { 0 }) - (right.getOrElse(i) { 0 })
                if (diff != 0) return if (diff > 0) 1 else -1
            }
            return 0
        }

        fun isNewerVersion(candidate: String, current: String): Boolean = compareVersions(candidate, current) > 0

        fun parseSha256(text: String): String? =
            Regex("""[a-fA-F0-9]{64}""").find(text)?.value?.lowercase()

        /** Picks the first line of release notes that is useful for the in-app dialog. */
        fun summarizeNotes(notes: String, maxChars: Int = 4000): String {
            val trimmed = notes.trim()
            return if (trimmed.length <= maxChars) trimmed else trimmed.take(maxChars).trimEnd() + "…"
        }
    }
}
