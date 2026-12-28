package com.bubblereader.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicInfoParserTest {
    private val sampleXml = """
        <?xml version="1.0" encoding="utf-8"?>
        <ComicInfo xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
          <Title>Тайна старого маяка</Title>
          <Series>Приключения</Series>
          <Number>3</Number>
          <Writer>Иван Автор</Writer>
          <Penciller>Пётр Художник</Penciller>
          <Publisher>Тестовое издательство</Publisher>
          <Year>2026</Year>
          <Genre>Приключения, Детектив</Genre>
          <Summary>Короткое описание выпуска.</Summary>
          <Characters>Аня, Борис; Аня, Кот</Characters>
          <Notes>Скан пользователя.</Notes>
          <PageCount>32</PageCount>
          <StoryArc>Сага о маяке</StoryArc>
          <CoverDate>2026-05</CoverDate>
        </ComicInfo>
    """.trimIndent()

    @Test
    fun parsesAllLocalMetadataFields() {
        val meta = ComicInfoParser.parse(sampleXml)
        assertTrue(meta != null)
        meta!!
        assertEquals("Тайна старого маяка", meta.title)
        assertEquals("Приключения", meta.series)
        assertEquals("3", meta.number)
        assertEquals("Иван Автор, Пётр Художник", meta.authorsLabel)
        assertEquals("Тестовое издательство", meta.publisher)
        assertEquals("2026", meta.year)
        assertEquals("Приключения, Детектив", meta.genre)
        assertEquals("Короткое описание выпуска.", meta.summary)
        assertEquals(listOf("Аня", "Борис", "Кот"), meta.characters)
        assertEquals("Скан пользователя.", meta.notes)
        assertEquals(32, meta.pageCount)
        assertEquals("Сага о маяке", meta.storyArc)
        assertEquals("2026-05", meta.coverDate)
    }

    @Test
    fun returnsNullForBlankOrInvalidOrEmptyInput() {
        assertNull(ComicInfoParser.parse(null))
        assertNull(ComicInfoParser.parse(""))
        assertNull(ComicInfoParser.parse("<not-xml"))
        assertNull(ComicInfoParser.parse("<ComicInfo><Unknown>value</Unknown></ComicInfo>"))
    }
}
