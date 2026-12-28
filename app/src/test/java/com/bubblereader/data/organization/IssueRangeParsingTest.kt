package com.bubblereader.data.organization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IssueRangeParsingTest {

    @Test
    fun parsesEnglishAndRussianInfoboxRanges() {
        assertEquals(129 to 138, OrganizationText.parseIssueRange("The Uncanny X-Men #129-138"))
        assertEquals(129 to 138, OrganizationText.parseIssueRange("''[[The Uncanny X-Men]]'' #129–138"))
        assertEquals(1 to 6, OrganizationText.parseIssueRange("Amazing Spider-Man #1—6"))
        assertEquals(10 to 12, OrganizationText.parseIssueRange("Выпуски #10 по #12"))
        assertEquals(129 to 138, OrganizationText.parseIssueRange("The Uncanny X-Men #129 to 138"))
    }

    @Test
    fun parsesSingleIssueAndIgnoresPageCounts() {
        assertEquals(129 to 129, OrganizationText.parseIssueRange("Uncanny X-Men #129"))
        assertEquals(5 to 5, OrganizationText.parseIssueRange("issue 5"))
        assertNull(OrganizationText.parseIssueRange("544"))
        assertNull(OrganizationText.parseIssueRange(""))
        assertNull(OrganizationText.parseIssueRange("no issue numbers"))
    }
}
