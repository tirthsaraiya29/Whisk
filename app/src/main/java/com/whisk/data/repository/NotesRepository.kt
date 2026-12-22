package com.whisk.data.repository

import com.whisk.data.local.FolderDao
import com.whisk.data.local.FolderEntity
import com.whisk.data.local.NoteDao
import com.whisk.data.local.NoteEntity
import com.whisk.data.local.TaskDao
import com.whisk.data.local.TaskEntity
import com.whisk.data.rag.repository.IndexingRepository
import com.whisk.data.rag.repository.VectorRepository
import com.whisk.domain.model.Backlink
import com.whisk.domain.model.Folder
import com.whisk.domain.model.Note
import com.whisk.domain.model.NoteLink
import com.whisk.domain.model.Tag
import com.whisk.domain.model.TaskItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

import com.whisk.domain.model.BrokenLinkItem
import com.whisk.domain.model.UnlinkedMention
import com.whisk.vault.EnhancedMultiVaultManager

class NotesRepository(
    private val noteDao: NoteDao,
    private val folderDao: FolderDao,
    private val taskDao: TaskDao,
    private val vectorRepository: VectorRepository? = null,
    private val indexingRepository: IndexingRepository? = null,
    private val taskSchedulerManager: com.whisk.tasks.TaskSchedulerManager? = null,
    private val multiVaultManager: EnhancedMultiVaultManager? = null,
) {

    private val activeVaultId: Flow<String> = multiVaultManager?.activeVault?.map { vault ->
        if (vault == null || vault.isLocked) LOCKED_VAULT_ID else vault.id
    } ?: kotlinx.coroutines.flow.flowOf("vault_personal")

    private suspend fun currentVaultIdOrNull(): String? =
        activeVaultId.first().takeUnless { it == LOCKED_VAULT_ID }

    private suspend fun requireCurrentVaultId(): String =
        currentVaultIdOrNull() ?: throw SecurityException("The active vault is locked or unavailable")

    private fun isLockedNote(note: Note): Boolean =
        note.isLocked || note.tags.any { it.equals("locked", true) || it.equals("secret", true) }

    @OptIn(ExperimentalCoroutinesApi::class)
    val allNotes: Flow<List<Note>> = activeVaultId.flatMapLatest { vaultId ->
        noteDao.getAllNotesByVaultId(vaultId)
    }.map { entities ->
        entities.map { it.toDomain() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val favoriteNotes: Flow<List<Note>> = activeVaultId.flatMapLatest { noteDao.getFavoriteNotesByVaultId(it) }
        .map { entities -> entities.map { it.toDomain() } }

    @OptIn(ExperimentalCoroutinesApi::class)
    val archivedNotes: Flow<List<Note>> = activeVaultId.flatMapLatest { noteDao.getArchivedNotesByVaultId(it) }
        .map { entities -> entities.map { it.toDomain() } }

    @OptIn(ExperimentalCoroutinesApi::class)
    val trashedNotes: Flow<List<Note>> = activeVaultId.flatMapLatest { noteDao.getTrashedNotesByVaultId(it) }
        .map { entities -> entities.map { it.toDomain() } }

    @OptIn(ExperimentalCoroutinesApi::class)
    val folders: Flow<List<Folder>> = activeVaultId.flatMapLatest { folderDao.getAllFoldersByVaultId(it) }
        .map { entities -> entities.map { (id, name, parentId) -> Folder(id = id, name = name, parentId = parentId) } }

    @OptIn(ExperimentalCoroutinesApi::class)
    val allTasks: Flow<List<TaskItem>> = activeVaultId.flatMapLatest { taskDao.getAllTasksByVaultId(it) }
        .map { entities -> entities.map { it.toDomain() } }

    fun getNotesByTypeId(typeId: String): Flow<List<Note>> {
        return activeVaultId.flatMapLatest { vaultId ->
            noteDao.getNotesByTypeIdInVault(typeId, vaultId)
        }.map { entities -> entities.map { it.toDomain() } }
    }

    suspend fun getObjectsForPicker(query: String, typeId: String?, limit: Int = 50): List<Note> {
        val vaultId = currentVaultIdOrNull() ?: return emptyList()
        return noteDao.getObjectsForPickerInVault(query, typeId, limit, vaultId).map { it.toDomain() }
    }

    suspend fun getAllNotesDirect(): List<Note> = withContext(Dispatchers.IO) {
        val vaultId = currentVaultIdOrNull() ?: return@withContext emptyList()
        noteDao.getAllNotesDirectByVaultId(vaultId).map { it.toDomain() }
    }

    suspend fun changeObjectType(noteId: String, newTypeId: String) {
        val vaultId = currentVaultIdOrNull() ?: return
        if (noteDao.getNoteByIdInVault(noteId, vaultId) == null) return
        noteDao.updateObjectTypeInVault(noteId, newTypeId, vaultId)
        indexingRepository?.deleteIndexingState(noteId)
    }

    suspend fun duplicateNote(noteId: String): Note? {
        val original = getNoteById(noteId, revealLockedContent = false) ?: return null
        if (isLockedNote(original)) {
            // Reject duplicating a locked note to prevent creating an empty duplicate (F-12)
            return null
        }
        val duplicate = original.copy(
            id = java.util.UUID.randomUUID().toString(),
            title = "${original.title} (Copy)",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
        )
        saveNote(duplicate)
        return duplicate
    }

    suspend fun getNoteById(id: String, revealLockedContent: Boolean = false): Note? {
        val vaultId = currentVaultIdOrNull() ?: return null
        return noteDao.getNoteByIdInVault(id, vaultId)?.toDomain(revealLockedContent = revealLockedContent)
    }

    suspend fun getNoteByTitle(title: String): Note? {
        val vaultId = currentVaultIdOrNull() ?: return null
        return noteDao.getNoteByTitleInVault(title, vaultId)?.toDomain()
    }

    suspend fun saveNote(note: Note) = withContext(Dispatchers.IO) {
        val vaultId = requireCurrentVaultId()
        require(note.vaultId == null || note.vaultId == vaultId) {
            "Cannot write a note from another vault into the active vault"
        }
        val existingOwner = noteDao.getNoteById(note.id)
        require(existingOwner == null || existingOwner.vaultId == vaultId) {
            "Cannot overwrite a note owned by another vault"
        }
        val existing = noteDao.getNoteByIdInVault(note.id, vaultId)
        val entity = NoteEntity.fromDomain(note.copy(updatedAt = System.currentTimeMillis(), vaultId = vaultId))
        // Metadata-only edits of a still-locked note carry an empty domain body. Preserve its
        // existing ciphertext rather than replacing it with an encrypted empty string.
        val safeEntity = if (isLockedNote(note) && note.body.isEmpty() && existing != null) {
            entity.copy(body = existing.body)
        } else entity
        noteDao.insertNote(safeEntity)
        if (!isLockedNote(note)) syncTasksForNote(note)
        if (note.isArchived) {
            vectorRepository?.deleteObjectVectors(note.id)
            indexingRepository?.deleteIndexingState(note.id)
        }
    }

    suspend fun deleteNote(id: String) {
        val vaultId = currentVaultIdOrNull() ?: return
        if (noteDao.getNoteByIdInVault(id, vaultId) == null) return
        noteDao.deleteNoteByIdInVault(id, vaultId)
        taskDao.deleteTasksForNote(id)
        vectorRepository?.deleteObjectVectors(id)
        indexingRepository?.deleteIndexingState(id)
    }

    suspend fun softDeleteNote(id: String) {
        val vaultId = currentVaultIdOrNull() ?: return
        if (noteDao.getNoteByIdInVault(id, vaultId) == null) return
        val now = System.currentTimeMillis()
        noteDao.softDeleteNoteInVault(id, now, vaultId)
        vectorRepository?.deleteObjectVectors(id)
        indexingRepository?.deleteIndexingState(id)
    }

    suspend fun restoreNote(id: String) {
        val vaultId = currentVaultIdOrNull() ?: return
        if (noteDao.getNoteByIdInVault(id, vaultId) != null) noteDao.restoreNoteInVault(id, vaultId)
    }

    suspend fun purgeOldTrash(olderThanDays: Int = 30) {
        val cutoff = System.currentTimeMillis() - (olderThanDays.toLong() * 24L * 60L * 60L * 1000L)
        // Purging is scoped by vault so one workspace cannot delete another workspace's trash.
        val vaultId = currentVaultIdOrNull() ?: return
        noteDao.purgeOldTrashedNotesByVaultId(cutoff, vaultId)
    }

    suspend fun togglePin(id: String, isPinned: Boolean) {
        val vaultId = currentVaultIdOrNull() ?: return
        if (noteDao.getNoteByIdInVault(id, vaultId) != null) noteDao.togglePinInVault(id, isPinned, vaultId)
    }

    suspend fun updateAccentColor(id: String, accentColor: String?) {
        val vaultId = currentVaultIdOrNull() ?: return
        if (noteDao.getNoteByIdInVault(id, vaultId) != null) noteDao.updateAccentColorInVault(id, accentColor, vaultId)
    }

    fun searchNotes(query: String): Flow<List<Note>> {
        return activeVaultId.flatMapLatest { vaultId ->
            noteDao.searchNotesByVaultId(query, vaultId)
        }.map { entities -> entities.map { it.toDomain() } }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun searchNotesFts(query: String): Flow<List<Note>> {
        val sanitized = sanitizeFtsQuery(query)
        if (sanitized.isBlank()) return allNotes
        return activeVaultId.flatMapLatest { vaultId ->
            noteDao.searchNotesFtsByVaultId(sanitized, vaultId).flatMapLatest { ftsResults ->
                if (ftsResults.isNotEmpty()) flowOf(ftsResults.map { it.toDomain() })
                else noteDao.searchNotesByVaultId(query, vaultId).map { entities -> entities.map { it.toDomain() } }
            }
        }
    }

    companion object {
        const val LOCKED_VAULT_ID = "__vault_locked__"

        fun sanitizeFtsQuery(query: String): String {
            val clean = query.replace(Regex("[\\^\"'*:\\-()~{}\\[\\]]"), " ")
                .replace(Regex("\\b(OR|AND|NOT|NEAR)\\b", RegexOption.IGNORE_CASE), " ")
                .trim()
            if (clean.isBlank()) return ""
            val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (tokens.isEmpty()) return ""
            return tokens.joinToString(" ") { "$it*" }
        }
    }

    suspend fun extractLinks(note: Note): List<NoteLink> {
        val pattern = Regex("\\[\\[(.*?)]]")
        val matches = pattern.findAll(note.body).toList()
        val links = mutableListOf<NoteLink>()
        for (match in matches) {
            val title = match.groupValues[1].trim()
            val vaultId = currentVaultIdOrNull() ?: return emptyList()
            val target = noteDao.getNoteByTitleInVault(title, vaultId)
            links.add(
                NoteLink(
                    sourceNoteId = note.id,
                    targetTitle = title,
                    targetNoteId = target?.id,
                    isBroken = target == null,
                ),
            )
        }
        return links
    }

    suspend fun getBacklinksForNote(noteTitle: String, noteId: String, aliases: List<String> = emptyList()): List<Backlink> = withContext(Dispatchers.Default) {
        val vaultId = currentVaultIdOrNull() ?: return@withContext emptyList()
        val allEntities = noteDao.getAllNotesDirectByVaultId(vaultId)
        val allNotes = allEntities.map { it.toDomain() }
        val backlinks = mutableListOf<Backlink>()

        val targets = mutableListOf(noteTitle)
        targets.addAll(aliases.filter { it.isNotBlank() })

        for (n in allNotes) {
            if (n.id == noteId) continue
            val wikilinks = WikilinkParser.parseWikilinks(n.body)
            val matches = wikilinks.filter { link ->
                targets.any { t -> link.targetTitle.equals(t, ignoreCase = true) }
            }

            if (matches.isNotEmpty()) {
                val line = n.body.lines().find { l -> matches.any { m -> l.contains(m.targetTitle, ignoreCase = true) } } ?: ""
                backlinks.add(
                    Backlink(
                        sourceNoteId = n.id,
                        sourceNoteTitle = n.title,
                        snippet = if (line.length > 80) line.take(80) + "..." else line,
                        updatedAt = n.updatedAt,
                    ),
                )
            }
        }
        backlinks.sortedByDescending { it.updatedAt }
    }

    suspend fun getUnlinkedMentionsForNote(note: Note): List<UnlinkedMention> = withContext(Dispatchers.Default) {
        val vaultId = currentVaultIdOrNull() ?: return@withContext emptyList()
        val allNotes = noteDao.getAllNotesDirectByVaultId(vaultId).map { it.toDomain() }
        UnlinkedMentionDetector.findUnlinkedMentions(note, allNotes)
    }

    suspend fun getBrokenLinks(): List<BrokenLinkItem> = withContext(Dispatchers.Default) {
        val vaultId = currentVaultIdOrNull() ?: return@withContext emptyList()
        val allNotes = noteDao.getAllNotesDirectByVaultId(vaultId).map { it.toDomain() }
        val brokenLinks = mutableListOf<BrokenLinkItem>()

        for (note in allNotes) {
            val parsed = WikilinkParser.parseWikilinks(note.body)
            for ((targetTitle, rawText) in parsed) {
                val resolved = WikilinkParser.resolveWikilink(targetTitle, allNotes)
                if (resolved == null) {
                    brokenLinks.add(
                        BrokenLinkItem(
                            id = java.util.UUID.randomUUID().toString(),
                            sourceNoteId = note.id,
                            sourceNoteTitle = note.title,
                            rawWikilinkText = rawText,
                            targetTitle = targetTitle,
                            updatedAt = note.updatedAt,
                        ),
                    )
                }
            }
        }
        brokenLinks
    }

    suspend fun convertUnlinkedMentionToLink(sourceNoteId: String, matchedText: String, targetTitle: String) {
        val note = getNoteById(sourceNoteId) ?: return
        val updatedBody = UnlinkedMentionDetector.convertMentionToWikilink(note.body, matchedText, targetTitle)
        if (updatedBody != note.body) {
            saveNote(note.copy(body = updatedBody, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun createNoteFromBrokenLink(targetTitle: String): Note {
        val existing = getNoteByTitle(targetTitle)
        if (existing != null) return existing

        val newNote = Note(
            id = java.util.UUID.randomUUID().toString(),
            title = targetTitle,
            body = "# $targetTitle\n\n",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
        )
        saveNote(newNote)
        return newNote
    }

    suspend fun getTagsWithCounts(): List<Tag> {
        val vaultId = currentVaultIdOrNull() ?: return emptyList()
        val notes = noteDao.getAllNotesDirectByVaultId(vaultId)
        val tagCounts = mutableMapOf<String, Int>()
        notes.forEach { n ->
            val tags = n.tags.split(",").asSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            tags.forEach { t -> tagCounts[t] = (tagCounts[t] ?: 0) + 1 }
        }
        return tagCounts.map { Tag(name = it.key, noteCount = it.value) }.sortedByDescending { it.noteCount }
    }

    suspend fun addFolder(name: String) {
        val vaultId = requireCurrentVaultId()
        folderDao.insertFolder(FolderEntity(id = java.util.UUID.randomUUID().toString(), name = name, parentId = null, vaultId = vaultId))
    }

    suspend fun toggleTaskStatus(taskId: String, targetStatus: Boolean? = null) {
        val vaultId = currentVaultIdOrNull() ?: return
        val task = taskDao.getTaskByIdInVault(taskId, vaultId) ?: return
        val noteEntity = noteDao.getNoteByIdInVault(task.noteId, vaultId) ?: return
        if (noteEntity.isLocked || noteEntity.tags.split(",").any {
                it.trim().equals("locked", true) || it.trim().equals("secret", true)
            }
        ) return

        val newStatus = targetStatus ?: !task.isCompleted
        val lines = noteEntity.body.lines().toMutableList()
        if (task.lineNumber !in 1..lines.size) return
        val lineIdx = task.lineNumber - 1
        val line = lines[lineIdx]
        val newCheck = if (newStatus) "- [x]" else "- [ ]"
        val updatedLine = line.replace(Regex("^\\s*-\\s*\\[([ xX])\\]"), newCheck)
        lines[lineIdx] = updatedLine
        noteDao.insertNote(noteEntity.copy(body = lines.joinToString("\n"), updatedAt = System.currentTimeMillis()))
        taskDao.updateTaskStatus(taskId, newStatus)
        if (newStatus) taskSchedulerManager?.cancelTaskReminder(taskId)
    }

    private suspend fun syncTasksForNote(note: Note) {
        if (isLockedNote(note)) return
        taskDao.deleteTasksForNote(note.id)
        val lines = note.body.lines()
        val taskEntities = mutableListOf<TaskEntity>()
        val taskRegex = Regex("^\\s*-\\s*\\[([ xX])\\]\\s*(.*)")
        lines.forEachIndexed { index, line ->
            val match = taskRegex.find(line)
            if (match != null) {
                val completed = match.groupValues[1].equals("x", ignoreCase = true)
                val taskText = match.groupValues[2].trim()
                if (taskText.isNotEmpty()) {
                    val taskId = "${note.id}_task_$index"
                    val taskEntity = TaskEntity(
                        id = taskId,
                        noteId = note.id,
                        noteTitle = note.title,
                        title = taskText,
                        isCompleted = completed,
                        lineNumber = index + 1,
                        tag = note.tags.firstOrNull(),
                    )
                    taskEntities.add(taskEntity)

                    val dueMillis = taskSchedulerManager?.extractDueDate(taskText)
                    if (dueMillis != null && !completed) {
                        taskSchedulerManager.scheduleTaskReminder(taskEntity.toDomain(), dueMillis)
                    }
                }
            }
        }
        if (taskEntities.isNotEmpty()) {
            taskDao.insertTasks(taskEntities)
        }
    }

    suspend fun seedWelcomeNoteIfEmpty() {
        val allNotes = getAllNotesDirect()
        allNotes.filter { it.title.contains("Untitled NArchitecture", ignoreCase = true) }.forEach { corrupted ->
            val updated = corrupted.copy(title = "Architecture Overview")
            saveNote(updated)
        }

        val existing = getNoteById("welcome_note_001")
        if (existing == null || !existing.body.contains("```mermaid")) {
            val welcomeNote = Note(
                id = "welcome_note_001",
                title = "Welcome to Whisk",
                body = """
# Welcome to Whisk 🚀

Whisk is your modern, minimalist developer knowledge workspace.

## Key Features
- **Markdown & Code**: Write fast with full syntax highlighting.
- **Internal Links**: Connect ideas using `[[Architecture Overview]]`.
- **Interactive Graph**: Visualize note relationships in 2D space.
- **Spatial Canvas**: Drag, arrange, and link cards freely.
- **Local AI & Remote Providers**: Leverage Google Gemma on-device or connect remote LLMs.
- **GitHub Integration**: Reference issues, PRs, commits, and MCP tool execution.

## System Architecture Diagram
```mermaid
graph TD
    A[Whisk Client] --> B[Notes & Vault Engine]
    A --> C[Local Gemma AI Model]
    A --> D[GitHub & MCP Services]
    B --> E[SQLite Local Database]
```

```kotlin
fun main() {
    println("Hello Whisk!")
}
```

### Quick Checklist
- [x] Launch Whisk
- [ ] Create your first note
- [ ] Link notes with `[[Title]]`
- [ ] Explore the Knowledge Graph
                """.trimIndent(),
                tags = listOf("welcome", "getting-started"),
                isFavorite = true,
            )
            saveNote(welcomeNote)
        }
    }
}
