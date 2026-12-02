package hr.divanguz.burin.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import hr.divanguz.burin.model.Kind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Weather icons drawn like small illustrations in a printed almanac: soft fills from the palette with
 * a thin ink outline (each shape is stroked in ink first, then filled on top). Big icons use a 96-unit
 * grid, small ones a 24-unit grid.
 */
@Composable
fun BigIcon(kind: Kind, isDay: Boolean, label: String, modifier: Modifier = Modifier, size: Dp = 96.dp) {
    val p = LocalPal.current
    Canvas(modifier.size(size).semantics { contentDescription = label }) {
        scale(this.size.width / 96f, pivot = Offset.Zero) { drawBig(kind, isDay, p) }
    }
}

@Composable
fun MiniIcon(kind: Kind, isDay: Boolean, modifier: Modifier = Modifier, size: Dp = 26.dp) {
    val p = LocalPal.current
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) { drawMini(kind, isDay, p) }
    }
}

// ---- big (96) ----

private data class Cloud(val circles: List<Triple<Float, Float, Float>>, val rect: RoundRect)

private val BACK = Cloud(
    listOf(Triple(58f, 30f, 12f), Triple(73f, 35f, 10f)),
    RoundRect(Rect(50f, 32f, 83f, 45f), CornerRadius(6.5f)),
)
private val FRONT = Cloud(
    listOf(Triple(29f, 54f, 13f), Triple(46f, 44f, 17f), Triple(63f, 53f, 12f)),
    RoundRect(Rect(16f, 54f, 75f, 67f), CornerRadius(6.5f)),
)

private fun Cloud.path(dx: Float = 0f, dy: Float = 0f): Path {
    var acc = Path().apply { addRoundRect(rect.translate(Offset(dx, dy))) }
    circles.forEach { (x, y, r) ->
        val c = Path().apply { addOval(Rect(Offset(x + dx, y + dy), r)) }
        acc = Path.combine(PathOperation.Union, acc, c)
    }
    return acc
}

private fun RoundRect.translate(o: Offset) = RoundRect(left + o.x, top + o.y, right + o.x, bottom + o.y, topLeftCornerRadius)

private fun DrawScope.outlined(path: Path, fill: Color, ink: Color, width: Float) {
    drawPath(path, ink, style = Stroke(width, join = StrokeJoin.Round))
    drawPath(path, fill)
}

private fun DrawScope.sun(cx: Float, cy: Float, r: Float, p: Pal, rays: Boolean = true) {
    if (rays) for (k in 0 until 12) {
        val a = k * PI / 6
        val r1 = r + 6f
        val r2 = if (k % 2 == 1) r + 14f else r + 19f
        drawLine(p.ink, Offset(cx + cos(a).toFloat() * r1, cy + sin(a).toFloat() * r1), Offset(cx + cos(a).toFloat() * r2, cy + sin(a).toFloat() * r2), 3f, StrokeCap.Round)
    }
    drawCircle(p.iconSun, r, Offset(cx, cy))
    drawCircle(p.ink, r, Offset(cx, cy), style = Stroke(1.8f))
    // A small highlight, as if the disc were printed with a lighter ink on top.
    drawArc(p.iconA, 200f, 60f, false, Offset(cx - r * 0.62f, cy - r * 0.62f), Size(r * 1.24f, r * 1.24f), style = Stroke(3f, cap = StrokeCap.Round))
}

private fun moonPath(cx: Float, cy: Float, r: Float): Path {
    val disc = Path().apply { addOval(Rect(Offset(cx, cy), r)) }
    val bite = Path().apply { addOval(Rect(Offset(cx + r * 0.48f, cy - r * 0.33f), r * 0.85f)) }
    return Path.combine(PathOperation.Difference, disc, bite)
}

private fun star(cx: Float, cy: Float, r: Float) = Path().apply {
    moveTo(cx, cy - r)
    quadraticTo(cx, cy, cx + r, cy)
    quadraticTo(cx, cy, cx, cy + r)
    quadraticTo(cx, cy, cx - r, cy)
    quadraticTo(cx, cy, cx, cy - r)
    close()
}

