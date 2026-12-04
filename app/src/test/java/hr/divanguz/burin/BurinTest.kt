package hr.divanguz.burin

import hr.divanguz.burin.data.AirQuality
import hr.divanguz.burin.data.DhmzWarnings
import hr.divanguz.burin.data.OpenMeteo
import hr.divanguz.burin.data.PlaceSearch
import hr.divanguz.burin.data.RainViewer
import hr.divanguz.burin.data.XmlParsers
import hr.divanguz.burin.model.Kind
import hr.divanguz.burin.model.Oklch
import hr.divanguz.burin.model.Palettes
import hr.divanguz.burin.model.Scene
import hr.divanguz.burin.model.Story
import hr.divanguz.burin.model.Words
import hr.divanguz.burin.ui.aheadSentence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.time.LocalDateTime

class BurinTest {
    @Before
    fun xml() { XmlParsers.factory = { KXmlParser() } }

    @Test
    fun parsesForecastFromTheCurrentHour() {
        val f = OpenMeteo.parse(Fixtures.forecast(quarterRain = { 0.0 }))
        assertEquals("2026-03-10T13:00", f.hours.first().time)
        assertEquals(10, f.days.size)
        assertEquals("2026-03-10T13:15", f.quarters.first().time)
        assertEquals(48, f.quarters.size)
        assertEquals(225, f.current.windDir)
        assertTrue(f.current.isDay)
    }

    @Test
    fun dryDayTellsSunsetAndFrost() {
        val f = OpenMeteo.parse(Fixtures.forecast(hourTemp = { if (it.hour in 0..6 && it.dayOfMonth == 11) -2.0 else 6.0 }))
        val p = Story.today(f)
        assertEquals("", p.highlight)
        assertEquals("Sunčano i suho. ", p.lead)
        assertTrue(p.tail, p.tail.startsWith("Sunce zalazi u 17:55, noću mraz do −2°."))
    }

    @Test
    fun rainLaterGetsStartPeakAndEnd() {
        val start = LocalDateTime.of(2026, 3, 10, 14, 30)
        val f = OpenMeteo.parse(
            Fixtures.forecast(
                code = 3,
                quarterRain = { t ->
                    when {
                        t.isBefore(start) -> 0.0
                        t.isBefore(start.plusMinutes(30)) -> 0.2
                        t.isBefore(start.plusMinutes(45)) -> 0.9
                        t.isBefore(start.plusMinutes(90)) -> 0.3
                        else -> 0.0
                    }
                },
            ),
        )
        val p = Story.today(f)
        assertEquals("Oblačno. ", p.lead)
        assertEquals("Kiša od 14:30", p.highlight)
        assertEquals(", najjača oko 15\u00A0h, prestaje oko 16:00.", p.tail)
    }

    @Test
    fun rainingNowSaysWhenItStops() {
        val f = OpenMeteo.parse(
            Fixtures.forecast(code = 61, precipNow = 0.4, quarterRain = { t -> if (t.dayOfMonth == 10 && t.hour < 15) 0.3 else 0.0 }),
        )
        val p = Story.today(f)
        assertEquals("Kiša pada", p.highlight)
        assertEquals(", prestaje oko 15:00.", p.tail)
    }

    @Test
    fun snowIsCalledSnow() {
        val f = OpenMeteo.parse(Fixtures.forecast(code = 73, hourCode = { 73 }, hourRain = { t -> if (t.hour >= 16) 1.2 else 0.0 }, quarterRain = { t -> if (t.hour >= 16) 0.3 else 0.0 }))
        assertEquals("Snijeg od 16:00", Story.today(f).highlight)
    }

    @Test
    fun nightTellsTheColdestHourAndTomorrow() {
        val now = LocalDateTime.of(2026, 3, 10, 22, 0)
        val f = OpenMeteo.parse(
            Fixtures.forecast(now = now, isDay = false, hourTemp = { if (it.dayOfMonth == 11 && it.hour == 6) -3.0 else 2.0 }),
        )
        val p = Story.today(f)
        assertEquals("Vedro i mirno. ", p.lead)
        assertEquals("Do jutra mraz, najniže −3° oko 6\u00A0h. Sutra pretežno sunčano, do 12°.", p.tail)
    }

    @Test
    fun nextRainyDayIsNamed() {
        // 10 March 2026 is a Tuesday; the 12th a Thursday.
        val f = OpenMeteo.parse(Fixtures.forecast(dayCodes = List(10) { if (it == 2) 63 else 1 }, dayPops = List(10) { if (it == 2) 80 else 0 }))
        assertTrue(Story.today(f).tail.endsWith("Kiša u četvrtak."))
    }

    @Test
    fun strongGustsAreMentioned() {
        val f = OpenMeteo.parse(Fixtures.forecast(gusts = 64.0))
        assertTrue(Story.today(f).tail.endsWith("Udari vjetra do 64\u00A0km/h."))
    }

    @Test
    fun scenesFollowTheSky() {
        assertEquals(Scene.RAIN, Scene.of(Kind.of(63), true))
        assertEquals(Scene.SUN, Scene.of(Kind.of(1), true))
        assertEquals(Scene.GREY, Scene.of(Kind.of(45), true))
        assertEquals(Scene.SNOW, Scene.of(Kind.of(73), true))
        assertEquals(Scene.NIGHT, Scene.of(Kind.of(63), false))
    }

    @Test
    fun palettesKeepTheirTextReadable() {
        Scene.entries.forEach { s ->
            val p = Palettes.of(s)
            assertTrue("$s ink", Oklch.contrast(p.ink, p.paper) >= 7.0)
            assertTrue("$s ink2 ${Oklch.contrast(p.ink2, p.paper)}", Oklch.contrast(p.ink2, p.paper) >= 4.5)
            assertTrue("$s rain", Oklch.contrast(p.rain, p.paper) >= 4.5)
            assertTrue("$s accent", Oklch.contrast(p.accent, p.paper) >= 4.5)
        }
    }

