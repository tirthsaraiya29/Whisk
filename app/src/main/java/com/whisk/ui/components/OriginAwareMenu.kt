package com.whisk.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp

/**
 * Origin-Aware Popup Context Menu.
 * Expands smoothly from touch origin offset coordinates.
 */
@Composable
fun OriginAwareMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    touchOrigin: Offset = Offset.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    val origin = if (touchOrigin != Offset.Unspecified) {
        TransformOrigin(
            pivotFractionX = (touchOrigin.x / 300f).coerceIn(0f, 1f),
            pivotFractionY = (touchOrigin.y / 300f).coerceIn(0f, 1f),
        )
    } else {
        TransformOrigin.Center
    }

    AnimatedVisibility(
        visible = expanded,
        enter = scaleIn(
            initialScale = 0.4f,
            transformOrigin = origin,
            animationSpec = spring(
                stiffness = Spring.StiffnessMediumLow,
                dampingRatio = Spring.DampingRatioLowBouncy,
            ),
        ) + fadeIn(),
        exit = scaleOut(
            targetScale = 0.4f,
            transformOrigin = origin,
        ) + fadeOut(),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 180.dp, max = 280.dp)
                .shadow(12.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(vertical = 8.dp),
        ) {
            Column {
                content()
            }
        }
    }
}
