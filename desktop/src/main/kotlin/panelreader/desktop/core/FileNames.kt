package panelreader.desktop.core

import java.io.File

/** Windows-safe file and folder names. */
object FileNames {
    private val ILLEGAL = Regex("""[<>:"/\\|?*\u0000-\u001F]""")
    private val SPACES = Regex("""\s+""")
    private val RESERVED = setOf("CON", "PRN", "AUX", "NUL", "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9", "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9")

    fun sanitizeSegment(raw: String, fallback: String = "Без названия", maxLength: Int = 110): String {
        var text = raw.replace(ILLEGAL, " ").replace(SPACES, " ").trim()
        text = text.trimEnd('.', ' ', '-')
        if (text.isBlank()) text = fallback
        val base = text.substringBefore('.').uppercase()
        if (base in RESERVED) text = "_$text"
        if (text.length > maxLength) text = text.take(maxLength).trimEnd('.', ' ', '-')
        return text.ifBlank { fallback }
    }

    /** Returns [baseName] or "baseName (2)", "baseName (3)"… if the directory already contains it. */
    fun uniqueFile(directory: File, baseName: String, extension: String, occupied: Set<String> = emptySet()): File {
        val ext = extension.trimStart('.').let { if (it.isBlank()) "" else ".$it" }
        var candidate = File(directory, "$baseName$ext")
        var counter = 2
        while (candidate.exists() || occupied.contains(candidate.absolutePath.lowercase())) {
            candidate = File(directory, "$baseName ($counter)$ext")
            counter++
        }
        return candidate
    }
}
