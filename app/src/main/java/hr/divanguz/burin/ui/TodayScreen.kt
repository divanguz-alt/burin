package hr.divanguz.burin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hr.divanguz.burin.data.Report
import hr.divanguz.burin.data.Warning
import hr.divanguz.burin.model.Kind
import hr.divanguz.burin.model.Story
import hr.divanguz.burin.model.Words
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayPage(report: Report?, loading: Boolean, error: String?, onRefresh: () -> Unit, onForecast: () -> Unit, onHealth: () -> Unit) {
    val p = LocalPal.current
    PullToRefreshBox(isRefreshing = loading && report != null, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        if (report == null) {
            Empty(if (error != null && !loading) "$error. Povuci prema dolje za novi pokušaj." else "Učitavam prognozu…")
            return@PullToRefreshBox
        }
        val f = report.forecast
        val c = f.current
        val kind = Kind.of(c.code)
        val today = f.days.firstOrNull()
        val prose = remember(f) { Story.today(f) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
        val minH = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().heightIn(min = minH), verticalArrangement = Arrangement.SpaceBetween) {
        Column {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Words.deg(c.temp), style = Type.of(84.sp, FontWeight.Light, p.ink, lineHeight = 84.sp))
                Spacer(Modifier.width(14.dp))
                val stats = buildString {
                    append("osjećaj ").append(Words.deg(c.feels)).append('\n')
                    if (today != null) {
                        if (c.isDay) append("max ").append(Words.deg(today.max)).append(" · min ").append(Words.deg(today.min))
                        else append("noćas ").append(Words.deg(f.hours.take(12).minOf { it.temp }))
                        append('\n')
                    }
                    append("vjetar ").append(c.wind.roundToInt()).append(" km/h ").append(Words.windFrom(c.windDir)).append('\n')
                    append("izvor ").append(report.source)
                }
                Text(stats, style = Type.of(13.sp, color = p.ink2, lineHeight = 21.sp), modifier = Modifier.weight(1f))
                BigIcon(kind, c.isDay, Words.sky(c.code, c.isDay))
            }

            Text(
                buildAnnotatedString {
                    append(prose.lead)
                    withStyle(SpanStyle(color = p.rain, fontWeight = FontWeight.SemiBold)) { append(prose.highlight) }
                    append(prose.tail)
                },
                style = Type.of(18.sp, color = p.ink, lineHeight = 25.sp),
                modifier = Modifier.padding(top = 14.dp),
            )

            WarningLines(report)

            Hairline()
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Text("Idućih 12 sati", style = Type.of(17.sp, FontWeight.SemiBold, p.ink))
                Text("°C gore · kiša mm dolje", style = Type.of(12.sp, color = p.ink2))
            }
            val temps = listOf(c.temp) + f.hours.drop(1).take(12).map { it.temp }
            val rain = f.hours.take(12).map { it.precip }
            val startHour = LocalDateTime.parse(f.hours.first().time).hour
            val peak = rain.indices.maxByOrNull { rain[it] } ?: 0
            DayChart(
                temps, rain, startHour,
                "Temperatura od ${Words.deg(temps.first())} do ${Words.deg(temps.last())} u idućih 12 sati. " +
                    if (rain.max() < 0.05) "Bez kiše." else "Kiša najjače ${Words.mm(rain[peak])} mm oko ${(startHour + peak) % 24} h.",
                Modifier.padding(top = 6.dp),
            )

            Hairline(strong = true, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                f.days.drop(1).take(5).forEach { d ->
                    val date = LocalDate.parse(d.date)
                    Column(
                        Modifier.weight(1f).heightIn(min = 44.dp).clickable(role = Role.Button, onClickLabel = "Prognoza", onClick = onForecast),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(Words.DAYS_SHORT[date.dayOfWeek.value - 1], style = Type.of(13.sp, color = p.ink2))
                        MiniIcon(Kind.of(d.code), true)
                        Text(
                            buildAnnotatedString {
                                append(Words.deg(d.max))
                                withStyle(SpanStyle(color = p.ink2)) { append(" " + Words.deg(d.min)) }
                            },
                            style = Type.of(14.sp, color = p.ink),
                        )
                        val pop = d.pop ?: 0
                        Text(if (pop >= 10) "$pop%" else "—", style = Type.of(12.sp, color = if (pop >= 40) p.rain else p.ink2))
                    }
                }
            }

        }
        Column(Modifier.padding(top = 12.dp)) {
            Hairline(strong = true, thickness = 2.dp)
            FooterLine(report, onHealth)
        }
        }
        }
        }
    }
}

