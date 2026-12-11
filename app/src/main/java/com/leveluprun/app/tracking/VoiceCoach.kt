package com.leveluprun.app.tracking

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.roundToInt

/** Ajustes de la voz elegidos en Ajustes. */
data class VoiceConfig(val engine: String? = null, val voice: String? = null, val pitch: Float = 1f, val rate: Float = 1f)

/** Avisos por voz durante la actividad, con el motor, la voz, el tono y la velocidad que elijas. */
class VoiceCoach(context: Context, config: VoiceConfig = VoiceConfig()) : TextToSpeech.OnInitListener {
    val engine: String? = config.engine
    private var pending = config
    private val tts = if (config.engine != null) TextToSpeech(context.applicationContext, this, config.engine)
    else TextToSpeech(context.applicationContext, this)
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val r = tts.setLanguage(Locale("es", "ES"))
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale("es"))
            applyConfig(pending)
            _ready.value = true
            queued.forEach { say(it) }
            queued.clear()
        }
    }

    /** Cambia voz, tono y velocidad (el motor necesita crear otro VoiceCoach). */
    fun applyConfig(c: VoiceConfig) {
        pending = c
        try {
            c.voice?.let { name -> tts.voices?.firstOrNull { it.name == name }?.let { tts.voice = it } }
            tts.setPitch(c.pitch.coerceIn(0.3f, 2.5f))
            tts.setSpeechRate(c.rate.coerceIn(0.4f, 2.5f))
        } catch (_: Exception) {
        }
    }

    /** Voces instaladas del motor actual (las de sin internet primero). */
    fun voices(): List<Voice> = try {
        (tts.voices ?: emptySet()).filter { v ->
            !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }.sortedWith(compareBy({ it.locale.toLanguageTag() }, { it.isNetworkConnectionRequired }, { it.name }))
    } catch (_: Exception) {
        emptyList()
    }

    fun engines(): List<TextToSpeech.EngineInfo> = try { tts.engines } catch (_: Exception) { emptyList() }

    fun defaultEngine(): String? = try { tts.defaultEngine } catch (_: Exception) { null }

    private val queued = ArrayList<String>()

    fun say(text: String, flush: Boolean = false) {
        if (!_ready.value) { if (queued.size < 5) queued += text; return }
        if (_ready.value) tts.speak(text, if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, text.hashCode().toString())
    }

    fun shutdown() {
        tts.stop(); tts.shutdown()
    }

    companion object {
        fun spokenDuration(seconds: Long): String {
            val h = seconds / 3600
            val m = (seconds % 3600) / 60
            val s = seconds % 60
            val parts = mutableListOf<String>()
            if (h > 0) parts += if (h == 1L) "1 hora" else "$h horas"
            if (m > 0) parts += if (m == 1L) "1 minuto" else "$m minutos"
            if (s > 0 && h == 0L) parts += if (s == 1L) "1 segundo" else "$s segundos"
            return parts.joinToString(" ").ifEmpty { "0 segundos" }
        }

        fun spokenPace(secPerKm: Double): String {
            if (secPerKm <= 0 || secPerKm > 3600) return "sin datos"
            val t = secPerKm.roundToInt()
            val m = t / 60
            val s = t % 60
            return "$m minutos${if (s > 0) " $s" else ""} por kilómetro"
        }

        fun spokenKm(km: Double): String =
            if (km % 1.0 == 0.0) "${km.toInt()}" else "%.1f".format(Locale("es", "ES"), km)
    }
}
