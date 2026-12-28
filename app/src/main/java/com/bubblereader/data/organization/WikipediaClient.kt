package com.bubblereader.data.organization

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class WikiLookupOutcome(
    val arc: ArcCandidate?,
    val series: SeriesCandidate?,
    val language: String,
    val networkError: String? = null,
    val requests: Int = 0,
)

/** Keyless MediaWiki API client for English and Russian Wikipedia. */
class WikipediaClient(
    private val requestDelayMs: Long = 220L,
) {
    private val pageCache = ConcurrentHashMap<String, List<WikiSearchPage>>()

    suspend fun lookup(query: EnrichmentQuery): WikiLookupOutcome = withContext(Dispatchers.IO) {
        var bestSeries: SeriesCandidate? = null
        var bestSeriesLanguage = "en"
        var networkError: String? = null
        var anySuccess = false
        var requestCount = 0

        suspend fun runSearch(lang: String, search: String): List<WikiSearchPage>? {
            val key = "$lang|$search"
            pageCache[key]?.let {
                anySuccess = true
                return it
            }
            if (requestCount > 0 && requestDelayMs > 0) delay(requestDelayMs)
            requestCount++
            return try {
                val url = buildSearchUrl(lang, search)
                val json = httpGet(url)
                val pages = parseGeneratorSearchPages(json)
                anySuccess = true
                if (pageCache.size > 300) pageCache.clear()
                pageCache[key] = pages
                pages
            } catch (e: Throwable) {
                networkError = describeNetworkError(e)
                null
            }
        }

        val hasHints = query.localArc.isNotBlank() || query.folderArcHint.isNotBlank() || query.issueTitle.isNotBlank()
        outer@ for (lang in listOf("en", "ru")) {
            val queries = searchQueries(query, lang)
            if (queries.isEmpty()) continue
            for ((index, search) in queries.withIndex()) {
                val pages = runSearch(lang, search)
                if (pages == null) {
                    // One Wikipedia endpoint may be blocked/unreachable while the other works:
                    // try Russian before declaring the network down.
                    if (lang == "en") continue@outer
                    break@outer
                }
                val arc = WikipediaPageMatcher.bestArc(query, pages, lang)
                if (arc != null) {
                    return@withContext WikiLookupOutcome(
                        arc = arc,
                        series = bestSeries,
                        language = lang,
                        networkError = null,
                        requests = requestCount,
                    )
                }
                val series = WikipediaPageMatcher.bestSeries(query, pages, lang)
                if (series != null && (bestSeries == null || series.score > bestSeries!!.score)) {
                    bestSeries = series
                    bestSeriesLanguage = lang
                }
                // Without local arc/title hints the second English query already verifies the
                // series; further generic queries rarely discover an issue-level arc.
                if (lang == "en" && !hasHints && bestSeries != null && index >= 1) break
            }
            if (lang == "en" && !hasHints) break@outer
        }

        WikiLookupOutcome(
            arc = null,
            series = bestSeries,
            language = bestSeriesLanguage,
            // If at least one request succeeded, the sources answered and this is "not found",
            // not a network failure.
            networkError = if (bestSeries == null && !anySuccess) networkError else null,
            requests = requestCount,
        )
    }

    private fun searchQueries(query: EnrichmentQuery, lang: String): List<String> {
        val result = LinkedHashSet<String>()
        val series = query.seriesName.trim()
        val issueLabel = query.issueLabel.trim()
        // ComicInfo.xml arc first; otherwise the folder-derived arc hint.
        val arcHint = query.localArc.trim().ifBlank { query.folderArcHint.trim() }
        if (lang == "ru") {
            if (arcHint.isNotBlank()) result.add("\"$arcHint\" $series комикс".replace(Regex("\\s+"), " ").trim())
            if (query.issueTitle.isNotBlank()) result.add("\"${query.issueTitle}\" $series комикс".replace(Regex("\\s+"), " ").trim())
            return result.take(2)
        }

        if (arcHint.isNotBlank()) {
            result.add("\"$arcHint\" $series comics".replace(Regex("\\s+"), " ").trim())
        }
        if (query.issueTitle.isNotBlank()) {
            result.add("\"${query.issueTitle}\" $series comics".replace(Regex("\\s+"), " ").trim())
        }
        if (arcHint.isBlank() && query.issueTitle.isBlank() && series.isNotBlank() && issueLabel.isNotBlank()) {
            result.add("$series $issueLabel story arc".replace(Regex("\\s+"), " ").trim())
        }
        if (series.isNotBlank()) result.add("$series comics series")
        if (arcHint.isBlank() && query.issueTitle.isBlank() && series.isNotBlank() && issueLabel.isNotBlank()) {
            result.add("$series $issueLabel story")
        }
        return result.take(3)
    }

    private fun buildSearchUrl(lang: String, search: String): String {
        val encoded = URLEncoder.encode(search, "UTF-8").replace("+", "%20")
        return "https://$lang.wikipedia.org/w/api.php" +
            "?action=query&generator=search&gsrsearch=$encoded&gsrlimit=$SEARCH_LIMIT" +
            "&gsrnamespace=0&prop=revisions%7Ccategories&rvprop=content&rvslots=main" +
            "&cllimit=20&clshow=%21hidden&redirects=1&format=json&formatversion=2"
    }

    private suspend fun httpGet(url: String): String {
        var lastError: IOException? = null
        for (attempt in 0..1) {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "PanelReader/3.1 (Android comic reader; open metadata check)")
            connection.setRequestProperty("Accept", "application/json")
            try {
                val code = connection.responseCode
                if (code == 429 || code == 503) {
                    lastError = IOException("HTTP $code (лимит запросов или сервис временно недоступен)")
                    if (attempt == 0) {
                        delay(1_500L)
                        continue
                    }
                    throw lastError!!
                }
                if (code !in 200..299) throw IOException("HTTP $code")
                return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (e: IOException) {
                lastError = e
                if (attempt == 0) {
                    delay(400L)
                    continue
                }
                throw e
            } finally {
                connection.disconnect()
            }
        }
        throw lastError ?: IOException("сетевая ошибка")
    }

    companion object {
        private const val SEARCH_LIMIT = 5
    }
}

