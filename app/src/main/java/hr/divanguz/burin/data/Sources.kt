package hr.divanguz.burin.data

import hr.divanguz.burin.model.Kind
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where the temperatures, sky and rain come from (Settings → Izvor prognoze). Open-Meteo's best match is
 * always fetched as the base: wind, sunrise, UV and the rest stay from it, and the chosen source replaces
 * the temperatures, conditions and rain of the current weather, the hours and the days.
 */
enum class Source(val label: String, val note: String, val model: String? = null) {
    OPEN_METEO("Open-Meteo", "Najbolji model za mjesto, s kišom u 15-minutnim koracima"),
    ICON("DWD ICON", "Njemačka meteorološka služba, preko Open-Meteo", "icon_seamless"),
    ECMWF("ECMWF", "Europski centar za srednjoročne prognoze, preko Open-Meteo", "ecmwf_ifs025"),
    METEO_FRANCE("Météo-France", "AROME i ARPEGE, preko Open-Meteo", "meteofrance_seamless"),
    MET_NO("MET Norway", "Norveški meteorološki institut (yr.no)"),
    DHMZ("DHMZ", "Izmjereno na najbližoj postaji i prognoza za 7 dana; samo Hrvatska"),
    ;

    val isOpenMeteo: Boolean get() = this == OPEN_METEO || model != null

    companion object {
        fun from(id: String?): Source = entries.firstOrNull { it.name == id } ?: OPEN_METEO
    }
}

/** What the settings ask for: one source, or the average of several. */
data class SourceChoice(val single: Source, val average: Boolean, val chosen: Set<Source>) {
    /** Stored with a report, so a changed choice fetches again. */
    val key: String get() = if (average) "avg:" + chosen.map { it.name }.sorted().joinToString(",") else single.name
}

/** The forecast that is shown, and how to name where it came from ("DHMZ (7h)", "Prosjek 3"). */
data class Sourced(val forecast: Forecast, val label: String)

object Sources {
    /** Fetches [choice] for [place] on top of [base] (Open-Meteo best match). Failures fall back to [base]. */
    fun fetch(place: Place, base: Forecast, choice: SourceChoice, dhmzCache: java.io.File): Sourced {
        fun one(s: Source): Pair<Forecast, String?>? = runCatching { one(place, base, s, dhmzCache) }.getOrNull()

        if (!choice.average) {
            val s = choice.single
            val got = one(s) ?: return Sourced(base, if (s == Source.DHMZ && place.countryCode != "HR") "Open-Meteo (DHMZ samo u HR)" else "Open-Meteo")
            return Sourced(got.first.keepQuarters(s.isOpenMeteo), s.label + (got.second?.let { " ($it)" } ?: ""))
        }
        val members = choice.chosen.sortedBy { it.ordinal }.mapNotNull { s -> one(s)?.let { Triple(s, it.first, it.second) } }
        return when (members.size) {
            0 -> Sourced(base, "Open-Meteo")
            1 -> members[0].let { (s, f, obs) -> Sourced(f.keepQuarters(s.isOpenMeteo), s.label + (obs?.let { " ($it)" } ?: "")) }
            else -> {
                val measured = members.firstOrNull { it.third != null }
                val avg = Average.combine(base, members.map { it.second }, measured?.second)
                Sourced(avg.keepQuarters(members.all { it.first.isOpenMeteo }), "Prosjek ${members.size}" + (measured?.third?.let { " ($it)" } ?: ""))
            }
        }
    }

    /**
     * One source on top of [base]; the second value is when DHMZ measured ("22h"). Null for DHMZ outside
     * Croatia; throws when the source doesn't answer.
     */
    fun one(place: Place, base: Forecast, s: Source, dhmzCache: java.io.File): Pair<Forecast, String?>? = when (s) {
        Source.OPEN_METEO -> base to null
        Source.ICON, Source.ECMWF, Source.METEO_FRANCE -> OpenMeteo.fetch(place.lat, place.lon, s.model) to null
        Source.MET_NO -> MetNo.overlay(base, Http.get(MetNo.url(place.lat, place.lon))) to null
        Source.DHMZ -> if (place.countryCode != "HR") null else Dhmz.overlay(base, place.lat, place.lon, dhmzCache)
    }

