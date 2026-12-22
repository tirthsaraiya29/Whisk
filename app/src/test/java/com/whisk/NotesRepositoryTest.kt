package com.whisk

import com.whisk.data.repository.NotesRepository
import com.whisk.domain.model.Note
import org.junit.Assert.assertEquals
import org.junit.Test

class NotesRepositoryTest {

    @Test
    fun testSanitizeFtsQueryStripsSpecialCharsAndOperators() {
        val raw1 = "query \"foo\" AND bar OR NOT baz"
        val clean1 = NotesRepository.sanitizeFtsQuery(raw1)
        assertEquals("query* foo* bar* baz*", clean1)

        val raw2 = "bar-baz: (test) ~ {} [ ] ^"
        val clean2 = NotesRepository.sanitizeFtsQuery(raw2)
        assertEquals("bar* baz* test*", clean2)

        val raw3 = "   \"\" '' - ( ) "
        val clean3 = NotesRepository.sanitizeFtsQuery(raw3)
        assertEquals("", clean3)
    }

    @Test
    fun testNoteDomainTagFormatting() {
        val note = Note(
            title = "Test Note",
            body = "Body content",
            tags = listOf("android", "kotlin", "architecture"),
        )
        assertEquals(3, note.tags.size)
        assertEquals("android", note.tags[0])
        assertEquals("kotlin", note.tags[1])
        assertEquals("architecture", note.tags[2])
    }
}
