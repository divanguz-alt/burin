package hr.divanguz.burin.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hr.divanguz.burin.data.Report
import hr.divanguz.burin.model.Oklch
import hr.divanguz.burin.model.Words
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** Traffic-light levels: 0 fine, 1 take care, 2 bad. */
object Signal {
    // Mid-tone lamps, the same on every paper; each lamp also has an ink ring, so it reads on light and dark.
    val GREEN = Color(Oklch.argb(68.0, 0.17, 145.0))
    val AMBER = Color(Oklch.argb(80.0, 0.16, 80.0))
    val RED = Color(Oklch.argb(62.0, 0.20, 28.0))
    private val LAMPS = listOf(GREEN, AMBER, RED)

    fun color(level: Int): Color = LAMPS[level.coerceIn(0, 2)]

    fun aqi(us: Int): Int = when { us <= 50 -> 0; us <= 100 -> 1; else -> 2 }
    fun aqiEu(eu: Int): Int = when { eu <= 40 -> 0; eu <= 60 -> 1; else -> 2 }
    fun uv(v: Double): Int = when { v < 3 -> 0; v < 6 -> 1; else -> 2 }
    fun pollen(word: String): Int = when (word) { "nema", "niska" -> 0; "umjerena" -> 1; else -> 2 }

    /** The European index bands as the EEA colours them; the last block is everything over 100. */
    val EU_BANDS = listOf(
        20 to Color(Oklch.argb(87.0, 0.12, 190.0)),
        40 to Color(Oklch.argb(76.0, 0.12, 170.0)),
        60 to Color(Oklch.argb(90.0, 0.17, 105.0)),
        80 to Color(Oklch.argb(66.0, 0.20, 25.0)),
        100 to Color(Oklch.argb(40.0, 0.15, 10.0)),
        150 to Color(Oklch.argb(38.0, 0.15, 320.0)),
    )

    /** US AQI bands as the EPA colours them, for the scale on the Health page. */
    val US_BANDS = listOf(
        50 to Color(Oklch.argb(72.0, 0.17, 145.0)),
        100 to Color(Oklch.argb(86.0, 0.17, 100.0)),
        150 to Color(Oklch.argb(76.0, 0.16, 60.0)),
        200 to Color(Oklch.argb(62.0, 0.20, 28.0)),
        300 to Color(Oklch.argb(52.0, 0.17, 330.0)),
        500 to Color(Oklch.argb(40.0, 0.12, 15.0)),
    )
}

/** Three lamps stacked like a traffic light; the one for [level] is lit (red on top), none for -1. */
@Composable
fun TrafficLight(level: Int, modifier: Modifier = Modifier, lamp: androidx.compose.ui.unit.Dp = 10.dp) {
    val p = LocalPal.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(lamp / 3)) {
        for (l in 2 downTo 0) {
            val on = l == level
            Box(
                Modifier.size(lamp)
                    .background(if (on) Signal.color(l) else p.rule, CircleShape)
                    .border(1.dp, if (on) p.ink.copy(alpha = 0.55f) else Color.Transparent, CircleShape),
            )
        }
    }
}

/** One column of the Today page's health row: lamp, label, big value, word and a small note. */
@Composable
private fun SignalTile(label: String, value: String, word: String, note: String, level: Int, modifier: Modifier) {
    val p = LocalPal.current
    Row(modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Top) {
        TrafficLight(level, Modifier.padding(top = 4.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, style = Type.of(12.sp, color = p.ink2))
            Text(value, style = Type.of(28.sp, FontWeight.Light, p.ink, lineHeight = 32.sp), maxLines = 1)
            Text(word, style = Type.of(13.sp, FontWeight.Medium, p.ink, lineHeight = 17.sp), maxLines = 2)
            if (note.isNotEmpty()) Text(note, style = Type.of(12.sp, color = p.ink2, lineHeight = 16.sp), maxLines = 1)
        }
    }
}

/** Air, pollen and UV at a glance; tapping opens the Health page. */
@Composable
fun HealthSignals(report: Report, euFirst: Boolean, onHealth: () -> Unit) {
    val air = report.air
    Row(
        Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(top = 14.dp, bottom = 10.dp)
            .clickable(role = Role.Button, onClickLabel = "Zdravlje", onClick = onHealth),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val us = air?.usAqi
        val eu = air?.aqi
        if (eu != null && (euFirst || us == null)) {
            SignalTile("Zrak", "$eu", Words.aqi(eu), us?.let { "AQI $it" } ?: "EU indeks", Signal.aqiEu(eu), Modifier.weight(1.15f))
        } else if (us != null) {
            SignalTile("Zrak", "$us", Words.usAqi(us), eu?.let { "EU $it" }.orEmpty(), Signal.aqi(us), Modifier.weight(1.15f))
        } else SignalTile("Zrak", "—", "nema podataka", "", -1, Modifier.weight(1.15f))

        val pollen = air?.pollen.orEmpty()
        if (pollen.isNotEmpty()) {
            val worst = pollen.maxBy { it.now ?: it.days.firstOrNull() ?: 0.0 }
            val v = worst.now ?: worst.days.firstOrNull()
            val word = Words.pollen(worst.key, v)
            SignalTile("Pelud", word, if (word == "nema") "u zraku" else Words.pollenName(worst.key).lowercase(), if (word == "nema") "" else "${v?.roundToInt()} /m³", Signal.pollen(word), Modifier.weight(1f))
        } else SignalTile("Pelud", "—", "samo Europa", "", -1, Modifier.weight(1f))

        val uv = report.forecast.days.firstOrNull()?.uvMax ?: air?.uv
        if (uv != null) SignalTile("UV danas", "${uv.roundToInt()}", Words.uv(uv), "najviše", Signal.uv(uv), Modifier.weight(0.85f))
        else SignalTile("UV", "—", "", "", -1, Modifier.weight(0.85f))
    }
}