    /** The 15-minute rain is Open-Meteo's: kept only when the hours are too, so the story never contradicts the chart. */
    private fun Forecast.keepQuarters(keep: Boolean) = if (keep) this else copy(quarters = emptyList())

    /** A condition name (as MET Norway and DHMZ are mapped) → the WMO code the screens draw. */
    fun code(condition: String): Int = when (condition) {
        "clear" -> 0
        "partly" -> 2
        "cloudy" -> 3
        "fog" -> 45
        "drizzle" -> 51
        "rain" -> 61
        "pouring" -> 65
        "sleet" -> 66
        "snow" -> 71
        "thunder" -> 95
        else -> 3
    }
}

/** MET Norway Locationforecast "complete": hourly for about 2.5 days, then 6-hourly; needs only a User-Agent. */
object MetNo {
    fun url(lat: Double, lon: Double) =
        String.format(Locale.US, "https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=%.4f&lon=%.4f", lat, lon)

    private class Point(
        val time: LocalDateTime, val temp: Double?, val symbol: String?, val precip: Double?, val pop: Int?,
        val hourly: Boolean, val max6: Double?, val min6: Double?,
    )

    fun overlay(base: Forecast, body: String): Forecast {
        val zone = ZoneId.of(base.zone)
        val root = Http.json.parseToJsonElement(body) as JsonObject
        val series = root.o("properties").arr("timeseries").orEmpty().mapNotNull { it.obj() }
        val points = series.mapNotNull { e ->
            val t = e.str("time")?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return@mapNotNull null
            val data = e.o("data")
            val one = data.o("next_1_hours")
            val six = data.o("next_6_hours")
            Point(
                time = LocalDateTime.ofInstant(t, zone),
                temp = data.o("instant").o("details").dbl("air_temperature"),
                symbol = (one ?: six).o("summary").str("symbol_code"),
                precip = one.o("details").dbl("precipitation_amount") ?: six.o("details").dbl("precipitation_amount"),
                pop = (one ?: six).o("details").dbl("probability_of_precipitation")?.roundToInt(),
                hourly = one != null,
                max6 = six.o("details").dbl("air_temperature_max"),
                min6 = six.o("details").dbl("air_temperature_min"),
            )
        }
        if (points.isEmpty()) error("MET Norway: empty forecast")
        val now = LocalDateTime.parse(base.current.time)
        val first = points.lastOrNull { !it.time.isAfter(now) } ?: points.first()
        val temp = first.temp ?: base.current.temp
        val current = base.current.copy(
            temp = temp,
            feels = base.current.feels + (temp - base.current.temp),
            code = first.symbol?.let { Sources.code(condition(it)) } ?: base.current.code,
        )
        val hourly = points.filter { it.hourly }.associateBy { it.time }
        val hours = base.hours.mapNotNull { h ->
            val m = hourly[LocalDateTime.parse(h.time)] ?: return@mapNotNull null
            h.copy(temp = m.temp ?: h.temp, precip = m.precip ?: 0.0, pop = m.pop, code = m.symbol?.let { Sources.code(condition(it)) } ?: h.code)
        }
        val byDate = points.groupBy { it.time.toLocalDate().toString() }
        val days = base.days.map { d ->
            val pts = byDate[d.date] ?: return@map d
            val temps = pts.mapNotNull { it.temp } + pts.filter { !it.hourly }.flatMap { listOfNotNull(it.max6, it.min6) }
            val noon = pts.filter { it.symbol != null }.minByOrNull { abs(it.time.hour - 13) }
            // Hourly amounts where there are hours; the 6-hour blocks are 6 h apart, so they don't overlap.
            val precip = pts.sumOf { it.precip ?: 0.0 }
            d.copy(
                code = noon?.symbol?.let { Sources.code(condition(it)) } ?: d.code,
                max = temps.maxOrNull() ?: d.max,
                min = temps.minOrNull() ?: d.min,
                precip = precip,
                pop = pts.mapNotNull { it.pop }.maxOrNull(),
            )
        }
        return base.copy(current = current, hours = if (hours.size >= 13) hours else base.hours, days = days)
    }

