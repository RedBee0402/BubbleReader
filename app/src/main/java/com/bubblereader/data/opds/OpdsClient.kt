package com.bubblereader.data.opds

import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import org.w3c.dom.Node

data class OpdsDownload(
    val url: String,
    val mimeType: String,
    val label: String,
) {
    val format: String?
        get() {
            val lowerType = mimeType.lowercase(Locale.ROOT)
            val lowerUrl = url.lowercase(Locale.ROOT).substringBefore('?')
            return when {
                lowerUrl.endsWith(".cbz") || "cbz" in lowerType || lowerType == "application/zip" ||
                    lowerType == "application/vnd.comicbook+zip" -> "CBZ"
                lowerUrl.endsWith(".cbr") || "rar" in lowerType || "cbr" in lowerType -> "CBR"
                lowerUrl.endsWith(".pdf") || "pdf" in lowerType -> "PDF"
                else -> null
            }
        }
}

data class OpdsEntry(
    val id: String,
    val title: String,
    val authors: String = "",
    val summary: String = "",
    val navigationUrl: String? = null,
    val downloads: List<OpdsDownload> = emptyList(),
) {
    val isNavigable: Boolean get() = navigationUrl != null
    val primaryDownload: OpdsDownload? get() = downloads.firstOrNull { it.format != null } ?: downloads.firstOrNull()
}

data class OpdsFeed(
    val title: String,
    val currentUrl: String,
    val entries: List<OpdsEntry>,
    val nextUrl: String? = null,
)

class OpdsException(message: String) : Exception(message)

/**
 * Minimal OPDS 1.2 / Atom catalog client. Works with generic OPDS servers and with
 * Komga's OPDS endpoint (e.g. http://host:25600/opds/v1.2) using optional Basic auth.
 */
class OpdsClient {

