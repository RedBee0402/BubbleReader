package com.bubblereader.data.organization

import java.util.Locale

data class WikiInfobox(
    val type: String,
    val params: Map<String, String>,
) {
    fun param(vararg names: String): String {
        for (name in names) {
            val value = params[name.lowercase(Locale.ROOT)]
            if (!value.isNullOrBlank()) return value
        }
        return ""
    }

    val isArcInfobox: Boolean
        get() {
            val t = type.lowercase(Locale.ROOT)
            return t.contains("comics story arc") || t.contains("comic story arc") ||
                t.contains("comics storyline") || t.contains("сюжетная арка")
        }

    val isSeriesInfobox: Boolean
        get() {
            if (isArcInfobox) return false
            val t = type.lowercase(Locale.ROOT)
            return t.contains("comics series") || t.contains("comic book title") ||
                t.contains("comics title") || t.contains("comics limited series") ||
                t.contains("ongoing comics") || t.contains("comic strip series") ||
                t.contains("карточка комикса")
        }
}

/**
 * Lightweight, dependency-free parser for Wikipedia infobox templates.
 * It understands balanced {{templates}} and [[wiki links]], so nested values such as
 * {{hlist|...}} or {{collapsible list|...}} do not break parameter extraction.
 */
object WikiInfoboxParser {
    private val COMMENT_REGEX = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)
    private val REF_REGEX = Regex("""<ref\b[^>]*/>|<ref\b[^>]*>.*?</ref>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TEMPLATE_START = Regex("""\{\{\s*([^{}|\n]{2,90})""")
    private val LINK_REGEX = Regex("""\[\[([^\[\]]+)\]\]""")
    private val TEMPLATE_REGEX = Regex("""\{\{([^{}]*)\}\}""")
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val SPACE_REGEX = Regex("""\s+""")

    fun parse(wikitext: String): List<WikiInfobox> {
        if (wikitext.isBlank()) return emptyList()
        val cleaned = REF_REGEX.replace(COMMENT_REGEX.replace(wikitext, " "), " ")
        val infoboxes = ArrayList<WikiInfobox>()
        var searchFrom = 0
        while (searchFrom < cleaned.length) {
            val match = TEMPLATE_START.find(cleaned, searchFrom) ?: break
            val start = match.range.first
            val end = findTemplateEnd(cleaned, start)
            if (end < 0) break
            val body = cleaned.substring(start + 2, end - 2)
            val parts = splitTopLevel(body, '|')
            val rawType = parts.firstOrNull().orEmpty().trim()
            val lowerType = rawType.lowercase(Locale.ROOT)
            val isCandidate = lowerType.contains("infobox") || lowerType.contains("карточка") ||
                lowerType.contains("сюжетная арка") || lowerType.contains("комикс")
            if (isCandidate) {
                val params = LinkedHashMap<String, String>()
                parts.drop(1).forEach { part ->
                    val eq = findTopLevelChar(part, '=')
                    if (eq > 0) {
                        val key = part.substring(0, eq).trim().lowercase(Locale.ROOT)
                        val value = cleanMarkup(part.substring(eq + 1))
                        if (key.isNotEmpty()) params[key] = value
                    }
                }
                infoboxes.add(WikiInfobox(type = rawType.substringBefore("<!--").trim(), params = params))
            }
            searchFrom = end
        }
        return infoboxes
    }

    private fun findTemplateEnd(text: String, start: Int): Int {
        var depth = 0
        var i = start
        while (i < text.length - 1) {
            if (text[i] == '{' && text[i + 1] == '{') {
                depth++
                i += 2
            } else if (text[i] == '}' && text[i + 1] == '}') {
                depth--
                i += 2
                if (depth == 0) return i
            } else {
                i++
            }
        }
        return -1
    }

    private fun splitTopLevel(text: String, delimiter: Char): List<String> {
        val result = ArrayList<String>()
        var curly = 0
        var square = 0
        var start = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '{' && i + 1 < text.length && text[i + 1] == '{') {
                curly++
                i += 2
                continue
            }
            if (c == '}' && i + 1 < text.length && text[i + 1] == '}') {
                curly = (curly - 1).coerceAtLeast(0)
                i += 2
                continue
            }
            if (c == '[' && i + 1 < text.length && text[i + 1] == '[') {
                square++
                i += 2
                continue
            }
            if (c == ']' && i + 1 < text.length && text[i + 1] == ']') {
                square = (square - 1).coerceAtLeast(0)
                i += 2
                continue
            }
            if (c == delimiter && curly == 0 && square == 0) {
                result.add(text.substring(start, i))
                start = i + 1
            }
            i++
        }
        result.add(text.substring(start))
        return result
    }

    private fun findTopLevelChar(text: String, target: Char): Int {
        var curly = 0
        var square = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '{' && i + 1 < text.length && text[i + 1] == '{') {
                curly++
                i += 2
                continue
            }
            if (c == '}' && i + 1 < text.length && text[i + 1] == '}') {
                curly = (curly - 1).coerceAtLeast(0)
                i += 2
                continue
            }
            if (c == '[' && i + 1 < text.length && text[i + 1] == '[') {
                square++
                i += 2
                continue
            }
            if (c == ']' && i + 1 < text.length && text[i + 1] == ']') {
                square = (square - 1).coerceAtLeast(0)
                i += 2
                continue
            }
            if (c == target && curly == 0 && square == 0) return i
            i++
        }
        return -1
    }

    fun cleanMarkup(raw: String): String {
        var text = raw
        repeat(4) {
            val before = text
            text = LINK_REGEX.replace(text) { match ->
                val inner = match.groupValues[1]
                if (inner.contains('|')) inner.substringAfterLast('|') else inner
            }
            text = TEMPLATE_REGEX.replace(text) { match ->
                val parts = splitTopLevel(match.groupValues[1], '|')
                if (parts.size <= 1) {
                    ""
                } else {
                    parts.drop(1).joinToString(" ") { part ->
                        val eq = findTopLevelChar(part, '=')
                        if (eq > 0) part.substring(eq + 1).trim() else part.trim()
                    }
                }
            }
            if (text == before) return@repeat
        }
        text = HTML_TAG_REGEX.replace(text, " ")
        text = text.replace("'''", "").replace("''", "")
        text = text.replace("&nbsp;", " ").replace("&amp;", "&").replace("&ndash;", "–").replace("&mdash;", "—")
        return text.replace(SPACE_REGEX, " ").trim()
    }
}
