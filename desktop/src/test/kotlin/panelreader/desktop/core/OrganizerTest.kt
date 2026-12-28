package panelreader.desktop.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import panelreader.desktop.OrganizerCli

class OrganizerTest {

    private val tempDirs = ArrayList<File>()

    private fun tempDir(name: String): File {
        val dir = File(Files.createTempDirectory("panel-organizer-$name").toFile(), name)
        dir.mkdirs()
        tempDirs.add(dir.parentFile)
        return dir
    }

    @After
    fun cleanup() {
        tempDirs.forEach { runCatching { it.deleteRecursively() } }
    }

    private fun createCbz(file: File, xml: String? = null, payload: String = file.name) {
        file.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zip.putNextEntry(ZipEntry("page1.jpg"))
            zip.write(payload.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            if (xml != null) {
                zip.putNextEntry(ZipEntry("ComicInfo.xml"))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }

    @Test
    fun folderHintsAndPlannerWorkOnDesktop() {
        val hints = FolderHints.parse("Marvel/Uncanny X-Men/Dark Phoenix Saga", "Uncanny X-Men")
        assertEquals("Dark Phoenix Saga", hints.arcHint)
        assertEquals("", FolderHints.parse("Marvel/X-Men", "Uncanny X-Men").arcHint)

        val query = ComicOrganizationPlanner.buildQuery(
            title = "Uncanny X-Men #130",
            folderPath = "Marvel/Uncanny X-Men/Dark Phoenix Saga",
            metadata = null,
        )
        assertEquals("Uncanny X-Men", query.seriesName)
        assertEquals(130.0, query.issueNumber!!, 0.001)
        assertEquals("#130", query.issueLabel)
        assertEquals("Dark Phoenix Saga", query.folderArcHint)

        val plan = ComicOrganizationPlanner.plan(query, arc = null, series = null, openLibrary = null, networkFailed = false)
        assertEquals(MetadataStatus.PARTIAL, plan.status)
        assertEquals("Dark Phoenix Saga", plan.storyArc)
        assertEquals("dark phoenix saga|0", plan.storyArcKey)
        assertEquals("Папка", plan.source)

        val offline = ComicOrganizationPlanner.plan(query, arc = null, series = null, openLibrary = null, networkFailed = true)
        assertEquals(MetadataStatus.ERROR, offline.status)
        assertEquals("Dark Phoenix Saga", offline.storyArc)
        assertEquals("dark phoenix saga|0", offline.storyArcKey)

        val numbered = ComicOrganizationPlanner.buildQuery(
            title = "130",
            folderPath = "Marvel/Uncanny X-Men/Dark Phoenix Saga",
            metadata = null,
        )
        assertEquals("Uncanny X-Men", numbered.seriesName)
        assertEquals("Dark Phoenix Saga", numbered.folderArcHint)
        assertEquals(130.0, numbered.issueNumber!!, 0.001)
        assertTrue(numbered.seriesFromFolder)
    }

    @Test
    fun planAndApplyOrganizesByFoldersAndCanBeUndone() {
        val source = File(tempDir("Comics"), "")
        val target = File(tempDir("Sorted"), "")
        createCbz(File(source, "Marvel/Uncanny X-Men/Dark Phoenix Saga/Uncanny X-Men #130.cbz"))
        createCbz(File(source, "Marvel/Uncanny X-Men/Dark Phoenix Saga/Uncanny X-Men #131.cbz"))
        createCbz(File(source, "Indie/001.cbz"))
        createCbz(File(source, "Indie/002.cbz"))

        val options = OrganizerOptions(
            sourceDir = source,
            targetDir = target,
            onlineLookup = false,
            sortMode = SortMode.SERIES_AND_ARC,
            renameMode = RenameMode.SERIES_ISSUE,
        )
        val organizer = ComicOrganizer(options)
        val plan = organizer.plan()
        assertEquals(4, plan.items.size)
        assertTrue(plan.items.all { it.action == PlannedAction.MOVE })

        val dest130 = File(target, "Uncanny X-Men/Dark Phoenix Saga/Uncanny X-Men #130.cbz").absoluteFile.normalize()
        val destIndie1 = File(target, "Indie/Indie #1.cbz").absoluteFile.normalize()
        assertTrue(plan.items.any { it.destination == dest130 })
        assertTrue(plan.items.any { it.destination == destIndie1 })
        val indieItem = plan.items.first { it.file.name == "001.cbz" }
        assertEquals("Indie", indieItem.organization.seriesName)
        assertEquals(1.0, indieItem.organization.issueNumber, 0.001)
        val phoenixItem = plan.items.first { it.file.name.endsWith("#130.cbz") }
        assertEquals("Dark Phoenix Saga", phoenixItem.organization.storyArc)
        assertEquals(130.0, phoenixItem.organization.issueNumber, 0.001)

        // Preview must not touch files or create target contents.
        assertTrue(File(source, "Indie/001.cbz").isFile)
        assertFalse(dest130.exists())

        val summary = organizer.apply(plan)
        assertEquals(4, summary.moved)
        assertEquals(0, summary.errors)
        assertTrue(dest130.isFile)
        assertTrue(destIndie1.isFile)
        assertFalse(File(source, "Indie/001.cbz").exists())
        assertFalse("empty source folders should be removed", File(source, "Indie").exists())
        assertNotNull(summary.undoManifestFile)
        assertTrue(summary.undoManifestFile!!.isFile)
        assertNotNull(summary.reportCsvFile)
        assertNotNull(summary.reportJsonFile)
        val csv = summary.reportCsvFile!!.readText(Charsets.UTF_8)
        assertTrue(csv.contains("Uncanny X-Men"))
        assertTrue(csv.contains("Перемещено"))
        val json = summary.reportJsonFile!!.readText(Charsets.UTF_8)
        assertTrue(json.contains("\"storyArc\": \"Dark Phoenix Saga\""))

        val undo = UndoManager.undo(summary.undoManifestFile!!)
        assertEquals(4, undo.restored)
        assertEquals(0, undo.errors)
        assertEquals(0, undo.skipped)
        assertTrue(File(source, "Indie/001.cbz").isFile)
        assertTrue(File(source, "Marvel/Uncanny X-Men/Dark Phoenix Saga/Uncanny X-Men #130.cbz").isFile)
        assertFalse(dest130.exists())
        assertFalse(destIndie1.exists())
    }

    @Test
    fun secondPlanSkipsAlreadyOrganizedFiles() {
        val source = File(tempDir("Comics"), "")
        val target = File(tempDir("Sorted"), "")
        createCbz(File(source, "Marvel/Uncanny X-Men/Dark Phoenix Saga/Uncanny X-Men #130.cbz"))
        createCbz(File(source, "Indie/001.cbz"))
        val options = OrganizerOptions(sourceDir = source, targetDir = target, onlineLookup = false)
        val organizer = ComicOrganizer(options)
        val summary = organizer.apply(organizer.plan())
        assertEquals(2, summary.moved)

        val secondOrganizer = ComicOrganizer(options.copy(sourceDir = target, targetDir = target))
        val secondPlan = secondOrganizer.plan()
        assertEquals(2, secondPlan.items.size)
        assertTrue(
            "expected all files to be already organized: " + secondPlan.items.map { it.action to it.destination },
            secondPlan.items.all { it.action == PlannedAction.SKIP_ALREADY_ORGANIZED },
        )
        val summary2 = ComicOrganizer(options.copy(sourceDir = target, targetDir = target), OfflineMetadataLookup()).apply(secondPlan)
        assertEquals(2, summary2.skipped)
        assertEquals(0, summary2.moved)
        assertNull(summary2.undoManifestFile)
    }

    @Test
    fun duplicateInTargetIsSkippedAndCopyModeKeepsSource() {
        val source = File(tempDir("Src"), "")
        val target = File(tempDir("Dst"), "")
        val sourceFile = File(source, "Indie/001.cbz")
        createCbz(sourceFile, payload = "same-bytes")
        val existingTarget = File(target, "Indie/Indie #1.cbz")
        existingTarget.parentFile.mkdirs()
        sourceFile.copyTo(existingTarget, overwrite = true)

        val plan = ComicOrganizer(OrganizerOptions(source, target, onlineLookup = false)).plan()
        val item = plan.items.single()
        assertEquals(PlannedAction.SKIP_DUPLICATE, item.action)
        assertTrue(sourceFile.isFile)

        val source2 = File(tempDir("Src2"), "")
        val target2 = File(tempDir("Dst2"), "")
        createCbz(File(source2, "Indie/001.cbz"), payload = "copy-bytes")
        val copyOptions = OrganizerOptions(source2, target2, onlineLookup = false, copyInsteadOfMove = true)
        val copyPlan = ComicOrganizer(copyOptions).plan()
        assertEquals(PlannedAction.COPY, copyPlan.items.single().action)
        val copySummary = ComicOrganizer(copyOptions, OfflineMetadataLookup()).apply(copyPlan)
        assertEquals(1, copySummary.copied)
        assertEquals(0, copySummary.errors)
        assertTrue(File(source2, "Indie/001.cbz").isFile)
        assertTrue(File(target2, "Indie/Indie #1.cbz").isFile)
        assertNull(copySummary.undoManifestFile)
    }

    @Test
    fun arcLookupAddsStoryFolderAndReportsMissingIssues() {
        val source = File(tempDir("Comics"), "")
        val target = File(tempDir("Sorted"), "")
        createCbz(File(source, "Marvel/Uncanny X-Men/Dark Phoenix Saga/Uncanny X-Men #130.cbz"))
        createCbz(File(source, "Marvel/Uncanny X-Men/Dark Phoenix Saga/Uncanny X-Men #131.cbz"))
        val arc = ArcCandidate(
            title = "The Dark Phoenix Saga",
            startYear = 1980,
            startMonth = 1,
            endYear = 1980,
            publisher = "Marvel Comics",
            issuesText = "The Uncanny X-Men #129–138",
            sourceUrl = "https://en.wikipedia.org/wiki/The_Dark_Phoenix_Saga",
            score = 20,
            issueRangeStart = 129,
            issueRangeEnd = 138,
        )
        val stub = object : MetadataLookup {
            override fun lookup(query: EnrichmentQuery) = LookupResult(arc = arc)
        }
        val options = OrganizerOptions(sourceDir = source, targetDir = target, onlineLookup = true)
        val plan = ComicOrganizer(options, stub).plan()
        assertEquals(2, plan.items.size)
        assertTrue(plan.items.all { it.organization.status == MetadataStatus.VERIFIED })
        assertTrue(plan.items.all { it.organization.storyArc == "The Dark Phoenix Saga" })
        assertTrue(plan.items.all { it.organization.arcIssueRangeStart == 129 })
        assertEquals(
            listOf(129, 132, 133, 134, 135, 136, 137, 138),
            plan.missingIssues["The Dark Phoenix Saga"],
        )
        val expectedDest = File(target, "Uncanny X-Men/The Dark Phoenix Saga/Uncanny X-Men #130.cbz").absoluteFile.normalize()
        assertTrue(plan.items.any { it.destination == expectedDest })
    }

    @Test
    fun networkFailureFallsBackToFolderStory() {
        val source = File(tempDir("Comics"), "")
        val target = File(tempDir("Sorted"), "")
        createCbz(File(source, "Marvel/Uncanny X-Men/Dark Phoenix Saga/Uncanny X-Men #130.cbz"))
        val failing = object : MetadataLookup {
            override fun lookup(query: EnrichmentQuery) = LookupResult(networkError = "offline")
        }
        val plan = ComicOrganizer(OrganizerOptions(source, target, onlineLookup = true), failing).plan()
        val item = plan.items.single()
        assertEquals(MetadataStatus.ERROR, item.organization.status)
        assertEquals("Dark Phoenix Saga", item.organization.storyArc)
        assertEquals("dark phoenix saga|0", item.organization.storyArcKey)
        assertEquals("папка", item.organization.source)
        assertTrue(item.organization.note.contains("история из папки"))
        val dest = File(target, "Uncanny X-Men/Dark Phoenix Saga/Uncanny X-Men #130.cbz").absoluteFile.normalize()
        assertEquals(dest, item.destination)
    }

    @Test
    fun fileNamesAreSanitizedForWindows() {
        assertEquals("Uncanny X-Men 130", FileNames.sanitizeSegment("Uncanny: X-Men / 130?"))
        assertEquals("_CON", FileNames.sanitizeSegment("CON"))
        assertEquals("Без названия", FileNames.sanitizeSegment("   "))
        assertEquals("Dark Phoenix Saga", FileNames.sanitizeSegment("Dark Phoenix Saga."))
    }

    @Test
    fun cliParsesOptionsAndPreviewDoesNotModifyFiles() {
        val parsed = OrganizerCli.parseOptions(
            listOf("--source", "C:\\Comics", "--offline", "--sort", "series", "--rename", "keep", "--copy")
        )
        assertNull(parsed.error)
        assertEquals("C:\\Comics", parsed.source)
        assertTrue(parsed.offline)
        assertTrue(parsed.copy)
        assertEquals(SortMode.SERIES_ONLY, parsed.sortMode)
        assertEquals(RenameMode.KEEP, parsed.renameMode)
        assertNotNull(OrganizerCli.parseOptions(listOf("--unknown")).error)
        assertNotNull(OrganizerCli.parseOptions(listOf("--source")).error)

        val source = File(tempDir("CliComics"), "")
        val file = File(source, "Indie/001.cbz")
        createCbz(file)
        val outBytes = ByteArrayOutputStream()
        val errBytes = ByteArrayOutputStream()
        val code = OrganizerCli.run(
            arrayOf("plan", "--source", source.absolutePath, "--offline"),
            PrintStream(outBytes, true, "UTF-8"),
            PrintStream(errBytes, true, "UTF-8"),
        )
        assertEquals("stderr: ${errBytes.toString("UTF-8")}", 0, code)
        val text = outBytes.toString("UTF-8")
        assertTrue(text.contains("Indie"))
        assertTrue(text.contains("План организации"))
        assertTrue("preview must keep source files", file.isFile)
        assertFalse("preview must not create target folders", File(source, "Indie/Indie #1.cbz").exists())

        val applyBytes = ByteArrayOutputStream()
        val applyCode = OrganizerCli.run(
            arrayOf("apply", "--source", source.absolutePath, "--offline", "--keep-empty-dirs"),
            PrintStream(applyBytes, true, "UTF-8"),
            PrintStream(errBytes, true, "UTF-8"),
        )
        assertEquals("stderr: ${errBytes.toString("UTF-8")}", 0, applyCode)
        val organized = File(source, "Indie/Indie #1.cbz")
        assertTrue("apply should organize file in place: ${applyBytes.toString("UTF-8")}", organized.isFile)
        assertFalse(file.exists())
    }
}
