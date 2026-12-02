package hr.divanguz.burin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hr.divanguz.burin.data.Report
import hr.divanguz.burin.model.Kind
import hr.divanguz.burin.model.Words
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** Ten days as min–max bars on one scale, then the next 24 hours line by line. */
@Composable
fun ForecastPage(report: Report?) {
    val p = LocalPal.current
    if (report == null) { Empty("Učitavam prognozu…"); return }
    val f = report.forecast
    val lo = f.days.minOf { it.min }
    val hi = f.days.maxOf { it.max }
    val today = LocalDateTime.parse(f.current.time).toLocalDate()
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text("10 dana", style = Type.of(17.sp, FontWeight.SemiBold, p.ink), modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            Hairline(strong = true)
        }
        items(f.days, key = { it.date }) { d ->
            val date = LocalDate.parse(d.date)
            val name = when (date) {
                today -> "danas"
                today.plusDays(1) -> "sutra"
                else -> "${Words.DAYS_SHORT[date.dayOfWeek.value - 1]} ${date.dayOfMonth}."
            }
            val pop = d.pop ?: 0
            Column {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clearAndSetSemantics {
                        contentDescription = "$name: ${Words.sky(d.code)}, od ${Words.deg(d.min)} do ${Words.deg(d.max)}" +
                            if (pop >= 10) ", kiša $pop posto" else ""
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, style = Type.of(15.sp, if (date == today) FontWeight.SemiBold else FontWeight.Normal, p.ink), modifier = Modifier.width(62.dp))
                    MiniIcon(Kind.of(d.code), true)
                    Text(Words.deg(d.min), style = Type.of(14.sp, color = p.ink2), textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
                    Spacer(Modifier.width(8.dp))
                    RangeBar(d.min, d.max, lo, hi, Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(Words.deg(d.max), style = Type.of(14.sp, FontWeight.SemiBold, p.ink), modifier = Modifier.width(34.dp))
                    Text(
                        if (pop >= 10) "$pop%" else "",
                        style = Type.of(12.sp, color = if (pop >= 40) p.rain else p.ink2),
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(38.dp),
                    )
                }
                Hairline()
            }
        }
        item {
            Text("Po satima", style = Type.of(17.sp, FontWeight.SemiBold, p.ink), modifier = Modifier.padding(top = 22.dp, bottom = 6.dp))
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("sat", style = Type.of(12.sp, color = p.ink2), modifier = Modifier.width(48.dp))
                Spacer(Modifier.weight(1f))
                Text("kiša", style = Type.of(12.sp, color = p.ink2), textAlign = TextAlign.End, modifier = Modifier.width(64.dp))
                Text("vjetar", style = Type.of(12.sp, color = p.ink2), textAlign = TextAlign.End, modifier = Modifier.width(64.dp))
            }
            Hairline(strong = true)
        }
        items(f.hours.take(24), key = { it.time }) { h ->
            val t = LocalDateTime.parse(h.time)
            Column {
                Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("%02d h".format(t.hour), style = Type.of(14.sp, color = p.ink2), modifier = Modifier.width(48.dp))
                    MiniIcon(Kind.of(h.code), h.isDay, size = 24.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(Words.deg(h.temp), style = Type.of(16.sp, FontWeight.Medium, p.ink), modifier = Modifier.width(44.dp))
                    Text(Words.sky(h.code, h.isDay).lowercase(), style = Type.of(13.sp, color = p.ink2), maxLines = 1, modifier = Modifier.weight(1f))
                    Text(
                        if (h.precip >= 0.05) Words.mm(h.precip) + " mm" else (h.pop?.takeIf { it >= 10 }?.let { "$it%" } ?: "—"),
                        style = Type.of(13.sp, color = if (h.precip >= 0.05) p.rain else p.ink2),
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(64.dp),
                    )
                    Text(h.wind?.let { "${it.roundToInt()} km/h" } ?: "", style = Type.of(13.sp, color = p.ink2), textAlign = TextAlign.End, modifier = Modifier.width(64.dp))
                }
                Hairline()
            }
        }
        item {
            val d0 = f.days.firstOrNull()
            if (d0 != null && d0.sunrise.isNotEmpty()) {
                val rise = LocalDateTime.parse(d0.sunrise); val set = LocalDateTime.parse(d0.sunset)
                Text(
                    "Izlazak sunca %02d:%02d, zalazak %02d:%02d.".format(rise.hour, rise.minute, set.hour, set.minute),
                    style = Type.of(14.sp, color = p.ink2),
                    modifier = Modifier.padding(top = 14.dp, bottom = 16.dp),
                )
            }
        }
    }
}
