package com.finora.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finora.app.ui.theme.Finora

/** Rounded bars with a value bubble over the selected one, as in the reference design. */
@Composable
fun BarChart(
    labels: List<String>,
    values: List<Double>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    valueLabel: (Double) -> String,
    modifier: Modifier = Modifier,
) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(values) {
        grow.snapTo(0f)
        grow.animateTo(1f, tween(700))
    }
    val measurer = rememberTextMeasurer()
    val max = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    val bubbleStyle = TextStyle(color = Finora.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(190.dp)
                .pointerInput(values.size) {
                    detectTapGestures { tap ->
                        val slot = size.width / values.size.coerceAtLeast(1)
                        onSelect((tap.x / slot).toInt().coerceIn(0, values.lastIndex))
                    }
                },
        ) {
            val slot = size.width / values.size.coerceAtLeast(1)
            val barWidth = slot * 0.92f
            val top = 40.dp.toPx()
            val chartHeight = size.height - top

            for (line in 0..3) {
                val y = top + chartHeight * line / 3f
                drawLine(
                    Finora.Border, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)),
                )
            }

            values.forEachIndexed { index, value ->
                val fraction = (value / max).toFloat() * grow.value
                val h = (chartHeight * fraction).coerceAtLeast(if (value > 0) 6.dp.toPx() else 2.dp.toPx())
                val left = slot * index + (slot - barWidth) / 2
                drawRoundRect(
                    brush = if (index == selected) Finora.barSelectedBrush else Finora.barBrush,
                    topLeft = Offset(left, size.height - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                    alpha = if (selected == null || index == selected) 1f else 0.75f,
                )
            }

            if (selected != null && selected in values.indices) {
                val value = values[selected]
                val h = chartHeight * (value / max).toFloat() * grow.value
                val cx = slot * selected + slot / 2
                val text = measurer.measure(valueLabel(value), bubbleStyle)
                val w = text.size.width + 20.dp.toPx()
                val bh = text.size.height + 10.dp.toPx()
                val bx = (cx - w / 2).coerceIn(0f, size.width - w)
                val by = (size.height - h - bh - 10.dp.toPx()).coerceAtLeast(0f)
                drawRoundRect(Finora.SurfaceRaised, Offset(bx, by), Size(w, bh), CornerRadius(bh / 2))
                drawRoundRect(
                    Finora.Accent.copy(alpha = 0.5f), Offset(bx, by), Size(w, bh), CornerRadius(bh / 2),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
                )
                drawText(text, topLeft = Offset(bx + 10.dp.toPx(), by + 5.dp.toPx()))
                drawCircle(Finora.Accent, 3.5.dp.toPx(), Offset(cx, size.height - h))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            labels.forEachIndexed { index, label ->
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (index == selected) Finora.Text else Finora.Muted,
                    maxLines = 1,
                )
            }
        }
    }
}
