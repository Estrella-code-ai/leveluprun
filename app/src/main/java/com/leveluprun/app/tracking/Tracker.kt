package com.leveluprun.app.tracking

import android.location.Location
import com.leveluprun.app.analysis.Analysis
import com.leveluprun.app.data.ActivityRecord
import com.leveluprun.app.data.ActivityType
import com.leveluprun.app.data.TrackPoint
import com.leveluprun.app.data.TrackSegment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

enum class RecStatus { IDLE, RECORDING, PAUSED }

data class LiveState(
    val status: RecStatus = RecStatus.IDLE,
    val type: ActivityType = ActivityType.RUN,
    val startTime: Long = 0,
    val segments: List<List<TrackPoint>> = emptyList(),
    val distanceM: Double = 0.0,
    /** Tiempo activo (sin pausas) en segundos */
    val activeSeconds: Long = 0,
    val autoPaused: Boolean = false,
    val currentSpeed: Double = 0.0,
    val lastLat: Double? = null,
    val lastLon: Double? = null,
    val accuracy: Float = 0f,
    val altitude: Double = Double.NaN,
    val elevGain: Double = 0.0,
    val hr: Int = 0,
    val gpsFix: Boolean = false,
    /** Tiempo y distancia al inicio del km/vuelta actual para calcular su ritmo */
    val lapStartSeconds: Long = 0,
    val lapStartDistance: Double = 0.0,
    val lastLapPace: Double = 0.0,
    /** Distancia objetivo de la sesión en metros (0 = libre) */
    val targetM: Double = 0.0,
    val targetReached: Boolean = false,
    /** Ritmo objetivo del día (s/km, 0 = ninguno) */
    val paceGoal: Int = 0,
    /** Entrenamiento guiado en curso */
    val workout: WorkoutLive? = null,
    /** Ida y vuelta: avisar de dar la vuelta a mitad de la distancia objetivo */
    val outAndBack: Boolean = false,
    val turnedAround: Boolean = false,
) {
    val avgPace: Double get() = if (distanceM > 10) activeSeconds / (distanceM / 1000.0) else 0.0
    val currentPace: Double get() = if (currentSpeed > 0.3) 1000.0 / currentSpeed else 0.0
    val lapPace: Double get() {
        val d = distanceM - lapStartDistance
        return if (d > 20) (activeSeconds - lapStartSeconds) / (d / 1000.0) else 0.0
    }
    val pointCount: Int get() = segments.sumOf { it.size }
}

/** Estado de la grabación en curso (vive mientras el servicio en primer plano está activo). */
class Tracker {
    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state.asStateFlow()

    private var stillSince = 0L
    private var lastAltRef = Double.NaN
    private val recentSpeeds = ArrayDeque<Pair<Long, Double>>()

    var autoPauseEnabled = true

    /** Objetivo elegido antes de empezar (desde la sesión del día). */
    var pendingTargetM: Double = 0.0
    /** Entrenamiento guiado y ritmos elegidos antes de empezar */
    var pendingWorkout: com.leveluprun.app.training.Workout? = null
    var pendingPaces: com.leveluprun.app.training.PaceSet? = null
    var pendingPaceGoal: Int = 0
    var pendingOutAndBack: Boolean = false
    /** Ruta propuesta que se dibuja en el mapa mientras corres */
    private val _guide = MutableStateFlow<List<Pair<Double, Double>>>(emptyList())
    val guide: StateFlow<List<Pair<Double, Double>>> = _guide.asStateFlow()
    fun setGuide(points: List<Pair<Double, Double>>) { _guide.value = points }

    private var coach: WorkoutCoach? = null
    private var coachClock = 0

    fun start(type: ActivityType) {
        _state.value = LiveState(
            status = RecStatus.RECORDING, type = type, startTime = System.currentTimeMillis(),
            targetM = pendingTargetM,
            paceGoal = pendingPaceGoal,
            outAndBack = pendingOutAndBack && pendingTargetM > 0,
            segments = listOf(emptyList()),
            lastLat = _state.value.lastLat, lastLon = _state.value.lastLon,
        )
        lastAltRef = Double.NaN
        recentSpeeds.clear()
        coach = pendingWorkout?.let { WorkoutCoach(it, pendingPaces) }
        coachClock = 0
    }

    fun pause() {
        if (_state.value.status == RecStatus.RECORDING) _state.value = _state.value.copy(status = RecStatus.PAUSED)
    }

    fun resume() {
        val s = _state.value
        if (s.status == RecStatus.PAUSED) {
            _state.value = s.copy(status = RecStatus.RECORDING, segments = s.segments + listOf(emptyList()), autoPaused = false)
        }
    }

    fun reset() {
        pendingTargetM = 0.0
        pendingWorkout = null
        pendingPaces = null
        pendingPaceGoal = 0
        pendingOutAndBack = false
        coach = null
        _state.value = LiveState(lastLat = _state.value.lastLat, lastLon = _state.value.lastLon)
    }

    fun setHr(bpm: Int) {
        if (_state.value.hr != bpm) _state.value = _state.value.copy(hr = bpm)
    }

