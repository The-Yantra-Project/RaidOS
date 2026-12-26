package dev.yantra.raidos.nav.google

import android.content.Context
import android.content.pm.PackageManager
import dev.yantra.raidos.core.map.Place
import dev.yantra.raidos.core.map.PlaceSearch
import dev.yantra.raidos.core.model.LatLng
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val AUTOCOMPLETE = "https://places.googleapis.com/v1/places:autocomplete"
private const val BIAS_RADIUS_M = 50_000.0

/**
 * Places Autocomplete (New) over REST, so the module carries no Places SDK.
 *
 * Results keep only the place ID and its display text, as Google's terms allow.
 */
internal class GooglePlaceSearch(private val context: Context, private val key: String) : PlaceSearch {
    // shortcut: one token for the provider's lifetime; use one per search once per-session billing matters.
    private val session = UUID.randomUUID().toString()
    private val cert by lazy { signingSha1(context) }

    override suspend fun suggest(query: String, near: LatLng?): List<Place> = withContext(Dispatchers.IO) {
        val body = JSONObject().put("input", query).put("sessionToken", session)
        near?.let {
            val center = JSONObject().put("latitude", it.lat).put("longitude", it.lng)
            body.put(
                "locationBias",
                JSONObject().put("circle", JSONObject().put("center", center).put("radius", BIAS_RADIUS_M)),
            )
        }
        val http = URL(AUTOCOMPLETE).openConnection() as HttpURLConnection
        try {
            http.requestMethod = "POST"
            http.doOutput = true
            http.setRequestProperty("Content-Type", "application/json")
            http.setRequestProperty("X-Goog-Api-Key", key)
            // Lets the key stay restricted to this app in Cloud Console.
            http.setRequestProperty("X-Android-Package", context.packageName)
            cert?.let { http.setRequestProperty("X-Android-Cert", it) }
            http.outputStream.use { it.write(body.toString().toByteArray()) }
            if (http.responseCode != HttpURLConnection.HTTP_OK) return@withContext emptyList()
            parseSuggestions(http.inputStream.bufferedReader().use { it.readText() })
        } finally {
            http.disconnect()
        }
    }
}

/**
 * Reads an autocomplete response.
 *
 * Args:
 *     json: Response body.
 *
 * Returns:
 *     Place predictions in Google's order; query predictions are skipped.
 */
internal fun parseSuggestions(json: String): List<Place> {
    val list = JSONObject(json).optJSONArray("suggestions") ?: JSONArray()
    return (0 until list.length()).mapNotNull { i ->
        val p = list.getJSONObject(i).optJSONObject("placePrediction") ?: return@mapNotNull null
        val format = p.optJSONObject("structuredFormat")
        Place(
            id = p.getString("placeId"),
            title = format?.optJSONObject("mainText")?.optString("text")
                ?: p.optJSONObject("text")?.optString("text").orEmpty(),
            subtitle = format?.optJSONObject("secondaryText")?.optString("text"),
            position = null,
        )
    }
}

private fun signingSha1(context: Context): String? {
    val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    val cert = info.signingInfo?.apkContentsSigners?.firstOrNull() ?: return null
    return MessageDigest.getInstance("SHA-1").digest(cert.toByteArray()).joinToString("") { "%02X".format(it) }
}
