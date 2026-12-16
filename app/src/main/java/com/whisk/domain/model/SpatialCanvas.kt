package com.whisk.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

enum class CardType {
    NOTE_CARD, NEW_NOTE, TEXT_BLOCK
}

@Serializable
data class CanvasCard(
    val id: String = UUID.randomUUID().toString(),
    val noteId: String? = null,
    val title: String,
    val content: String,
    val x: Float,
    val y: Float,
    val width: Float = 220f,
    val height: Float = 140f,
    val type: CardType = CardType.NOTE_CARD,
    val colorHex: String? = null,
)

@Serializable
data class CanvasConnection(
    val id: String = UUID.randomUUID().toString(),
    val fromCardId: String,
    val toCardId: String,
    val label: String? = null,
)

@Serializable
data class CanvasPoint(val x: Float, val y: Float)

@Serializable
sealed class CanvasDrawingElement {
    @Serializable
    data class FreehandStroke(
        val points: List<CanvasPoint>,
        val colorArgb: Long,
        val strokeWidth: Float,
        val isHighlighter: Boolean = false,
    ) : CanvasDrawingElement()

    @Serializable
    data class Rectangle(
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float,
        val colorArgb: Long,
        val strokeWidth: Float,
        val isFilled: Boolean = false,
    ) : CanvasDrawingElement()

    @Serializable
    data class Ellipse(
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float,
        val colorArgb: Long,
        val strokeWidth: Float,
        val isFilled: Boolean = false,
    ) : CanvasDrawingElement()

    @Serializable
    data class Arrow(
        val start: CanvasPoint,
        val end: CanvasPoint,
        val colorArgb: Long,
        val strokeWidth: Float,
    ) : CanvasDrawingElement()
}

@Serializable
data class SpatialCanvas(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val cards: List<CanvasCard> = emptyList(),
    val connections: List<CanvasConnection> = emptyList(),
    val drawings: List<CanvasDrawingElement> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis(),
)
