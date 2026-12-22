package com.whisk.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    private val primary = Color.Blue
    private val onBg = Color.Black
    private val codeBg = Color.Gray

    @Test
    fun testSnakeCaseIsNoteParsedAsItalic() {
        val input = "snake_case_identifier and file_path_variable"
        val parsed = MarkdownParser.parseInlineMarkdown(input, primary, onBg, codeBg)

        // None of the spans should have FontStyle.Italic
        val italicStyles = parsed.spanStyles.filter { it.item.fontStyle == FontStyle.Italic }
        assertTrue("Intra-word underscores should not be parsed as italic", italicStyles.isEmpty())
        assertEquals(input, parsed.text)
    }

    @Test
    fun testStandaloneUnderscoreIsParsedAsItalic() {
        val input = "This is _italic text_ here"
        val parsed = MarkdownParser.parseInlineMarkdown(input, primary, onBg, codeBg)

        val italicStyles = parsed.spanStyles.filter { it.item.fontStyle == FontStyle.Italic }
        assertTrue("Standalone _italic_ should be parsed as italic", italicStyles.isNotEmpty())
    }

    @Test
    fun testWikilinkInsideCodeSpanNotParsedAsWikilink() {
        val input = "Use `code [[inside]] backticks` for inline code"
        val parsed = MarkdownParser.parseInlineMarkdown(input, primary, onBg, codeBg)

        val noteLinkAnnotations = parsed.getStringAnnotations(tag = "NOTE_LINK", start = 0, end = parsed.length)
        assertTrue("Wikilinks inside backtick code spans should not create NOTE_LINK annotations", noteLinkAnnotations.isEmpty())
    }

    @Test
    fun testNormalWikilinkParsedWithoutExtraInternalSpaces() {
        val input = "Link to [[My Target Note]]"
        val parsed = MarkdownParser.parseInlineMarkdown(input, primary, onBg, codeBg)

        val noteLinkAnnotations = parsed.getStringAnnotations(tag = "NOTE_LINK", start = 0, end = parsed.length)
        assertTrue("Normal wikilink should produce NOTE_LINK annotation", noteLinkAnnotations.isNotEmpty())
        assertEquals("My Target Note", noteLinkAnnotations.first().item)
        assertEquals("Link to [[My Target Note]]", parsed.text)
    }
}
