package com.leveluprun.app.data

import kotlinx.serialization.Serializable

/** Modos de actividad. Para añadir uno nuevo basta con añadir una entrada aquí. */
@Serializable
enum class ActivityType(
    val label: String,
    val emoji: String,
    /** Valor MET aproximado para estimar calorías. */
    val met: Double,
    /** Multiplicador de XP por km para el Sistema. */
    val xpPerKm: Int,
) {
    RUN("Correr", "🏃", 9.8, 10),
    WALK("Caminar", "🚶", 3.8, 6),
    HIKE("Senderismo", "🥾", 6.0, 8),
}

@Serializable
data class TrackPoint(
    /** Epoch millis */
    val t: Long,
    val lat: Double,
    val lon: Double,
    /** Altitud en metros (NaN si no hay) */
    val alt: Double = Double.NaN,
    /** Pulso en ppm (0 si no hay) */
    val hr: Int = 0,
    /** Precisión GPS en metros (0 si desconocida) */
    val acc: Float = 0f,
    /** Cadencia en pasos por minuto (0 si no hay) */
    val cad: Int = 0,
)

/** Segmento continuo de grabación (entre pausas). */
@Serializable
data class TrackSegment(val points: List<TrackPoint>)

@Serializable
data class ActivityRecord(
    val id: String,
    val type: ActivityType,
    val name: String,
    val startTime: Long,
    val endTime: Long,
    val segments: List<TrackSegment>,
    /** "phone", "gpx", "tcx", "fit" */
    val source: String = "phone",
    val notes: String = "",
    val xpAwarded: Int = 0,
)

/** Resumen ligero guardado en el índice para listar rápido. */
@Serializable
data class ActivitySummary(
    val id: String,
    val type: ActivityType,
    val name: String,
    val startTime: Long,
    val distanceM: Double,
    val movingTimeS: Long,
    val elapsedTimeS: Long,
    val elevationGainM: Double,
    val avgHr: Int,
    val source: String,
    val xpAwarded: Int,
)

@Serializable
data class UserProfile(
    val hunterName: String = "Cazador",
    val age: Int = 30,
    val weightKg: Double = 70.0,
    val maxHr: Int = 0,
    val restHr: Int = 60,
    val voiceEnabled: Boolean = true,
    val voiceEveryKm: Double = 1.0,
    /** Ritmo objetivo en segundos por km (0 = desactivado) */
    val targetPaceSecPerKm: Int = 0,
    val autoPause: Boolean = true,
    /** Voz de los avisos: motor TTS (paquete), nombre de la voz, tono y velocidad */
    val ttsEngine: String? = null,
    val ttsVoice: String? = null,
    val ttsPitch: Float = 1.0f,
    val ttsRate: Float = 1.0f,
    val hrDeviceAddress: String? = null,
    val hrDeviceName: String? = null,
    val avatarUri: String? = null,
    val bannerUri: String? = null,
) {
    /** Pulso máximo: el introducido o estimado con Tanaka (208 - 0.7·edad). */
    val effectiveMaxHr: Int get() = if (maxHr > 0) maxHr else (208 - 0.7 * age).toInt()
}
