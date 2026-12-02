package hr.divanguz.burin

import java.time.LocalDateTime

/** Synthetic Open-Meteo answers (no real places), built around a chosen "now". */
object Fixtures {
    fun forecast(
        now: LocalDateTime = LocalDateTime.of(2026, 3, 10, 13, 15),
        code: Int = 0,
        isDay: Boolean = true,
        precipNow: Double = 0.0,
        gusts: Double = 20.0,
        hourTemp: (LocalDateTime) -> Double = { 8.0 - (it.hour - 13) * 0.5 },
        hourRain: (LocalDateTime) -> Double = { 0.0 },
        hourCode: (LocalDateTime) -> Int = { code },
        quarterRain: ((LocalDateTime) -> Double)? = null,
        dayCodes: List<Int> = List(10) { 1 },
        dayPops: List<Int> = List(10) { 0 },
    ): String {
        val start = now.toLocalDate().atStartOfDay()
        val hours = (0 until 24 * 10).map { start.plusHours(it.toLong()) }
        val quarters = (0 until 4 * 24 * 2).map { start.plusMinutes(15L * it) }
        fun arr(xs: List<Any?>) = xs.joinToString(",", "[", "]") { x -> if (x is String) "\"$x\"" else x.toString() }
        val days = (0 until 10).map { now.toLocalDate().plusDays(it.toLong()) }
        return """
        {"timezone":"Europe/Test",
         "current":{"time":"$now","temperature_2m":${hourTemp(now)},"apparent_temperature":${hourTemp(now) - 2},"weather_code":$code,
           "is_day":${if (isDay) 1 else 0},"precipitation":$precipNow,"wind_speed_10m":9.0,"wind_gusts_10m":$gusts,
           "wind_direction_10m":225,"relative_humidity_2m":70,"pressure_msl":1015.2},
         "hourly":{"time":${arr(hours.map { it.toString() })},
           "temperature_2m":${arr(hours.map(hourTemp))},
           "precipitation":${arr(hours.map(hourRain))},
           "precipitation_probability":${arr(hours.map { if (hourRain(it) > 0) 80 else 5 })},
           "weather_code":${arr(hours.map(hourCode))},
           "is_day":${arr(hours.map { if (it.hour in 7..16) 1 else 0 })},
           "wind_speed_10m":${arr(hours.map { 10.0 })},
           "uv_index":${arr(hours.map { if (it.hour in 10..14) 2.5 else 0.0 })}},
         "daily":{"time":${arr(days.map { it.toString() })},
           "weather_code":${arr(dayCodes)},
           "temperature_2m_max":${arr(days.map { 12.0 })},"temperature_2m_min":${arr(days.map { -1.0 })},
           "precipitation_sum":${arr(days.map { 0.0 })},"precipitation_probability_max":${arr(dayPops)},
           "sunrise":${arr(days.map { it.atTime(6, 40).toString() })},"sunset":${arr(days.map { it.atTime(17, 55).toString() })},
           "uv_index_max":${arr(days.map { 2.6 })},"wind_speed_10m_max":${arr(days.map { 20.0 })}}
         ${if (quarterRain != null) ""","minutely_15":{"time":${arr(quarters.map { it.toString() })},"precipitation":${arr(quarters.map(quarterRain))}}""" else ""}
        }
        """.trimIndent()
    }

    const val CAP = """<?xml version="1.0" encoding="UTF-8"?>
<alert xmlns="urn:oasis:names:tc:emergency:cap:1.2">
  <info>
    <language>en-GB</language>
    <onset>2026-03-10 15:00:00+01:00</onset>
    <expires>2099-03-10 23:59:59+01:00</expires>
    <parameter><valueName>awareness_level</valueName><value>2; yellow; Moderate</value></parameter>
    <parameter><valueName>awareness_type</valueName><value>1; Wind</value></parameter>
    <area><areaDesc>Primjer-sjeverna</areaDesc></area>
  </info>
  <info>
    <language>hr-HR</language>
    <onset>2026-03-10 15:00:00+01:00</onset>
    <expires>2099-03-10 23:59:59+01:00</expires>
    <description>Udari vjetra do 75 km/h.</description>
    <parameter><valueName>awareness_level</valueName><value>2; yellow; Moderate</value></parameter>
    <parameter><valueName>awareness_type</valueName><value>1; Wind</value></parameter>
    <area><areaDesc>Primjer-sjeverna</areaDesc></area>
    <area><areaDesc>Grad Primjer</areaDesc></area>
  </info>
  <info>
    <language>hr-HR</language>
    <onset>2026-03-10 06:00:00+01:00</onset>
    <expires>2099-03-10 12:00:00+01:00</expires>
    <description>Slaba magla.</description>
    <parameter><valueName>awareness_level</valueName><value>1; green; Minor</value></parameter>
    <parameter><valueName>awareness_type</valueName><value>4; fog</value></parameter>
    <area><areaDesc>Primjer-južna</areaDesc></area>
  </info>
</alert>"""
}