/** Pure JSON parsing helpers (unit-tested on the JVM). */
object WikipediaJsonParser {
    internal fun parseGeneratorSearchPages(json: String): List<WikiSearchPage> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val pages = root.optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        val result = ArrayList<WikiSearchPage>(pages.length())
        for (i in 0 until pages.length()) {
            val obj = pages.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            if (title.isEmpty()) continue
            val rank = (obj.optInt("index", i + 1) - 1).coerceAtLeast(0)
            var wikitext = ""
            val revisions = obj.optJSONArray("revisions")
            if (revisions != null && revisions.length() > 0) {
                val rev = revisions.optJSONObject(0)
                wikitext = rev?.optJSONObject("slots")
                    ?.optJSONObject("main")
                    ?.optString("content")
                    .orEmpty()
            }
            val categories = ArrayList<String>()
            val cats = obj.optJSONArray("categories")
            if (cats != null) {
                for (j in 0 until cats.length()) {
                    val cat = cats.optJSONObject(j)?.optString("title").orEmpty()
                    if (cat.isNotEmpty()) categories.add(cat.removePrefix("Category:"))
                }
            }
            result.add(WikiSearchPage(title = title, rank = rank, wikitext = wikitext, categories = categories))
        }
        result.sortBy { it.rank }
        return result
    }
}

/** Parses MediaWiki generator=search JSON. */
fun parseGeneratorSearchPages(json: String): List<WikiSearchPage> = WikipediaJsonParser.parseGeneratorSearchPages(json)

/** Short, human-readable description of a network failure (shown in plan notes). */
internal fun describeNetworkError(error: Throwable): String {
    val root = generateSequence(error) { it.cause }.lastOrNull() ?: error
    val base = when (root) {
        is UnknownHostException -> "DNS не найден (${root.message ?: "хост недоступен"})"
        is SocketTimeoutException -> "таймаут (${root.message ?: "сервер не ответил"})"
        is javax.net.ssl.SSLException -> "ошибка TLS/SSL: ${root.message ?: "сертификат или прокси"}"
        else -> root.message?.takeIf { it.isNotBlank() } ?: root.javaClass.simpleName
    }
    val top = error.javaClass.simpleName
    return if (root === error) base else "$top: $base"
}

data class OpenLibraryLookupOutcome(
    val info: OpenLibraryInfo? = null,
    val error: String? = null,
)

/** Keyless OpenLibrary search fallback for publication year and author hints. */
class OpenLibraryClient {
    suspend fun lookup(query: EnrichmentQuery): OpenLibraryLookupOutcome = withContext(Dispatchers.IO) {
        val searchTerm = listOf(query.seriesName, query.localArc, query.folderArcHint, query.issueTitle)
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?: return@withContext OpenLibraryLookupOutcome()
        val encoded = URLEncoder.encode(searchTerm, "UTF-8").replace("+", "%20")
        val url = "https://openlibrary.org/search.json?q=$encoded&limit=3&fields=title,first_publish_year,author_name,publisher"
        val json = try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 12_000
            connection.readTimeout = 25_000
            connection.setRequestProperty("User-Agent", "PanelReader/3.1 (Android comic reader)")
            try {
                val code = connection.responseCode
                if (code !in 200..299) return@withContext OpenLibraryLookupOutcome(error = "HTTP $code")
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                connection.disconnect()
            }
        } catch (t: Throwable) {
            return@withContext OpenLibraryLookupOutcome(error = describeNetworkError(t))
        }
        OpenLibraryLookupOutcome(info = parseOpenLibrary(json, searchTerm), error = null)
    }

    companion object {
        internal fun parseOpenLibrary(json: String, queryText: String): OpenLibraryInfo? {
            val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
            val docs = root.optJSONArray("docs") ?: return null
            val queryTokens = OrganizationText.significantTokens(queryText).toSet()
            var best: OpenLibraryInfo? = null
            var bestScore = 0
            for (i in 0 until docs.length()) {
                val doc = docs.optJSONObject(i) ?: continue
                val title = doc.optString("title").trim()
                if (title.isEmpty()) continue
                val year = doc.optInt("first_publish_year", 0).takeIf { it in 1850..2100 }
                val overlap = OrganizationText.significantTokens(title).toSet().intersect(queryTokens).size
                val score = overlap * 4 + (if (year != null) 1 else 0)
                if (score > bestScore) {
                    bestScore = score
                    val authors = ArrayList<String>()
                    doc.optJSONArray("author_name")?.let { arr ->
                        for (a in 0 until arr.length()) arr.optString(a).takeIf { it.isNotBlank() }?.let { authors.add(it) }
                    }
                    best = OpenLibraryInfo(
                        title = title,
                        year = year,
                        authors = authors.take(3),
                        sourceUrl = "https://openlibrary.org/search?q=${
                            URLEncoder.encode(title, "UTF-8").replace("+", "%20")
                        }",
                    )
                }
            }
            return best
        }
    }
}
