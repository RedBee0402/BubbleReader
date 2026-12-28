package panelreader.desktop.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONObject

data class WikiLookupOutcome(
    val arc: ArcCandidate?,
    val series: SeriesCandidate?,
    val language: String,
    val networkError: String? = null,
    val requests: Int = 0,
)

/** Keyless MediaWiki API client for English and Russian Wikipedia (blocking, desktop-friendly). */
class WikipediaClient(
    private val requestDelayMs: Long = 200L,
) {
    private val pageCache = ConcurrentHashMap<String, List<WikiSearchPage>>()
    private var requestCount = 0
    private var lastRequestAt = 0L

    fun lookup(query: EnrichmentQuery): WikiLookupOutcome {
        var bestSeries: SeriesCandidate? = null
        var bestSeriesLanguage = "en"
        var networkError: String? = null
        requestCount = 0

        fun runSearch(lang: String, search: String): List<WikiSearchPage>? {
            val key = "$lang|$search"
            pageCache[key]?.let { return it }
            throttle()
            requestCount++
            return try {
                val url = buildSearchUrl(lang, search)
                val json = httpGet(url)
                val pages = parseGeneratorSearchPages(json)
                if (pageCache.size > 300) pageCache.clear()
                pageCache[key] = pages
                pages
            } catch (e: Throwable) {
                networkError = e.message ?: "сетевая ошибка"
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
                    break@outer // network unavailable: no point hammering further
                }
                val arc = WikipediaPageMatcher.bestArc(query, pages, lang)
                if (arc != null) {
                    return WikiLookupOutcome(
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
                if (lang == "en" && !hasHints && bestSeries != null && index >= 1) break
            }
            if (lang == "en" && !hasHints) break@outer
        }

        return WikiLookupOutcome(
            arc = null,
            series = bestSeries,
            language = bestSeriesLanguage,
            networkError = if (bestSeries == null) networkError else null,
            requests = requestCount,
        )
    }

    private fun throttle() {
        if (requestDelayMs <= 0L) return
        val now = System.currentTimeMillis()
        val wait = lastRequestAt + requestDelayMs - now
        if (wait > 0L) {
            try {
                Thread.sleep(wait)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        lastRequestAt = System.currentTimeMillis()
    }

    private fun searchQueries(query: EnrichmentQuery, lang: String): List<String> {
        val result = LinkedHashSet<String>()
        val series = query.seriesName.trim()
        val issueLabel = query.issueLabel.trim()
        val arcHint = query.localArc.trim().ifBlank { query.folderArcHint.trim() }
        fun clean(text: String) = text.replace(Regex("\\s+"), " ").trim()

        if (lang == "ru") {
            if (arcHint.isNotBlank()) result.add(clean("\"$arcHint\" $series комикс"))
            if (query.issueTitle.isNotBlank()) result.add(clean("\"${query.issueTitle}\" $series комикс"))
            return result.take(2)
        }

        if (arcHint.isNotBlank()) {
            result.add(clean("\"$arcHint\" $series comics"))
        }
        if (query.issueTitle.isNotBlank()) {
            result.add(clean("\"${query.issueTitle}\" $series comics"))
        }
        if (arcHint.isBlank() && query.issueTitle.isBlank() && series.isNotBlank() && issueLabel.isNotBlank()) {
            result.add(clean("$series $issueLabel story arc"))
        }
        if (series.isNotBlank()) result.add(clean("$series comics series"))
        if (arcHint.isBlank() && query.issueTitle.isBlank() && series.isNotBlank() && issueLabel.isNotBlank()) {
            result.add(clean("$series $issueLabel story"))
        }
        return result.take(3)
    }

    private fun buildSearchUrl(lang: String, search: String): String {
        val encoded = URLEncoder.encode(search, "UTF-8").replace("+", "%20")
        return "https://$lang.wikipedia.org/w/api.php" +
            "?action=query&generator=search&gsrsearch=$encoded&gsrlimit=5" +
            "&gsrnamespace=0&prop=revisions%7Ccategories&rvprop=content&rvslots=main" +
            "&cllimit=20&clshow=%21hidden&redirects=1&format=json&formatversion=2"
    }

    private fun httpGet(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 12_000
        connection.readTimeout = 25_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "PanelReaderOrganizer/1.0 (Windows PC comic organizer; open metadata check)")
        connection.setRequestProperty("Accept", "application/json")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("Wikipedia HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        fun parseGeneratorSearchPages(json: String): List<WikiSearchPage> {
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
}

/** Keyless OpenLibrary search fallback for publication year and author hints. */
class OpenLibraryClient {

    fun lookup(query: EnrichmentQuery): OpenLibraryInfo? {
        val searchTerm = listOf(query.seriesName, query.localArc, query.folderArcHint, query.issueTitle)
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?: return null
        val encoded = URLEncoder.encode(searchTerm, "UTF-8").replace("+", "%20")
        val url = "https://openlibrary.org/search.json?q=$encoded&limit=3&fields=title,first_publish_year,author_name,publisher"
        val json = try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "PanelReaderOrganizer/1.0 (Windows PC comic organizer)")
            try {
                if (connection.responseCode !in 200..299) return null
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                connection.disconnect()
            }
        } catch (_: Throwable) {
            return null
        }
        return parseOpenLibrary(json, searchTerm)
    }

    companion object {
        fun parseOpenLibrary(json: String, queryText: String): OpenLibraryInfo? {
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
