package panelreader.desktop.core

import java.text.Normalizer
import java.util.Locale

object OrganizationText {
    private val NON_WORD = Regex("""[^\p{L}\p{N}]+""")
    private val MULTISPACE = Regex("""\s+""")

    private val ISSUE_TOKEN_REGEX = Regex(
        """(?i)\b(?:#\s*\d+(?:\.\d+)?|no\.?\s*\d+|issue\s*\d+|ch(?:apter)?\.?\s*\d+|выпуск\s*\d+|том\s*\d+)\b"""
    )
    private val YEAR_REGEX = Regex("""\b(18[5-9]\d|19\d{2}|20\d{2}|2100)\b""")
    private val MONTH_NUMBER_REGEX = Regex("""^\s*(1[0-2]|0?[1-9])(?:\s*[/.\-]\s*\d{1,4})?\s*$""")

    private val STOP_WORDS = setOf(
        "the", "and", "of", "in", "to", "a", "an", "for", "on", "at", "by", "from", "with", "comics", "comic",
        "book", "books", "story", "arc", "storyline", "storylines", "saga", "серия", "комикс", "комиксы", "арка",
        "история", "выпуск", "часть"
    )

    fun normalize(raw: String): String {
        val lower = raw.lowercase(Locale.ROOT).replace('ё', 'е').replace('Ё', 'е')
        val decomposed = runCatching { Normalizer.normalize(lower, Normalizer.Form.NFKD) }.getOrDefault(lower)
        val stripped = decomposed.replace(Regex("""\p{M}+"""), "")
        return NON_WORD.replace(stripped, " ").trim().replace(MULTISPACE, " ")
    }

    fun tokens(raw: String): List<String> = normalize(raw).split(' ').filter { it.isNotEmpty() }

    fun significantTokens(raw: String): List<String> {
        return tokens(raw).filter { it.length >= 3 && it !in STOP_WORDS }
    }

    fun tokenOverlap(a: String, b: String): Float {
        val left = significantTokens(a).toSet()
        val right = significantTokens(b).toSet()
        if (left.isEmpty() || right.isEmpty()) return 0f
        val common = left.intersect(right).size
        return common.toFloat() / minOf(left.size, right.size).toFloat()
    }

    fun arcKey(arcTitle: String, startYear: Int): String {
        val norm = normalize(arcTitle)
        if (norm.isBlank()) return ""
        return "$norm|${startYear.coerceAtLeast(0)}"
    }

    fun extractTitleHint(rawTitle: String, seriesName: String, parsedIssueLabel: String): String {
        var text = rawTitle
        if (seriesName.isNotBlank()) {
            val idx = text.lowercase(Locale.ROOT).indexOf(seriesName.lowercase(Locale.ROOT))
            if (idx >= 0) text = text.removeRange(idx, idx + seriesName.length)
        }
        parsedIssueLabel.takeIf { it.isNotBlank() }?.let { label ->
            val lower = text.lowercase(Locale.ROOT)
            val target = label.lowercase(Locale.ROOT)
            val idx = lower.indexOf(target)
            if (idx >= 0) text = text.removeRange(idx, idx + label.length)
        }
        text = ISSUE_TOKEN_REGEX.replace(text, " ")
        text = text.replace(Regex("""^[\s\-–—:.,()\[\]]+|[\s\-–—:.,()\[\]]+$"""), " ")
        text = text.replace(Regex("""\s+"""), " ").trim()
        val normalized = normalize(text)
        return if (normalized.isBlank() || normalized == normalize(seriesName)) "" else text
    }

