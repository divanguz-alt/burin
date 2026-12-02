package hr.divanguz.burin.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import hr.divanguz.burin.model.Kind
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private class Mote(val x: Float, val period: Float, val phase: Float, val sway: Float, val size: Float, val alpha: Float)

/**
 * Faint weather behind the Today page's text: slow snowflakes, thin rain streaks, a few stars on a
 * clear night. Pale and behind everything, so the numbers are still read first. Nothing with motion off.
 */
@Composable
fun WeatherBackdrop(kind: Kind, isDay: Boolean, modifier: Modifier = Modifier) {
    if (!LocalMotion.current) return
    val mode = when (kind) {
        Kind.SNOW, Kind.SLEET -> 1
        Kind.RAIN, Kind.DRIZZLE, Kind.THUNDER -> 2
        Kind.CLEAR, Kind.PARTLY -> if (isDay) 0 else 3
        else -> 0
    }
    if (mode == 0) return
    val p = LocalPal.current
    // Periods divide the 120 s loop, so nothing jumps when it wraps.
    val motes = remember(mode) {
        val r = Random(mode * 31)
        when (mode) {
            1 -> List(16) { Mote(r.nextFloat(), listOf(10f, 12f, 15f)[r.nextInt(3)], r.nextFloat(), (6 + r.nextInt(8)) * (if (r.nextBoolean()) 1f else -1f), 1.6f + r.nextFloat() * 1.8f, 0.16f + r.nextFloat() * 0.2f) }
            2 -> List(18) { Mote(r.nextFloat(), listOf(1f, 1.2f, 1.5f)[r.nextInt(3)], r.nextFloat(), 0f, 10f + r.nextFloat() * 8f, 0.10f + r.nextFloat() * 0.1f) }
            else -> List(7) { Mote(r.nextFloat(), listOf(4f, 5f, 6f)[r.nextInt(3)], r.nextFloat(), r.nextFloat(), 2f + r.nextFloat() * 1.5f, 0.45f) }
        }
    }
    val t = loopSeconds()
    Canvas(modifier.fillMaxSize()) {
        val d = density
        val w = size.width
        val h = size.height
        val s = t.value
        motes.forEach { m ->
            val c = ((s / m.period + m.phase) % 1f)
            when (mode) {
                1 -> {
                    val y = c * (h + 20 * d) - 10 * d
                    val x = m.x * w + sin(2 * PI * c * 2).toFloat() * m.sway * d
                    drawCircle(p.rain.copy(alpha = m.alpha), m.size * d, Offset(x, y))
                }
                2 -> {
                    val y = c * (h + 40 * d) - 20 * d
                    val x = m.x * w - c * 30 * d
                    drawLine(p.rain.copy(alpha = m.alpha), Offset(x, y), Offset(x - m.size * d / 4f, y + m.size * d), 1.4f * d, StrokeCap.Round)
                }
                else -> {
                    // Stars sit in the upper half and fade in and out, never all at once.
                    val k = 0.5f + 0.5f * sin(2 * PI * c).toFloat()
                    drawCircle(p.iconA.copy(alpha = m.alpha * k), m.size * d * (0.6f + 0.4f * k), Offset(m.x * w, m.sway * h * 0.55f))
                }
            }
        }
    }
}
