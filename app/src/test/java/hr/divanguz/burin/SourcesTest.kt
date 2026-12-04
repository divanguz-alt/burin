package hr.divanguz.burin

import hr.divanguz.burin.data.Average
import hr.divanguz.burin.data.Dhmz
import hr.divanguz.burin.data.MetNo
import hr.divanguz.burin.data.OpenMeteo
import hr.divanguz.burin.data.Source
import hr.divanguz.burin.data.SourceChoice
import hr.divanguz.burin.data.XmlParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.io.StringReader
import java.time.LocalDate

class SourcesTest {
    @Before
    fun xml() { XmlParsers.factory = { KXmlParser() } }

    private val base = OpenMeteo.parse(Fixtures.forecast()).copy(zone = "UTC")

    /** A synthetic MET Norway "complete" answer: hourly for 48 h from midnight, then 6-hourly. */
    private fun metNo(temp: Double, symbol: String, rain: Double): String {
        val start = LocalDate.of(2026, 3, 10).atStartOfDay()
        val hourly = (0 until 48).map { start.plusHours(it.toLong()) }
        val six = (0 until 8).map { start.plusHours(48L + 6 * it) }
        val steps = hourly.map {
            """{"time":"${it}:00Z","data":{"instant":{"details":{"air_temperature":$temp}},
              "next_1_hours":{"summary":{"symbol_code":"$symbol"},"details":{"precipitation_amount":$rain,"probability_of_precipitation":60.0}}}}"""
        } + six.map {
            """{"time":"${it}:00Z","data":{"instant":{"details":{"air_temperature":$temp}},
              "next_6_hours":{"summary":{"symbol_code":"$symbol"},"details":{"precipitation_amount":${rain * 6},"air_temperature_max":${temp + 3},"air_temperature_min":${temp - 3}}}}}"""
        }
        return """{"properties":{"timeseries":[${steps.joinToString(",")}]}}"""
    }

    @Test fun metNoReplacesTemperaturesSkyAndRain() {
        val f = MetNo.overlay(base, metNo(3.0, "rain", 0.8))
        assertEquals(3.0, f.current.temp, 0.01)
        assertEquals(61, f.current.code)
        // Feels-like moves with the temperature.
        assertEquals(base.current.feels + (3.0 - base.current.temp), f.current.feels, 0.01)
        assertTrue(f.hours.size >= 13)
        assertTrue(f.hours.all { it.temp == 3.0 && it.precip == 0.8 && it.pop == 60 && it.code == 61 })
        // Day 3 is 6-hourly: the block extremes count.
        val d3 = f.days.first { it.date == "2026-03-12" }
        assertEquals(6.0, d3.max, 0.01)
        assertEquals(0.0, d3.min, 0.01)
        // Wind and sunrise stay Open-Meteo's.
        assertEquals(base.current.wind, f.current.wind, 0.0)
        assertEquals(base.days[0].sunrise, f.days[0].sunrise)
    }

    @Test fun metSymbols() {
        assertEquals("partly", MetNo.condition("fair_day"))
        assertEquals("drizzle", MetNo.condition("lightrainshowers_night"))
        assertEquals("thunder", MetNo.condition("heavyrainandthunder"))
        assertEquals("sleet", MetNo.condition("sleetshowers_day"))
    }

    @Test fun averageMeansAndMajority() {
        val wet = MetNo.overlay(base, metNo(4.0, "rain", 1.0))
        val dry = MetNo.overlay(base, metNo(8.0, "clearsky_day", 0.0))
        val avg = Average.combine(base, listOf(wet, dry, base))
        assertEquals((4.0 + 8.0 + base.current.temp) / 3, avg.current.temp, 0.01)
        val h = avg.hours.first()
        assertEquals((1.0 + 0.0 + base.hours.first().precip) / 3, h.precip, 0.01)
        // A measured temperature wins over the mean.
        assertEquals(4.0, Average.combine(base, listOf(wet, dry), measured = wet).current.temp, 0.01)
        // Rain needs more than half; one model's snow grains against dry ones stay dry.
        assertEquals(0, Average.code(listOf(61, 0)))
        assertEquals(0, Average.code(listOf(61, 0, 0)))
        assertEquals(63, Average.code(listOf(61, 63, 63, 1)))
        assertEquals(45, Average.code(listOf(77, 77, 45, 3, 45)))
        // Between dry skies a tie still goes to the wetter one.
        assertEquals(3, Average.code(listOf(3, 0)))
    }

    @Test fun codesFollowTheAmountAndTemperature() {
        assertEquals(45, hr.divanguz.burin.model.Kind.measured(77, 0.0, -1.5))
        assertEquals(3, hr.divanguz.burin.model.Kind.measured(51, 0.03, -1.4))
        assertEquals(56, hr.divanguz.burin.model.Kind.measured(51, 0.2, -1.0))
        assertEquals(66, hr.divanguz.burin.model.Kind.measured(61, 0.8, 0.0))
        assertEquals(61, hr.divanguz.burin.model.Kind.measured(61, 0.8, 3.0))
        assertEquals(73, hr.divanguz.burin.model.Kind.measured(73, 1.0, -3.0))
        assertEquals(95, hr.divanguz.burin.model.Kind.measured(95, 0.0, 10.0))
    }

    @Test fun dhmzFeed() {
        val steps = Dhmz.placeSteps(StringReader(DHMZ_7D), listOf("PRIMJER-POSTAJA", "PRIMJER"))
        assertEquals(48, steps.size)
        val f = Dhmz.apply(base, Dhmz.Station("Primjer", 0.0, 0.0, 5.4, "slaba kiša"), steps)
        assertEquals(5.4, f.current.temp, 0.01)
        assertEquals(61, f.current.code)
        val wetHour = f.hours.first { it.time.endsWith("T15:00") }
        assertEquals(2.0, wetHour.precip, 0.01)
        assertEquals(70, wetHour.pop)
        assertEquals(61, wetHour.code)
        val today = f.days.first()
        assertEquals(61, today.code)
        assertEquals(12.0, today.max, 0.01)
        assertEquals(Dhmz.observedHour("<Termin>7</Termin>"), 7)
        assertTrue(Dhmz.km(45.0, 16.0, 45.1, 16.0) in 11.0..11.2)
    }

    @Test fun choiceKey() {
        assertEquals("DHMZ", SourceChoice(Source.DHMZ, false, setOf(Source.MET_NO)).key)
        assertEquals("avg:DHMZ,MET_NO", SourceChoice(Source.DHMZ, true, setOf(Source.MET_NO, Source.DHMZ)).key)
    }

    companion object {
        /** Hourly steps for one made-up place on the fixture day; rain from 14 to 17 h. */
        val DHMZ_7D = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?><prognoza><grad ime=\"Primjer-Postaja\">")
            for (d in 10..11) for (h in 0 until 24) {
                val rain = if (d == 10 && h in 14..16) 2.0 else 0.0
                val temp = if (d == 10 && h == 14) 12.0 else 6.0
                append("<dan datum=\"$d.3.2026.\" sat=\"$h\"><t_2m>$temp</t_2m><simbol>${if (rain > 0) 21 else 2}</simbol>")
                append("<vjerojatnost>${if (rain > 0) 70 else 10}</vjerojatnost><oborina>$rain</oborina></dan>")
            }
            append("</grad><grad ime=\"Drugo\"><dan datum=\"10.3.2026.\" sat=\"0\"><t_2m>1</t_2m></dan></grad></prognoza>")
        }
    }
}
