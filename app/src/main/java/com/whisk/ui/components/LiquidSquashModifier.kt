package com.whisk.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Liquid Glass Press & Squash Motion.
 * Stretches horizontally and squashes vertically on press, then springs back fluidly.
 */
fun Modifier.liquidSquashPress(
    pressedScaleX: Float = 1.06f,
    pressedScaleY: Float = 0.92f,
): Modifier = composed {
    var isPressed by remember { mutableStateOf(false) }

    val scaleX by animateFloatAsState(
        targetValue = if (isPressed) pressedScaleX else 1.0f,
        animationSpec = spring(
            stiffness = Spring.StiffnessMedium,
            dampingRatio = Spring.DampingRatioMediumBouncy,
        ),
        label = "liquidSquashScaleX",
    )

    val scaleY by animateFloatAsState(
        targetValue = if (isPressed) pressedScaleY else 1.0f,
        animationSpec = spring(
            stiffness = Spring.StiffnessMedium,
            dampingRatio = Spring.DampingRatioMediumBouncy,
        ),
        label = "liquidSquashScaleY",
    )

    this
        .graphicsLayer {
            this.scaleX = scaleX
            this.scaleY = scaleY
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(false)
                    isPressed = true
                    waitForUpOrCancellation()
                    isPressed = false
                }
            }
        }
}