    suspend fun fetch(url: String, username: String?, password: String?): OpdsFeed =
        withContext(Dispatchers.IO) {
            val target = normalizeUrl(url)
            val connection = openConnection(target, username, password)
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    val hint = when (code) {
                        401 -> "Требуется авторизация (проверьте логин и пароль)."
                        403 -> "Доступ запрещён сервером каталога."
                        404 -> "Каталог не найден (проверьте адрес OPDS/Komga)."
                        else -> "Сервер вернул ошибку HTTP $code."
                    }
                    throw OpdsException(hint)
                }
                val xml = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val builder = StringBuilder()
                    val buffer = CharArray(8192)
                    var total = 0
                    while (true) {
                        val read = reader.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_FEED_CHARS) throw OpdsException("Ответ каталога слишком большой.")
                        builder.append(buffer, 0, read)
                    }
                    builder.toString()
                }
                val finalUrl = connection.url.toString()
                parseFeed(xml, finalUrl)
            } catch (e: OpdsException) {
                throw e
            } catch (t: Throwable) {
                throw OpdsException("Не удалось подключиться к каталогу: ${t.message ?: "неизвестная ошибка"}")
            } finally {
                connection.disconnect()
            }
        }

    suspend fun download(
        download: OpdsDownload,
        entryTitle: String,
        username: String?,
        password: String?,
        targetDir: File,
    ): File = withContext(Dispatchers.IO) {
        targetDir.mkdirs()
        val safeBase = entryTitle
            .replace(Regex("""[\\/:*?"<>|]+"""), "_")
            .trim()
            .ifBlank { "comic" }
            .take(80)
        val extension = (download.format ?: "CBZ").lowercase(Locale.ROOT)
        val tempFile = File(targetDir, "$safeBase.$extension.part")
        val finalFile = File(targetDir, "$safeBase.$extension")

        val connection = openConnection(normalizeUrl(download.url), username, password)
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw OpdsException("Не удалось скачать файл: HTTP $code.")
            }
            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output, bufferSize = 65536)
                    output.fd.sync()
                }
            }
            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            finalFile
        } catch (e: OpdsException) {
            tempFile.delete()
            throw e
        } catch (t: Throwable) {
            tempFile.delete()
            throw OpdsException("Ошибка загрузки: ${t.message ?: "неизвестная ошибка"}")
        } finally {
            connection.disconnect()
        }
    }

    /** Parses an Atom/OPDS feed. Public for unit tests; performs no network access. */
    fun parseFeed(xml: String, feedUrl: String): OpdsFeed {
        val document = try {
            val factory = DocumentBuilderFactory.newInstance()
            factory.isNamespaceAware = false
            runCatching {
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }
            runCatching {
                factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
            }
            runCatching {
                factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            }
            factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        } catch (t: Throwable) {
            throw OpdsException("Сервер вернул не OPDS/Atom-каталог.")
        }

        val root = document.documentElement ?: throw OpdsException("Пустой ответ каталога.")
        val feedTitle = directChildText(root, "title").ifBlank { "Каталог" }
        var nextUrl: String? = null
        directChildren(root, "link").forEach { link ->
            val rel = link.getAttribute("rel").orEmpty()
            val href = link.getAttribute("href").orEmpty()
            if (rel == "next" && href.isNotBlank()) {
                nextUrl = resolveUrl(feedUrl, href)
            }
        }

        val entries = ArrayList<OpdsEntry>()
        directChildren(root, "entry").forEach { entry ->
            val id = directChildText(entry, "id")
            val title = directChildText(entry, "title").ifBlank { "Без названия" }
            val authors = directChildren(entry, "author")
                .map { directChildText(it, "name") }
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(", ")
            val summary = directChildText(entry, "summary")
                .ifBlank { directChildText(entry, "content") }
                .take(800)

            var navigationUrl: String? = null
            val downloads = ArrayList<OpdsDownload>()
            directChildren(entry, "link").forEach { link ->
                val href = link.getAttribute("href").orEmpty()
                if (href.isBlank()) return@forEach
                val rel = link.getAttribute("rel").orEmpty()
                val type = link.getAttribute("type").orEmpty()
                val label = link.getAttribute("title").orEmpty()
                val resolved = resolveUrl(feedUrl, href)
                when {
                    rel.startsWith("http://opds-spec.org/acquisition") -> {
                        downloads.add(OpdsDownload(resolved, type, label))
                    }
                    rel == "subsection" || rel == "http://opds-spec.org/sort/new" ||
                        type.contains("atom+xml") || type.contains("opds-catalog") -> {
                        if (navigationUrl == null) navigationUrl = resolved
                    }
                }
            }
            if (navigationUrl != null || downloads.isNotEmpty()) {
                entries.add(
                    OpdsEntry(
                        id = id.ifBlank { navigationUrl ?: downloads.first().url },
                        title = title,
                        authors = authors,
                        summary = summary,
                        navigationUrl = navigationUrl,
                        downloads = downloads,
                    )
                )
            }
        }
        return OpdsFeed(title = feedTitle, currentUrl = feedUrl, entries = entries, nextUrl = nextUrl)
    }

    private fun directChildren(parent: Element, localName: String): List<Element> {
        val result = ArrayList<Element>()
        val nodes = parent.childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            if (node.nodeType == Node.ELEMENT_NODE && node.localTagName() == localName) {
                result.add(node as Element)
            }
        }
        return result
    }

    private fun directChildText(parent: Element, localName: String): String {
        return directChildren(parent, localName).firstOrNull()?.textContent?.trim().orEmpty()
    }

    private fun Node.localTagName(): String {
        val raw = localName ?: nodeName.orEmpty()
        return raw.substringAfter(':').lowercase(Locale.ROOT)
    }

    private fun openConnection(url: String, username: String?, password: String?): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "PanelReader/3.0 (Android; OPDS)")
        connection.setRequestProperty(
            "Accept",
            "application/atom+xml, application/xml, text/xml;q=0.9, */*;q=0.5"
        )
        if (!username.isNullOrBlank()) {
            val token = Base64.getEncoder().encodeToString("$username:${password.orEmpty()}".toByteArray(Charsets.UTF_8))
            connection.setRequestProperty("Authorization", "Basic $token")
        }
        return connection
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) throw OpdsException("Укажите адрес OPDS-каталога.")
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "http://$trimmed"
        }
        return runCatching { URL(withScheme).toString() }
            .getOrElse { throw OpdsException("Некорректный адрес каталога.") }
    }

    private fun resolveUrl(base: String, href: String): String {
        return runCatching { URL(URL(base), href).toString() }.getOrDefault(href)
    }

    companion object {
        private const val MAX_FEED_CHARS = 8 * 1024 * 1024
    }
}
