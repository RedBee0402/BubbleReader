package com.bubblereader.data.organization

import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.ComicMetadata
import com.bubblereader.data.model.MetadataStatus
import com.bubblereader.data.model.ProcessingStatus
import com.bubblereader.data.model.ReadingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicOrganizationPlannerTest {
    private fun comic(title: String) = ComicEntity(
        id = 1L,
        title = title,
        localFilePath = "C:/comics/1.cbz",
        coverImagePath = "",
        format = "CBZ",
        pageCount = 24,
        readingDirection = ReadingDirection.LTR,
        processingStatus = ProcessingStatus.READY,
    )

    @Test
    fun buildsQueryFromComicInfoMetadataFirst() {
        val comic = comic("Uncanny X-Men #130")
        val metadata = ComicMetadata(
            title = "Dark Phoenix Saga, Part 2",
            series = "Uncanny X-Men",
            number = "130",
            storyArc = "Dark Phoenix Saga",
            coverDate = "1980-02",
        )
        val query = ComicOrganizationPlanner.buildQuery(comic, metadata)
        assertEquals("Uncanny X-Men", query.seriesName)
        assertEquals(130.0, query.issueNumber!!, 0.001)
        assertEquals("#130", query.issueLabel)
        assertEquals("Dark Phoenix Saga, Part 2", query.issueTitle)
        assertEquals("Dark Phoenix Saga", query.localArc)
        assertEquals(1980, query.localYear)
        assertEquals(2, query.localMonth)
    }

    @Test
    fun buildsFallbackQueryFromFileName() {
        val query = ComicOrganizationPlanner.buildQuery(comic("Uncanny X-Men 135 (Dark Phoenix)"), null)
        assertEquals("Uncanny X-Men", query.seriesName)
        assertEquals(135.0, query.issueNumber!!, 0.001)
        assertTrue(query.issueTitle.contains("Dark Phoenix", ignoreCase = true))
    }

    @Test
    fun wikipediaArcProducesVerifiedStoryAndKey() {
        val query = EnrichmentQuery("Uncanny X-Men", 130.0, "#130", "", "", 1980, 2)
        val arc = ArcCandidate(
            title = "The Dark Phoenix Saga",
            startYear = 1980,
            startMonth = 1,
            endYear = 1980,
            publisher = "Marvel Comics",
            issuesText = "The Uncanny X-Men #129–138",
            sourceUrl = "https://en.wikipedia.org/wiki/The_Dark_Phoenix_Saga",
            score = 18,
        )
        val plan = ComicOrganizationPlanner.plan(query, arc, null, null, networkFailed = false)
        assertEquals(MetadataStatus.VERIFIED, plan.status)
        assertEquals("The Dark Phoenix Saga", plan.storyArc)
        assertEquals("the dark phoenix saga|1980", plan.storyArcKey)
        assertEquals(1980, plan.arcStartYear)
        assertEquals(1, plan.arcStartMonth)
        assertEquals(1980, plan.chronologyYear)
        assertEquals(2, plan.chronologyMonth) // local cover date month wins for the issue itself
        assertTrue(plan.source.contains("Wikipedia"))
    }

    @Test
    fun localArcWithoutExternalMatchIsPartial() {
        val query = EnrichmentQuery("Uncanny X-Men", 130.0, "#130", "", "Dark Phoenix Saga", 1980, 2)
        val plan = ComicOrganizationPlanner.plan(query, arc = null, series = null, openLibrary = null, networkFailed = false)
        assertEquals(MetadataStatus.PARTIAL, plan.status)
        assertEquals("Dark Phoenix Saga", plan.storyArc)
        assertEquals("dark phoenix saga|1980", plan.storyArcKey)
        assertEquals("ComicInfo.xml", plan.source)
    }

    @Test
    fun seriesOnlyAndOpenLibraryOnlyArePartialWithoutArc() {
        val query = EnrichmentQuery("Uncanny X-Men", 130.0, "#130", "", "", null, null)
        val seriesPlan = ComicOrganizationPlanner.plan(
            query,
            arc = null,
            series = SeriesCandidate("Uncanny X-Men", 1963, null, "Marvel Comics", "url", 12),
            openLibrary = null,
            networkFailed = false,
        )
        assertEquals(MetadataStatus.PARTIAL, seriesPlan.status)
        assertEquals("", seriesPlan.storyArc)
        assertEquals("Uncanny X-Men", seriesPlan.seriesName)
        assertEquals(1963, seriesPlan.chronologyYear)

        val openLibraryPlan = ComicOrganizationPlanner.plan(
            query,
            arc = null,
            series = null,
            openLibrary = OpenLibraryInfo("X-Men", 1994, listOf("Author"), "url"),
            networkFailed = false,
        )
        assertEquals(MetadataStatus.PARTIAL, openLibraryPlan.status)
        assertEquals(1994, openLibraryPlan.chronologyYear)
        assertTrue(openLibraryPlan.source.contains("OpenLibrary"))
    }

    @Test
    fun noMatchAndNetworkFailureStatuses() {
        val queryNoArc = EnrichmentQuery("Unknown Indie Comic", 3.0, "#3", "", "", 2020, null)
        val notFound = ComicOrganizationPlanner.plan(queryNoArc, null, null, null, networkFailed = false)
        assertEquals(MetadataStatus.NOT_FOUND, notFound.status)
        assertEquals("", notFound.storyArc)
        assertEquals(2020, notFound.chronologyYear)

        val queryWithLocalArc = queryNoArc.copy(localArc = "Local Arc")
        val failed = ComicOrganizationPlanner.plan(queryWithLocalArc, null, null, null, networkFailed = true)
        assertEquals(MetadataStatus.ERROR, failed.status)
        assertEquals("ComicInfo.xml", failed.source)
        assertEquals("Local Arc", failed.storyArc)
        assertEquals(2020, failed.chronologyYear)
    }
}
