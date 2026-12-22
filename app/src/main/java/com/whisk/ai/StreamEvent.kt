package com.whisk.ai

sealed interface StreamEvent {
    data class Chunk(val text: String) : StreamEvent
    data class Error(val message: String, val code: Int? = null) : StreamEvent
}
