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
    /** Where the forecast came from, as shown ("DHMZ (7h)", "Prosjek 3"). */
    val source: String = "Open-Meteo",
    /** [SourceChoice.key] it was fetched for. */
    val sourceKey: String = "OPEN_METEO",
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

    /** Show the European air index first instead of the US AQI (tap on the Health page). */
    var euAqi: Boolean
        get() = prefs.getBoolean("aqi_eu", false)
        set(v) = prefs.edit().putBoolean("aqi_eu", v).apply()

    var lastPlaceKey: String?
        get() = prefs.getString("last_place", null)
        set(v) = prefs.edit().putString("last_place", v).apply()

    /** Settings → Izvor prognoze. */
    var source: SourceChoice
        get() = SourceChoice(
            single = Source.from(prefs.getString("source", null)),
            average = prefs.getBoolean("source_average", false),
            chosen = prefs.getStringSet("source_chosen", null)?.map { Source.from(it) }?.toSet()
                ?: setOf(Source.OPEN_METEO, Source.MET_NO, Source.DHMZ),
        )
        set(v) = prefs.edit()
            .putString("source", v.single.name)
            .putBoolean("source_average", v.average)
            .putStringSet("source_chosen", v.chosen.map { it.name }.toSet())
            .apply()

    fun cached(place: Place): Report? = runCatching {
        json.decodeFromString(Report.serializer(), File(dir, place.key + ".json").readText())
    }.getOrNull()

    private fun save(r: Report) = runCatching {
        val f = File(dir, r.place.key + ".json")
        val tmp = File(dir, r.place.key + ".tmp")
        tmp.writeText(json.encodeToString(Report.serializer(), r))
        tmp.renameTo(f)
    }

    /** What every source says right now for [place] (Settings → Izvor prognoze). */
    suspend fun compare(place: Place): Map<Source, Result<Pair<Forecast, String?>?>> = withContext(Dispatchers.IO) {
        val base = runCatching { OpenMeteo.fetch(place.lat, place.lon) }
        coroutineScope {
            Source.entries.associateWith { s ->
                async { base.mapCatching { b -> Sources.one(place, b, s, File(app.cacheDir, "dhmz_7d.xml")) } }
            }.mapValues { it.value.await() }
        }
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
        val choice = source
        cached(place)?.takeIf { System.currentTimeMillis() - it.fetchedAt < maxAgeMs && it.place.name == place.name && it.sourceKey == choice.key }
            ?.let { return@withContext it }
        coroutineScope {
            val forecast = async { Sources.fetch(place, OpenMeteo.fetch(place.lat, place.lon), choice, File(app.cacheDir, "dhmz_7d.xml")) }
            val air = async { runCatching { AirQuality.fetch(place.lat, place.lon) }.getOrNull() }
            val warnings = async {
                if (place.countryCode == "HR") runCatching { DhmzWarnings.forCounty(place.admin) }.getOrDefault(emptyList()) else emptyList()
            }
            val f = forecast.await()
            Report(place, System.currentTimeMillis(), f.forecast, air.await(), warnings.await(), f.label, choice.key).also { save(it) }
        }
    }
}
