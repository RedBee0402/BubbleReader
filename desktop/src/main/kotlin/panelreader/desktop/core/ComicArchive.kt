package panelreader.desktop.core

import com.github.junrar.Archive
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile

/** Reads ComicInfo.xml from CBZ/ZIP and CBR/RAR archives; PDFs fall back to file/folder hints. */
object ComicArchive {
    private const val MAX_XML_BYTES = 2 * 1024 * 1024

    val supportedExtensions: Set<String> = setOf("cbz", "cbr", "pdf", "zip", "rar")

    fun readComicInfo(file: File): ComicMetadata? {
        val xml = readComicInfoXml(file) ?: return null
        return ComicInfoParser.parse(xml)
    }

    fun readComicInfoXml(file: File): String? {
        return when (file.extension.lowercase(Locale.ROOT)) {
            "cbz", "zip" -> runCatching { readFromZip(file) }.getOrNull()
            "cbr", "rar" -> runCatching { readFromRar(file) }.getOrNull()
            else -> null
        }
    }

    private fun readFromZip(file: File): String? {
        ZipFile(file).use { zip ->
            val entry = zip.entries().asSequence().firstOrNull {
                !it.isDirectory && it.name.substringAfterLast('/').equals("ComicInfo.xml", ignoreCase = true)
            } ?: return null
            if (entry.size > MAX_XML_BYTES) return null
            zip.getInputStream(entry).use { input -> return readLimited(input) }
        }
    }

    private fun readFromRar(file: File): String? {
        val archive = Archive(file)
        try {
            val header = archive.fileHeaders.firstOrNull {
                !it.isDirectory && it.fileName.substringAfterLast('\\').substringAfterLast('/')
                    .equals("ComicInfo.xml", ignoreCase = true)
            } ?: return null
            archive.getInputStream(header).use { input -> return readLimited(input) }
        } finally {
            runCatching { archive.close() }
        }
    }

    private fun readLimited(input: InputStream): String? {
        val bytes = input.readNBytes(MAX_XML_BYTES + 1)
        if (bytes.isEmpty() || bytes.size > MAX_XML_BYTES) return null
        return String(bytes, Charsets.UTF_8)
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