    @Test
    fun oklchEndsAreWhiteAndBlack() {
        assertEquals(0xFFFFFFFF.toInt(), Oklch.argb(100.0, 0.0, 0.0))
        assertEquals(0xFF000000.toInt(), Oklch.argb(0.0, 0.0, 0.0))
    }

    @Test
    fun wordsFormatNumbers() {
        assertEquals("−2°", Words.deg(-2.4))
        assertEquals("7°", Words.deg(6.6))
        assertEquals("0,4", Words.mm(0.43))
        assertEquals("2", Words.mm(2.0))
        assertEquals("JZ", Words.windFrom(225))
        assertEquals("S", Words.windFrom(359))
        assertEquals("prihvatljiv", Words.aqi(32))
    }

    @Test
    fun warningsMatchTheCounty() {
        val alerts = DhmzWarnings.parse(Fixtures.CAP)
        assertEquals(2, alerts.size) // the Croatian block, both areas; the green one is left out
        assertEquals(1, alerts.first().warning.type)
        assertEquals("jak vjetar", alerts.first().warning.typeName)
        assertEquals("Udari vjetra do 75 km/h.", alerts.first().warning.description)
        assertTrue(DhmzWarnings.matches("Primjer-sjeverna županija", "Primjer-sjeverna"))
        assertTrue(DhmzWarnings.matches("Grad Primjer", "Grad Primjer"))
        assertTrue(!DhmzWarnings.matches("Primjer-južna županija", "Primjer-sjeverna"))
    }

    @Test
    fun parsesPlaceSearch() {
        val r = PlaceSearch.parse(
            """{"results":[{"id":1,"name":"Mjesto","latitude":45.1,"longitude":15.2,"country_code":"HR","country":"Hrvatska","admin1":"Primjer-sjeverna"},
               {"id":2,"name":"Mjesto","latitude":45.1001,"longitude":15.2001,"country_code":"HR"}]}""",
        )
        assertEquals(1, r.size)
        assertEquals("HR", r[0].countryCode)
        assertEquals("Primjer-sjeverna", r[0].admin)
        assertEquals(0, PlaceSearch.parse("{\"generationtime_ms\":0.1}").size)
    }

    @Test
    fun parsesRadarFrames() {
        val f = RainViewer.parse("""{"host":"https://tiles.example","radar":{"past":[{"time":200,"path":"/v2/radar/b"},{"time":100,"path":"/v2/radar/a"}],"nowcast":[]}}""")
        assertEquals(listOf(100L, 200L), f.map { it.time })
        assertEquals("https://tiles.example/v2/radar/a/256/{z}/{x}/{y}/2/1_1.png", f[0].tiles)
    }

    @Test
    fun parsesAirAndPollen() {
        val times = (0 until 96).map { LocalDateTime.of(2026, 3, 10, 0, 0).plusHours(it.toLong()).toString() }
        fun arr(xs: List<Any?>) = xs.joinToString(",", "[", "]") { if (it is String) "\"$it\"" else it.toString() }
        val body = """{"current":{"time":"2026-03-10T13:00","european_aqi":32,"us_aqi":158,"pm2_5":9.0,"pm10":16.0,"nitrogen_dioxide":28.0,"ozone":50.0,"uv_index":1.0,
            "alder_pollen":4.0,"birch_pollen":0.0,"grass_pollen":null,"mugwort_pollen":null,"olive_pollen":null,"ragweed_pollen":null},
            "hourly":{"time":${arr(times)},"european_aqi":${arr(times.indices.map { if (it == 19) 45 else 30 })},"us_aqi":${arr(times.indices.map { if (it == 19) 170 else 100 })},
            "pm2_5":${arr(times.map { 9.0 })},"pm10":${arr(times.map { 16.0 })},"nitrogen_dioxide":${arr(times.map { 28.0 })},
            "alder_pollen":${arr(times.indices.map { (it % 24).toDouble() })},"birch_pollen":${arr(times.map { 0.0 })},
            "grass_pollen":${arr(times.map { null })},"mugwort_pollen":${arr(times.map { null })},"olive_pollen":${arr(times.map { null })},"ragweed_pollen":${arr(times.map { null })}}}"""
        val a = AirQuality.parse(body)
        assertEquals(32, a.aqi)
        assertEquals(45, a.aqiPeak)
        assertEquals(158, a.usAqi)
        assertEquals(170, a.usAqiPeak)
        assertEquals("AQI 158 (EU: 32)", Words.aqiPair(a.usAqi, a.aqi))
        assertEquals("nezdrav", Words.aqiWord(a.usAqi, a.aqi))
        assertEquals("AQI (EU: 89)", Words.aqiPair(null, 89))
        assertEquals("2026-03-10T19:00", a.aqiPeakTime)
        assertEquals(listOf("alder", "birch"), a.pollen.map { it.key })
        assertEquals(23.0, a.pollen[0].days[0]!!, 0.0)
        assertEquals("niska", Words.pollen("alder", 4.0))
    }

    @Test
    fun aheadSentences() {
        val t0 = LocalDateTime.of(2026, 3, 10, 13, 15)
        val q = (0 until 8).map { t0.plusMinutes(15L * it) to listOf(0.0, 0.0, 0.1, 0.4, 0.2, 0.0, 0.0, 0.0)[it] }
        assertEquals("Kiša od 13:45, najjača oko 14:00, prestaje oko 14:30.", aheadSentence(q, 2))
        assertEquals("Suho idućih 2 sata.", aheadSentence(q.map { it.first to 0.0 }, 2))
    }
}
