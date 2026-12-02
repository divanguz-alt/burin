package hr.divanguz.burin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hr.divanguz.burin.data.Report
import hr.divanguz.burin.model.Words
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** Pollen, air and UV, as tables. */
@Composable
fun HealthPage(report: Report?) {
    val p = LocalPal.current
    if (report == null) { Empty("Učitavam…"); return }
    val air = report.air
    val f = report.forecast
    val now = LocalDateTime.parse(f.current.time)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val pollenWorst = air?.pollen?.maxByOrNull { it.now ?: it.days.firstOrNull() ?: 0.0 }
        val sentence = buildString {
            if (air == null) append("Podaci o zraku i peludi trenutačno nisu stigli. ")
            else {
                if (air.pollen.isEmpty()) append("Peludna prognoza postoji samo za Europu. ")
                else {
                    val level = Words.pollen(pollenWorst!!.key, pollenWorst.now ?: pollenWorst.days.firstOrNull())
                    if (level == "nema") append("Peludi u zraku nema. ")
                    else append("Pelud je ").append(level).append(", najviše ").append(Words.pollenName(pollenWorst.key).lowercase()).append(". ")
                }
                Words.aqiWord(air.usAqi, air.aqi)?.let { append("Zrak je ").append(it).append(": ").append(Words.aqiPair(air.usAqi, air.aqi)).append('.') }
            }
        }
        Text(sentence.trim(), style = Type.of(18.sp, color = p.ink, lineHeight = 25.sp), modifier = Modifier.padding(top = 14.dp))

        if (air != null && air.pollen.isNotEmpty()) {
            val days = listOf("danas") + (1..3).map { Words.DAYS_SHORT[now.toLocalDate().plusDays(it.toLong()).dayOfWeek.value - 1] }
            TableHead("pelud, zrnca/m³", days)
            air.pollen.forEach { pol ->
                val active = (pol.days.firstOrNull() ?: 0.0) >= 1
                Column {
                    Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(Words.pollenName(pol.key), style = Type.of(14.sp, if (active) FontWeight.SemiBold else FontWeight.Normal, if (active) p.ink else p.ink2), modifier = Modifier.weight(1f))
                        pol.days.forEachIndexed { i, v ->
                            Text(v?.roundToInt()?.toString() ?: "—", style = Type.of(14.sp, color = if (i == 0) p.ink else p.ink2), textAlign = TextAlign.End, modifier = Modifier.width(48.dp))
                        }
                    }
                    Hairline()
                }
            }
        }

        Text("Sezona", style = Type.of(17.sp, FontWeight.SemiBold, p.ink), modifier = Modifier.padding(top = 18.dp))
        SeasonChart(now.monthValue - 1)

        if (air != null) {
            TableHead("zrak, µg/m³", listOf("sada", "vrh danas"), wide = true)
            listOf(
                Triple("PM2.5", air.pm25, air.pm25Peak),
                Triple("PM10", air.pm10, air.pm10Peak),
                Triple("NO₂", air.no2, air.no2Peak),
                Triple("O₃", air.o3, null),
            ).forEach { (name, v, peak) ->
                Column {
                    Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, style = Type.of(14.sp, FontWeight.Medium, p.ink), modifier = Modifier.weight(1f))
                        Text(v?.roundToInt()?.toString() ?: "—", style = Type.of(14.sp, color = p.ink), textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
                        Text(peak?.roundToInt()?.toString() ?: "", style = Type.of(14.sp, color = p.ink2), textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
                    }
                    Hairline()
                }
            }
            Words.aqiPair(air.usAqiPeak, air.aqiPeak)?.let { pk ->
                val at = air.aqiPeakTime?.let { runCatching { LocalDateTime.parse(it).hour }.getOrNull() }
                Text(
                    "Indeks kvalitete zraka: sada ${Words.aqiPair(air.usAqi, air.aqi) ?: "—"}, danas najviše $pk${at?.let { " oko $it h" }.orEmpty()} (${Words.aqiWord(air.usAqiPeak, air.aqiPeak)}). AQI je američka ljestvica (0–500), EU europska (0–100+).",
                    style = Type.of(13.sp, color = p.ink2, lineHeight = 18.sp),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        val uvHour = f.hours.take(24).filter { LocalDateTime.parse(it.time).toLocalDate() == now.toLocalDate() }.maxByOrNull { it.uv ?: 0.0 }
        val uvMax = f.days.firstOrNull()?.uvMax ?: uvHour?.uv
        Box(Modifier.padding(top = 18.dp)) { Hairline(strong = true, thickness = 2.dp) }
        Text(
            if (uvMax == null) "UV indeks nije dostupan."
            else "UV danas najviše ${uvMax.roundToInt()} (${Words.uv(uvMax)})" +
                (uvHour?.takeIf { (it.uv ?: 0.0) > 0 }?.let { " oko ${LocalDateTime.parse(it.time).hour} h" } ?: "") +
                if (uvMax >= 3) ". Krema i šešir oko podneva." else ". Krema nije potrebna.",
            style = Type.of(14.sp, color = p.ink2, lineHeight = 20.sp),
            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
        )
        Text("Izvori: Open-Meteo, Copernicus CAMS.", style = Type.of(12.sp, color = p.ink2), modifier = Modifier.padding(bottom = 16.dp))
    }
}

@Composable
private fun TableHead(first: String, cols: List<String>, wide: Boolean = false) {
    val p = LocalPal.current
    Column(Modifier.padding(top = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(first, style = Type.of(12.sp, color = p.ink2), modifier = Modifier.weight(1f))
            cols.forEachIndexed { i, c ->
                Text(c, style = Type.of(12.sp, color = p.ink2), textAlign = TextAlign.End, modifier = Modifier.width(if (wide) (if (i == 0) 72.dp else 96.dp) else 48.dp))
            }
        }
        Hairline(strong = true)
    }
}

/** When each main allergen flies in a typical Central European year: darker is stronger, the outlined column is now. */
@Composable
private fun SeasonChart(month: Int) {
    val p = LocalPal.current
    val season = listOf(
        "Joha" to listOf(2, 3, 2, 0, 0, 0, 0, 0, 0, 0, 0, 1),
        "Breza" to listOf(0, 0, 2, 4, 2, 0, 0, 0, 0, 0, 0, 0),
        "Trave" to listOf(0, 0, 0, 1, 3, 4, 2, 1, 0, 0, 0, 0),
        "Ambrozija" to listOf(0, 0, 0, 0, 0, 0, 1, 4, 4, 1, 0, 0),
    )
    val shade = listOf(0f, 0.18f, 0.38f, 0.62f, 0.9f)
    Column(Modifier.padding(top = 8.dp).semantics { contentDescription = "Sezona peludi po mjesecima za johu, brezu, trave i ambroziju" }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.width(76.dp))
            Words.MONTHS_SHORT.forEachIndexed { i, m ->
                Text(m, style = Type.of(11.sp, if (i == month) FontWeight.SemiBold else FontWeight.Normal, if (i == month) p.accent else p.ink2), textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        season.forEach { (name, ms) ->
            Row(Modifier.fillMaxWidth().height(22.dp).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = Type.of(13.sp, color = p.ink), modifier = Modifier.width(76.dp))
                ms.forEachIndexed { i, v ->
                    val c: Color = if (v == 0) p.rule else p.ink.copy(alpha = shade[v])
                    Box(
                        Modifier.weight(1f).height(if (v == 0) 1.dp else 14.dp).background(c)
                            .then(if (i == month) Modifier.background(Color.Transparent) else Modifier),
                    )
                }
            }
        }
        Text("Puniji kvadrat je jača sezona. Ovaj mjesec je istaknut.", style = Type.of(12.sp, color = p.ink2), modifier = Modifier.padding(top = 6.dp))
    }
}
