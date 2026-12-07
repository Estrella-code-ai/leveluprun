package com.leveluprun.app.analysis

import com.leveluprun.app.data.ActivityRecord
import com.leveluprun.app.data.ActivitySummary
import com.leveluprun.app.data.TrackPoint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Punto con distancia y tiempo en movimiento acumulados. */
data class AnalyzedPoint(
    val p: TrackPoint,
    /** Distancia acumulada en metros */
    val dist: Double,
    /** Tiempo en movimiento acumulado en segundos */
    val moving: Double,
    /** Altitud suavizada */
    val altSmooth: Double,
    /** Velocidad suavizada en m/s */
    val speed: Double,
)

data class Split(
    val index: Int,
    val distanceM: Double,
    val timeS: Double,
    val avgHr: Int,
    val elevGain: Double,
    val elevLoss: Double,
) {
    val paceSecPerKm: Double get() = if (distanceM > 0) timeS / (distanceM / 1000.0) else 0.0
}

data class SegmentStats(
    val fromKm: Double,
    val toKm: Double,
    val distanceM: Double,
    val timeS: Double,
    val avgHr: Int,
    val maxHr: Int,
    val elevGain: Double,
    val elevLoss: Double,
) {
    val avgSpeedKmh: Double get() = if (timeS > 0) distanceM / timeS * 3.6 else 0.0
    val paceSecPerKm: Double get() = if (distanceM > 0) timeS / (distanceM / 1000.0) else 0.0
}

data class HrZone(val name: String, val lowBpm: Int, val highBpm: Int, val seconds: Double)

data class BestEffort(val label: String, val distanceM: Double, val timeS: Double)

data class FullAnalysis(
    val points: List<AnalyzedPoint>,
    val distanceM: Double,
    val movingTimeS: Double,
    val elapsedTimeS: Double,
    val elevGain: Double,
    val elevLoss: Double,
    val maxAlt: Double,
    val minAlt: Double,
    val avgHr: Int,
    val maxHr: Int,
    val maxSpeed: Double,
    val splits: List<Split>,
    val bestEfforts: List<BestEffort>,
    val calories: Int,
) {
    val avgSpeedKmh: Double get() = if (movingTimeS > 0) distanceM / movingTimeS * 3.6 else 0.0
    val avgPaceSecPerKm: Double get() = if (distanceM > 0) movingTimeS / (distanceM / 1000.0) else 0.0
}

object Analysis {
    private const val EARTH_R = 6371008.8

    /** Velocidad por debajo de la cual consideramos que estás parado (m/s). */
    const val MOVING_THRESHOLD = 0.5

    fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_R * atan2(sqrt(a), sqrt(1 - a))
    }

    /**
     * Calcula distancia/tiempo acumulados. Las pausas entre segmentos no cuentan
     * como tiempo ni distancia. Un tramo con velocidad < umbral no suma tiempo en movimiento.
     */
    fun analyzePoints(record: ActivityRecord): List<AnalyzedPoint> {
        val out = ArrayList<AnalyzedPoint>()
        var dist = 0.0
        var moving = 0.0
        val altSm = smoothAltitudes(record.segments.flatMap { it.points })
        var idx = 0
        for (seg in record.segments) {
            var prev: TrackPoint? = null
            for (p in seg.points) {
                var speed = 0.0
                if (prev != null) {
                    val d = haversine(prev.lat, prev.lon, p.lat, p.lon)
                    val dt = (p.t - prev.t) / 1000.0
                    if (dt > 0) {
                        speed = d / dt
                        // Descarta saltos imposibles de GPS (> 12 m/s ≈ 43 km/h a pie)
                        if (speed < 12.0) {
                            dist += d
                            if (speed >= MOVING_THRESHOLD || dt <= 2.0 && d > 0.3) moving += dt
                        } else {
                            speed = 0.0
                        }
                    }
                }
                out.add(AnalyzedPoint(p, dist, moving, altSm[idx], speed))
                prev = p
                idx++
            }
        }
        return smoothSpeeds(out)
    }

    private fun smoothSpeeds(pts: List<AnalyzedPoint>, window: Int = 5): List<AnalyzedPoint> {
        if (pts.size < 3) return pts
        return pts.mapIndexed { i, ap ->
            val from = max(0, i - window)
            val to = min(pts.size - 1, i + window)
            val dd = pts[to].dist - pts[from].dist
            val dt = (pts[to].p.t - pts[from].p.t) / 1000.0
            ap.copy(speed = if (dt > 0) dd / dt else 0.0)
        }
    }

    /** Media móvil sobre altitudes para evitar ruido del GPS al calcular desnivel. */
    fun smoothAltitudes(points: List<TrackPoint>, window: Int = 5): DoubleArray {
        val raw = DoubleArray(points.size) { points[it].alt }
        // Rellena huecos con el último valor conocido
        var last = raw.firstOrNull { !it.isNaN() } ?: 0.0
        for (i in raw.indices) {
            if (raw[i].isNaN()) raw[i] = last else last = raw[i]
        }
        val out = DoubleArray(raw.size)
        for (i in raw.indices) {
            val from = max(0, i - window)
            val to = min(raw.size - 1, i + window)
            var s = 0.0
            for (j in from..to) s += raw[j]
            out[i] = s / (to - from + 1)
        }
        return out
    }

    private fun elevation(points: List<AnalyzedPoint>, threshold: Double = 2.0): Pair<Double, Double> {
        if (points.isEmpty()) return 0.0 to 0.0
        var gain = 0.0
        var loss = 0.0
        var ref = points.first().altSmooth
        for (ap in points) {
            val diff = ap.altSmooth - ref
            if (diff >= threshold) {
                gain += diff; ref = ap.altSmooth
            } else if (diff <= -threshold) {
                loss += -diff; ref = ap.altSmooth
            }
        }
        return gain to loss
    }

    /** Interpola el tiempo en movimiento a una distancia dada. */
    fun movingTimeAt(points: List<AnalyzedPoint>, distM: Double): Double {
        if (points.isEmpty()) return 0.0
        if (distM <= points.first().dist) return points.first().moving
        if (distM >= points.last().dist) return points.last().moving
        var lo = 0
        var hi = points.size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) / 2
            if (points[mid].dist < distM) lo = mid else hi = mid
        }
        val a = points[lo]
        val b = points[hi]
        val span = b.dist - a.dist
        if (span <= 0) return a.moving
        val f = (distM - a.dist) / span
        return a.moving + f * (b.moving - a.moving)
    }

    /** Estadísticas de un tramo arbitrario: p. ej. del km 2 al km 4. */
    fun segment(points: List<AnalyzedPoint>, fromKm: Double, toKm: Double): SegmentStats {
        val fromM = fromKm * 1000
        val toM = toKm * 1000
        val inRange = points.filter { it.dist in fromM..toM }
        val t = movingTimeAt(points, toM) - movingTimeAt(points, fromM)
        val realTo = min(toM, points.lastOrNull()?.dist ?: 0.0)
        val hrs = inRange.map { it.p.hr }.filter { it > 0 }
        val (g, l) = elevation(inRange)
        return SegmentStats(
            fromKm = fromKm,
            toKm = toKm,
            distanceM = max(0.0, realTo - fromM),
            timeS = max(0.0, t),
            avgHr = if (hrs.isNotEmpty()) hrs.average().roundToInt() else 0,
            maxHr = hrs.maxOrNull() ?: 0,
            elevGain = g,
            elevLoss = l,
        )
    }

    fun splits(points: List<AnalyzedPoint>, splitM: Double = 1000.0): List<Split> {
        if (points.isEmpty()) return emptyList()
        val total = points.last().dist
        val out = ArrayList<Split>()
        var start = 0.0
        var i = 1
        while (start < total - 1.0) {
            val end = min(start + splitM, total)
            val s = segment(points, start / 1000, end / 1000)
            out.add(Split(i, end - start, s.timeS, s.avgHr, s.elevGain, s.elevLoss))
            start = end
            i++
        }
        return out
    }

    /** Mejor tiempo para cubrir una distancia (ventana deslizante). */
    fun bestEffort(points: List<AnalyzedPoint>, distM: Double): Double? {
        if (points.isEmpty() || points.last().dist < distM) return null
        var best = Double.MAX_VALUE
        var j = 0
        for (i in points.indices) {
            val target = points[i].dist + distM
            while (j < points.size && points[j].dist < target) j++
            if (j >= points.size) break
            val t = movingTimeAt(points, target) - points[i].moving
            if (t in 1.0..best) best = t
        }
        return if (best == Double.MAX_VALUE) null else best
    }

    fun hrZones(points: List<AnalyzedPoint>, maxHr: Int, restHr: Int): List<HrZone> {
        // Zonas por reserva de frecuencia cardiaca (Karvonen)
        val reserve = maxHr - restHr
        val bounds = listOf(0.5, 0.6, 0.7, 0.8, 0.9, 1.0).map { (restHr + reserve * it).roundToInt() }
        val names = listOf("Z1 Recuperación", "Z2 Base aeróbica", "Z3 Tempo", "Z4 Umbral", "Z5 VO2máx")
        val secs = DoubleArray(5)
        for (k in 1 until points.size) {
            val hr = points[k].p.hr
            if (hr <= 0) continue
            val dt = (points[k].p.t - points[k - 1].p.t) / 1000.0
            if (dt <= 0 || dt > 30) continue
            val z = when {
                hr < bounds[1] -> 0
                hr < bounds[2] -> 1
                hr < bounds[3] -> 2
                hr < bounds[4] -> 3
                else -> 4
            }
            secs[z] += dt
        }
        return (0 until 5).map { HrZone(names[it], bounds[it], bounds[it + 1], secs[it]) }
    }

    fun full(record: ActivityRecord, weightKg: Double): FullAnalysis {
        val pts = analyzePoints(record)
        val all = record.segments.flatMap { it.points }
        val (g, l) = elevation(pts)
        val hrs = all.map { it.hr }.filter { it > 0 }
        val alts = pts.map { it.altSmooth }
        val distance = pts.lastOrNull()?.dist ?: 0.0
        val moving = pts.lastOrNull()?.moving ?: 0.0
        val elapsed = (record.endTime - record.startTime) / 1000.0
        val efforts = listOf(
            "400 m" to 400.0, "1 km" to 1000.0, "1 milla" to 1609.34, "5 km" to 5000.0,
            "10 km" to 10000.0, "21,1 km" to 21097.5, "42,2 km" to 42195.0,
        ).mapNotNull { (label, d) -> bestEffort(pts, d)?.let { BestEffort(label, d, it) } }
        // Calorías ≈ MET × kg × horas
        val kcal = (record.type.met * weightKg * (moving / 3600.0)).roundToInt()
        return FullAnalysis(
            points = pts,
            distanceM = distance,
            movingTimeS = moving,
            elapsedTimeS = elapsed,
            elevGain = g,
            elevLoss = l,
            maxAlt = alts.maxOrNull() ?: 0.0,
            minAlt = alts.minOrNull() ?: 0.0,
            avgHr = if (hrs.isNotEmpty()) hrs.average().roundToInt() else 0,
            maxHr = hrs.maxOrNull() ?: 0,
            maxSpeed = pts.maxOfOrNull { it.speed } ?: 0.0,
            splits = splits(pts),
            bestEfforts = efforts,
            calories = kcal,
        )
    }

    fun summary(record: ActivityRecord): ActivitySummary {
        val pts = analyzePoints(record)
        val (g, _) = elevation(pts)
        val hrs = record.segments.flatMap { it.points }.map { it.hr }.filter { it > 0 }
        return ActivitySummary(
            id = record.id,
            type = record.type,
            name = record.name,
            startTime = record.startTime,
            distanceM = pts.lastOrNull()?.dist ?: 0.0,
            movingTimeS = (pts.lastOrNull()?.moving ?: 0.0).toLong(),
            elapsedTimeS = (record.endTime - record.startTime) / 1000,
            elevationGainM = g,
            avgHr = if (hrs.isNotEmpty()) hrs.average().roundToInt() else 0,
            source = record.source,
            xpAwarded = record.xpAwarded,
        )
    }

    /** Distancia total rápida (sin suavizado) para métricas en vivo. */
    fun quickDistance(points: List<TrackPoint>): Double {
        var d = 0.0
        for (i in 1 until points.size) {
            val step = haversine(points[i - 1].lat, points[i - 1].lon, points[i].lat, points[i].lon)
            val dt = (points[i].t - points[i - 1].t) / 1000.0
            if (dt > 0 && step / dt < 12.0) d += step
        }
        return d
    }
}

object Fmt {
    fun duration(seconds: Double): String = duration(seconds.toLong())

    fun duration(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun pace(secPerKm: Double): String {
        if (secPerKm <= 0 || secPerKm.isNaN() || secPerKm.isInfinite() || secPerKm > 3600) return "--:--"
        val total = secPerKm.roundToInt()
        return "%d:%02d".format(total / 60, total % 60)
    }

    fun km(meters: Double): String = "%.2f".format(meters / 1000.0)

    fun speedKmh(ms: Double): String = "%.1f".format(ms * 3.6)

    fun signed(v: Double): String = if (abs(v) < 0.5) "0" else "%.0f".format(v)
}