/** One AQI as shown: its number, word, lamp and scale. */
private class Index(val value: Int, val name: String, val word: String, val level: Int, val bands: List<Pair<Int, Color>>, val labels: List<String>)

private fun usIndex(v: Int) = Index(v, "američki AQI", Words.usAqi(v), Signal.aqi(v), Signal.US_BANDS, listOf("0", "50", "100", "150", "200", "300", "500"))
private fun euIndex(v: Int) = Index(v, "europski indeks", Words.aqi(v), Signal.aqiEu(v), Signal.EU_BANDS, listOf("0", "20", "40", "60", "80", "100", "100+"))

/**
 * The Health page's air block: the chosen index big, with its lamp and colour scale; the other one small
 * beside it. Tapping the small one makes it the big one ([onScale] with true for the European index).
 */
@Composable
fun AqiBlock(us: Int?, eu: Int?, peakUs: Int?, peakEu: Int?, peakTime: String?, euFirst: Boolean, onScale: (Boolean) -> Unit) {
    val p = LocalPal.current
    if (us == null && eu == null) return
    val showEu = (euFirst && eu != null) || us == null
    val main = if (showEu) euIndex(eu!!) else usIndex(us!!)
    val other = if (showEu) us?.let { usIndex(it) } else eu?.let { euIndex(it) }
    Column(Modifier.padding(top = 16.dp).animateContentSize()) {
        Hairline(strong = true, thickness = 2.dp)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TrafficLight(main.level, lamp = 16.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Kvaliteta zraka, " + main.name, style = Type.of(13.sp, color = p.ink2))
                Text("${main.value}", style = Type.of(64.sp, FontWeight.Light, p.ink, lineHeight = 66.sp))
                Text(main.word.replaceFirstChar { it.uppercase() }, style = Type.of(17.sp, FontWeight.SemiBold, p.ink))
            }
            if (other != null) {
                Column(
                    Modifier.heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClickLabel = "Prikaži " + other.name) { onScale(!showEu) }
                        .padding(start = 12.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(if (showEu) "američki" else "europski", style = Type.of(13.sp, color = p.ink2).copy(textDecoration = TextDecoration.Underline))
                    Text("${other.value}", style = Type.of(34.sp, FontWeight.Light, p.ink, lineHeight = 38.sp))
                    Text(other.word, style = Type.of(14.sp, color = p.ink2))
                }
            }
        }
        AqiScale(main, Modifier.padding(top = 14.dp))
        val at = peakTime?.let { runCatching { LocalDateTime.parse(it).hour }.getOrNull() }
        val peak = if (showEu) peakEu?.let { "EU $it" + (peakUs?.let { u -> " (AQI $u)" } ?: "") } else Words.aqiPair(peakUs, peakEu)
        Text(
            listOfNotNull(
                peak?.let { "Danas najviše $it${at?.let { h -> " oko $h h" }.orEmpty()}." },
                if (other != null) "Dodirni manji broj za drugu ljestvicu." else null,
                "AQI je američka ljestvica (0–500), EU europska (0–100+).",
            ).joinToString(" "),
            style = Type.of(13.sp, color = p.ink2, lineHeight = 18.sp),
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** An index's bands as equal blocks, with a marker over the value. */
@Composable
private fun AqiScale(index: Index, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val bands = index.bands
    var lower = 0
    var pos = 1f
    for ((i, b) in bands.withIndex()) {
        if (index.value <= b.first) { pos = (i + (index.value - lower).toFloat() / (b.first - lower)) / bands.size; break }
        lower = b.first
    }
    BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "${index.name} ${index.value} na ljestvici od 0 do ${index.labels.last()}" }) {
        val w = maxWidth
        Column {
            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                val x = size.width * pos.coerceIn(0f, 1f)
                drawPath(Path().apply { moveTo(x - 6.dp.toPx(), 0f); lineTo(x + 6.dp.toPx(), 0f); lineTo(x, size.height); close() }, p.ink)
            }
            Spacer(Modifier.height(3.dp))
            Row(Modifier.fillMaxWidth().height(10.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                bands.forEach { (_, c) -> Box(Modifier.weight(1f).height(10.dp).background(c)) }
            }
            Box(Modifier.fillMaxWidth().height(18.dp)) {
                index.labels.forEachIndexed { i, v ->
                    val x = w * (i.toFloat() / bands.size)
                    Text(
                        v, style = Type.of(11.sp, color = p.ink2),
                        textAlign = if (i == 0) TextAlign.Start else if (i == bands.size) TextAlign.End else TextAlign.Center,
                        modifier = Modifier.width(32.dp).offset(x = (x - if (i == 0) 0.dp else if (i == bands.size) 32.dp else 16.dp)).padding(top = 3.dp),
                    )
                }
            }
        }
    }
}
