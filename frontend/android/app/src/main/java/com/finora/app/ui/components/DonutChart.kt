package com.finora.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.finora.app.ui.theme.Finora

data class DonutSlice(val label: String, val value: Double, val color: Color)

/** Segment colours, in order of size: the chosen accent first, then shades of it and greys that read on light and dark. */
val DonutPalette: List<Color>
    get() {
        val a = Finora.Accent
        return listOf(
            a, a.copy(alpha = 0.72f), a.copy(alpha = 0.5f), a.copy(alpha = 0.32f),
            Color(0xFF6FB8A8), Color(0xFFA3ABA6), Color(0xFF68716C),
        )
    }

@Composable
fun DonutChart(
    slices: List<DonutSlice>,
    caption: String,
    value: String,
    modifier: Modifier = Modifier,
    diameter: Dp = 220.dp,
    thickness: Dp = 20.dp,
) {
    val reveal = remember(slices) { Animatable(0f) }
    LaunchedEffect(slices) { reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val total = slices.sumOf { it.value }.takeIf { it > 0 } ?: 1.0

    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokePx = thickness.toPx()
            val radius = (size.minDimension - strokePx) / 2f
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2, radius * 2)
            drawArc(Finora.Border.copy(alpha = 0.5f), 0f, 360f, false, topLeft, arcSize, style = Stroke(strokePx))

            val gap = if (slices.size > 1) 4f else 0f
            val capDegrees = Math.toDegrees((strokePx / 2f / radius).toDouble()).toFloat()
            var start = -90f
            slices.forEach { slice ->
                val sweep = (slice.value / total * 360.0).toFloat() * reveal.value
                val drawn = sweep - gap - if (slices.size > 1) 2 * capDegrees else 0f
                if (drawn > 0.5f) {
                    drawArc(
                        slice.color, start + gap / 2 + (if (slices.size > 1) capDegrees else 0f), drawn, false,
                        topLeft, arcSize, style = Stroke(strokePx, cap = StrokeCap.Round),
                    )
                } else if (sweep > 0f) {
                    drawArc(slice.color, start + gap / 2, (sweep - gap).coerceAtLeast(0.8f), false, topLeft, arcSize, style = Stroke(strokePx))
                }
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(caption, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            Text(value, style = MaterialTheme.typography.headlineSmall, color = Finora.Text)
        }
    }
}
