package hr.divanguz.burin.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hr.divanguz.burin.model.Words
import java.time.LocalDateTime

/** How old the data on screen is: fine, over an hour ("staro"), or over two hours / not refreshed (red). */
enum class Stale { NO, OLD, RED }

/** Place name (a button that opens the place list) on the left, data time on the right. */
@Composable
fun Header(
    name: String, isHere: Boolean, open: Boolean, stamp: String, stale: Stale, onToggle: () -> Unit,
    settingsOpen: Boolean, updateAvailable: Boolean, onSettings: () -> Unit,
) {
    val p = LocalPal.current
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f, fill = false)
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = if (open) "Zatvori popis mjesta" else "Promijeni mjesto", onClick = onToggle)
                .semantics { stateDescription = if (open) "otvoreno" else "zatvoreno" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isHere) {
                LocationArrow(p.ink, Modifier.size(14.dp).semantics { contentDescription = "Trenutna lokacija" })
                Spacer(Modifier.width(8.dp))
            }
            Crossfade(name, Modifier.weight(1f, fill = false), animationSpec = tween(260), label = "name") { n ->
                Text(n, style = Type.of(26.sp, FontWeight.Bold, p.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Canvas(Modifier.size(16.dp).rotate(turn)) {
                val s = size.width / 16f
                val path = Path().apply { moveTo(3 * s, 6 * s); lineTo(8 * s, 11 * s); lineTo(13 * s, 6 * s) }
                drawPath(path, p.ink, style = Stroke(2 * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Crossfade(stamp, Modifier.padding(start = 12.dp), animationSpec = tween(400), label = "stamp") { st ->
                val c = when (stale) { Stale.RED -> Signal.RED; Stale.OLD -> p.accent; Stale.NO -> p.ink2 }
                Text(st, style = Type.of(13.sp, if (stale == Stale.RED) FontWeight.SemiBold else FontWeight.Normal, c), maxLines = 1)
            }
            Box(
                Modifier
                    .size(48.dp)
                    .clickable(role = Role.Button, onClickLabel = if (settingsOpen) "Zatvori postavke" else "Otvori postavke", onClick = onSettings)
                    .semantics { contentDescription = if (updateAvailable) "Postavke, ima nova verzija" else "Postavke" },
                contentAlignment = Alignment.CenterEnd,
            ) {
                SlidersIcon(if (settingsOpen) p.ink else p.ink2, if (updateAvailable) p.accent else null, Modifier.size(20.dp))
            }
        }
    }
}

/** Three sliders: the settings mark. [dot] marks a waiting update. */
@Composable
private fun SlidersIcon(color: androidx.compose.ui.graphics.Color, dot: androidx.compose.ui.graphics.Color?, modifier: Modifier) {
    Canvas(modifier) {
        val s = size.width / 20f
        listOf(4f to 13f, 10f to 6f, 16f to 11f).forEach { (y, knob) ->
            drawLine(color, Offset(2 * s, y * s), Offset(18 * s, y * s), strokeWidth = 1.6f * s, cap = StrokeCap.Round)
            drawCircle(color, 2.4f * s, Offset(knob * s, y * s))
        }
        if (dot != null) drawCircle(dot, 3.2f * s, Offset(18 * s, 2.5f * s))
    }
}

@Composable
fun LocationArrow(color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.width / 14f
        drawPath(Path().apply { moveTo(13 * s, 1 * s); lineTo(1 * s, 6.2f * s); lineTo(6.4f * s, 7.6f * s); lineTo(7.8f * s, 13 * s); close() }, color)
    }
}

/** The masthead's double rule: 2 dp over 1 dp. */
@Composable
fun DoubleRule(modifier: Modifier = Modifier) {
    val p = LocalPal.current
    Column(modifier.fillMaxWidth().padding(top = 4.dp)) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(p.ink))
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.ink))
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier, strong: Boolean = false, thickness: Dp = 1.dp) {
    val p = LocalPal.current
    Box(modifier.fillMaxWidth().height(thickness).background(if (strong) p.ink else p.rule))
}

/** Four quiet words at the bottom, the current one underlined. */
@Composable
fun BottomNav(tab: Tab, onTab: (Tab) -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth()) {
        Hairline()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Tab.entries.forEach { t ->
                val on = t == tab
                Box(
                    Modifier
                        .heightIn(min = 52.dp)
                        .clickable(role = Role.Tab) { onTab(t) }
                        .semantics { selected = on }
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        t.title,
                        style = Type.of(15.sp, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) p.ink else p.ink2)
                            .copy(textDecoration = if (on) TextDecoration.Underline else null),
                    )
                }
            }
        }
    }
}

/** Small square page marks for the places one can swipe through. */
@Composable
fun PageMarks(count: Int, current: Int, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    if (count < 2) return
    Row(modifier.semantics { contentDescription = "Mjesto ${current + 1} od $count" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            val on = i == current
            val sz by animateDpAsState(if (on) 7.dp else 5.dp, tween(260), label = "mark")
            Box(Modifier.size(sz).background(animateColorAsState(if (on) p.ink else p.rule, tween(260), label = "markc").value).align(Alignment.CenterVertically))
        }
    }
}

/** "ned 29. 11. · 13:15" from the forecast's local time. */
fun stamp(time: String): String = runCatching {
    val t = LocalDateTime.parse(time)
    "${Words.DAYS_SHORT[t.dayOfWeek.value - 1]} ${t.dayOfMonth}. ${t.monthValue}. · %02d:%02d".format(t.hour, t.minute)
}.getOrDefault("")

/** A text link styled like the almanac: underlined ink, 44 dp tall. */
@Composable
fun Link(text: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color? = null, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.CenterStart) {
        Text(text, style = Type.of(14.sp, color = color ?: p.ink).copy(textDecoration = TextDecoration.Underline))
    }
}
