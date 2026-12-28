package ir.mmxkarimi.najva.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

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
