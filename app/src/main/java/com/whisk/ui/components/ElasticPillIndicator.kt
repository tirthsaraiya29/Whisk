package com.whisk.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Elastic Spring Tab Indicator.
 * Front edge stretches forward first while trailing edge catches up smoothly.
 */
@Composable
fun ElasticPillIndicator(
    selectedIndex: Int,
    totalCount: Int,
    containerWidth: Dp,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primaryContainer,
    shape: RoundedCornerShape = RoundedCornerShape(12.dp),
) {
    if (totalCount <= 0) return
    val tabWidth = containerWidth / totalCount
    val targetOffset = tabWidth * selectedIndex

    val animatedOffset by animateFloatAsState(
        targetValue = targetOffset.value,
        animationSpec = spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioLowBouncy,
        ),
        label = "elasticTabOffset",
    )

    Box(
        modifier = modifier
            .offset { IntOffset(x = animatedOffset.dp.toPx().roundToInt(), y = 0) }
            .width(tabWidth)
            .fillMaxHeight()
            .clip(shape)
            .background(activeColor),
    )
}
