package hr.divanguz.burin.model

import hr.divanguz.burin.data.Forecast
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** The day told in one or two sentences; [highlight] is set in the rain colour. */
data class Prose(val lead: String, val highlight: String, val tail: String) {
    val text: String get() = lead + highlight + tail
}

object Story {
    private data class Slot(val time: LocalDateTime, val mmPerHour: Double, val code: Int) {
        val wet: Boolean get() = mmPerHour >= 0.2
    }

    private fun hhmm(t: LocalDateTime) = String.format(java.util.Locale.ROOT, "%02d:%02d", t.hour, t.minute)

    /** What falls, as the subject of a sentence. */
    private fun what(code: Int): String = when (code) {
        56, 57 -> "Ledena rosulja"
        66, 67 -> "Ledena kiša"
        else -> when (Kind.of(code)) {
        Kind.SNOW -> "Snijeg"
        Kind.SLEET -> "Susnježica"
        Kind.THUNDER -> "Pljusak s grmljavinom"
        Kind.DRIZZLE -> "Rosulja"
        else -> "Kiša"
        }
    }

    /** The next 12 hours in 15-minute steps where Open-Meteo has them, else hourly. */
    private fun slots(f: Forecast): List<Slot> {
        val codeAt = { t: LocalDateTime ->
            f.hours.firstOrNull { LocalDateTime.parse(it.time).let { h -> !h.isAfter(t) && h.plusHours(1).isAfter(t) } }?.code ?: f.current.code
        }
        return if (f.quarters.size >= 8) {
            f.quarters.take(48).map { q -> LocalDateTime.parse(q.time).let { Slot(it, q.precip * 4, codeAt(it)) } }
        } else {
            f.hours.take(12).map { h -> Slot(LocalDateTime.parse(h.time), h.precip, h.code) }
        }
    }

    fun today(f: Forecast): Prose = tell(f).let { p -> Prose(p.lead.nb(), p.highlight.nb(), p.tail.nb()) }

    /** Keeps "8 h", "−6°" and "64 km/h" on one line. */
    private fun String.nb() = replace(Regex("(\\d) (h|km/h)\\b"), "$1\u00A0$2")

    private fun tell(f: Forecast): Prose {
        val now = LocalDateTime.parse(f.current.time)
        val s = slots(f)
        val run = if (f.quarters.size >= 8) 2 else 1 // dry steps in a row that end a shower
        fun dryFrom(i: Int) = (i until (i + run).coerceAtMost(s.size)).all { !s[it].wet } && i < s.size
        fun gusts() = if (f.current.gusts >= 50) " Udari vjetra do ${f.current.gusts.roundToInt()} km/h." else ""

        val wetNow = s.firstOrNull()?.wet == true || f.current.precip >= 0.1
        if (wetNow) {
            val word = what(s.firstOrNull { it.wet }?.code ?: f.current.code)
            val end = (1 until s.size).firstOrNull { dryFrom(it) }
            val again = end?.let { e -> (e until s.size).firstOrNull { s[it].wet } }
            val tail = when {
                end == null -> ", i dalje idućih 12 sati."
                again != null -> ", prestaje oko ${hhmm(s[end].time)}, ponovno oko ${s[again].time.hour} h."
                else -> ", prestaje oko ${hhmm(s[end].time)}."
            }
            return Prose("", "$word pada", tail + gusts())
        }

        val start = s.indexOfFirst { it.wet }
        if (start >= 0) {
            val end = (start + 1 until s.size).firstOrNull { dryFrom(it) }
            val peak = (start until (end ?: s.size)).maxByOrNull { s[it].mmPerHour } ?: start
            val lead = if (Kind.of(f.current.code).wet) "Zasad suho. " else Words.sky(f.current.code, f.current.isDay) + ". "
            val peakText = if (peak != start && (end ?: s.size) - start > run + 1) ", najjača oko ${s[peak].time.hour} h" else ""
            val endText = if (end != null) ", prestaje oko ${hhmm(s[end].time)}." else ", traje i dalje."
            return Prose(lead, "${what(s[start].code)} od ${hhmm(s[start].time)}", peakText + endText + gusts())
        }

        // Dry for the next 12 hours.
        val kind = Kind.of(f.current.code)
        val lead = when {
            !f.current.isDay && (kind == Kind.CLEAR || kind == Kind.PARTLY) -> if (f.current.wind < 15) "Vedro i mirno. " else "Vedro i suho. "
            kind == Kind.CLOUDY -> "Oblačno, ali suho. "
            kind == Kind.FOG -> "Magla, bez oborina. "
            kind.wet -> "Zasad suho. "
            else -> Words.sky(f.current.code, f.current.isDay) + " i suho. "
        }
        val today = f.days.firstOrNull { LocalDate.parse(it.date) == now.toLocalDate() }
        val sunset = today?.sunset?.takeIf { it.isNotEmpty() }?.let { LocalDateTime.parse(it) }
        val night = f.hours.take(24).filter { LocalDateTime.parse(it.time).let { t -> sunset == null || !t.isBefore(sunset) } }
        val coldest = night.minByOrNull { it.temp }
        val tail = StringBuilder()
        if (f.current.isDay && sunset != null && sunset.isAfter(now) && coldest != null) {
            val lo = coldest.temp.roundToInt()
            tail.append("Sunce zalazi u ${hhmm(sunset)}, noću ").append(if (lo <= 0) "mraz do " else "do ").append(Words.deg(lo)).append('.')
        } else if (coldest != null) {
            val lo = coldest.temp.roundToInt()
            val t = LocalDateTime.parse(coldest.time)
            tail.append("Do jutra ").append(if (lo <= 0) "mraz, " else "").append("najniže ${Words.deg(lo)} oko ${t.hour} h.")
            // Tomorrow is today's forecast while it's still before sunrise.
            val next = f.days.firstOrNull { LocalDate.parse(it.date) == now.toLocalDate().plusDays(if (now.hour < 5) 0 else 1) }
            if (next != null) tail.append(" Sutra ").append(Words.sky(next.code).lowercase()).append(", do ").append(Words.deg(next.max)).append('.')
        }
        // The next rainy day, if one comes this week.
        if (f.current.isDay) {
            val wetDay = f.days.drop(1).take(4).firstOrNull { (it.pop ?: 0) >= 50 && Kind.of(it.code).wet }
            if (wetDay != null) {
                val d = LocalDate.parse(wetDay.date)
                val whenText = if (d == now.toLocalDate().plusDays(1)) "sutra" else "u " + dayAcc(d)
                tail.append(' ').append(what(wetDay.code)).append(' ').append(whenText).append('.')
            }
        }
        return Prose(lead, "", tail.toString().trim() + gusts())
    }

    /** "u ponedjeljak", "u srijedu" — the accusative the sentence needs. */
    fun dayAcc(d: LocalDate): String = when (d.dayOfWeek.value) {
        3 -> "srijedu"
        6 -> "subotu"
        7 -> "nedjelju"
        else -> Words.DAYS[d.dayOfWeek.value - 1]
    }
}