private fun DrawScope.drawBig(kind: Kind, isDay: Boolean, p: Pal) {
    fun clouds(back: Boolean = true, dy: Float = 0f) {
        if (back) outlined(BACK.path(dy = dy), p.iconB, p.ink, 3.2f)
        outlined(FRONT.path(dy = dy), p.iconA, p.ink, 3.2f)
    }
    fun drops(width: Float = 3.4f, short: Boolean = false) {
        val l = if (short) 0.45f else 1f
        listOf(Triple(30f, 75f, 12f), Triple(45f, 75f, 17f), Triple(60f, 75f, 11f)).forEach { (x, y, len) ->
            drawLine(p.rain, Offset(x, y), Offset(x - len * l / 3f, y + len * l), width, StrokeCap.Round)
        }
    }
    fun flake(x: Float, y: Float, r: Float) {
        for (k in 0 until 3) {
            val a = k * PI / 3
            drawLine(p.ink, Offset(x - cos(a).toFloat() * r, y - sin(a).toFloat() * r), Offset(x + cos(a).toFloat() * r, y + sin(a).toFloat() * r), 2.4f, StrokeCap.Round)
        }
    }
    when (kind) {
        Kind.CLEAR -> if (isDay) sun(48f, 48f, 20f, p) else {
            drawPath(moonPath(44f, 50f, 27f), p.iconA)
            listOf(Triple(78f, 20f, 6f), Triple(84f, 46f, 3.5f), Triple(70f, 74f, 4f)).forEach { (x, y, r) -> drawPath(star(x, y, r), p.iconA) }
        }
        Kind.PARTLY -> {
            if (isDay) sun(62f, 30f, 14f, p) else {
                drawPath(moonPath(60f, 28f, 17f), p.iconA)
                drawPath(star(84f, 14f, 4f), p.iconA)
            }
            clouds(back = false, dy = 6f)
        }
        Kind.CLOUDY -> clouds()
        Kind.FOG -> {
            clouds(back = false, dy = -6f)
            listOf(Triple(14f, 78f, 82f), Triple(22f, 86f, 74f), Triple(14f, 94f, 82f)).forEach { (x1, y, x2) ->
                drawLine(p.ink, Offset(x1, y - 4f), Offset(x2, y - 4f), 3f, StrokeCap.Round)
            }
        }
        Kind.DRIZZLE -> { clouds(); drops(2.8f, short = true) }
        Kind.RAIN -> { clouds(); drops() }
        Kind.SLEET -> {
            clouds()
            drawLine(p.rain, Offset(30f, 75f), Offset(26f, 87f), 3.4f, StrokeCap.Round)
            flake(45f, 84f, 5.5f)
            drawLine(p.rain, Offset(60f, 75f), Offset(56f, 86f), 3.4f, StrokeCap.Round)
        }
        Kind.SNOW -> { clouds(); flake(28f, 80f, 5.5f); flake(46f, 88f, 5.5f); flake(64f, 80f, 5.5f) }
        Kind.THUNDER -> {
            clouds()
            val bolt = Path().apply {
                moveTo(47f, 64f); lineTo(36f, 82f); lineTo(45f, 82f); lineTo(40f, 95f); lineTo(58f, 74f); lineTo(48f, 74f); lineTo(54f, 64f); close()
            }
            outlined(bolt, p.iconSun, p.ink, 2.4f)
            drawLine(p.rain, Offset(26f, 75f), Offset(22f, 86f), 3.4f, StrokeCap.Round)
            drawLine(p.rain, Offset(66f, 75f), Offset(62f, 86f), 3.4f, StrokeCap.Round)
        }
    }
}

// ---- mini (24) ----

