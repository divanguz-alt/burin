package hr.divanguz.burin.model

/** What the sky is doing, reduced from a WMO weather code to what the icons and colours need. */
enum class Kind { CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, SLEET, SNOW, THUNDER;

    val wet: Boolean get() = this == DRIZZLE || this == RAIN || this == SLEET || this == SNOW || this == THUNDER

    companion object {
        fun of(code: Int): Kind = when (code) {
            0 -> CLEAR
            1, 2 -> PARTLY
            3 -> CLOUDY
            45, 48 -> FOG
            51, 53, 55 -> DRIZZLE
            56, 57, 66, 67 -> SLEET
            61, 63, 65, 80, 81, 82 -> RAIN
            71, 73, 75, 77, 85, 86 -> SNOW
            95, 96, 99 -> THUNDER
            else -> CLOUDY
        }

        /**
         * The code a screen should show, given how much actually falls ([mm] in the hour, or the last 15 minutes
         * for the current weather) and the temperature. A wet code under 0.1 mm is not shown as rain or snow:
         * ICON reports "snow grains" (77) in freezing fog with 0.0 mm, ECMWF drizzle at 0.03 mm. Snow becomes fog,
         * the rest cloudy. Rain or drizzle at or below 0 °C is freezing (glaze), so it reads "Ledena kiša".
         */
        fun measured(code: Int, mm: Double?, temp: Double?): Int {
            val kind = of(code)
            if (!kind.wet || kind == THUNDER) return code
            if (mm != null && mm < 0.1) return if (kind == SNOW) 45 else 3
            if (temp != null && temp <= 0.0) return when (code) {
                51, 53, 55 -> 56
                61, 63, 65, 80, 81, 82 -> 66
                else -> code
            }
            return code
        }
    }
}

/** The page colours: one paper per kind of weather, so the screen itself says what it's like outside. */
enum class Scene { RAIN, SUN, NIGHT, SNOW, GREY;

    companion object {
        fun of(kind: Kind, isDay: Boolean): Scene = when {
            !isDay -> NIGHT
            kind == Kind.SNOW -> SNOW
            kind.wet -> RAIN
            kind == Kind.CLOUDY || kind == Kind.FOG -> GREY
            else -> SUN
        }
    }
}

object Words {
    /** Croatian words for a WMO code, as a sentence would start ("Slaba kiša"). */
    fun sky(code: Int, isDay: Boolean = true): String = when (code) {
        0 -> if (isDay) "Sunčano" else "Vedro"
        1 -> if (isDay) "Pretežno sunčano" else "Pretežno vedro"
        2 -> "Djelomično oblačno"
        3 -> "Oblačno"
        45 -> "Magla"
        48 -> "Magla s injem"
        51 -> "Slaba rosulja"
        53 -> "Rosulja"
        55 -> "Jaka rosulja"
        56, 57 -> "Ledena rosulja"
        61 -> "Slaba kiša"
        63 -> "Kiša"
        65 -> "Jaka kiša"
        66, 67 -> "Ledena kiša"
        71 -> "Slab snijeg"
        73 -> "Snijeg"
        75 -> "Jak snijeg"
        77 -> "Zrnati snijeg"
        80 -> "Slabi pljuskovi"
        81 -> "Pljuskovi"
        82 -> "Jaki pljuskovi"
        85, 86 -> "Snježni pljuskovi"
        95 -> "Grmljavina"
        96, 99 -> "Grmljavina s tučom"
        else -> "Oblačno"
    }

    /** "7°", "−2°" with a real minus sign, rounded. */
    fun deg(t: Double): String = deg(Math.round(t).toInt())
    fun deg(t: Int): String = (if (t < 0) "−${-t}" else "$t") + "°"

    /** "0,4" — one decimal with a Croatian comma, no trailing ",0". */
    fun mm(v: Double): String {
        val r = Math.round(v * 10) / 10.0
        return if (r == Math.floor(r)) r.toInt().toString() else r.toString().replace('.', ',')
    }

    /** Wind direction the wind blows from, as Croatian winds are named on the coast. */
    fun windFrom(deg: Int): String = when (((deg % 360) + 360) % 360) {
        in 23..67 -> "SI"
        in 68..112 -> "I"
        in 113..157 -> "JI"
        in 158..202 -> "J"
        in 203..247 -> "JZ"
        in 248..292 -> "Z"
        in 293..337 -> "SZ"
        else -> "S"
    }

    /** European AQI bands. */
    fun aqi(v: Int): String = when {
        v <= 20 -> "dobar"
        v <= 40 -> "prihvatljiv"
        v <= 60 -> "umjeren"
        v <= 80 -> "loš"
        v <= 100 -> "vrlo loš"
        else -> "izrazito loš"
    }

    /** US EPA bands. */
    fun usAqi(v: Int): String = when {
        v <= 50 -> "dobar"
        v <= 100 -> "umjeren"
        v <= 150 -> "nezdrav za osjetljive"
        v <= 200 -> "nezdrav"
        v <= 300 -> "vrlo nezdrav"
        else -> "opasan"
    }

    /** "AQI 158 (EU: 89)": the US index first, the European one beside it; either may be missing. */
    fun aqiPair(us: Int?, eu: Int?): String? = when {
        us != null && eu != null -> "AQI $us (EU: $eu)"
        us != null -> "AQI $us"
        eu != null -> "AQI (EU: $eu)"
        else -> null
    }

    /** The word for the pair: the US scale when there is a US value, else the European one. */
    fun aqiWord(us: Int?, eu: Int?): String? = us?.let { usAqi(it) } ?: eu?.let { aqi(it) }

    fun uv(v: Double): String = when {
        v < 3 -> "nizak"
        v < 6 -> "umjeren"
        v < 8 -> "visok"
        v < 11 -> "vrlo visok"
        else -> "ekstreman"
    }

    /** Pollen grains/m³ to a word; grasses count as high sooner than trees. */
    fun pollen(key: String, v: Double?): String {
        if (v == null || v < 1) return "nema"
        val (low, mid, high) = if (key == "grass") Triple(5.0, 30.0, 80.0) else Triple(10.0, 50.0, 200.0)
        return when {
            v < low -> "niska"
            v < mid -> "umjerena"
            v < high -> "visoka"
            else -> "vrlo visoka"
        }
    }

    fun pollenName(key: String): String = when (key) {
        "alder" -> "Joha"
        "birch" -> "Breza"
        "grass" -> "Trave"
        "mugwort" -> "Pelin"
        "olive" -> "Maslina"
        "ragweed" -> "Ambrozija"
        else -> key
    }

    val DAYS_SHORT = listOf("pon", "uto", "sri", "čet", "pet", "sub", "ned")
    val DAYS = listOf("ponedjeljak", "utorak", "srijeda", "četvrtak", "petak", "subota", "nedjelja")
    val MONTHS_SHORT = listOf("S", "V", "O", "T", "S", "L", "S", "K", "R", "L", "S", "P")
}
