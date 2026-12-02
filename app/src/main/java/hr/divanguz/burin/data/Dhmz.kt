package hr.divanguz.burin.data

import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.io.Reader
import java.io.StringReader
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * DHMZ (meteo.hr), Croatia only. The current temperature is measured at the nearest station (vrijeme.hr),
 * the hours and days come from meteo.hr's 7-day per-place feed. That feed is big, so it is cached on disk and
 * downloaded again only when its ETag changes. It has no coordinates: the place is matched by the names of
 * the nearest stations ("Split-Marjan" ↔ "SPLIT-MARJAN").
 *
 * The feed's weather symbols are undocumented; the condition comes from the forecast rain, with the low
 * codes (cloud cover) used only on dry steps.
 */
object Dhmz {
    private const val CURRENT_URL = "https://vrijeme.hr/hrvatska_n.xml"
    private const val FORECAST_URL = "https://meteo.hr/7d_graf_i_simboli.xml"
    private const val MAX_STATION_KM = 40.0
    private val DATE = DateTimeFormatter.ofPattern("d.M.yyyy.")

    internal data class Station(val name: String, val lat: Double, val lon: Double, val temp: Double?, val text: String?)
    internal data class Step(val date: LocalDate, val hour: Int, val temp: Double?, val symbol: Int?, val rain: Double, val chance: Int?) {
        val time: LocalDateTime get() = date.atStartOfDay().plusHours(hour.toLong())
    }

    /** [base] with DHMZ's temperatures, sky and rain; the second value is the hour the temperature was measured ("7h"). */
    fun overlay(base: Forecast, lat: Double, lon: Double, cache: File): Pair<Forecast, String?> {
        val xml = Http.get(CURRENT_URL)
        val near = stations(xml).map { it to km(lat, lon, it.lat, it.lon) }.filter { it.second <= MAX_STATION_KM }.sortedBy { it.second }.map { it.first }
        val station = near.firstOrNull { it.temp != null } ?: throw IOException("DHMZ: no station nearby")
        val steps = runCatching { forecastFile(cache).reader().use { placeSteps(it, near.map { s -> s.name.uppercase() }) } }.getOrDefault(emptyList())
        return apply(base, station, steps) to observedHour(xml)?.let { "${it}h" }
    }

    internal fun apply(base: Forecast, station: Station, steps: List<Step>): Forecast {
        val temp = station.temp ?: base.current.temp
        val current = base.current.copy(
            temp = temp,
            feels = base.current.feels + (temp - base.current.temp),
            code = Sources.code(currentCondition(station.text)),
        )
        val byTime = steps.associateBy { it.time }
        val hours = base.hours.mapNotNull { h ->
            val s = byTime[LocalDateTime.parse(h.time)] ?: return@mapNotNull null
            h.copy(temp = s.temp ?: h.temp, precip = s.rain, pop = s.chance, code = Sources.code(stepCondition(s)))
        }
        val byDate = steps.groupBy { it.date.toString() }
        val days = base.days.map { d ->
            val ss = byDate[d.date]?.takeIf { it.size >= 4 } ?: return@map d
            val temps = ss.mapNotNull { it.temp }
            d.copy(
                code = Sources.code(dayCondition(ss)),
                max = temps.maxOrNull() ?: d.max,
                min = temps.minOrNull() ?: d.min,
                precip = ss.sumOf { it.rain },
                pop = ss.mapNotNull { it.chance }.maxOrNull(),
            )
        }
        return base.copy(current = current, hours = if (hours.size >= 13) hours else base.hours, days = days)
    }

    /** The hour of the station readings, from the feed's `<Termin>`. */
    internal fun observedHour(xml: String): Int? =
        Regex("<Termin>\\s*(\\d+)\\s*</Termin>").find(xml)?.groupValues?.get(1)?.toIntOrNull()?.rem(24)

