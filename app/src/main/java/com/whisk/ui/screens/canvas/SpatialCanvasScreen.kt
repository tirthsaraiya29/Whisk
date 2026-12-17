package com.whisk.ui.screens.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.whisk.canvas.CanvasTool
import com.whisk.canvas.DrawingElement
import com.whisk.canvas.ExcalidrawOverlay
import com.whisk.domain.model.CanvasCard
import com.whisk.domain.model.CanvasDrawingElement
import com.whisk.domain.model.CanvasPoint
import com.whisk.domain.model.Note
import com.whisk.ui.components.WhiskTopBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpatialCanvasScreen(
    state: CanvasUiState,
    onAddTextCard: () -> Unit,
    onAddNoteCard: (Note) -> Unit,
    onUpdateCardPos: (String, Float, Float) -> Unit,
    onDeleteCard: (String) -> Unit,
    onCreateCanvas: () -> Unit = {},
    onSelectCanvas: (String) -> Unit = {},
    onRetryLoad: () -> Unit = {},
    onUpdateDrawings: (List<CanvasDrawingElement>) -> Unit = {},
    onOpenNote: (String) -> Unit,
) {
    var showNotePickerSheet by remember { mutableStateOf(false) }
    var showCanvasMenu by remember { mutableStateOf(false) }
    var canvasScale by remember { mutableFloatStateOf(1f) }
    var canvasOffset by remember { mutableStateOf(Offset.Zero) }
    var activeTool by remember { mutableStateOf(CanvasTool.PAN_NAVIGATE) }
    val drawingElements = remember { mutableStateListOf<DrawingElement>() }
    var elementsRevision by remember { mutableStateOf(0) }

    val currentCanvas = state.currentCanvas

    LaunchedEffect(currentCanvas?.id, currentCanvas?.drawings) {
        drawingElements.clear()
        currentCanvas?.drawings.orEmpty().mapTo(drawingElements) { it.toUiDrawingElement() }
    }

    Scaffold(
        topBar = {
            WhiskTopBar(
                title = currentCanvas?.title ?: "Spatial Canvas",
                subtitle = if (currentCanvas != null) {
                    "${currentCanvas.cards.size} spatial cards • Zoom: ${(canvasScale * 100).toInt()}%"
                } else {
                    "No active canvas"
                },
                actions = {
                    if (state.allCanvases.size > 1) {
                        Box {
                            IconButton(onClick = { showCanvasMenu = true }) {
                                Icon(Icons.Default.Folder, contentDescription = "Switch Canvas")
                            }
                            DropdownMenu(
                                expanded = showCanvasMenu,
                                onDismissRequest = { showCanvasMenu = false },
                            ) {
                                state.allCanvases.forEach { canvas ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = canvas.title,
                                                fontWeight = if (canvas.id == state.selectedCanvasId) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            showCanvasMenu = false
                                            onSelectCanvas(canvas.id)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = {
                        canvasScale = 1f
                        canvasOffset = Offset.Zero
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset Zoom")
                    }
                },
            )
        },
        floatingActionButton = {
            Column(
                modifier = Modifier.padding(bottom = 72.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FloatingActionButton(
                    onClick = { showNotePickerSheet = true },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = "Add Note to Canvas")
                }

                FloatingActionButton(
                    onClick = onAddTextCard,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Text Card")
                }
            }
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            when {
                state.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                state.errorMessage != null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                            )
                            Button(onClick = onRetryLoad, shape = RoundedCornerShape(8.dp)) {
                                Text("Retry")
                            }
                        }
                    }
                }

                currentCanvas == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "No spatial canvas found.\nCreate a new canvas to start.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Button(onClick = onCreateCanvas, shape = RoundedCornerShape(8.dp)) {
                                Text("Create Canvas")
                            }
                        }
                    }
                }

                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (activeTool == CanvasTool.PAN_NAVIGATE) {
                                    Modifier.pointerInput(Unit) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            canvasScale = (canvasScale * zoom).coerceIn(0.4f, 3.0f)
                                            canvasOffset += pan
                                        }
                                    }
                                } else Modifier
                            ),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = canvasScale
                                    scaleY = canvasScale
                                    translationX = canvasOffset.x
                                    translationY = canvasOffset.y
                                },
                        ) {
                            val strokeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)

                            Canvas(modifier = Modifier.fillMaxSize()) {
                                currentCanvas.connections.forEach { conn ->
                                    val fromCard = currentCanvas.cards.find { it.id == conn.fromCardId }
                                    val toCard = currentCanvas.cards.find { it.id == conn.toCardId }
                                    if (fromCard != null && toCard != null) {
                                        drawLine(
                                            color = strokeColor,
                                            start = Offset(fromCard.x + 110f, fromCard.y + 60f),
                                            end = Offset(toCard.x + 110f, toCard.y + 60f),
                                            strokeWidth = 3f,
                                            cap = StrokeCap.Round,
                                        )
                                    }
                                }
                            }

                            if (currentCanvas.cards.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Spatial Canvas is empty.\nTap + or Note icon to place cards.",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            } else {
                                currentCanvas.cards.forEach { card ->
                                    CanvasCardItem(
                                        card = card,
                                        onDrag = { dx, dy ->
                                            if (activeTool == CanvasTool.PAN_NAVIGATE) {
                                                onUpdateCardPos(card.id, card.x + dx / canvasScale, card.y + dy / canvasScale)
                                            }
                                        },
                                        onDelete = { onDeleteCard(card.id) },
                                        onOpenNote = {
                                            val nId = card.noteId
                                            if (nId != null) onOpenNote(nId)
                                        },
                                    )
                                }
                            }
                        }

                        ExcalidrawOverlay(
                            modifier = Modifier.fillMaxSize(),
                            activeTool = activeTool,
                            onToolChange = { activeTool = it },
                            elements = drawingElements,
                            onElementsChange = {
                                elementsRevision++
                                onUpdateDrawings(drawingElements.map { it.toPersistedDrawingElement() })
                            },
                            canvasScale = canvasScale,
                            canvasOffset = canvasOffset
                        )
                    }
                }
            }
        }
    }

    if (showNotePickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showNotePickerSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Text(
                    text = "Add Vault Note to Canvas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (state.allNotes.isEmpty()) {
                    Text(
                        text = "No notes in vault. Create notes first.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.allNotes, key = { it.id }) { note ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onAddNoteCard(note)
                                        showNotePickerSheet = false
                                    },
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = note.title.ifBlank { "Untitled" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val excerpt = note.body.take(80).replace("\n", " ")
                                    if (excerpt.isNotBlank()) {
                                        Text(
                                            text = excerpt,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CanvasCardItem(
    card: CanvasCard,
    onDrag: (Float, Float) -> Unit,
    onDelete: () -> Unit,
    onOpenNote: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = Modifier
            .offset { IntOffset(card.x.toInt(), card.y.toInt()) }
            .size(card.width.dp, card.height.dp)
            .pointerInput(card.id) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            },
    ) {
        Card(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                .clickable {
                    if (card.noteId != null) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenNote()
                    }
                },
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = card.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete Card",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                if (card.content.isNotBlank()) {
                    Text(
                        text = card.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 4,
                    )
                }
            }
        }
    }
}


