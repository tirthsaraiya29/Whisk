package com.whisk.ui.screens.markdown

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object SharedDocumentHolder {
    data class SharedDocument(val title: String, val content: String)

    private val _pendingSharedDocument = MutableStateFlow<SharedDocument?>(null)
    val pendingSharedDocument: StateFlow<SharedDocument?> = _pendingSharedDocument.asStateFlow()

    fun setPendingDocument(title: String, content: String) {
        _pendingSharedDocument.value = SharedDocument(title, content)
    }

    fun consumePendingDocument(): SharedDocument? {
        val current = _pendingSharedDocument.value
        _pendingSharedDocument.value = null
        return current
    }
}
