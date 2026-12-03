package com.anki.stepbystep.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max

/**
 * Seven paired bars: this week in solid colour, the same weekday of last week as a hollow
 * outline right behind it, so "better or worse than last week" is readable at a glance.
 */
@Composable
fun WeekComparisonChart(
    current: List<Int>,
    previous: List<Int>,
    labels: List<String>,
    goal: Int,
    modifier: Modifier = Modifier,
    barColor: Color = MaterialTheme.colorScheme.primary,
    ghostColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    goalColor: Color = MaterialTheme.colorScheme.tertiary
) {
    val maxValue = max(
        max(current.maxOrNull() ?: 0, previous.maxOrNull() ?: 0),
        max(goal, 1)
    ).toFloat()

    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
                .padding(top = 8.dp)
        ) {
            val slots = max(current.size, 1)
            val slotWidth = size.width / slots
            val barWidth = slotWidth * 0.42f
            val gap = slotWidth * 0.06f
            val baseline = size.height

            if (goal > 0) {
                val y = baseline - (goal / maxValue) * baseline
                var x = 0f
                // Dashed goal line, drawn as short segments so no path effect is needed.
                while (x < size.width) {
                    drawLine(
                        color = goalColor.copy(alpha = 0.65f),
                        start = Offset(x, y),
                        end = Offset(x + 8f, y),
                        strokeWidth = 2f
                    )
                    x += 16f
                }
            }

            current.forEachIndexed { index, value ->
                val slotStart = index * slotWidth
                val previousValue = previous.getOrElse(index) { 0 }

                val ghostHeight = (previousValue / maxValue) * baseline
                if (previousValue > 0) {
                    drawRoundRect(
                        color = ghostColor.copy(alpha = 0.35f),
                        topLeft = Offset(slotStart + gap, baseline - ghostHeight),
                        size = Size(barWidth, ghostHeight),
                        cornerRadius = CornerRadius(6f, 6f),
                        style = Stroke(width = 2f)
                    )
                }

                val barHeight = (value / maxValue) * baseline
                if (value > 0) {
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(slotStart + gap + barWidth * 0.55f, baseline - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(barColor, "هذا الأسبوع")
            LegendDot(ghostColor.copy(alpha = 0.55f), "الأسبوع الماضي")
            LegendDot(goalColor, "الهدف اليومي")
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 8.dp)
    ) {
        Canvas(Modifier.size(10.dp)) { drawCircle(color) }
        Text(
            text = " $label",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
    }
}

/** GitHub-style activity grid: twelve weeks of study, one square per day. */
@Composable
fun ActivityHeatmap(
    values: List<Int>,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val peak = max(values.maxOrNull() ?: 0, 1).toFloat()
    val emptyColor = MaterialTheme.colorScheme.surfaceVariant

    Canvas(
        modifier
            .fillMaxWidth()
            .height(112.dp)
    ) {
        val weeks = (values.size + 6) / 7
        if (weeks == 0) return@Canvas
        val cell = minOf(size.width / weeks, size.height / 7)
        val padding = cell * 0.14f

        values.forEachIndexed { index, value ->
            val week = index / 7
            val day = index % 7
            val intensity = if (value <= 0) 0f else 0.25f + 0.75f * (value / peak)
            drawRoundRect(
                color = if (value <= 0) emptyColor else color.copy(alpha = intensity.coerceIn(0f, 1f)),
                topLeft = Offset(week * cell + padding, day * cell + padding),
                size = Size(cell - padding * 2, cell - padding * 2),
                cornerRadius = CornerRadius(cell * 0.22f, cell * 0.22f)
            )
        }
    }
}

/** Circular progress towards the daily goal. */
@Composable
fun GoalRing(
    reviewed: Int,
    goal: Int,
    modifier: Modifier = Modifier,
    ringColor: Color = MaterialTheme.colorScheme.primary
) {
    val fraction = if (goal <= 0) 0f else (reviewed.toFloat() / goal).coerceIn(0f, 1f)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val stroke = 16f
            val diameter = minOf(size.width, size.height) - stroke
            val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            )
            drawArc(
                color = ringColor,
                startAngle = 135f,
                sweepAngle = 270f * fraction,
                useCenter = false,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$reviewed", style = MaterialTheme.typography.headlineMedium)
            Text(
                "من $goal اليوم",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
