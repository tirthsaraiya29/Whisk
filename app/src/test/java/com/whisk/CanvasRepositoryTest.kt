package com.whisk

import com.whisk.domain.model.CanvasCard
import com.whisk.domain.model.CanvasDrawingElement
import com.whisk.domain.model.CanvasPoint
import com.whisk.domain.model.CardType
import com.whisk.domain.model.SpatialCanvas
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class CanvasRepositoryTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun testSpatialCanvasSerialization() {
        val card = CanvasCard(
            id = "c1",
            title = "Idea 1",
            content = "Details",
            x = 100f,
            y = 200f,
            type = CardType.NOTE_CARD,
        )
        val canvas = SpatialCanvas(id = "canvas1", title = "Design Space", cards = listOf(card))

        val cardsJson = json.encodeToString(canvas.cards)
        val decodedCards: List<CanvasCard> = json.decodeFromString(cardsJson)

        assertEquals(1, decodedCards.size)
        assertEquals("Idea 1", decodedCards[0].title)
        assertEquals(100f, decodedCards[0].x)
        assertEquals(200f, decodedCards[0].y)
    }
    @Test
    fun testSpatialCanvasDrawingSerialization() {
        val drawing = CanvasDrawingElement.FreehandStroke(
            points = listOf(CanvasPoint(1f, 2f), CanvasPoint(3f, 4f)),
            colorArgb = 0xFF35B9A5,
            strokeWidth = 4f,
            isHighlighter = false,
        )
        val canvas = SpatialCanvas(
            id = "canvas-drawings",
            title = "Research board",
            drawings = listOf(drawing),
        )

        val serialized = json.encodeToString(canvas.drawings)
        val restored: List<CanvasDrawingElement> = json.decodeFromString(serialized)
        assertEquals(canvas.drawings, restored)
    }

}
