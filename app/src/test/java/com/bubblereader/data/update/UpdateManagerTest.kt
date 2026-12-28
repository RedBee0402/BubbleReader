package com.bubblereader.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {

    @Test
    fun parsesVersionsFromTagsAndReleaseNames() {
        assertEquals("3.3.0", UpdateManager.parseVersion("v3.3.0"))
        assertEquals("3.3.0", UpdateManager.parseVersion("V3.3.0"))
        assertEquals("3.3.0", UpdateManager.parseVersion("3.3.0"))
        assertEquals("3.4.2", UpdateManager.parseVersion("Панель 3.4.2 — обновление"))
        assertEquals("3.3.0", UpdateManager.parseVersion("v3.3.0-fold8"))
        assertEquals("10.0.1", UpdateManager.parseVersion("PanelReader-10.0.1.apk"))
        assertEquals("3.3.0", UpdateManager.parseVersion("3.3"))
        assertNull(UpdateManager.parseVersion("no digits here"))
    }

    @Test
    fun comparesSemanticVersionsNumerically() {
        assertTrue(UpdateManager.isNewerVersion("3.3.0", "3.2.0"))
        assertTrue(UpdateManager.isNewerVersion("v3.10.0", "3.9.9"))
        assertTrue(UpdateManager.isNewerVersion("4.0.0", "3.99.99"))
        assertFalse(UpdateManager.isNewerVersion("3.2.0", "3.2.0"))
        assertFalse(UpdateManager.isNewerVersion("3.1.9", "3.2.0"))
        assertEquals(0, UpdateManager.compareVersions("3.2", "3.2.0"))
        assertEquals(1, UpdateManager.compareVersions("3.2.1", "3.2.0"))
        assertEquals(-1, UpdateManager.compareVersions("3.2.0", "3.2.1"))
    }

    @Test
    fun extractsSha256FromChecksumFileContent() {
        val hash = "e1a3e8e9e2105ae61c330aa414af7b644306b93b6b9cae5768ba4ef178078590"
        assertEquals(hash, UpdateManager.parseSha256("$hash  PanelReader-3.2.0.apk\n"))
        assertEquals(hash, UpdateManager.parseSha256("SHA-256: ${hash.uppercase()}"))
        assertNull(UpdateManager.parseSha256("not a hash"))
    }

    @Test
    fun summarizesLongReleaseNotes() {
        val short = "Первая строка\nВторая строка"
        assertEquals(short, UpdateManager.summarizeNotes(short))
        val long = "a".repeat(50)
        val summary = UpdateManager.summarizeNotes(long, maxChars = 10)
        assertEquals(11, summary.length)
        assertTrue(summary.endsWith("…"))
    }
}
