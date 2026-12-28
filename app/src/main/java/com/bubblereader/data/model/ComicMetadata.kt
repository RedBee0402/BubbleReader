package com.bubblereader.data.model

import java.io.ByteArrayInputStream
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * Offline metadata read from a ComicInfo.xml file stored inside a CBZ/CBR archive.
 * Used by the in-reader "О комиксе" (local X-Ray) panel.
 */
data class ComicMetadata(
    val title: String = "",
    val series: String = "",
    val number: String = "",
    val writer: String = "",
    val penciller: String = "",
    val publisher: String = "",
    val year: String = "",
    val genre: String = "",
    val summary: String = "",
    val characters: List<String> = emptyList(),
    val notes: String = "",
    val pageCount: Int? = null,
    val storyArc: String = "",
    val coverDate: String = "",
) {
    val hasAnyContent: Boolean
        get() = title.isNotBlank() || series.isNotBlank() || writer.isNotBlank() ||
            penciller.isNotBlank() || publisher.isNotBlank() || summary.isNotBlank() ||
            characters.isNotEmpty() || notes.isNotBlank() || genre.isNotBlank() ||
            storyArc.isNotBlank() || coverDate.isNotBlank()

    val authorsLabel: String
        get() = listOf(writer, penciller).filter { it.isNotBlank() }.distinct().joinToString(", ")
}

object ComicInfoParser {
    private val knownFields = setOf(
        "title", "series", "number", "writer", "penciller", "publisher", "year",
        "genre", "summary", "characters", "notes", "pagecount", "storyarc", "coverdate"
    )

    fun parse(xml: String?): ComicMetadata? {
        if (xml.isNullOrBlank()) return null
        val document = runCatching {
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
        }.getOrNull() ?: return null

        val root = document.documentElement ?: return null
        val values = HashMap<String, String>()
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val element = node as Element
            val key = (element.localName ?: element.tagName).substringAfter(':').lowercase(Locale.ROOT)
            if (key in knownFields) {
                val text = element.textContent?.trim().orEmpty()
                if (text.isNotEmpty()) values[key] = text
            }
        }
        if (values.isEmpty()) return null

        val characters = values["characters"]
            .orEmpty()
            .split(',', ';', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return ComicMetadata(
            title = values["title"].orEmpty(),
            series = values["series"].orEmpty(),
            number = values["number"].orEmpty(),
            writer = values["writer"].orEmpty(),
            penciller = values["penciller"].orEmpty(),
            publisher = values["publisher"].orEmpty(),
            year = values["year"].orEmpty(),
            genre = values["genre"].orEmpty(),
            summary = values["summary"].orEmpty(),
            characters = characters,
            notes = values["notes"].orEmpty(),
            pageCount = values["pagecount"]?.toIntOrNull(),
            storyArc = values["storyarc"].orEmpty(),
            coverDate = values["coverdate"].orEmpty(),
        ).takeIf { it.hasAnyContent }
    }
}
