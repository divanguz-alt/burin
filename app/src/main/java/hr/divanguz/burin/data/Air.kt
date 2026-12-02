package hr.divanguz.burin.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** Air quality, UV and pollen from Open-Meteo's air-quality API (CAMS). Pollen only exists in Europe. */
@Serializable
data class Air(
    val aqi: Int?,
    val pm25: Double?,
    val pm10: Double?,
    val no2: Double?,
    val o3: Double?,
    val uv: Double?,
    /** Today's highest European AQI after now, and the hour it comes. */
    val aqiPeak: Int?,
    val aqiPeakTime: String?,
    val pm25Peak: Double?,
    val pm10Peak: Double?,
    val no2Peak: Double?,
    val pollen: List<Pollen>,
    /** US EPA AQI (what most watches and US apps show), now and today's highest after now. */
    val usAqi: Int? = null,
    val usAqiPeak: Int? = null,
)

/** One pollen type: grains/m³ now and the highest value of today and the next three days. */
@Serializable
data class Pollen(val key: String, val now: Double?, val days: List<Double?>)

object AirQuality {
    val POLLEN = listOf("alder", "birch", "grass", "mugwort", "olive", "ragweed")

    fun url(lat: Double, lon: Double): String = String.format(
        Locale.US,
        "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.4f&longitude=%.4f" +
            "&current=european_aqi,us_aqi,pm2_5,pm10,nitrogen_dioxide,ozone,uv_index,%s" +
            "&hourly=european_aqi,us_aqi,pm2_5,pm10,nitrogen_dioxide,%s&forecast_days=4&timezone=auto",
        lat, lon, POLLEN.joinToString(",") { "${it}_pollen" }, POLLEN.joinToString(",") { "${it}_pollen" },
    )

    fun fetch(lat: Double, lon: Double): Air = parse(Http.get(url(lat, lon)))

    fun parse(body: String): Air {
        val root = Http.json.parseToJsonElement(body) as JsonObject
        val c = root.o("current")
        val now = c.str("time")?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: LocalDateTime.now()
        val h = root.o("hourly")
        val times = h.arr("time").strs().map { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        val today = now.toLocalDate()

        fun series(key: String) = h.arr(key).dbls()
        fun restOfToday(key: String): List<Pair<LocalDateTime, Double>> {
            val v = series(key)
            return times.indices.mapNotNull { i ->
                val t = times[i] ?: return@mapNotNull null
                val x = v.getOrNull(i) ?: return@mapNotNull null
                if (t.toLocalDate() == today && !t.isBefore(now.withMinute(0))) t to x else null
            }
        }

        val aqiPeak = restOfToday("european_aqi").maxByOrNull { it.second }
        val pollen = POLLEN.mapNotNull { key ->
            val v = series("${key}_pollen")
            val days = (0 until 4).map { d ->
                val date: LocalDate = today.plusDays(d.toLong())
                times.indices.mapNotNull { i -> if (times[i]?.toLocalDate() == date) v.getOrNull(i) else null }.maxOrNull()
            }
            val nowV = c.dbl("${key}_pollen")
            if (nowV == null && days.all { it == null }) null else Pollen(key, nowV, days)
        }
        return Air(
            aqi = c.int("european_aqi"),
            pm25 = c.dbl("pm2_5"),
            pm10 = c.dbl("pm10"),
            no2 = c.dbl("nitrogen_dioxide"),
            o3 = c.dbl("ozone"),
            uv = c.dbl("uv_index"),
            aqiPeak = aqiPeak?.second?.toInt(),
            aqiPeakTime = aqiPeak?.first?.toString(),
            pm25Peak = restOfToday("pm2_5").maxOfOrNull { it.second },
            pm10Peak = restOfToday("pm10").maxOfOrNull { it.second },
            no2Peak = restOfToday("nitrogen_dioxide").maxOfOrNull { it.second },
            pollen = pollen,
            usAqi = c.int("us_aqi"),
            usAqiPeak = restOfToday("us_aqi").maxOfOrNull { it.second }?.toInt(),
        )
    }
}
