package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.sin

@Composable
fun LiveWaveformBar(
    amplitudes: List<Float>,
    isRecording: Boolean,
    modifier: Modifier = Modifier
) {
    val activeStart = MaterialTheme.colorScheme.primary
    val activeEnd = MaterialTheme.colorScheme.secondary
    val idleColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        val bars = amplitudes.ifEmpty { List(36) { 0.1f } }
        val count = bars.size
        val slotWidth = size.width / count
        val barWidth = (slotWidth * 0.54f).coerceAtLeast(3.dp.toPx())
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val brush = Brush.horizontalGradient(listOf(activeStart, activeEnd))

        bars.forEachIndexed { index, raw ->
            val amp = if (isRecording) raw.coerceIn(0.1f, 1.0f) else 0.12f
            val barHeight = (size.height * amp).coerceAtLeast(4.dp.toPx())
            val left = index * slotWidth + (slotWidth - barWidth) / 2f
            val top = (size.height - barHeight) / 2f

            if (isRecording) {
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = radius
                )
            } else {
                drawRoundRect(
                    color = idleColor,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = radius
                )
            }
        }
    }
}

@Composable
fun PlaybackScrubberBar(
    progress: Float,
    seedKey: Long,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val playedColor = MaterialTheme.colorScheme.primary
    val unplayedColor = MaterialTheme.colorScheme.outlineVariant
    val pattern = remember(seedKey) {
        List(38) { idx ->
            val wave = kotlin.math.abs(sin((idx + 1) * 0.65 + (seedKey % 7)))
            (0.22f + wave.toFloat() * 0.72f).coerceIn(0.2f, 0.96f)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeek(fraction)
                }
            }
    ) {
        val count = pattern.size
        val slotWidth = size.width / count
        val barWidth = (slotWidth * 0.56f).coerceAtLeast(2.5.dp.toPx())
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        pattern.forEachIndexed { index, amp ->
            val barFraction = (index + 0.5f) / count.toFloat()
            val barHeight = size.height * amp
            val left = index * slotWidth + (slotWidth - barWidth) / 2f
            val top = (size.height - barHeight) / 2f
            drawRoundRect(
                color = if (barFraction <= progress) playedColor else unplayedColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = radius
            )
        }
    }
}
