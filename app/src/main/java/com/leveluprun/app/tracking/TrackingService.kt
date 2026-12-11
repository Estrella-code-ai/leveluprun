package com.leveluprun.app.tracking

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.leveluprun.app.LevelUpApp
import com.leveluprun.app.MainActivity
import com.leveluprun.app.R
import com.leveluprun.app.analysis.Fmt
import com.leveluprun.app.data.ActivityType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano que graba el GPS directamente del chip (LocationManager.GPS_PROVIDER).
 * No necesita datos móviles ni mapa: sigue grabando aunque pierdas la cobertura.
 */
class TrackingService : android.app.Service(), LocationListener {
    companion object {
        const val CHANNEL = "tracking"
        const val NOTIF_ID = 42
        const val ACTION_START = "start"
        const val ACTION_PAUSE = "pause"
        const val ACTION_RESUME = "resume"
        const val ACTION_STOP_SERVICE = "stop_service"
        const val ACTION_WARMUP = "warmup"
        const val EXTRA_TYPE = "type"

        fun send(context: Context, action: String, type: ActivityType? = null) {
            if (action == ACTION_STOP_SERVICE) {
                context.stopService(Intent(context, TrackingService::class.java))
                return
            }
            val i = Intent(context, TrackingService::class.java).setAction(action)
            if (type != null) i.putExtra(EXTRA_TYPE, type.name)
            ContextCompat.startForegroundService(context, i)
        }

        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Grabación de actividad", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ticker: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var listening = false
    private var voice: VoiceCoach? = null
    private var nextCueKm = 1.0

    private val app get() = application as LevelUpApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel(this)
        voice = VoiceCoach(this, voiceConfig())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        startLocation()
        val tracker = app.tracker
        when (intent?.action) {
            ACTION_WARMUP -> { /* solo buscar señal GPS antes de empezar */ }
            ACTION_START -> {
                val type = intent.getStringExtra(EXTRA_TYPE)?.let { ActivityType.valueOf(it) } ?: ActivityType.RUN
                tracker.autoPauseEnabled = app.profile.profile.value.autoPause
                refreshVoice()
                tracker.start(type)
                nextCueKm = app.profile.profile.value.voiceEveryKm.coerceAtLeast(0.5)
                acquireWakeLock()
                startTicker()
                val target = tracker.state.value.targetM
                speak("Sistema activado. ${type.label}. " +
                    (if (target > 0) "Objetivo: ${"%.1f".format(java.util.Locale("es", "ES"), target / 1000)} kilómetros. " else "") +
                    "¡Comienza la misión!")
            }
            ACTION_PAUSE -> {
                tracker.pause(); speak("Pausa")
            }
            ACTION_RESUME -> {
                tracker.resume(); speak("Reanudando")
            }
            ACTION_STOP_SERVICE -> {
                stopEverything()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    private fun voiceConfig(): VoiceConfig {
        val p = app.profile.profile.value
        return VoiceConfig(p.ttsEngine, p.ttsVoice, p.ttsPitch, p.ttsRate)
    }

    /** Aplica la voz elegida en Ajustes (si cambió el motor, crea uno nuevo). */
    private fun refreshVoice() {
        val c = voiceConfig()
        val v = voice
        if (v == null || v.engine != c.engine) {
            v?.shutdown()
            voice = VoiceCoach(this, c)
        } else v.applyConfig(c)
    }

    private fun speak(text: String, flush: Boolean = false) {
        if (app.profile.profile.value.voiceEnabled) voice?.say(text, flush)
    }

    private fun goForeground() {
        val n = buildNotification()
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, n, type)
        } catch (e: Exception) {
            // Sin permiso de ubicación Android no deja iniciar el servicio
            stopSelf()
        }
    }

    private fun buildNotification(): Notification {
        val s = app.tracker.state.value
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = when (s.status) {
            RecStatus.IDLE -> "Buscando señal GPS…"
            RecStatus.PAUSED -> "[SISTEMA] Misión en pausa"
            RecStatus.RECORDING -> if (s.autoPaused) "[SISTEMA] Auto-pausa" else "[SISTEMA] ${s.type.label} en curso"
        }
        val text = "${Fmt.km(s.distanceM)} km · ${Fmt.duration(s.activeSeconds)} · ${Fmt.pace(s.avgPace)} /km" +
            if (s.hr > 0) " · ❤ ${s.hr}" else ""
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun startLocation() {
        if (listening) return
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
            listening = true
        } catch (e: SecurityException) {
            stopSelf()
        } catch (e: IllegalArgumentException) {
            stopSelf()
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LevelUpRun:tracking").apply {
                setReferenceCounted(false)
                acquire(6 * 60 * 60 * 1000L)
            }
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            var n = 0
            while (isActive) {
                delay(1000)
                val tracker = app.tracker
                tracker.setHr(app.heartRate.currentBpm())
                // el entrenamiento guiado habla siempre (aunque los avisos por km estén desactivados)
                tracker.tick().forEach { c -> speak(c.text, c.flush) }
                if (tracker.checkTurnaround()) {
                    speak("Mitad de la distancia: ${"%.1f".format(java.util.Locale("es", "ES"), tracker.state.value.targetM / 2000)} kilómetros. Da la vuelta y regresa por el mismo camino.", flush = true)
                }
                if (!tracker.inIntervals) checkVoiceCue()
                if (tracker.checkTarget()) {
                    speak("¡Objetivo cumplido! Has completado ${"%.1f".format(java.util.Locale("es", "ES"), tracker.state.value.targetM / 1000)} kilómetros. Misión de carrera superada.")
                }
                if (++n % 3 == 0) {
                    val nm = getSystemService(NotificationManager::class.java)
                    try {
                        nm.notify(NOTIF_ID, buildNotification())
                    } catch (_: SecurityException) {
                    }
                }
            }
        }
    }