    /** MET symbol codes ("partlycloudy_day", "lightrainshowers_night", …) → condition names. */
    fun condition(symbol: String): String {
        val s = symbol.substringBefore('_')
        return when {
            s == "clearsky" -> "clear"
            s == "fair" || s == "partlycloudy" -> "partly"
            s == "cloudy" -> "cloudy"
            s == "fog" -> "fog"
            "thunder" in s -> "thunder"
            "sleet" in s -> "sleet"
            "snow" in s -> "snow"
            "heavyrain" in s -> "pouring"
            "lightrain" in s -> "drizzle"
            "rain" in s -> "rain"
            else -> "cloudy"
        }
    }
}

/**
 * Several forecasts combined: temperatures, rain and its chance are means, the sky is what most of them say.
 * Rain or snow needs more than half of them; otherwise the most common dry sky (a tie goes to the wetter). A measured temperature (DHMZ station) is kept as it is.
 */
object Average {
    /** Wettest first: breaks a tie between equally common kinds. */
    private val WETNESS = listOf(Kind.THUNDER, Kind.SLEET, Kind.SNOW, Kind.RAIN, Kind.DRIZZLE, Kind.FOG, Kind.CLOUDY, Kind.PARTLY, Kind.CLEAR)

    fun code(all: List<Int>): Int? {
        if (all.isEmpty()) return null
        val wet = all.filter { Kind.of(it).wet }
        val codes = if (wet.size * 2 > all.size) wet else all.filter { !Kind.of(it).wet }
        val kinds = codes.groupingBy { Kind.of(it) }.eachCount()
        val top = kinds.values.max()
        val kind = kinds.filterValues { it == top }.keys.minBy { WETNESS.indexOf(it) }
        // The most common code of that kind; the stronger one on a tie.
        val same = codes.filter { Kind.of(it) == kind }.groupingBy { it }.eachCount()
        return same.entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenByDescending { it.key }).first().key
    }

    private fun mean(v: List<Double>) = v.average()

    fun combine(base: Forecast, members: List<Forecast>, measured: Forecast? = null): Forecast {
        val temp = measured?.current?.temp ?: mean(members.map { it.current.temp })
        val current = base.current.copy(
            temp = temp,
            feels = base.current.feels + (temp - base.current.temp),
            code = Kind.measured(code(members.map { it.current.code }) ?: base.current.code, null, temp),
        )
        val hours = base.hours.mapNotNull { h ->
            val same = members.mapNotNull { m -> m.hours.firstOrNull { it.time == h.time } }
            if (same.isEmpty()) return@mapNotNull null
            h.copy(
                temp = mean(same.map { it.temp }),
                precip = mean(same.map { it.precip }),
                pop = same.mapNotNull { it.pop }.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
                code = Kind.measured(code(same.map { it.code }) ?: h.code, mean(same.map { it.precip }), mean(same.map { it.temp })),
            )
        }
        val days = base.days.map { d ->
            val same = members.mapNotNull { m -> m.days.firstOrNull { it.date == d.date } }
            if (same.isEmpty()) d
            else d.copy(
                code = code(same.map { it.code }) ?: d.code,
                max = mean(same.map { it.max }),
                min = mean(same.map { it.min }),
                precip = mean(same.map { it.precip }),
                pop = same.mapNotNull { it.pop }.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
            )
        }
        return base.copy(current = current, hours = if (hours.size >= 13) hours else base.hours, days = days)
    }
}