    internal fun stations(xml: String): List<Station> {
        val out = mutableListOf<Station>()
        val p = XmlParsers.factory().apply { setInput(StringReader(xml)) }
        var name: String? = null; var la: Double? = null; var lo: Double? = null
        var temp: Double? = null; var text: String? = null
        var tag = ""
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> {
                    tag = p.name
                    if (tag == "Grad") { name = null; la = null; lo = null; temp = null; text = null }
                }
                XmlPullParser.TEXT -> {
                    val v = p.text.trim()
                    when (tag) {
                        "GradIme" -> name = v
                        "Lat" -> la = v.toDoubleOrNull()
                        "Lon" -> lo = v.toDoubleOrNull()
                        "Temp" -> temp = v.toDoubleOrNull()
                        "Vrijeme" -> text = v.ifBlank { null }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (p.name == "Grad" && name != null && la != null && lo != null) out += Station(name!!, la!!, lo!!, temp, text)
                    tag = ""
                }
            }
        }
        return out
    }

    /** Every forecast step for the first of [names] the feed has. */
    internal fun placeSteps(reader: Reader, names: List<String>): List<Step> {
        val wanted = names.toSet()
        val found = mutableMapOf<String, MutableList<Step>>()
        val p = XmlParsers.factory().apply { setInput(reader) }
        var place: String? = null
        var date: LocalDate? = null; var hour = 0
        var temp: Double? = null; var symbol: Int? = null; var rain = 0.0; var chance: Int? = null
        var tag = ""
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> {
                    tag = p.name
                    when (tag) {
                        "grad" -> place = p.getAttributeValue(null, "ime")?.uppercase()?.takeIf { it in wanted }
                        "dan" -> if (place != null) {
                            date = runCatching { LocalDate.parse(p.getAttributeValue(null, "datum"), DATE) }.getOrNull()
                            hour = p.getAttributeValue(null, "sat")?.toIntOrNull() ?: 0
                            temp = null; symbol = null; rain = 0.0; chance = null
                        }
                    }
                }
                XmlPullParser.TEXT -> if (place != null) {
                    val v = p.text.trim()
                    when (tag) {
                        "t_2m" -> temp = v.toDoubleOrNull()
                        "simbol" -> symbol = v.trimEnd('n').toIntOrNull()
                        "vjerojatnost" -> chance = v.toDoubleOrNull()?.roundToInt()
                        "oborina" -> rain = v.toDoubleOrNull() ?: 0.0
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (p.name == "dan" && place != null && date != null) found.getOrPut(place!!) { mutableListOf() } += Step(date!!, hour, temp, symbol, rain, chance)
                    tag = ""
                }
            }
        }
        return names.firstNotNullOfOrNull { found[it] }.orEmpty()
    }

    /** The cached 7-day feed, fetched again with If-None-Match so an unchanged one isn't downloaded. */
    private fun forecastFile(file: File): File {
        val tagFile = File(file.path + ".etag")
        val etag = tagFile.takeIf { file.exists() && it.exists() }?.readText()
        val req = Request.Builder().url(FORECAST_URL).header("User-Agent", Http.USER_AGENT)
            .apply { etag?.let { header("If-None-Match", it) } }.build()
        runCatching {
            Http.client.newCall(req).execute().use { resp ->
                if (resp.code == 200) {
                    val tmp = File(file.path + ".tmp")
                    tmp.outputStream().use { resp.body.byteStream().copyTo(it) }
                    if (tmp.renameTo(file)) resp.header("ETag")?.let { tagFile.writeText(it) } ?: tagFile.delete()
                }
            }
        }
        if (!file.exists()) throw IOException("DHMZ forecast unavailable")
        return file
    }

    /** One step: rain first, else the cloud-cover codes (1 clear, 2–3 partly, 15 fog). */
    internal fun stepCondition(s: Step): String = when {
        s.rain >= 0.1 && (s.symbol == 30 || s.symbol == 31) -> "thunder"
        s.rain >= 0.1 && (s.temp ?: 5.0) <= 1.0 -> "snow"
        s.rain >= 4.0 -> "pouring"
        s.rain >= 0.1 -> "rain"
        s.symbol == 1 -> "clear"
        s.symbol == 2 || s.symbol == 3 -> "partly"
        s.symbol == 15 -> "fog"
        else -> "cloudy"
    }

    /** A day from its daytime steps (7–20h), so rain in the small hours doesn't make a sunny day rainy. */
    internal fun dayCondition(steps: List<Step>): String {
        val daytime = steps.filter { it.hour in 7..20 }.ifEmpty { steps }
        val rain = daytime.sumOf { it.rain }.takeIf { it >= 1.0 } ?: if (steps.sumOf { it.rain } >= 10.0) 10.0 else 0.0
        val warmest = steps.mapNotNull { it.temp }.maxOrNull() ?: 10.0
        if (rain >= 1.0) return when {
            daytime.any { it.symbol == 30 || it.symbol == 31 } -> "thunder"
            warmest <= 1.0 -> "snow"
            rain >= 15.0 -> "pouring"
            else -> "rain"
        }
        val midday = steps.filter { it.hour in 10..16 }.mapNotNull { it.symbol }.ifEmpty { steps.mapNotNull { it.symbol } }
        return when (midday.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key) {
            1 -> "clear"
            2, 3 -> "partly"
            15 -> "fog"
            else -> "cloudy"
        }
    }

    /** DHMZ's observation words ("umjereno oblačno", "slaba kiša", …) → condition names. */
    internal fun currentCondition(text: String?): String {
        val t = text?.lowercase() ?: return "cloudy"
        return when {
            "grmlj" in t -> "thunder"
            "susnjež" in t -> "sleet"
            "snijeg" in t -> "snow"
            "jaka kiša" in t || ("pljusak" in t && "jak" in t) -> "pouring"
            "rosulja" in t -> "drizzle"
            "kiša" in t || "pljus" in t -> "rain"
            "magl" in t -> "fog"
            "vedro" in t -> "clear"
            "malo oblačno" in t || "djelomično" in t || "umjereno oblačno" in t -> "partly"
            else -> "cloudy"
        }
    }

    internal fun km(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val r = Math.toRadians(1.0)
        val h = sin((bLat - aLat) * r / 2).pow(2) + cos(aLat * r) * cos(bLat * r) * sin((bLon - aLon) * r / 2).pow(2)
        return 2 * 6371.0 * asin(sqrt(h))
    }
}