private val MINI_CLOUD = PathParser().parsePathString("M7 17h10a3.5 3.5 0 0 0 .4-6.98A5 5 0 0 0 7.6 10.4 3.3 3.3 0 0 0 7 17z").toPath()
private val MINI_CLOUD_HIGH = PathParser().parsePathString("M7 15h10a3.5 3.5 0 0 0 .4-6.98A5 5 0 0 0 7.6 8.4 3.3 3.3 0 0 0 7 15z").toPath()
private val MINI_PART = PathParser().parsePathString("M9 19h9a3 3 0 0 0 .3-6A4.5 4.5 0 0 0 9.6 12.6 3.2 3.2 0 0 0 9 19z").toPath()

private fun DrawScope.drawMini(kind: Kind, isDay: Boolean, p: Pal) {
    fun cloud(path: Path) { drawPath(path, p.iconA); drawPath(path, p.ink, style = Stroke(1.2f, join = StrokeJoin.Round)) }
    fun miniSun(cx: Float, cy: Float, r: Float, rays: Boolean) {
        if (rays) for (k in 0 until 8) {
            val a = k * PI / 4
            drawLine(p.ink, Offset(cx + cos(a).toFloat() * (r + 2f), cy + sin(a).toFloat() * (r + 2f)), Offset(cx + cos(a).toFloat() * (r + 4.5f), cy + sin(a).toFloat() * (r + 4.5f)), 1.4f, StrokeCap.Round)
        }
        drawCircle(p.iconSun, r, Offset(cx, cy)); drawCircle(p.ink, r, Offset(cx, cy), style = Stroke(1f))
    }
    fun drops(y: Float) = listOf(9f, 13f, 17f).forEach { x -> drawLine(p.rain, Offset(x, y), Offset(x - 1f, y + 3f), 1.8f, StrokeCap.Round) }
    fun dots(y: Float) = listOf(9f to y, 13f to y + 1.5f, 17f to y).forEach { (x, yy) -> drawCircle(p.ink, 1.2f, Offset(x, yy)) }
    when (kind) {
        Kind.CLEAR -> if (isDay) miniSun(12f, 12f, 5f, true) else drawPath(moonPath(11f, 12.5f, 7f), p.iconA.takeIf { p.dark } ?: p.ink)
        Kind.PARTLY -> {
            if (isDay) miniSun(9f, 8f, 4f, false) else drawPath(moonPath(9f, 8.5f, 4.6f), p.iconA.takeIf { p.dark } ?: p.ink)
            cloud(MINI_PART)
        }
        Kind.CLOUDY -> cloud(MINI_CLOUD)
        Kind.FOG -> listOf(Triple(4f, 9f, 20f), Triple(6f, 13f, 18f), Triple(4f, 17f, 20f)).forEach { (x1, y, x2) ->
            drawLine(p.ink, Offset(x1, y), Offset(x2, y), 1.6f, StrokeCap.Round)
        }
        Kind.DRIZZLE, Kind.RAIN -> { cloud(MINI_CLOUD_HIGH); drops(17.5f) }
        Kind.THUNDER -> {
            cloud(MINI_CLOUD_HIGH)
            val bolt = Path().apply { moveTo(12.5f, 15f); lineTo(10f, 19f); lineTo(12.5f, 19f); lineTo(11f, 23f); lineTo(15.5f, 18f); lineTo(13f, 18f); lineTo(14.5f, 15f); close() }
            drawPath(bolt, p.iconSun); drawPath(bolt, p.ink, style = Stroke(0.8f, join = StrokeJoin.Round))
        }
        Kind.SNOW -> { cloud(MINI_CLOUD_HIGH); dots(19f) }
        Kind.SLEET -> { cloud(MINI_CLOUD_HIGH); drawLine(p.rain, Offset(9f, 17.5f), Offset(8f, 20.5f), 1.8f, StrokeCap.Round); drawCircle(p.ink, 1.2f, Offset(13f, 20f)); drawLine(p.rain, Offset(17f, 17.5f), Offset(16f, 20.5f), 1.8f, StrokeCap.Round) }
    }
}
