package com.rewised.launcher.ui.life

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.ui.P
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/* Calm charts: one muted colour, no red, no grades. Days below goal are just shorter bars. */

private fun DrawScope.goalLine(goal: Float?, max: Float) {
    if (goal == null || goal <= 0f) return
    val y = size.height - size.height * goal / max
    drawLine(
        P.soft.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y),
        strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
    )
}

@Composable
fun BarChart(values: List<Float?>, goal: Float?, modifier: Modifier = Modifier, labels: List<String>? = null) {
    val max = maxOf(values.filterNotNull().maxOrNull() ?: 0f, goal ?: 0f, 1f) * 1.15f
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val bw = slot * if (n <= 7) 0.42f else 0.62f
            val radius = minOf(bw / 2f, 6.dp.toPx())
            values.forEachIndexed { i, v ->
                val x = slot * i + (slot - bw) / 2f
                if (v == null || v <= 0f) {
                    val h = 3.dp.toPx()
                    drawRoundRect(P.line, Offset(x, size.height - h), Size(bw, h), CornerRadius(h / 2))
                } else {
                    val h = size.height * v / max
                    drawRoundRect(
                        if (i == values.lastIndex) P.accent else P.accent.copy(alpha = 0.55f),
                        Offset(x, size.height - h), Size(bw, h), CornerRadius(radius),
                    )
                }
            }
            goalLine(goal, max)
        }
        if (labels != null) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                labels.forEach { Text(it, Modifier.weight(1f), color = P.faint, fontSize = 11.sp, textAlign = TextAlign.Center) }
            }
        }
    }
}

@Composable
fun LineChart(values: List<Float?>, goal: Float?, modifier: Modifier = Modifier) {
    val max = maxOf(values.filterNotNull().maxOrNull() ?: 0f, goal ?: 0f, 1f) * 1.15f
    Canvas(modifier.fillMaxWidth().height(140.dp)) {
        val n = values.size
        if (n < 2) return@Canvas
        val step = size.width / (n - 1)
        val path = Path()
        var started = false
        values.forEachIndexed { i, v ->
            if (v == null) return@forEachIndexed
            val x = step * i
            val y = size.height - size.height * v / max
            if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
        }
        drawLine(P.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        if (started) drawPath(path, P.accent, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        goalLine(goal, max)
    }
}

/** One dot per day for the last year. Missed days are quiet gaps, never red. */
@Composable
fun YearGrid(logged: Set<String>, created: LocalDate, today: LocalDate, modifier: Modifier = Modifier) {
    val start = today.minusWeeks(52).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val weeks = (ChronoUnit.DAYS.between(start, today) / 7 + 1).toInt()
    Canvas(modifier.fillMaxWidth().aspectRatio(weeks / 7f)) {
        val cell = size.width / weeks
        val r = cell * 0.34f
        var d = start
        while (!d.isAfter(today)) {
            val idx = ChronoUnit.DAYS.between(start, d).toInt()
            val col = idx / 7
            val row = d.dayOfWeek.value - 1
            val color = when {
                d.toString() in logged -> P.accent
                d.isBefore(created) -> P.surface2
                else -> P.line
            }
            drawCircle(color, r, Offset(col * cell + cell / 2, row * cell + cell / 2))
            d = d.plusDays(1)
        }
    }
}
