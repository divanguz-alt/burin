package hr.divanguz.burin.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hr.divanguz.burin.model.Words
import kotlin.math.roundToInt

/**
 * The next 12 hours: temperature as a line above, rain per hour as bars below. The rain part is
 * always drawn; when dry it shows flat marks and says so, so the chart never changes its shape.
 */
@Composable
fun DayChart(temps: List<Double>, rain: List<Double>, startHour: Int, label: String, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val tm = rememberTextMeasurer()
    Canvas(modifier.fillMaxWidth().height(226.dp).semantics { contentDescription = label }) {
        val w = size.width
        val d = density
        val n = (temps.size - 1).coerceAtLeast(1)
        val step = w / n
        val tMin = temps.min() - 2
        val tMax = temps.max() + 2
        fun ty(t: Double) = ((22 + (tMax - t) / (tMax - tMin) * 96) * d).toFloat()
        val line = Path()
        temps.forEachIndexed { i, t -> if (i == 0) line.moveTo(0f, ty(t)) else line.lineTo(i * step, ty(t)) }
        val area = Path().apply { addPath(line); lineTo(w, 128 * d); lineTo(0f, 128 * d); close() }
        drawPath(area, p.area)
        drawPath(line, p.ink, style = Stroke(2 * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(p.accent, 4.5f * d, Offset(4 * d, ty(temps[0])))
        val style = Type.of(12.sp, color = p.ink)
        for (i in listOf(0, 3, 6, 9, 12).filter { it <= n }) {
            val txt = Words.deg(temps[i])
            val m = tm.measure(txt, style)
            val x = when (i) { 0 -> 8 * d; n -> w - m.size.width; else -> i * step - m.size.width / 2f }
            drawText(m, topLeft = Offset(x, ty(temps[i]) - 9 * d - m.size.height * 0.8f))
        }

        // Rain zone.
        drawLine(p.rule, Offset(0f, 138.5f * d), Offset(w, 138.5f * d), 1 * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * d, 4 * d)))
        val mmMax = maxOf(3.0, rain.maxOrNull() ?: 0.0)
        val base = 198 * d
        rain.forEachIndexed { i, v ->
            val h = if (v < 0.05) 2 * d else (maxOf(4.0, v / mmMax * 52) * d).toFloat()
            drawRect(p.rain, Offset(i * step + step * 0.2f, base - h), Size(step * 0.6f, h))
        }
        val peak = rain.indices.maxByOrNull { rain[it] }
        val dry = (rain.maxOrNull() ?: 0.0) < 0.05
        if (!dry && peak != null) {
            val h = (maxOf(4.0, rain[peak] / mmMax * 52) * d).toFloat()
            val m = tm.measure(Words.mm(rain[peak]), Type.of(11.sp, color = p.rain))
            drawText(m, topLeft = Offset((peak * step + step * 0.5f - m.size.width / 2f).coerceIn(0f, w - m.size.width), base - h - 5 * d - m.size.height))
        } else {
            val m = tm.measure("bez kiše idućih 12 sati", Type.of(13.sp, color = p.ink2))
            drawText(m, topLeft = Offset((w - m.size.width) / 2f, 178 * d - m.size.height * 0.8f))
        }
        drawLine(p.ink, Offset(0f, base + 0.5f * d), Offset(w, base + 0.5f * d), 1 * d)
        hourLabels(tm, startHour, n, step, w, 208 * d, p)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.hourLabels(tm: TextMeasurer, startHour: Int, n: Int, step: Float, w: Float, y: Float, p: Pal) {
    val style = Type.of(12.sp, color = p.ink2)
    for (i in listOf(0, 3, 6, 9, 12).filter { it <= n }) {
        val txt = if (i == 0) "sada" else "%02d".format((startHour + i) % 24)
        val m = tm.measure(txt, style)
        val x = when (i) { 0 -> 0f; n -> w - m.size.width; else -> i * step - m.size.width / 2f }
        drawText(m, topLeft = Offset(x, y))
    }
}

/** Rain ahead in 15-minute bars for the radar page: dry steps are flat marks, wet ones grow. */
@Composable
fun RainBars(mm: List<Double>, label: String, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    Canvas(modifier.fillMaxWidth().height(70.dp).semantics { contentDescription = label }) {
        if (mm.isEmpty()) return@Canvas
        val d = density
        val gap = when { mm.size > 30 -> 1 * d; mm.size > 12 -> 2 * d; else -> 4 * d }
        val bw = (size.width - gap * (mm.size - 1)) / mm.size
        val max = maxOf(0.8, mm.max()) // mm per 15 minutes
        mm.forEachIndexed { i, v ->
            val wet = v >= 0.05
            val h = if (wet) maxOf(8 * d, (v / max * size.height).toFloat()) else 4 * d
            drawRect(if (wet) p.rain else p.rule, Offset(i * (bw + gap), size.height - h), Size(bw, h))
        }
    }
}

/** A min–max bar for one day on a shared scale (the ten-day list). */
@Composable
fun RangeBar(min: Double, max: Double, lo: Double, hi: Double, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    Canvas(modifier.height(12.dp)) {
        val span = (hi - lo).coerceAtLeast(1.0)
        val x1 = ((min - lo) / span * size.width).toFloat()
        val x2 = ((max - lo) / span * size.width).toFloat().coerceAtLeast(x1 + 6 * density)
        val y = size.height / 2
        drawLine(p.rule, Offset(0f, y), Offset(size.width, y), 1 * density)
        drawLine(p.ink, Offset(x1, y), Offset(x2, y), 4 * density, StrokeCap.Round)
        drawCircle(p.paper, 3.2f * density, Offset(x1, y))
        drawCircle(p.ink, 3.2f * density, Offset(x1, y), style = Stroke(1.5f * density))
        drawCircle(p.ink, 3.6f * density, Offset(x2, y))
    }
}

internal fun roundDeg(t: Double) = t.roundToInt()
