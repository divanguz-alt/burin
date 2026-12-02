package hr.divanguz.burin.data

import kotlinx.serialization.json.JsonObject

/** One past radar picture from RainViewer: when it was taken and its tile URL template. */
data class RadarFrame(val time: Long, val tiles: String)

/**
 * RainViewer's public radar mosaic: the last two hours in 10-minute frames. Its own nowcast was
 * switched off, so the forward look comes from Open-Meteo's 15-minute rain forecast instead.
 * Free tiles go up to zoom 7; the map over-zooms them.
 */
object RainViewer {
    const val URL = "https://api.rainviewer.com/public/weather-maps.json"
    const val MAX_ZOOM = 7

    fun fetch(): List<RadarFrame> = parse(Http.get(URL))

    fun parse(body: String): List<RadarFrame> {
        val root = Http.json.parseToJsonElement(body) as JsonObject
        val host = root.str("host") ?: "https://tilecache.rainviewer.com"
        return root.o("radar").arr("past").orEmpty().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val time = o.int("time")?.toLong() ?: return@mapNotNull null
            val path = o.str("path") ?: return@mapNotNull null
            // 256 px tiles, colour scheme 2 (blue, light to dark), smoothed, snow shown separately.
            RadarFrame(time, "$host$path/256/{z}/{x}/{y}/2/1_1.png")
        }.sortedBy { it.time }
    }
}
