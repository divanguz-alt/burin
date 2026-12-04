package hr.divanguz.burin.data

import hr.divanguz.burin.model.Kind

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.time.LocalDateTime
import java.util.Locale

/** Everything the screens show about the sky for one place, from Open-Meteo's forecast API. */
@Serializable
data class Forecast(
    val zone: String,
    val current: Current,
    /** Hourly steps from the current hour on (local time, at least 48). */
    val hours: List<Hour>,
    /** Daily steps from today on (10). */
    val days: List<Day>,
    /** 15-minute rain amounts from now on (12 h), empty where Open-Meteo has none. */
    val quarters: List<Quarter>,
)

@Serializable
data class Current(
    val time: String,
    val temp: Double,
    val feels: Double,
    val code: Int,
    val isDay: Boolean,
    val precip: Double,
    val wind: Double,
    val gusts: Double,
    val windDir: Int,
    val humidity: Int,
    val pressure: Double,
)

@Serializable
data class Hour(val time: String, val temp: Double, val precip: Double, val pop: Int?, val code: Int, val isDay: Boolean, val wind: Double?, val uv: Double?)

@Serializable
data class Day(
    val date: String,
    val code: Int,
    val max: Double,
    val min: Double,
    val precip: Double,
    val pop: Int?,
    val sunrise: String,
    val sunset: String,
    val uvMax: Double?,
    val windMax: Double?,
)

@Serializable
data class Quarter(val time: String, val precip: Double)

object OpenMeteo {
    private val CURRENT = listOf(
        "temperature_2m", "apparent_temperature", "weather_code", "is_day", "precipitation",
        "wind_speed_10m", "wind_gusts_10m", "wind_direction_10m", "relative_humidity_2m", "pressure_msl",
    ).joinToString(",")
    private val HOURLY = listOf(
        "temperature_2m", "precipitation", "precipitation_probability", "weather_code", "is_day", "wind_speed_10m", "uv_index",
    ).joinToString(",")
    private val DAILY = listOf(
        "weather_code", "temperature_2m_max", "temperature_2m_min", "precipitation_sum",
        "precipitation_probability_max", "sunrise", "sunset", "uv_index_max", "wind_speed_10m_max",
    ).joinToString(",")

    fun url(lat: Double, lon: Double, model: String? = null): String = String.format(
        Locale.US,
        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=%s&hourly=%s&daily=%s" +
            "&minutely_15=precipitation&forecast_days=10&forecast_minutely_15=52&timezone=auto&wind_speed_unit=kmh",
        lat, lon, CURRENT, HOURLY, DAILY,
    ) + (model?.let { "&models=$it" } ?: "")

    fun fetch(lat: Double, lon: Double, model: String? = null): Forecast = parse(Http.get(url(lat, lon, model)))

    fun parse(body: String): Forecast {
        val root = Http.json.parseToJsonElement(body) as JsonObject
        val c = root.o("current") ?: error("No current weather")
        val now = c.str("time") ?: error("No time")
        val current = Current(
            time = now,
            temp = c.dbl("temperature_2m") ?: error("No temperature"),
            feels = c.dbl("apparent_temperature") ?: c.dbl("temperature_2m")!!,
            code = Kind.measured(c.int("weather_code") ?: 0, c.dbl("precipitation"), c.dbl("temperature_2m")),
            isDay = (c.int("is_day") ?: 1) == 1,
            precip = c.dbl("precipitation") ?: 0.0,
            wind = c.dbl("wind_speed_10m") ?: 0.0,
            gusts = c.dbl("wind_gusts_10m") ?: 0.0,
            windDir = c.int("wind_direction_10m") ?: 0,
            humidity = c.int("relative_humidity_2m") ?: 0,
            pressure = c.dbl("pressure_msl") ?: 0.0,
        )
        val nowTime = LocalDateTime.parse(now)
        val hourStart = nowTime.withMinute(0).withSecond(0)

        val h = root.o("hourly")
        val ht = h.arr("time").strs()
        val hTemp = h.arr("temperature_2m").dbls()
        val hPrecip = h.arr("precipitation").dbls()
        val hPop = h.arr("precipitation_probability").ints()
        val hCode = h.arr("weather_code").ints()
        val hDay = h.arr("is_day").ints()
        val hWind = h.arr("wind_speed_10m").dbls()
        val hUv = h.arr("uv_index").dbls()
        val hours = ht.indices.mapNotNull { i ->
            val t = runCatching { LocalDateTime.parse(ht[i]) }.getOrNull() ?: return@mapNotNull null
            if (t.isBefore(hourStart)) return@mapNotNull null
            Hour(
                time = ht[i],
                temp = hTemp.getOrNull(i) ?: return@mapNotNull null,
                precip = hPrecip.getOrNull(i) ?: 0.0,
                pop = hPop.getOrNull(i),
                code = Kind.measured(hCode.getOrNull(i) ?: 0, hPrecip.getOrNull(i), hTemp.getOrNull(i)),
                isDay = (hDay.getOrNull(i) ?: 1) == 1,
                wind = hWind.getOrNull(i),
                uv = hUv.getOrNull(i),
            )
        }

        val d = root.o("daily")
        val dt = d.arr("time").strs()
        val dCode = d.arr("weather_code").ints()
        val dMax = d.arr("temperature_2m_max").dbls()
        val dMin = d.arr("temperature_2m_min").dbls()
        val dSum = d.arr("precipitation_sum").dbls()
        val dPop = d.arr("precipitation_probability_max").ints()
        val dRise = d.arr("sunrise").strs()
        val dSet = d.arr("sunset").strs()
        val dUv = d.arr("uv_index_max").dbls()
        val dWind = d.arr("wind_speed_10m_max").dbls()
        val days = dt.indices.mapNotNull { i ->
            Day(
                date = dt[i],
                code = dCode.getOrNull(i) ?: 0,
                max = dMax.getOrNull(i) ?: return@mapNotNull null,
                min = dMin.getOrNull(i) ?: return@mapNotNull null,
                precip = dSum.getOrNull(i) ?: 0.0,
                pop = dPop.getOrNull(i),
                sunrise = dRise.getOrElse(i) { "" },
                sunset = dSet.getOrElse(i) { "" },
                uvMax = dUv.getOrNull(i),
                windMax = dWind.getOrNull(i),
            )
        }

        val q = root.o("minutely_15")
        val qt = q.arr("time").strs()
        val qp = q.arr("precipitation").dbls()
        val quarterStart = nowTime.withMinute(nowTime.minute / 15 * 15).withSecond(0)
        val quarters = qt.indices.mapNotNull { i ->
            val t = runCatching { LocalDateTime.parse(qt[i]) }.getOrNull() ?: return@mapNotNull null
            if (t.isBefore(quarterStart)) return@mapNotNull null
            Quarter(qt[i], qp.getOrNull(i) ?: return@mapNotNull null)
        }.take(48)

        if (hours.size < 13 || days.isEmpty()) error("Forecast too short")
        return Forecast(root.str("timezone") ?: "UTC", current, hours, days, quarters)
    }
}
