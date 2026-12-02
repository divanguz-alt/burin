package hr.divanguz.burin.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume

/** A place to forecast for: a search result, a favourite, or where the phone is ("here"). */
@Serializable
data class Place(
    val name: String,
    /** County or region, as the geocoder names it. */
    val admin: String = "",
    val country: String = "",
    val countryCode: String = "",
    val lat: Double,
    val lon: Double,
    val here: Boolean = false,
) {
    /** Two places closer than ~1 km are the same place. */
    val key: String get() = String.format(Locale.US, "%.2f,%.2f", lat, lon)

    fun same(other: Place) = key == other.key
}

/** Open-Meteo's free geocoder (GeoNames), answered in Croatian where names exist. */
object PlaceSearch {
    fun url(query: String) =
        "https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(query.trim(), "UTF-8")}&count=12&language=hr&format=json"

    fun search(query: String): List<Place> = if (query.trim().length < 2) emptyList() else parse(Http.get(url(query)))

    fun parse(body: String): List<Place> {
        val root = Http.json.parseToJsonElement(body) as JsonObject
        return root.arr("results").orEmpty().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            Place(
                name = o.str("name") ?: return@mapNotNull null,
                admin = o.str("admin1").orEmpty(),
                country = o.str("country").orEmpty(),
                countryCode = o.str("country_code").orEmpty().uppercase(),
                lat = o.dbl("latitude") ?: return@mapNotNull null,
                lon = o.dbl("longitude") ?: return@mapNotNull null,
            )
        }.distinctBy { it.key }
    }
}

/** Where the phone is, named by the system geocoder. Needs coarse location permission. */
object Here {
    @SuppressLint("MissingPermission")
    suspend fun locate(context: Context): Place? {
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        val recent = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time < 30 * 60_000L }.maxByOrNull { it.time }
        if (recent != null) return name(context, recent.latitude, recent.longitude)
        val fresh = providers.firstNotNullOfOrNull { p ->
            withTimeoutOrNull(8_000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val cancel = CancellationSignal()
                    cont.invokeOnCancellation { cancel.cancel() }
                    runCatching {
                        lm.getCurrentLocation(p, cancel, context.mainExecutor) { loc -> if (cont.isActive) cont.resume(loc) }
                    }.onFailure { if (cont.isActive) cont.resume(null) }
                }
            }
        }
        val loc = fresh ?: providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
            ?: return null
        return name(context, loc.latitude, loc.longitude)
    }

    @Suppress("DEPRECATION") // blocking call on an IO thread; the listener overload needs API 33
    suspend fun name(context: Context, lat: Double, lon: Double): Place = withContext(Dispatchers.IO) {
        val a = runCatching {
            if (Geocoder.isPresent()) Geocoder(context, Locale.forLanguageTag("hr")).getFromLocation(lat, lon, 1)?.firstOrNull() else null
        }.getOrNull()
        Place(
            name = a?.locality ?: a?.subAdminArea ?: a?.adminArea ?: String.format(Locale.US, "%.2f°, %.2f°", lat, lon),
            admin = a?.adminArea.orEmpty(),
            country = a?.countryName.orEmpty(),
            countryCode = a?.countryCode.orEmpty().uppercase(),
            lat = lat,
            lon = lon,
            here = true,
        )
    }
}
