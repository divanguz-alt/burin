package hr.divanguz.burin.data

import android.util.Xml
import kotlinx.serialization.Serializable
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/** One official DHMZ warning for a county. Level: 2 yellow, 3 orange, 4 red. */
@Serializable
data class Warning(
    val level: Int,
    /** MeteoAlarm awareness type number (1 wind, 2 snow/ice, 3 thunderstorm, …). */
    val type: Int,
    val onset: String?,
    val expires: String?,
    val description: String,
) {
    val color: String get() = when (level) { 4 -> "crveno"; 3 -> "narančasto"; else -> "žuto" }

    val typeName: String get() = when (type) {
        1 -> "jak vjetar"
        2 -> "snijeg i poledica"
        3 -> "grmljavina"
        4 -> "magla"
        5 -> "vrućina"
        6 -> "hladnoća"
        7 -> "obalne pojave"
        8 -> "šumski požari"
        9 -> "lavine"
        10 -> "kiša"
        12 -> "poplave"
        13 -> "bujične poplave"
        else -> "nepogoda"
    }
}

/** Where XML parsers come from: Android's on the phone; unit tests swap in a JVM one (kxml2). */
internal object XmlParsers {
    var factory: () -> XmlPullParser = { Xml.newPullParser() }
}

/**
 * DHMZ's official warnings (MeteoAlarm CAP feeds for today and tomorrow), Croatia only. Areas are
 * counties named in Croatian without coordinates, so places are matched by county name.
 */
object DhmzWarnings {
    private val FEEDS = listOf(
        "https://meteo.hr/upozorenja/cap_hr_today.xml",
        "https://meteo.hr/upozorenja/cap_hr_tomorrow.xml",
    )
    // CAP times here look like "2026-10-19 09:49:29+02:00".
    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ssXXX")

    internal data class Alert(val area: String, val warning: Warning)

    /** Active warnings for [county], strongest and soonest first, one per type. */
    fun forCounty(county: String): List<Warning> {
        if (county.isBlank()) return emptyList()
        val now = OffsetDateTime.now()
        return FEEDS.flatMap { url -> runCatching { parse(Http.get(url)) }.getOrDefault(emptyList()) }
            .filter { matches(county, it.area) }
            .map { it.warning }
            .filter { w -> w.expires?.let { runCatching { OffsetDateTime.parse(it).isAfter(now) }.getOrNull() } ?: true }
            .sortedWith(compareByDescending<Warning> { it.level }.thenBy { it.onset.orEmpty() })
            .distinctBy { it.type }
    }

    /** "Primorsko-goranska županija" ↔ "Primorsko-goranska", "Grad Zagreb" ↔ "Grad Zagreb". */
    internal fun matches(county: String, area: String): Boolean {
        val c = county.lowercase().replace("županija", "").trim()
        val a = area.lowercase().replace("županija", "").trim()
        return c.isNotEmpty() && a.isNotEmpty() && (c == a || c.startsWith(a) || a.startsWith(c))
    }

    /** Croatian-language <info> blocks at yellow or above, one Alert per area. */
    internal fun parse(xml: String): List<Alert> {
        val out = mutableListOf<Alert>()
        val p = XmlParsers.factory().apply { setInput(StringReader(xml)) }
        var lang = ""; var onset: String? = null; var expires: String? = null
        var level = 0; var type = 0; var valueName = ""; var description = ""
        val areas = mutableListOf<String>()
        var tag = ""
        fun time(v: String) = runCatching { OffsetDateTime.parse(v, TIME).toString() }.getOrNull()
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> {
                    tag = p.name
                    if (tag == "info") { lang = ""; onset = null; expires = null; level = 0; type = 0; description = ""; areas.clear() }
                }
                XmlPullParser.TEXT -> {
                    val v = p.text.trim()
                    if (v.isEmpty()) continue
                    when (tag) {
                        "language" -> lang = v
                        "onset" -> onset = time(v)
                        "expires" -> expires = time(v)
                        "description" -> description = v
                        "valueName" -> valueName = v
                        "value" -> when (valueName) {
                            "awareness_level" -> level = v.substringBefore(';').trim().toIntOrNull() ?: 0
                            "awareness_type" -> type = v.substringBefore(';').trim().toIntOrNull() ?: 0
                        }
                        "areaDesc" -> areas += v
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (p.name == "info" && lang.startsWith("hr") && level >= 2) {
                        areas.forEach { out += Alert(it, Warning(level, type, onset, expires, description)) }
                    }
                    tag = ""
                }
            }
        }
        return out
    }
}
