package com.bubblereader.data.opds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpdsClientTest {
    private val sampleFeed = """
        <?xml version="1.0" encoding="utf-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom" xmlns:opds="http://opds-spec.org/2010/catalog">
          <id>urn:komga:root</id>
          <title>Komga Library</title>
          <link rel="self" href="http://192.168.1.10:25600/opds/v1.2"/>
          <link rel="next" href="/opds/v1.2?page=2"/>
          <entry>
            <id>series-1</id>
            <title>Наруто</title>
            <author><name>Автор Тестов</name></author>
            <summary>История о молодом ниндзя.</summary>
            <link rel="subsection" href="/opds/v1.2/series/series-1" type="application/atom+xml;profile=opds-catalog;kind=acquisition"/>
          </entry>
          <entry>
            <id>book-42</id>
            <title>Наруто #1</title>
            <author><name>Автор Тестов</name></author>
            <link rel="http://opds-spec.org/acquisition/open-access" href="http://192.168.1.10:25600/opds/v1.2/books/42/file.cbz" type="application/vnd.comicbook+zip"/>
            <link rel="http://opds-spec.org/image" href="/image/42"/>
          </entry>
          <entry>
            <id>book-43</id>
            <title>Наруто #2</title>
            <link rel="http://opds-spec.org/acquisition" href="/opds/v1.2/files/43.pdf" type="application/pdf"/>
            <content type="text">Второй выпуск</content>
          </entry>
        </feed>
    """.trimIndent()

    @Test
    fun parsesTitleNextLinkAndEntries() {
        val feed = OpdsClient().parseFeed(sampleFeed, "http://192.168.1.10:25600/opds/v1.2")

        assertEquals("Komga Library", feed.title)
        assertEquals("http://192.168.1.10:25600/opds/v1.2?page=2", feed.nextUrl)
        assertEquals(3, feed.entries.size)

        val series = feed.entries[0]
        assertEquals("Наруто", series.title)
        assertTrue(series.isNavigable)
        assertEquals("http://192.168.1.10:25600/opds/v1.2/series/series-1", series.navigationUrl)
        assertNull(series.primaryDownload)

        val book = feed.entries[1]
        assertEquals("Автор Тестов", book.authors)
        val download = book.primaryDownload
        assertNotNull(download)
        assertEquals("CBZ", download!!.format)
        assertEquals("Наруто #1", book.title)
        // Image links must not be treated as navigation or downloads.
        assertNull(book.navigationUrl)

        val pdf = feed.entries[2].primaryDownload
        assertNotNull(pdf)
        assertEquals("PDF", pdf!!.format)
        assertEquals("http://192.168.1.10:25600/opds/v1.2/files/43.pdf", pdf.url)
        assertEquals("Второй выпуск", feed.entries[2].summary)
    }

    @Test(expected = OpdsException::class)
    fun rejectsNonXmlResponse() {
        OpdsClient().parseFeed("<html><body>not a feed", "http://example.org/opds")
    }
}
