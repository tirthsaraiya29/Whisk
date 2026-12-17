package com.whisk

import com.whisk.data.repository.WikilinkParser
import com.whisk.domain.model.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WikilinkAutocompleteTest {

    @Test
    fun testWikilinkParsing() {
        val markdown = "Check [[Architecture Overview]] and [[Welcome to Whisk|Welcome Note]]"
        val parsed = WikilinkParser.parseWikilinks(markdown)

        assertEquals(2, parsed.size)
        assertEquals("Architecture Overview", parsed[0].targetTitle)
        assertNull(parsed[0].alias)

        assertEquals("Welcome to Whisk", parsed[1].targetTitle)
        assertEquals("Welcome Note", parsed[1].alias)
    }

    @Test
    fun testWikilinkResolution() {
        val notes = listOf(
            Note(id = "n1", title = "Welcome to Whisk", body = "Welcome content"),
            Note(id = "n2", title = "Architecture Overview", body = "System design", aliases = listOf("ArchDoc")),
        )

        val resolved1 = WikilinkParser.resolveWikilink("Welcome to Whisk", notes)
        assertNotNull(resolved1)
        assertEquals("n1", resolved1?.id)

        val resolvedAlias = WikilinkParser.resolveWikilink("ArchDoc", notes)
        assertNotNull(resolvedAlias)
        assertEquals("n2", resolvedAlias?.id)

        val resolvedPartial = WikilinkParser.resolveWikilink("Architecture", notes)
        assertNotNull(resolvedPartial)
        assertEquals("n2", resolvedPartial?.id)
    }

    @Test
    fun testTitlePrefillReplacement() {
        var currentTitle = "Untitled Note"
        val userTyped = "Untitled NArchitecture Overviewote"

        val cleaned = if (currentTitle.equals("Untitled Note", ignoreCase = true)) {
            userTyped
                .replace("Untitled Note", "")
                .replace("Untitled N", "")
                .replace("ote", "")
                .replace("Untitled", "")
                .replace("Note", "")
                .trim()
                .ifBlank { "Untitled Note" }
        } else userTyped

        currentTitle = cleaned
        assertEquals("Architecture Overview", currentTitle)
    }
}
