package dev.yantra.raidos.nav.osm

import dev.yantra.raidos.core.map.Place
import dev.yantra.raidos.core.map.PlaceSearch
import dev.yantra.raidos.core.model.LatLng
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

// shortcut: public community servers with fair-use limits; make the URLs a setting if one goes down or self-host.
private const val PHOTON = "https://photon.komoot.io/api/"
private const val VALHALLA = "https://valhalla1.openstreetmap.de/route"
private const val USER_AGENT = "RaidOS (Android)"
private const val TIMEOUT_MS = 15_000

/** Destination search with Photon, an OSM geocoder that suits search-as-you-type. */
internal object PhotonSearch : PlaceSearch {
    override suspend fun suggest(query: String, near: LatLng?): List<Place> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query, Charsets.UTF_8)
        val bias = near?.let { "&lat=${it.lat}&lon=${it.lng}" }.orEmpty()
        http("$PHOTON?q=$q&limit=5&lang=en$bias")?.let(::parsePhoton).orEmpty()
    }
}

/** Two-wheeler routes from Valhalla's motorcycle profile. */
internal object ValhallaRouter {
    /**
     * Returns:
     *     The route, or null when Valhalla finds none or cannot be reached.
     */
    suspend fun route(from: LatLng, to: LatLng): OsmRoute? = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put(
                "locations",
                org.json.JSONArray()
                    .put(JSONObject().put("lat", from.lat).put("lon", from.lng))
                    .put(JSONObject().put("lat", to.lat).put("lon", to.lng)),
            )
            .put("costing", "motorcycle")
            .put("directions_options", JSONObject().put("units", "kilometers"))
        http(VALHALLA, body.toString())?.let(::parseValhalla)
    }
}

/**
 * Reads a Photon response.
 *
 * Args:
 *     json: GeoJSON feature collection.
 *
 * Returns:
 *     Places with their positions, best first.
 */
internal fun parsePhoton(json: String): List<Place> {
    val features = JSONObject(json).optJSONArray("features") ?: return emptyList()
    return (0 until features.length()).map { i ->
        val f = features.getJSONObject(i)
        val p = f.getJSONObject("properties")
        val c = f.getJSONObject("geometry").getJSONArray("coordinates")
        val title = p.optString("name").ifBlank { p.optString("street") }
        Place(
            id = "osm:${p.optString("osm_type")}${p.optLong("osm_id")}",
            title = title,
            subtitle = listOf("street", "city", "state").map(p::optString)
                .filter { it.isNotBlank() && it != title }
                .joinToString(", ")
                .ifBlank { null },
            position = LatLng(c.getDouble(1), c.getDouble(0)),
        )
    }
}

private fun http(url: String, post: String? = null): String? {
    val c = URL(url).openConnection() as HttpURLConnection
    return try {
        c.connectTimeout = TIMEOUT_MS
        c.readTimeout = TIMEOUT_MS
        c.setRequestProperty("User-Agent", USER_AGENT)
        if (post != null) {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(post.toByteArray()) }
        }
        if (c.responseCode == HttpURLConnection.HTTP_OK) c.inputStream.bufferedReader().use { it.readText() } else null
    } catch (_: java.io.IOException) {
        null
    } finally {
        c.disconnect()
    }
}
