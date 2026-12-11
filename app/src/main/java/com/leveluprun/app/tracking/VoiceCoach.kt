package com.leveluprun.app.tracking

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale
import kotlin.math.roundToInt

/** Avisos por voz en español durante la actividad. */
class VoiceCoach(context: Context) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context.applicationContext, this)
    private var ready = false

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val r = tts.setLanguage(Locale("es", "ES"))
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale("es"))
            ready = true
        }
    }

    fun say(text: String, flush: Boolean = false) {
        if (ready) tts.speak(text, if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, text.hashCode().toString())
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