    /** Llamado cada segundo. Devuelve los avisos de voz del entrenamiento guiado. */
    fun tick(): List<Cue> {
        val s = _state.value
        if (s.status != RecStatus.RECORDING) return emptyList()
        var cues: List<Cue> = emptyList()
        var next = s
        coach?.let { c ->
            coachClock++
            val (live, cs) = c.update(coachClock, s.distanceM)
            cues = cs
            next = next.copy(workout = live)
        }
        if (!s.autoPaused) next = next.copy(activeSeconds = s.activeSeconds + 1)
        _state.value = next
        return cues
    }

    /** True cuando toca dar la vuelta (ida y vuelta). */
    fun checkTurnaround(): Boolean {
        val s = _state.value
        if (s.outAndBack && !s.turnedAround && s.targetM > 0 && s.distanceM >= s.targetM / 2) {
            _state.value = s.copy(turnedAround = true)
            return true
        }
        return false
    }

    /** True si el entrenamiento guiado está en una serie o descanso (para no mezclar avisos por km). */
    val inIntervals: Boolean
        get() = _state.value.workout?.let { !it.finished && (it.kind == com.leveluprun.app.training.StepKind.WORK || it.kind == com.leveluprun.app.training.StepKind.RECOVER) } == true

    /** Devuelve true la primera vez que se alcanza la distancia objetivo. */
    fun checkTarget(): Boolean {
        val s = _state.value
        if (s.targetM > 0 && !s.targetReached && s.distanceM >= s.targetM) {
            _state.value = s.copy(targetReached = true)
            return true
        }
        return false
    }

    fun markLap() {
        val s = _state.value
        _state.value = s.copy(lapStartSeconds = s.activeSeconds, lapStartDistance = s.distanceM, lastLapPace = s.lapPace)
    }

    fun onLocation(loc: Location) {
        val s = _state.value
        val now = loc.time.takeIf { it > 0 } ?: System.currentTimeMillis()
        val good = loc.accuracy <= 35f
        var next = s.copy(
            lastLat = loc.latitude, lastLon = loc.longitude, accuracy = loc.accuracy,
            gpsFix = good, altitude = if (loc.hasAltitude()) loc.altitude else s.altitude,
        )
        if (s.status != RecStatus.RECORDING || !good) {
            _state.value = next
            return
        }
        val seg = s.segments.lastOrNull() ?: emptyList()
        val prev = seg.lastOrNull()
        val point = TrackPoint(
            t = now, lat = loc.latitude, lon = loc.longitude,
            alt = if (loc.hasAltitude()) loc.altitude else Double.NaN,
            hr = s.hr, acc = loc.accuracy,
        )
        var addDist = 0.0
        var speed = if (loc.hasSpeed()) loc.speed.toDouble() else 0.0
        if (prev != null) {
            val d = Analysis.haversine(prev.lat, prev.lon, point.lat, point.lon)
            val dt = (point.t - prev.t) / 1000.0
            if (dt <= 0) return
            val v = d / dt
            if (v > 12.0) return // salto de GPS
            // Ignora micro-movimientos por ruido cuando estás quieto
            if (d < loc.accuracy * 0.25 && v < 0.6) {
                speed = 0.0
            } else {
                addDist = d
            }
            if (!loc.hasSpeed()) speed = v
        }
        // Velocidad suavizada de los últimos ~6 s
        recentSpeeds.addLast(now to speed)
        while (recentSpeeds.size > 1 && now - recentSpeeds.first().first > 6000) recentSpeeds.removeFirst()
        val smooth = recentSpeeds.map { it.second }.average()

        // Auto-pausa: parado más de 8 s
        var autoPaused = s.autoPaused
        if (autoPauseEnabled) {
            if (smooth < 0.45) {
                if (stillSince == 0L) stillSince = now
                if (now - stillSince > 8000) autoPaused = true
            } else {
                stillSince = 0L
                autoPaused = false
            }
        } else autoPaused = false

        // Desnivel con histéresis de 3 m para evitar ruido
        var gain = s.elevGain
        if (!point.alt.isNaN()) {
            if (lastAltRef.isNaN()) lastAltRef = point.alt
            val diff = point.alt - lastAltRef
            if (diff >= 3) { gain += diff; lastAltRef = point.alt } else if (diff <= -3) lastAltRef = point.alt
        }

        val newSegs = s.segments.dropLast(1) + listOf(seg + point)
        next = next.copy(
            segments = newSegs,
            distanceM = s.distanceM + if (autoPaused) 0.0 else addDist,
            currentSpeed = smooth,
            autoPaused = autoPaused,
            elevGain = gain,
        )
        _state.value = next
    }

    fun buildRecord(): ActivityRecord? {
        val s = _state.value
        val segs = s.segments.filter { it.size >= 2 }.map { TrackSegment(it) }
        if (segs.isEmpty()) return null
        val start = s.startTime
        val hour = LocalDateTime.now().hour
        val moment = when (hour) {
            in 5..11 -> "matutina"
            in 12..19 -> "vespertina"
            else -> "nocturna"
        }
        val name = "${s.type.label} $moment · " +
            LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM", Locale("es", "ES")))
        return ActivityRecord(
            id = UUID.randomUUID().toString(),
            type = s.type,
            name = name,
            startTime = start,
            endTime = System.currentTimeMillis(),
            segments = segs,
            source = "phone",
        )
    }
}