private fun CanvasDrawingElement.toUiDrawingElement(): DrawingElement = when (this) {
    is CanvasDrawingElement.FreehandStroke -> DrawingElement.FreehandStroke(
        points = points.map { Offset(it.x, it.y) },
        color = Color(colorArgb),
        strokeWidth = strokeWidth,
        isHighlighter = isHighlighter,
    )
    is CanvasDrawingElement.Rectangle -> DrawingElement.Rectangle(
        topLeft = Offset(x, y),
        size = androidx.compose.ui.geometry.Size(width, height),
        color = Color(colorArgb),
        strokeWidth = strokeWidth,
        isFilled = isFilled,
    )
    is CanvasDrawingElement.Ellipse -> DrawingElement.Ellipse(
        topLeft = Offset(x, y),
        size = androidx.compose.ui.geometry.Size(width, height),
        color = Color(colorArgb),
        strokeWidth = strokeWidth,
        isFilled = isFilled,
    )
    is CanvasDrawingElement.Arrow -> DrawingElement.Arrow(
        start = Offset(start.x, start.y),
        end = Offset(end.x, end.y),
        color = Color(colorArgb),
        strokeWidth = strokeWidth,
    )
}

private fun DrawingElement.toPersistedDrawingElement(): CanvasDrawingElement = when (this) {
    is DrawingElement.FreehandStroke -> CanvasDrawingElement.FreehandStroke(
        points = points.map { CanvasPoint(it.x, it.y) },
        colorArgb = color.toArgb().toLong(),
        strokeWidth = strokeWidth,
        isHighlighter = isHighlighter,
    )
    is DrawingElement.Rectangle -> CanvasDrawingElement.Rectangle(
        x = topLeft.x,
        y = topLeft.y,
        width = size.width,
        height = size.height,
        colorArgb = color.toArgb().toLong(),
        strokeWidth = strokeWidth,
        isFilled = isFilled,
    )
    is DrawingElement.Ellipse -> CanvasDrawingElement.Ellipse(
        x = topLeft.x,
        y = topLeft.y,
        width = size.width,
        height = size.height,
        colorArgb = color.toArgb().toLong(),
        strokeWidth = strokeWidth,
        isFilled = isFilled,
    )
    is DrawingElement.Arrow -> CanvasDrawingElement.Arrow(
        start = CanvasPoint(start.x, start.y),
        end = CanvasPoint(end.x, end.y),
        colorArgb = color.toArgb().toLong(),
        strokeWidth = strokeWidth,
    )
}
