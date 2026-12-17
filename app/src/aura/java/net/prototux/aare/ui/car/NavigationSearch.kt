package net.prototux.aare.ui.car

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.prototux.aare.home.HomeHttp
import org.json.JSONObject

// Search Box results are temporary and stay in the open picker.
internal data class NavPlace(val name: String, val address: String, val longitude: Double, val latitude: Double)

internal fun parsePlaces(body: String): List<NavPlace> {
    val features = JSONObject(body).getJSONArray("features")
    return buildList {
        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val props = feature.optJSONObject("properties") ?: continue
            val name = props.optString("name").trim()
            val point = feature.optJSONObject("geometry") ?: continue
            if (name.isEmpty() || point.optString("type") != "Point") continue
            val xy = point.optJSONArray("coordinates") ?: continue
            val lon = xy.optDouble(0)
            val lat = xy.optDouble(1)
            if (lon !in -180.0..180.0 || lat !in -90.0..90.0) continue
            val address = props.optString("full_address").ifBlank { props.optString("place_formatted") }
            add(NavPlace(name, address, lon, lat))
        }
    }
}

internal suspend fun findPlaces(query: String, origin: String, token: String): List<NavPlace> =
    withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = URL("https://api.mapbox.com/search/searchbox/v1/forward?q=$encoded" +
            "&proximity=$origin&language=en&limit=6&access_token=$token")
        val http = url.openConnection() as HttpURLConnection
        try {
            http.instanceFollowRedirects = false
            http.useCaches = false
            http.connectTimeout = 8_000
            http.readTimeout = 10_000
            if (http.responseCode != 200) throw IOException("Search unavailable")
            parsePlaces(http.inputStream.use { HomeHttp.readCapped(it, 256 * 1024) })
        } finally {
            http.disconnect()
        }
    }
