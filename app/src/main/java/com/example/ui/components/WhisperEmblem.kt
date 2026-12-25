package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Clean 5-bar symmetric acoustic whisper emblem that adapts automatically to Dynamic Color.
 */
@Composable
fun WhisperEmblem(
    contentDescription: String,
    modifier: Modifier = Modifier,
    containerSize: Dp = 80.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    barColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    isActive: Boolean = false,
) {
    val scale by animateFloatAsState(
        targetValue = if (isActive) 1.06f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "emblem_scale",
    )

    Box(
        modifier = modifier
            .size(containerSize * scale)
            .background(
                color = containerColor,
                shape = RoundedCornerShape(containerSize * 0.32f),
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        WhisperBars(
            modifier = Modifier.size(containerSize * 0.56f),
            color = barColor,
            barHeightFractions = listOf(0.32f, 0.62f, 0.96f, 0.62f, 0.32f),
        )
    }
}

@Composable
fun WhisperBars(
    barHeightFractions: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val count = barHeightFractions.size
        if (count == 0) return@Canvas
        val totalWidth = size.width
        val totalHeight = size.height
        val slotWidth = totalWidth / count
        val barWidth = slotWidth * 0.54f
        val cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)

        barHeightFractions.forEachIndexed { index, rawFraction ->
            val fraction = rawFraction.coerceIn(0.16f, 1f)
            val barHeight = totalHeight * fraction
            val left = index * slotWidth + (slotWidth - barWidth) / 2f
            val top = (totalHeight - barHeight) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = cornerRadius,
            )
        }
    }
}

/**
 * Material 3 Expressive grouped-item corner shapes (matching modern Google/Pixel Settings).
 */
object ExpressiveGroupShapes {
    private val Outer = 24.dp
    private val Inner = 6.dp

    val Single: Shape = RoundedCornerShape(Outer)
    val First: Shape = RoundedCornerShape(
        topStart = Outer,
        topEnd = Outer,
        bottomStart = Inner,
        bottomEnd = Inner,
    )
    val Middle: Shape = RoundedCornerShape(Inner)
    val Last: Shape = RoundedCornerShape(
        topStart = Inner,
        topEnd = Inner,
        bottomStart = Outer,
        bottomEnd = Outer,
    )
}