@Composable
private fun WarningLines(report: Report) {
    val p = LocalPal.current
    if (report.place.countryCode != "HR") { Spacer(Modifier.height(12.dp)); return }
    if (report.warnings.isEmpty()) {
        Box(Modifier.heightIn(min = 44.dp).padding(top = 8.dp), contentAlignment = Alignment.CenterStart) {
            Text("Bez upozorenja DHMZ-a", style = Type.of(14.sp, color = p.ink2))
        }
        return
    }
    Column(Modifier.padding(top = 8.dp)) { report.warnings.take(3).forEach { w -> WarningLine(w) } }
}

@Composable
private fun WarningLine(w: Warning) {
    val p = LocalPal.current
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (open) "Sakrij opis" else "Prikaži opis") { open = !open }) {
        Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(p.accent))
            Spacer(Modifier.width(8.dp))
            Text("DHMZ: ${w.typeName}${whenText(w)}, ${w.color} upozorenje", style = Type.of(14.sp, FontWeight.SemiBold, p.accent))
        }
        if (open && w.description.isNotBlank()) {
            Text(w.description, style = Type.of(14.sp, color = p.ink, lineHeight = 20.sp), modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
        }
    }
}

private fun whenText(w: Warning): String = runCatching {
    val on = OffsetDateTime.parse(w.onset ?: return "").atZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime()
    val now = LocalDateTime.now()
    when {
        !on.isAfter(now) -> w.expires?.let { e -> " do " + OffsetDateTime.parse(e).atZoneSameInstant(java.time.ZoneId.systemDefault()).hour + " h" }.orEmpty()
        on.toLocalDate() == now.toLocalDate() -> " od ${on.hour} h"
        on.toLocalDate() == now.toLocalDate().plusDays(1) -> " sutra od ${on.hour} h"
        else -> " od ${Words.DAYS_SHORT[on.dayOfWeek.value - 1]} ${on.hour} h"
    }
}.getOrDefault("")

@Composable
private fun FooterLine(report: Report, onHealth: () -> Unit) {
    val p = LocalPal.current
    val air = report.air
    val parts = buildList {
        air?.pollen?.takeIf { it.isNotEmpty() }?.let { list ->
            val worst = list.maxByOrNull { it.now ?: it.days.firstOrNull() ?: 0.0 }
            add("Pelud " + Words.pollen(worst?.key.orEmpty(), worst?.now ?: worst?.days?.firstOrNull()))
        }
        air?.let { a -> Words.aqiPair(a.usAqi, a.aqi)?.let { add("$it, ${Words.aqiWord(a.usAqi, a.aqi)}") } }
        val uv = report.forecast.days.firstOrNull()?.uvMax ?: air?.uv
        uv?.let { add("UV ${it.roundToInt()}") }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(bottom = 4.dp).clickable(role = Role.Button, onClickLabel = "Zdravlje", onClick = onHealth),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(parts.joinToString(" · ").ifEmpty { "Pelud i zrak" }, style = Type.of(14.sp, color = p.ink2).copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline))
    }
}

@Composable
fun Empty(text: String) {
    val p = LocalPal.current
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 48.dp)) {
        Text(text, style = Type.of(17.sp, color = p.ink2, lineHeight = 24.sp))
    }
}
