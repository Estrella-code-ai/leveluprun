package com.leveluprun.app.routes

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class SuggestedRoute(
    val name: String,
    val points: List<Pair<Double, Double>>,
    val distanceM: Double,
    /** "loop" = ruta nueva, "history" = una ruta que ya corriste */
    val source: String,
)

/**
 * Propone rutas circulares desde tu posición con la distancia que toca.
 * Usa el enrutador a pie de OpenStreetMap (routing.openstreetmap.de, servidor OSRM de FOSSGIS):
 * coloca 3 puntos en un círculo que pasa por tu posición, calcula la ruta por calles y caminos
 * y ajusta el tamaño del círculo hasta acercarse a la distancia objetivo.
 * Necesita internet solo para generarla; luego la ruta queda guardada en el móvil.
 */
object RouteSuggester {
    private const val BASE = "https://routing.openstreetmap.de/routed-foot/route/v1/driving/"
    private const val EARTH = 6371000.0

    fun destination(lat: Double, lon: Double, bearingDeg: Double, distM: Double): Pair<Double, Double> {
        val d = distM / EARTH
        val b = Math.toRadians(bearingDeg)
        val la = Math.toRadians(lat); val lo = Math.toRadians(lon)
        val la2 = asin(sin(la) * cos(d) + cos(la) * sin(d) * cos(b))
        val lo2 = lo + atan2(sin(b) * sin(d) * cos(la), cos(d) - sin(la) * sin(la2))
        return Math.toDegrees(la2) to Math.toDegrees(lo2)
    }

    private fun request(points: List<Pair<Double, Double>>, userAgent: String): Pair<Double, List<Pair<Double, Double>>>? {
        val coords = points.joinToString(";") { "%.6f,%.6f".format(java.util.Locale.US, it.second, it.first) }
        val url = URL("$BASE$coords?overview=full&geometries=geojson&continue_straight=false")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 12000
        conn.readTimeout = 20000
        conn.setRequestProperty("User-Agent", userAgent)
        return try {
            if (conn.responseCode != 200) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val root = Json.parseToJsonElement(text).jsonObject
            val route = root["routes"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
            val dist = route["distance"]!!.jsonPrimitive.double
            val coordsArr = route["geometry"]!!.jsonObject["coordinates"]!!.jsonArray
            val pts = coordsArr.map { c -> val a = c.jsonArray; a[1].jsonPrimitive.double to a[0].jsonPrimitive.double }
            dist to pts
        } finally {
            conn.disconnect()
        }
    }

    /** Genera hasta 3 rutas circulares en direcciones distintas. Lanza excepción si no hay conexión. */
    suspend fun loops(lat: Double, lon: Double, km: Double, userAgent: String): List<SuggestedRoute> = withContext(Dispatchers.IO) {
        val target = km * 1000
        val out = ArrayList<SuggestedRoute>()
        val names = listOf("Norte", "Este", "Sur", "Oeste")
        var lastError: Exception? = null
        val start = (Math.random() * 90).toInt()
        for (k in 0 until 3) {
            val bearing = (start + k * 120) % 360.0
            var radius = target / (2 * PI) / 1.3
            var best: Pair<Double, List<Pair<Double, Double>>>? = null
            for (attempt in 0 until 3) {
                val center = destination(lat, lon, bearing, radius)
                // tu posición está en el ángulo bearing+180 visto desde el centro
                val wps = listOf(90.0, 180.0, 270.0).map { destination(center.first, center.second, bearing + 180 + it, radius) }
                val r = try {
                    request(listOf(lat to lon) + wps + listOf(lat to lon), userAgent)
                } catch (e: Exception) {
                    lastError = e; null
                } ?: break
                if (best == null || abs(r.first - target) < abs(best.first - target)) best = r
                if (abs(r.first - target) / target < 0.08) break
                radius *= (target / r.first).coerceIn(0.5, 2.0)
                delay(400) // ser amables con el servidor gratuito
            }
            best?.let { (d, pts) ->
                val dir = names[(((bearing + 45) % 360) / 90).toInt()]
                out += SuggestedRoute("Circular hacia el $dir", pts, d, "loop")
            }
            delay(400)
        }
        if (out.isEmpty() && lastError != null) throw lastError!!
        out.sortedBy { abs(it.distanceM - target) }
    }
}