    fun parseMonth(raw: String?): Int? {
        val value = raw?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (value.isBlank()) return null
        val english = listOf(
            "january", "february", "march", "april", "may", "june",
            "july", "august", "september", "october", "november", "december"
        )
        english.forEachIndexed { index, name ->
            if (value.startsWith(name.take(3)) && (value.startsWith(name) || value.length <= 4)) return index + 1
        }
        val russian = listOf(
            "январ", "феврал", "март", "апрел", "ма", "июн",
            "июл", "август", "сентябр", "октябр", "ноябр", "декабр"
        )
        russian.forEachIndexed { index, stem ->
            if (index != 4 && value.startsWith(stem)) return index + 1
        }
        return MONTH_NUMBER_REGEX.find(value)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..12 }
    }

    fun parseYear(raw: String?): Int? {
        return YEAR_REGEX.find(raw.orEmpty())?.value?.toIntOrNull()?.takeIf { it in 1850..2100 }
    }

    fun parseAllYears(raw: String?): List<Int> {
        return YEAR_REGEX.findAll(raw.orEmpty()).mapNotNull { it.value.toIntOrNull()?.takeIf { y -> y in 1850..2100 } }.toList()
    }

    /** Extracts the inclusive issue range of a story arc from infobox text like "The Uncanny X-Men #129–138". */
    fun parseIssueRange(rawText: String?): Pair<Int, Int>? {
        val text = rawText.orEmpty()
        if (text.isBlank()) return null
        val range = Regex("""#?\s*(\d{1,4})\s*(?:[-–—−]|to|по)\s*#?\s*(\d{1,4})""", RegexOption.IGNORE_CASE)
            .find(text)
        if (range != null) {
            val from = range.groupValues[1].toIntOrNull() ?: 0
            val to = range.groupValues[2].toIntOrNull() ?: 0
            if (from in 1..999 && to >= from && to - from in 0..80) return from to to
        }
        val single = Regex("""#\s*(\d{1,4})\b""").find(text)
            ?: Regex("""(?:no\.?|issue|выпуск\w*)\s*(\d{1,4})\b""", RegexOption.IGNORE_CASE).find(text)
        val number = single?.groupValues?.get(1)?.toIntOrNull() ?: return null
        return if (number in 1..999) number to number else null
    }

    fun issueNumberInText(rawText: String, issueNumber: Double): Boolean {
        if (issueNumber <= 0.0) return false
        val normalizedNumber = if (issueNumber % 1.0 == 0.0) issueNumber.toInt().toString() else null
        if (normalizedNumber != null) {
            val number = Regex.escape(normalizedNumber)
            val range = Regex(
                """#?\s*(\d{1,4})\s*(?:[-–—−]|to|по)\s*#?\s*(\d{1,4})""",
                RegexOption.IGNORE_CASE,
            )
            for (match in range.findAll(rawText)) {
                val from = match.groupValues[1].toIntOrNull() ?: continue
                val to = match.groupValues[2].toIntOrNull() ?: continue
                if (from <= to && to - from in 0..120 && issueNumber.toInt() in from..to) return true
            }
            val single = Regex("""#\s*0*$number\b|(?:no\.?|issue|выпуск\w*)\s*0*$number\b""", RegexOption.IGNORE_CASE)
            return single.containsMatchIn(rawText)
        }
        val token = Regex.escape(issueNumber.toString().trimEnd('0').trimEnd('.'))
        return Regex("""#\s*$token\b""").containsMatchIn(rawText)
    }

    /** Formats an issue number as a human-readable label ("#130", "#1.5"). */
    fun formatIssueLabel(issueNumber: Double): String {
        if (issueNumber <= 0.0) return ""
        return if (issueNumber % 1.0 == 0.0) {
            "#${issueNumber.toInt()}"
        } else {
            "#${issueNumber.toString().trimEnd('0').trimEnd('.')}"
        }
    }

    /**
     * Extracts an issue number from file names that are just a number ("130.cbz", "001.cbz",
     * "130 (Dark Phoenix).cbz"). Used only when a series is known from ComicInfo.xml or folders.
     */
    fun extractBareIssueNumber(rawTitle: String): Double? {
        val cleaned = rawTitle
            .replace('_', ' ')
            .replace(Regex("""\s*(?:\([^)]*\)|\[[^\]]*\])\s*$"""), "")
            .trim()
        val match = Regex(
            """^(?:#|no\.?|issue|выпуск)?\s*0*(\d{1,4})(?:\.(\d+))?(?:\s*[-–—:]\s*.+)?$""",
            RegexOption.IGNORE_CASE,
        ).matchEntire(cleaned) ?: return null
        val whole = match.groupValues[1].toIntOrNull() ?: return null
        if (whole !in 1..999) return null
        val fraction = match.groupValues[2].takeIf { it.isNotBlank() }
            ?.let { ".$it".toDoubleOrNull() } ?: 0.0
        return whole + fraction
    }
}
