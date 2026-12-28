package panelreader.desktop.core

import java.io.File
import java.net.UnknownHostException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkFallbackTest {

    private val query = EnrichmentQuery(
        seriesName = "Uncanny X-Men",
        issueNumber = 130.0,
        issueLabel = "#130",
        issueTitle = "",
        localArc = "",
        localYear = null,
        localMonth = null,
    )

    @Test
    fun openLibraryIsTriedWhenWikipediaFails() {
        val lookup = OnlineMetadataLookup(
            wikipediaLookup = { WikiLookupOutcome(arc = null, series = null, language = "en", networkError = "таймаут") },
            openLibraryLookup = { OpenLibraryOutcome(info = OpenLibraryInfo("X-Men", 1994, emptyList(), "url"), error = null) },
        )
        val result = lookup.lookup(query)
        assertNull("OpenLibrary worked, so this is not a total network failure", result.networkError)
        assertEquals("X-Men", result.openLibrary?.title)
        assertNotNull(result.warning)
        assertTrue(result.warning!!.contains("Википедия"))
    }

    @Test
    fun failureIsReportedOnlyWhenEveryServiceFails() {
        val lookup = OnlineMetadataLookup(
            wikipediaLookup = { WikiLookupOutcome(arc = null, series = null, language = "en", networkError = "DNS не найден") },
            openLibraryLookup = { OpenLibraryOutcome(info = null, error = "HTTP 503") },
        )
        val result = lookup.lookup(query)
        assertNull(result.openLibrary)
        assertNull(result.warning)
        assertNotNull(result.networkError)
        assertTrue(result.networkError!!.contains("Википедия"))
        assertTrue(result.networkError!!.contains("OpenLibrary"))
    }

    @Test
    fun openLibraryFailureAloneDoesNotMeanNoNetwork() {
        val lookup = OnlineMetadataLookup(
            wikipediaLookup = { WikiLookupOutcome(arc = null, series = null, language = "en", networkError = null) },
            openLibraryLookup = { OpenLibraryOutcome(info = null, error = "таймаут") },
        )
        val result = lookup.lookup(query)
        assertNull(result.networkError)
        assertNotNull(result.warning)
        assertTrue(result.warning!!.contains("OpenLibrary"))
    }

    @Test
    fun lookupCacheReusesResultForSameQuery() {
        var wikiCalls = 0
        var openLibraryCalls = 0
        val lookup = OnlineMetadataLookup(
            wikipediaLookup = {
                wikiCalls++
                WikiLookupOutcome(arc = null, series = null, language = "en", networkError = "таймаут")
            },
            openLibraryLookup = {
                openLibraryCalls++
                OpenLibraryOutcome(info = null, error = null)
            },
        )
        lookup.lookup(query)
        lookup.lookup(query)
        assertEquals(1, wikiCalls)
        assertEquals(1, openLibraryCalls)
    }

    @Test
    fun organizerPlanKeepsDetailedNetworkReasonInNote() {
        val base = Files.createTempDirectory("panel-network-test").toFile()
        try {
            val source = File(base, "Comics").apply { mkdirs() }
            val comic = File(source, "Indie/001.cbz")
            comic.parentFile.mkdirs()
            ZipOutputStream(comic.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("page1.jpg"))
                zip.write("page".toByteArray())
                zip.closeEntry()
            }
            val failingLookup = object : MetadataLookup {
                override fun lookup(query: EnrichmentQuery) =
                    LookupResult(networkError = "Википедия: таймаут (Connect timed out); OpenLibrary: HTTP 503")
            }
            val plan = ComicOrganizer(
                OrganizerOptions(sourceDir = source, targetDir = File(base, "Sorted"), onlineLookup = true),
                failingLookup,
            ).plan()
            val item = plan.items.single()
            assertEquals(MetadataStatus.ERROR, item.organization.status)
            assertTrue(item.organization.note.contains("недоступны"))
            assertTrue(item.organization.note.contains("таймаут"))
            assertTrue(item.organization.note.contains("OpenLibrary"))
            assertFalse(item.organization.note.length > 360)
        } finally {
            base.deleteRecursively()
        }
    }

    @Test
    fun networkErrorMessagesAreReadable() {
        assertTrue(NetworkSupport.describeError(UnknownHostException("en.wikipedia.org")).contains("DNS"))
        assertTrue(NetworkSupport.describeError(java.net.SocketTimeoutException("Read timed out")).contains("таймаут"))
        assertTrue(NetworkSupport.describeError(javax.net.ssl.SSLHandshakeException("PKIX")).contains("TLS/SSL"))
    }
}
