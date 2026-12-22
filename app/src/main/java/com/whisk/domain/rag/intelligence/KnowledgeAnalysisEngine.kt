package com.whisk.domain.rag.intelligence

import com.whisk.data.local.NoteDao
import com.whisk.domain.model.Note
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class KnowledgeGapSuggestion(
    val objectId: String,
    val objectTitle: String,
    val objectType: String,
    val gapType: String,
    val suggestionText: String,
)

data class AutoLinkSuggestion(
    val sourceNoteId: String,
    val sourceNoteTitle: String,
    val targetNoteId: String,
    val targetNoteTitle: String,
    val matchedText: String,
    val confidence: Float,
    val reason: String,
)

class KnowledgeAnalysisEngine(
    private val noteDao: NoteDao,
    private val activeVaultIdProvider: () -> String = { "vault_personal" },
) {

    suspend fun detectKnowledgeGaps(): List<KnowledgeGapSuggestion> = withContext(Dispatchers.Default) {
        val vaultId = activeVaultIdProvider()
        if (vaultId == "__vault_locked__") return@withContext emptyList()
        val notes = noteDao.getAllNotesDirectByVaultId(vaultId).map { it.toDomain() }
            .filter { !it.isArchived && !it.isLocked }
        val suggestions = mutableListOf<KnowledgeGapSuggestion>()

        for (note in notes) {
            // Check empty body or minimal documentation
            if (note.body.trim().length < 50) {
                suggestions.add(
                    KnowledgeGapSuggestion(
                        objectId = note.id,
                        objectTitle = note.title,
                        objectType = note.typeId,
                        gapType = "Minimal Content",
                        suggestionText = "Object '${note.title}' has very brief content. Consider expanding details or adding architecture documentation.",
                    ),
                )
            }

            // Projects or Repositories without description
            if ((note.typeId.lowercase() in listOf("project", "repository", "book", "course")) && note.description.isNullOrBlank()) {
                suggestions.add(
                    KnowledgeGapSuggestion(
                        objectId = note.id,
                        objectTitle = note.title,
                        objectType = note.typeId,
                        gapType = "Missing Description",
                        suggestionText = "${note.typeId.replaceFirstChar { it.uppercase() }} '${note.title}' lacks a summary description.",
                    ),
                )
            }
        }

        suggestions
    }

    suspend fun suggestAutoLinks(currentNote: Note): List<AutoLinkSuggestion> = withContext(Dispatchers.Default) {
        val vaultId = activeVaultIdProvider()
        if (vaultId == "__vault_locked__") return@withContext emptyList()
        val currentEntity = noteDao.getNoteByIdInVault(currentNote.id, vaultId) ?: return@withContext emptyList()
        if (currentEntity.isLocked) return@withContext emptyList()
        val allNotes = noteDao.getAllNotesDirectByVaultId(vaultId).map { it.toDomain() }
            .filter { it.id != currentNote.id && !it.isArchived && !it.isLocked }
        val suggestions = mutableListOf<AutoLinkSuggestion>()

        for (other in allNotes) {
            if (other.title.isBlank() || other.title.length < 3) continue
            // Check if current note contains unlinked title mention
            val titlePattern = Regex("\\b${Regex.escape(other.title)}\\b", RegexOption.IGNORE_CASE)
            val match = titlePattern.find(currentNote.body)
            val isAlreadyLinked = currentNote.body.contains("[[${other.title}]]", ignoreCase = true)

            if (match != null && !isAlreadyLinked) {
                suggestions.add(
                    AutoLinkSuggestion(
                        sourceNoteId = currentNote.id,
                        sourceNoteTitle = currentNote.title,
                        targetNoteId = other.id,
                        targetNoteTitle = other.title,
                        matchedText = match.value,
                        confidence = 0.9f,
                        reason = "Found unlinked mention of '${other.title}' in text.",
                    ),
                )
            }
        }

        suggestions.take(10)
    }
}
