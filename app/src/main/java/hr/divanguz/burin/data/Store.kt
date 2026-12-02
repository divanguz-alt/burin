package hr.divanguz.burin.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/** Everything shown for one place, fetched together and kept on disk so the app opens instantly and offline. */
@Serializable
data class Report(
    val place: Place,
    val fetchedAt: Long,
    val forecast: Forecast,
    val air: Air? = null,
    val warnings: List<Warning> = emptyList(),
)

/** Favourites, the last known "here", and the reports cache. */
class Store(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("burin", Context.MODE_PRIVATE)
    private val json = Http.json
    private val dir = File(app.filesDir, "reports").apply { mkdirs() }

    var favourites: List<Place>
        get() = prefs.getString("favourites", null)
            ?.let { runCatching { json.decodeFromString(ListSerializer(Place.serializer()), it) }.getOrNull() }
            .orEmpty()
        set(v) = prefs.edit().putString("favourites", json.encodeToString(ListSerializer(Place.serializer()), v)).apply()

    var here: Place?
        get() = prefs.getString("here", null)?.let { runCatching { json.decodeFromString(Place.serializer(), it) }.getOrNull() }
        set(v) = prefs.edit().apply { if (v == null) remove("here") else putString("here", json.encodeToString(Place.serializer(), v)) }.apply()

    /** False once the user said no to location; the app then works from favourites only. */
    var useLocation: Boolean
        get() = prefs.getBoolean("use_location", true)
        set(v) = prefs.edit().putBoolean("use_location", v).apply()

    var lastPlaceKey: String?
        get() = prefs.getString("last_place", null)
        set(v) = prefs.edit().putString("last_place", v).apply()

    fun cached(place: Place): Report? = runCatching {
        json.decodeFromString(Report.serializer(), File(dir, place.key + ".json").readText())
    }.getOrNull()

    private fun save(r: Report) = runCatching {
        val f = File(dir, r.place.key + ".json")
        val tmp = File(dir, r.place.key + ".tmp")
        tmp.writeText(json.encodeToString(Report.serializer(), r))
        tmp.renameTo(f)
    }

    /** Drops cached reports of places that are neither here nor a favourite. */
    fun prune() {
        val keep = (favourites + listOfNotNull(here)).map { it.key + ".json" }.toSet()
        dir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
    }

    /**
     * A fresh report for [place]: the cached one if younger than [maxAgeMs], else a new fetch. The
     * forecast must come; air quality and warnings are left out when they fail.
     */
    suspend fun report(place: Place, maxAgeMs: Long = 10 * 60_000L): Report = withContext(Dispatchers.IO) {
        cached(place)?.takeIf { System.currentTimeMillis() - it.fetchedAt < maxAgeMs && it.place.name == place.name }?.let { return@withContext it }
        coroutineScope {
            val forecast = async { OpenMeteo.fetch(place.lat, place.lon) }
            val air = async { runCatching { AirQuality.fetch(place.lat, place.lon) }.getOrNull() }
            val warnings = async {
                if (place.countryCode == "HR") runCatching { DhmzWarnings.forCounty(place.admin) }.getOrDefault(emptyList()) else emptyList()
            }
            Report(place, System.currentTimeMillis(), forecast.await(), air.await(), warnings.await()).also { save(it) }
        }
    }
}
