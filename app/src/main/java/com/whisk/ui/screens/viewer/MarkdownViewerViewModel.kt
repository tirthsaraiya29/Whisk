package com.whisk.ui.screens.viewer

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whisk.data.repository.ExportImportRepository
import com.whisk.data.repository.NotesRepository
import com.whisk.domain.model.Note
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MarkdownViewerUiState(
    val fileUri: Uri? = null,
    val title: String = "Markdown Document",
    val content: String = "",
    val isEditing: Boolean = false,
    val isReadOnly: Boolean = false,
    val isSaving: Boolean = false,
    val isImportedToVault: Boolean = false,
    val importedNoteId: String? = null,
    val errorMessage: String? = null,
    val wordCount: Int = 0,
    val charCount: Int = 0,
    val lineCount: Int = 0,
    val readingTimeMinutes: Int = 1,
)

class MarkdownViewerViewModel(
    private val exportImportRepository: ExportImportRepository,
    private val notesRepository: NotesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MarkdownViewerUiState())
    val uiState: StateFlow<MarkdownViewerUiState> = _uiState.asStateFlow()

    fun loadFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val (title, content) = exportImportRepository.readMarkdownFromUri(uri)
                updateState(
                    fileUri = uri,
                    title = title,
                    content = content,
                    isEditing = false,
                )
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Failed to load markdown: ${e.localizedMessage}") }
            }
        }
    }

    fun loadFromRawContent(title: String, content: String) {
        updateState(
            fileUri = null,
            title = title,
            content = content,
            isEditing = false,
        )
    }

    fun updateContent(newContent: String) {
        val words = if (newContent.isBlank()) 0 else newContent.trim().split(Regex("\\s+")).size
        val chars = newContent.length
        val lines = newContent.lines().size
        val readTime = maxOf(1, (words + 100) / 200)

        _uiState.update {
            it.copy(
                content = newContent,
                wordCount = words,
                charCount = chars,
                lineCount = lines,
                readingTimeMinutes = readTime,
            )
        }
    }

    fun updateTitle(newTitle: String) {
        _uiState.update { it.copy(title = newTitle) }
    }

    fun toggleEditMode() {
        _uiState.update { it.copy(isEditing = !it.isEditing) }
    }

    fun setEditMode(editing: Boolean) {
        _uiState.update { it.copy(isEditing = editing) }
    }

    fun saveChanges(
        context: Context,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        val currentState = _uiState.value
        val uri = currentState.fileUri

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                if (uri != null) {
                    val success = exportImportRepository.writeMarkdownToUri(uri, currentState.content)
                    if (success) {
                        _uiState.update { it.copy(isSaving = false, isEditing = false) }
                        onSuccess()
                    } else {
                        _uiState.update { it.copy(isSaving = false, errorMessage = "Failed to save file") }
                        onError("Failed to save file")
                    }
                } else if (currentState.importedNoteId != null) {
                    val existingNote = notesRepository.getNoteById(currentState.importedNoteId)
                    if (existingNote != null) {
                        notesRepository.saveNote(
                            existingNote.copy(
                                title = currentState.title,
                                body = currentState.content,
                                updatedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                    _uiState.update { it.copy(isSaving = false, isEditing = false) }
                    onSuccess()
                } else {
                    // Save as new note in vault if no URI
                    val newNote = Note(
                        title = currentState.title.ifBlank { "Markdown Document" },
                        body = currentState.content,
                        createdAt = System.currentTimeMillis(),
                    )
                    notesRepository.saveNote(newNote)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            isEditing = false,
                            isImportedToVault = true,
                            importedNoteId = newNote.id,
                        )
                    }
                    onSuccess()
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, errorMessage = e.localizedMessage) }
                onError(e.localizedMessage ?: "Save failed")
            }
        }
    }

    fun importToVault(onSuccess: (String) -> Unit = {}) {
        val currentState = _uiState.value
        viewModelScope.launch {
            try {
                val newNote = Note(
                    title = currentState.title.ifBlank { "Imported Markdown" },
                    body = currentState.content,
                    createdAt = System.currentTimeMillis(),
                )
                notesRepository.saveNote(newNote)
                _uiState.update {
                    it.copy(
                        isImportedToVault = true,
                        importedNoteId = newNote.id,
                    )
                }
                onSuccess(newNote.id)
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Import failed: ${e.localizedMessage}") }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun updateState(
        fileUri: Uri?,
        title: String,
        content: String,
        isEditing: Boolean,
    ) {
        val words = if (content.isBlank()) 0 else content.trim().split(Regex("\\s+")).size
        val chars = content.length
        val lines = content.lines().size
        val readTime = maxOf(1, (words + 100) / 200)

        _uiState.update {
            it.copy(
                fileUri = fileUri,
                title = title,
                content = content,
                isEditing = isEditing,
                wordCount = words,
                charCount = chars,
                lineCount = lines,
                readingTimeMinutes = readTime,
            )
        }
    }
}
