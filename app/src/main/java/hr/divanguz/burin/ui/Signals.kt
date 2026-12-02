package hr.divanguz.burin.ui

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
fun HealthSignals(report: Report, onHealth: () -> Unit) {
    val air = report.air
    Row(
        Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(top = 14.dp, bottom = 10.dp)
            .clickable(role = Role.Button, onClickLabel = "Zdravlje", onClick = onHealth),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val us = air?.usAqi
        val eu = air?.aqi
        if (us != null || eu != null) {
            SignalTile(
                "Zrak", "${us ?: eu}",
                Words.aqiWord(us, eu).orEmpty(),
                if (us != null && eu != null) "EU $eu" else if (us == null) "EU indeks" else "",
                if (us != null) Signal.aqi(us) else Signal.aqiEu(eu!!),
                Modifier.weight(1.15f),
            )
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

/** The Health page's air block: a big US AQI with its lamp, the European index beside it, and the US scale. */
@Composable
fun AqiBlock(us: Int?, eu: Int?, peakUs: Int?, peakEu: Int?, peakTime: String?) {
    val p = LocalPal.current
    if (us == null && eu == null) return
    Column(Modifier.padding(top = 16.dp)) {
        Hairline(strong = true, thickness = 2.dp)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TrafficLight(if (us != null) Signal.aqi(us) else Signal.aqiEu(eu!!), lamp = 16.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Kvaliteta zraka, AQI", style = Type.of(13.sp, color = p.ink2))
                Text("${us ?: eu}", style = Type.of(64.sp, FontWeight.Light, p.ink, lineHeight = 66.sp))
                Text(Words.aqiWord(us, eu).orEmpty().replaceFirstChar { it.uppercase() }, style = Type.of(17.sp, FontWeight.SemiBold, p.ink))
            }
            if (us != null && eu != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text("europski", style = Type.of(13.sp, color = p.ink2))
                    Text("$eu", style = Type.of(34.sp, FontWeight.Light, p.ink, lineHeight = 38.sp))
                    Text(Words.aqi(eu), style = Type.of(14.sp, color = p.ink2))
                }
            }
        }
        if (us != null) AqiScale(us, Modifier.padding(top = 14.dp))
        val at = peakTime?.let { runCatching { LocalDateTime.parse(it).hour }.getOrNull() }
        Words.aqiPair(peakUs, peakEu)?.let { pk ->
            Text(
                "Danas najviše $pk${at?.let { " oko $it h" }.orEmpty()}. AQI je američka ljestvica (0–500), EU europska (0–100+).",
                style = Type.of(13.sp, color = p.ink2, lineHeight = 18.sp),
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

/** The US AQI bands as six equal blocks, with a marker over the value. */
@Composable
private fun AqiScale(us: Int, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val bands = Signal.US_BANDS
    // Where the value sits: equal width per band, linear inside it.
    var lower = 0
    var pos = 1f
    for ((i, b) in bands.withIndex()) {
        if (us <= b.first) { pos = (i + (us - lower).toFloat() / (b.first - lower)) / bands.size; break }
        lower = b.first
    }
    BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "AQI $us na ljestvici od 0 do 500" }) {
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
                listOf(0).plus(bands.map { it.first }).forEachIndexed { i, v ->
                    val x = w * (i.toFloat() / bands.size)
                    Text(
                        "$v", style = Type.of(11.sp, color = p.ink2),
                        textAlign = if (i == 0) TextAlign.Start else if (i == bands.size) TextAlign.End else TextAlign.Center,
                        modifier = Modifier.width(32.dp).offset(x = (x - if (i == 0) 0.dp else if (i == bands.size) 32.dp else 16.dp)).padding(top = 3.dp),
                    )
                }
            }
        }
    }
}
