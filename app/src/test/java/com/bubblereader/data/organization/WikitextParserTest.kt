package com.bubblereader.data.organization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WikitextParserTest {
    private val darkPhoenixInfobox = """
        {{Infobox comics story arc <!--Wikipedia:WikiProject Comics-->
        |image          = XMen135.jpg
        |caption        = {{Descript-cvr|[[Uncanny X-Men]]|art=[[John Byrne (cartoonist)|John Byrne]]|135|July 1980}}
        |publisher      = [[Marvel Comics]]
        |startmo        = January
        |startyr        = 1980
        |endmo          = October
        |endyr          = 1980
        |titles         = ''[[The Uncanny X-Men]]'' #129–138
        |main_char_team = [[X-Men]]<br>[[Hellfire Club (comics)|Hellfire Club]]
        |writers        = [[Chris Claremont]]<br>[[John Byrne (cartoonist)|John Byrne]]
        |TPB            = Dark Phoenix Saga
        |cat            = X-Men
        }}
        "'''The Dark Phoenix Saga'''" is an extended [[X-Men]] storyline published by [[Marvel Comics]].
    """.trimIndent()

    private val xMenSeriesInfobox = """
        {{Infobox comic book title
        | publisher = [[Marvel Comics]]
        | startyr   = 1963
        | endyr     = present
        | issues    = 544
        | writers   = [[Stan Lee]]
        }}
    """.trimIndent()

    private val russianArcInfobox = """
        {{Сюжетная арка комиксов
        |название = Сага о Тёмном Фениксе
        |издатель = [[Marvel Comics]]
        |даты = 1979 - 1980
        |выпуски = ''[[The Uncanny X-Men]]'' #129–138
        }}
    """.trimIndent()

    @Test
    fun parsesEnglishArcInfobox() {
        val boxes = WikiInfoboxParser.parse(darkPhoenixInfobox)
        assertEquals(1, boxes.size)
        val box = boxes.single()
        assertTrue(box.isArcInfobox)
        assertEquals("Marvel Comics", box.param("publisher"))
        assertEquals("1980", box.param("startyr"))
        assertEquals("The Uncanny X-Men #129–138", box.param("titles"))
    }

    @Test
    fun matchesDarkPhoenixArcBySeriesAndIssueRange() {
        val query = EnrichmentQuery(
            seriesName = "Uncanny X-Men",
            issueNumber = 130.0,
            issueLabel = "#130",
            issueTitle = "",
            localArc = "",
            localYear = 1980,
            localMonth = 1,
        )
        val page = WikiSearchPage(
            title = "The Dark Phoenix Saga",
            rank = 2,
            wikitext = darkPhoenixInfobox,
            categories = listOf("X-Men storylines", "1980 in comics"),
        )
        val arc = WikipediaPageMatcher.bestArc(query, listOf(page), "en")
        assertNotNull(arc)
        arc!!
        assertEquals("The Dark Phoenix Saga", arc.title)
        assertEquals(1980, arc.startYear)
        assertEquals(1, arc.startMonth)
        assertTrue(arc.score >= WikipediaPageMatcher.ARC_MATCH_THRESHOLD)
    }

    @Test
    fun rejectsArcWhenIssueIsOutsideRange() {
        val query = EnrichmentQuery(
            seriesName = "Uncanny X-Men",
            issueNumber = 200.0,
            issueLabel = "#200",
            issueTitle = "",
            localArc = "",
            localYear = null,
            localMonth = null,
        )
        val page = WikiSearchPage("The Dark Phoenix Saga", 0, darkPhoenixInfobox, emptyList())
        assertNull(WikipediaPageMatcher.bestArc(query, listOf(page), "en"))
    }

    @Test
    fun matchesLocalStoryArcNameEvenWithoutIssueNumber() {
        val query = EnrichmentQuery(
            seriesName = "X-Men",
            issueNumber = null,
            issueLabel = "",
            issueTitle = "",
            localArc = "Dark Phoenix Saga",
            localYear = 1980,
            localMonth = null,
        )
        val page = WikiSearchPage("The Dark Phoenix Saga", 0, darkPhoenixInfobox, emptyList())
        val arc = WikipediaPageMatcher.bestArc(query, listOf(page), "en")
        assertNotNull(arc)
        assertEquals("The Dark Phoenix Saga", arc!!.title)
    }

    @Test
    fun matchesSeriesInfoboxAndYear() {
        val query = EnrichmentQuery(
            seriesName = "Uncanny X-Men",
            issueNumber = 130.0,
            issueLabel = "#130",
            issueTitle = "",
            localArc = "",
            localYear = null,
            localMonth = null,
        )
        val page = WikiSearchPage("Uncanny X-Men", 0, xMenSeriesInfobox, emptyList())
        val series = WikipediaPageMatcher.bestSeries(query, listOf(page), "en")
        assertNotNull(series)
        assertEquals("Uncanny X-Men", series!!.title)
        assertEquals(1963, series.startYear)
        assertEquals("Marvel Comics", series.publisher)
    }

    @Test
    fun parsesAndMatchesRussianArcTemplate() {
        val boxes = WikiInfoboxParser.parse(russianArcInfobox)
        assertTrue(boxes.single().isArcInfobox)
        val query = EnrichmentQuery(
            seriesName = "Люди Икс",
            issueNumber = 130.0,
            issueLabel = "#130",
            issueTitle = "",
            localArc = "Сага о Тёмном Фениксе",
            localYear = 1980,
            localMonth = null,
        )
        val page = WikiSearchPage("Сага о Тёмном Фениксе", 0, russianArcInfobox, listOf("Сюжетные арки комиксов"))
        val arc = WikipediaPageMatcher.bestArc(query, listOf(page), "ru")
        assertNotNull(arc)
        assertEquals("Сага о Тёмном Фениксе", arc!!.title)
        assertEquals(1979, arc.startYear)
    }

    @Test
    fun orgJsonIsAvailableInJvmTests() {
        val obj = org.json.JSONObject("""{"a":1}""")
        assertEquals(1, obj.optInt("a"))
    }

    @Test
    fun parsesMediaWikiGeneratorSearchJson() {
        val json = """
            {"batchcomplete":true,"query":{"pages":[
              {"pageid":2,"ns":0,"title":"Uncanny X-Men","index":1,
               "revisions":[{"slots":{"main":{"content":"{{Infobox comic book title}}"}}}],
               "categories":[{"title":"Category:X-Men titles"}]},
              {"pageid":1,"ns":0,"title":"The Dark Phoenix Saga","index":2,
               "revisions":[{"slots":{"main":{"content":"{{Infobox comics story arc}}"}}}],
               "categories":[{"title":"Category:X-Men storylines"},{"title":"Category:1980 in comics"}]}
            ]}}
        """.trimIndent()
        val pages = WikipediaJsonParser.parseGeneratorSearchPages(json)
        assertEquals(2, pages.size)
        assertEquals("Uncanny X-Men", pages[0].title)
        assertEquals(0, pages[0].rank)
        assertEquals("The Dark Phoenix Saga", pages[1].title)
        assertEquals(1, pages[1].rank)
        assertTrue(pages[1].wikitext.contains("comics story arc"))
        assertTrue(pages[1].categories.contains("X-Men storylines"))
    }
}
