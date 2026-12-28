package panelreader.desktop.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

data class EndpointCheck(
    val name: String,
    val url: String,
    val ok: Boolean,
    val message: String,
)

/** Shared HTTP helpers with readable diagnostics for the desktop organizer. */
object NetworkSupport {
    const val USER_AGENT = "PanelReaderOrganizer/1.0 (PC comic organizer; open metadata check)"

    /** Turns Java network exceptions into short, actionable Russian messages. */
    fun describeError(error: Throwable): String {
        val root = generateSequence(error) { it.cause }.lastOrNull() ?: error
        val base = when (root) {
            is UnknownHostException -> "DNS не найден (${root.message ?: "хост недоступен"})"
            is SocketTimeoutException -> "таймаут (${root.message ?: "сервер не ответил"})"
            is SSLException -> "ошибка TLS/SSL: ${root.message ?: "сертификат или прокси"}"
            else -> root.message?.takeIf { it.isNotBlank() } ?: root.javaClass.simpleName
        }
        val top = error.javaClass.simpleName
        return if (root === error) base else "$top: $base"
    }

    fun getText(
        url: String,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 30_000,
        retries: Int = 1,
        userAgent: String = USER_AGENT,
    ): String {
        var lastError: Throwable? = null
        var attempt = 0
        while (attempt <= retries) {
            try {
                return requestOnce(url, connectTimeoutMs, readTimeoutMs, userAgent)
            } catch (e: IOException) {
                lastError = e
                attempt++
                if (attempt <= retries) {
                    val waitMs = if (e.message?.contains("HTTP 429") == true || e.message?.contains("HTTP 503") == true) 1_500L else 400L
                    try {
                        Thread.sleep(waitMs)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw e
                    }
                }
            }
        }
        throw lastError ?: IOException("неизвестная сетевая ошибка")
    }

    private fun requestOnce(
        url: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        userAgent: String,
    ): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Accept", "application/json")
            val code = connection.responseCode
            if (code == 429 || code == 503) {
                throw IOException("HTTP $code (лимит запросов или сервис временно недоступен)")
            }
            if (code !in 200..299) throw IOException("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            runCatching { connection.disconnect() }
        }
    }
}

/** Live check of every external service used for metadata (also available as CLI `check`). */
object NetworkDiagnostics {

    fun checkAll(): List<EndpointCheck> = listOf(
        check(
            "Википедия (EN)",
            "https://en.wikipedia.org/w/api.php?action=query&meta=siteinfo&format=json",
        ),
        check(
            "Википедия (RU)",
            "https://ru.wikipedia.org/w/api.php?action=query&meta=siteinfo&format=json",
        ),
        check(
            "OpenLibrary",
            "https://openlibrary.org/search.json?q=comics&limit=1&fields=title",
        ),
    )

    fun check(name: String, url: String): EndpointCheck {
        val started = System.currentTimeMillis()
        return try {
            val text = NetworkSupport.getText(url, connectTimeoutMs = 8_000, readTimeoutMs = 12_000, retries = 0)
            val elapsed = System.currentTimeMillis() - started
            if (text.isNotBlank()) {
                EndpointCheck(name, url, true, "OK, ответ ${text.length} байт, $elapsed мс")
            } else {
                EndpointCheck(name, url, false, "пустой ответ, $elapsed мс")
            }
        } catch (t: Throwable) {
            EndpointCheck(name, url, false, NetworkSupport.describeError(t))
        }
    }

    fun proxySummary(): String {
        return runCatching {
            val proxies = java.net.ProxySelector.getDefault()?.select(java.net.URI("https://en.wikipedia.org/")) ?: emptyList()
            val list = proxies.map { it.toString() }.filter { it.isNotBlank() }
            if (list.isEmpty()) "не используется" else list.joinToString(", ")
        }.getOrDefault("не удалось определить")
    }
}
