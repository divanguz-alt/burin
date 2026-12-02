package hr.divanguz.burin.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One HTTP client for every public API the app reads (all https, none needs a key). */
object Http {
    const val USER_AGENT = "Burin/1 (Android weather app; github.com/divanguz-alt/burin)"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun get(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} from ${req.url.host}")
            return resp.body.string()
        }
    }

    val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
}

// Small helpers for reading loosely typed JSON without a class per response.
internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject
internal fun JsonObject?.o(key: String): JsonObject? = this?.get(key) as? JsonObject
internal fun JsonObject?.arr(key: String): JsonArray? = this?.get(key) as? JsonArray
internal fun JsonObject?.str(key: String): String? = (this?.get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
internal fun JsonObject?.dbl(key: String): Double? = (this?.get(key) as? JsonPrimitive)?.doubleOrNull
internal fun JsonObject?.int(key: String): Int? = (this?.get(key) as? JsonPrimitive)?.let { it.intOrNull ?: it.doubleOrNull?.toInt() }
internal fun JsonArray?.dbls(): List<Double?> = this?.map { (it as? JsonPrimitive)?.doubleOrNull }.orEmpty()
internal fun JsonArray?.ints(): List<Int?> = this?.map { (it as? JsonPrimitive)?.let { p -> p.intOrNull ?: p.doubleOrNull?.toInt() } }.orEmpty()
internal fun JsonArray?.strs(): List<String> = this?.map { (it as? JsonPrimitive)?.contentOrNull.orEmpty() }.orEmpty()