    private fun checkVoiceCue() {
        val tracker = app.tracker
        val s = tracker.state.value
        if (s.status != RecStatus.RECORDING) return
        val profile = app.profile.profile.value
        val every = profile.voiceEveryKm.coerceAtLeast(0.5)
        val km = s.distanceM / 1000.0
        if (km >= nextCueKm) {
            val lapPace = s.lapPace
            tracker.markLap()
            val sb = StringBuilder()
            sb.append("Kilómetro ${VoiceCoach.spokenKm(nextCueKm)}. ")
            sb.append("Tiempo ${VoiceCoach.spokenDuration(s.activeSeconds)}. ")
            sb.append("Ritmo del tramo ${VoiceCoach.spokenPace(lapPace)}. ")
            sb.append("Ritmo medio ${VoiceCoach.spokenPace(s.avgPace)}. ")
            if (s.hr > 0) sb.append("Pulso ${s.hr}. ")
            val target = if (s.paceGoal > 0) s.paceGoal else profile.targetPaceSecPerKm
            if (target > 0 && lapPace > 0) {
                if (s.paceGoal > 0) sb.append("Objetivo de hoy ${VoiceCoach.spokenPace(target.toDouble())}. ")
                val diff = lapPace - target
                when {
                    diff > 15 -> sb.append("Vas ${diff.toInt()} segundos más lento que tu objetivo. ¡Acelera, cazador!")
                    diff < -15 -> sb.append("Vas ${(-diff).toInt()} segundos más rápido que tu objetivo. Guarda energía.")
                    else -> sb.append("Ritmo objetivo perfecto.")
                }
            }
            speak(sb.toString())
            nextCueKm += every
        }
    }

    // --- LocationListener ---
    override fun onLocationChanged(location: Location) {
        app.tracker.onLocation(location)
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
    }

    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    private fun stopEverything() {
        ticker?.cancel()
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        lm.removeUpdates(this)
        listening = false
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        ticker?.cancel()
        if (listening) {
            (getSystemService(LOCATION_SERVICE) as LocationManager).removeUpdates(this)
        }
        wakeLock?.let { if (it.isHeld) it.release() }
        voice?.shutdown()
        scope.cancel()
        super.onDestroy()
    }
}
