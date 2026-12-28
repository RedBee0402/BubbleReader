package com.bubblereader.data.organization

import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.MetadataStatus
import com.bubblereader.data.model.ProcessingStatus
import com.bubblereader.data.model.ReadingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderOrganizationTest {

    private fun comic(title: String, folder: String = "") = ComicEntity(
        id = 1L,
        title = title,
        localFilePath = "C:/comics/1.cbz",
        coverImagePath = "",
        format = "CBZ",
        pageCount = 24,
        readingDirection = ReadingDirection.LTR,
        processingStatus = ProcessingStatus.READY,
        sourceFolderPath = folder,
    )

    private val darkPhoenixInfobox = """
        {{Infobox comics story arc
        |publisher      = [[Marvel Comics]]
        |startmo        = January
        |startyr        = 1980
        |endmo          = October
        |endyr          = 1980
        |titles         = ''[[The Uncanny X-Men]]'' #129–138
        |TPB            = Dark Phoenix Saga
        |cat            = X-Men
        }}
        "'''The Dark Phoenix Saga'''" is an extended [[X-Men]] storyline published by [[Marvel Comics]].
    """.trimIndent()

    private val mutantMassacreInfobox = """
        {{Infobox comics story arc
        |publisher      = [[Marvel Comics]]
        |startyr        = 1986
        |titles         = ''[[The Uncanny X-Men]]'' #210–213
        |cat            = X-Men
        }}
        "'''Mutant Massacre'''" is a storyline published by [[Marvel Comics]].
    """.trimIndent()

    @Test
    fun folderHintsUnderstandNestedCollections() {
        val nested = FolderHints.parse("Marvel/Uncanny X-Men/Dark Phoenix Saga", "Uncanny X-Men")
        assertEquals("Dark Phoenix Saga", nested.arcHint)
        assertTrue(nested.seriesHint.isEmpty())

        val franchise = FolderHints.parse("Marvel/X-Men", "Uncanny X-Men")
        assertTrue(franchise.arcHint.isEmpty())

        val technical = FolderHints.parse("Marvel/Uncanny X-Men/Vol. 1/1980-е", "Uncanny X-Men")
        assertTrue(technical.arcHint.isEmpty())

        val singleWithoutSeries = FolderHints.parse("Marvel/Uncanny X-Men", "")
        assertEquals("Uncanny X-Men", singleWithoutSeries.seriesHint)
        assertTrue(singleWithoutSeries.arcHint.isEmpty())

        val deepWithoutSeries = FolderHints.parse("Marvel/X-Men/Dark Phoenix Saga", "")
        assertEquals("Dark Phoenix Saga", deepWithoutSeries.arcHint)
        assertEquals("X-Men", deepWithoutSeries.seriesHint)

        val generic = FolderHints.parse("Marvel/DC/Комиксы/1980/Том 1", "")
        assertTrue(generic.arcHint.isEmpty())
        assertTrue(generic.seriesHint.isEmpty())
    }

    @Test
    fun buildQueryUsesFolderHierarchyAsHints() {
        val query = ComicOrganizationPlanner.buildQuery(
            comic("Uncanny X-Men #130", "Marvel/Uncanny X-Men/Dark Phoenix Saga"),
            metadata = null,
        )
        assertEquals("Uncanny X-Men", query.seriesName)
        assertEquals(130.0, query.issueNumber!!, 0.001)
        assertEquals("#130", query.issueLabel)
        assertEquals("", query.localArc)
        assertEquals("Dark Phoenix Saga", query.folderArcHint)
        assertEquals("Marvel/Uncanny X-Men/Dark Phoenix Saga", query.folderPath)
        assertEquals(false, query.seriesFromFolder)

        // File name is just a number: series and arc come from the folder tree.
        val numbered = ComicOrganizationPlanner.buildQuery(
            comic("130", "Marvel/Uncanny X-Men/Dark Phoenix Saga"),
            metadata = null,
        )
        assertEquals("Uncanny X-Men", numbered.seriesName)
        assertEquals("Dark Phoenix Saga", numbered.folderArcHint)
        assertEquals(130.0, numbered.issueNumber!!, 0.001)
        assertEquals("#130", numbered.issueLabel)
        assertTrue(numbered.seriesFromFolder)

        // Single folder + numbered file: folder is the series, no invented arc.
        val seriesOnly = ComicOrganizationPlanner.buildQuery(
            comic("002 (Annual)", "Marvel/Uncanny X-Men"),
            metadata = null,
        )
        assertEquals("Uncanny X-Men", seriesOnly.seriesName)
        assertEquals("", seriesOnly.folderArcHint)
        assertEquals(2.0, seriesOnly.issueNumber!!, 0.001)
        assertTrue(seriesOnly.seriesFromFolder)
    }

    @Test
    fun folderArcFallbackGroupsBothOnlineAndOffline() {
        val issue130 = ComicOrganizationPlanner.buildQuery(
            comic("Uncanny X-Men #130", "Marvel/Uncanny X-Men/Dark Phoenix Saga"),
            metadata = null,
        ).copy(localYear = 1980, localMonth = 2)
        val issue131 = issue130.copy(issueNumber = 131.0, issueLabel = "#131", localYear = 1981, localMonth = 3)

        val partial = ComicOrganizationPlanner.plan(
            query = issue130,
            arc = null,
            series = null,
            openLibrary = null,
            networkFailed = false,
        )
        assertEquals(MetadataStatus.PARTIAL, partial.status)
        assertEquals("Dark Phoenix Saga", partial.storyArc)
        assertEquals("dark phoenix saga|0", partial.storyArcKey)
        assertEquals("Папка", partial.source)
        assertTrue(partial.note.contains("папок"))
        assertEquals(1980, partial.chronologyYear)
        assertEquals(0, partial.arcStartYear)

        val second = ComicOrganizationPlanner.plan(issue131, null, null, null, networkFailed = false)
        assertEquals(partial.storyArcKey, second.storyArcKey)

        val offline = ComicOrganizationPlanner.plan(issue130, null, null, null, networkFailed = true)
        assertEquals(MetadataStatus.ERROR, offline.status)
        assertEquals("Dark Phoenix Saga", offline.storyArc)
        assertEquals("dark phoenix saga|0", offline.storyArcKey)
        assertEquals("папка", offline.source)
        assertTrue(offline.note.contains("история из папки"))
    }

    @Test
    fun folderArcHintThatIsActuallyTheSeriesIsDemoted() {
        val demoted = EnrichmentQuery(
            seriesName = "Uncanny X-Men",
            issueNumber = 130.0,
            issueLabel = "#130",
            issueTitle = "",
            localArc = "",
            localYear = 1980,
            localMonth = 2,
            folderArcHint = "X-Men",
            folderPath = "Marvel/X-Men",
        )
        val series = SeriesCandidate("Uncanny X-Men", 1963, null, "Marvel Comics", "url", 12)
        val plan = ComicOrganizationPlanner.plan(demoted, arc = null, series = series, openLibrary = null, networkFailed = false)
        assertEquals("", plan.storyArc)
        assertEquals("", plan.storyArcKey)
        assertEquals(MetadataStatus.PARTIAL, plan.status)
        assertEquals("Wikipedia: Uncanny X-Men", plan.source)

        val confirmedArc = ArcCandidate(
            title = "The Dark Phoenix Saga",
            startYear = 1980,
            startMonth = 1,
            endYear = 1980,
            publisher = "Marvel Comics",
            issuesText = "The Uncanny X-Men #129–138",
            sourceUrl = "url",
            score = 18,
            issueRangeStart = 129,
            issueRangeEnd = 138,
        )
        val verifiedQuery = demoted.copy(folderArcHint = "Dark Phoenix Saga", folderPath = "Marvel/Uncanny X-Men/Dark Phoenix Saga")
        val verified = ComicOrganizationPlanner.plan(verifiedQuery, confirmedArc, series, null, networkFailed = false)
        assertEquals(MetadataStatus.VERIFIED, verified.status)
        assertEquals("The Dark Phoenix Saga", verified.storyArc)
        assertTrue(verified.source.contains("Wikipedia"))
        assertTrue(verified.source.contains("папка"))
        assertEquals(129, verified.arcIssueRangeStart)
        assertEquals(138, verified.arcIssueRangeEnd)
    }

    @Test
    fun folderArcHintMatchesRealStoryArcButNotUnrelatedIssue() {
        val realPage = WikiSearchPage(
            title = "The Dark Phoenix Saga",
            rank = 0,
            wikitext = darkPhoenixInfobox,
            categories = listOf("X-Men storylines", "1980 in comics"),
        )
        val realQuery = EnrichmentQuery(
            seriesName = "Uncanny X-Men",
            issueNumber = 130.0,
            issueLabel = "#130",
            issueTitle = "",
            localArc = "",
            localYear = null,
            localMonth = null,
            folderArcHint = "Dark Phoenix Saga",
        )
        val matched = WikipediaPageMatcher.bestArc(realQuery, listOf(realPage), "en")
        assertNotNull(matched)
        assertEquals("The Dark Phoenix Saga", matched!!.title)
        assertEquals(129, matched.issueRangeStart)
        assertEquals(138, matched.issueRangeEnd)

        val unrelatedPage = WikiSearchPage(
            title = "Mutant Massacre",
            rank = 0,
            wikitext = mutantMassacreInfobox,
            categories = listOf("X-Men storylines"),
        )
        val falseQuery = realQuery.copy(folderArcHint = "X-Men")
        assertNull(WikipediaPageMatcher.bestArc(falseQuery, listOf(unrelatedPage), "en"))
    }
}
