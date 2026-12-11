package com.leveluprun.app.tracking

import com.leveluprun.app.training.PaceSet
import com.leveluprun.app.training.PaceZone
import com.leveluprun.app.training.StepKind
import com.leveluprun.app.training.Workout
import com.leveluprun.app.training.WorkoutStep
import kotlin.math.roundToInt

enum class PaceStatus { NONE, SLOW, OK, FAST }

data class RepResult(val rep: Int, val distM: Double, val seconds: Int) {
    val pace: Double get() = if (distM > 10) seconds / (distM / 1000.0) else 0.0
}

/** Lo que la pantalla de grabación muestra del entrenamiento guiado. */
data class WorkoutLive(
    val title: String,
    val stepIndex: Int,
    val stepCount: Int,
    val kind: StepKind,
    val label: String,
    val remainingM: Double,
    val remainingS: Int,
    val targetPace: Int,
    val currentPace: Double,
    val status: PaceStatus,
    val results: List<RepResult>,
    val finished: Boolean,
)

/** Aviso de voz. [flush] = cortar lo que se esté diciendo (cuenta atrás, "¡ya!", "¡para!"). */
data class Cue(val text: String, val flush: Boolean = false)

/**
 * Guía un entrenamiento por pasos: anuncia el inicio de cada serie, avisa si vas más lento
 * que el ritmo objetivo (y lo repite hasta que lo alcances), dice cuándo has completado la
 * distancia, cuenta el descanso y hace la cuenta atrás de la siguiente serie.
 *
 * Usa su propio reloj (segundos grabando, incluida la auto-pausa) para que el descanso parado cuente.
 */
class WorkoutCoach(private val workout: Workout, private val paces: PaceSet?) {
    private var index = -1
    private var stepStartClock = 0
    private var stepStartDist = 0.0
    private var lastPaceCue = -999
    private var okAnnounced = false
    private var said = HashSet<String>()
    private val history = ArrayDeque<Pair<Int, Double>>()
    private val results = ArrayList<RepResult>()
    private var finished = false
    private var lastStatus = PaceStatus.NONE
    private var slowCount = 0

    private val step: WorkoutStep? get() = workout.steps.getOrNull(index)

    private fun target(s: WorkoutStep): Int = paces?.of(s.zone) ?: 0

    /** Llamar cada segundo mientras se graba. */
    fun update(clock: Int, distM: Double): Pair<WorkoutLive, List<Cue>> {
        val cues = ArrayList<Cue>()
        history.addLast(clock to distM)
        while (history.size > 1 && clock - history.first().first > 30) history.removeFirst()

        if (index == -1) {
            cues += Cue("Entrenamiento guiado: ${workout.title}.")
            enter(0, clock, distM, cues)
        }
        if (!finished) {
            val s = step!!
            // ¿Paso completado?
            val done = if (s.distanceM > 0) distM - stepStartDist >= s.distanceM else clock - stepStartClock >= s.seconds
            if (done) {
                leave(s, clock, distM, cues)
                if (index + 1 >= workout.steps.size) {
                    finished = true
                    cues += Cue("Entrenamiento completado. ${summary()}¡Buen trabajo, cazador!")
                } else {
                    enter(index + 1, clock, distM, cues)
                }
            } else {
                during(s, clock, distM, cues)
            }
        }
        return live(clock, distM) to cues
    }

    private fun enter(i: Int, clock: Int, distM: Double, cues: MutableList<Cue>) {
        index = i
        stepStartClock = clock
        stepStartDist = distM
        lastPaceCue = clock
        okAnnounced = false
        said.clear()
        lastStatus = PaceStatus.NONE
        slowCount = 0
        val s = workout.steps[i]
        val t = target(s)
        val paceTxt = if (t > 0) " Ritmo objetivo ${VoiceCoach.spokenPace(t.toDouble())}." else ""
        when (s.kind) {
            StepKind.WARMUP -> cues += Cue("Calentamiento: ${dist(s.distanceM)} suaves.$paceTxt")
            StepKind.RUN -> cues += Cue("${s.zone.label}: ${dist(s.distanceM)}.$paceTxt")
            StepKind.WORK -> cues += if (workout.sprint) {
                Cue("¡Ya! Sprint ${s.rep} de ${s.reps}: ${dist(s.distanceM)}.", flush = true)
            } else {
                Cue("¡Ya! Serie ${s.rep} de ${s.reps}: ${dist(s.distanceM)}.$paceTxt", flush = true)
            }
            StepKind.RECOVER -> {
                if (s.rep == 0) cues += Cue("Ahora los sprints. Prepárate: ${s.seconds} segundos caminando.")
                // el resto se anuncia al terminar la serie (leave)
            }
            StepKind.COOLDOWN -> cues += Cue("Vuelta a la calma: ${dist(s.distanceM)} trotando muy suave.")
        }
    }

    private fun leave(s: WorkoutStep, clock: Int, distM: Double, cues: MutableList<Cue>) {
        if (s.kind == StepKind.WORK) {
            val secs = clock - stepStartClock
            val r = RepResult(s.rep, distM - stepStartDist, secs)
            results += r
            val t = target(s)
            val verdict = when {
                t <= 0 || workout.sprint -> ""
                r.pace <= t * 1.02 -> " Objetivo cumplido."
                else -> " ${(r.pace - t).roundToInt()} segundos por kilómetro más lento que el objetivo."
            }
            val next = workout.steps.getOrNull(index + 1)
            val rest = if (next?.kind == StepKind.RECOVER) {
                " Descansa ${next.seconds} segundos ${if (workout.sprint) "caminando" else "trotando suave"}."
            } else ""
            cues += Cue(
                "¡Para! ${if (workout.sprint) "Sprint ${s.rep} completado" else "Serie ${s.rep} completada"} en ${VoiceCoach.spokenDuration(secs.toLong())}" +
                    (if (!workout.sprint) ", ritmo ${VoiceCoach.spokenPace(r.pace)}." else ".") + verdict + rest,
                flush = true,
            )
        }
    }

    private fun once(key: String, cue: Cue, cues: MutableList<Cue>) {
        if (said.add(key)) cues += cue
    }

    private fun during(s: WorkoutStep, clock: Int, distM: Double, cues: MutableList<Cue>) {
        val elapsed = clock - stepStartClock
        when (s.kind) {
            StepKind.RECOVER -> {
                val left = s.seconds - elapsed
                if (s.seconds >= 60 && left == 30) once("30", Cue("Quedan 30 segundos de descanso."), cues)
                if (left == 10) once("10", Cue("10 segundos. Prepárate."), cues)
                if (left in 1..3) once("cd$left", Cue("$left", flush = true), cues)
            }
            StepKind.WORK -> {
                val remaining = s.distanceM - (distM - stepStartDist)
                if (s.distanceM >= 300 && remaining <= 100) once("100", Cue("Últimos 100 metros."), cues)
                if (workout.sprint || s.distanceM < 150) return // sprints cortos: sin avisos de ritmo
                if (elapsed < 12) return
                paceCheck(s, clock, window = 10, slowEvery = 10, fastEvery = 25, slowTol = 1.03, fastTol = 0.92, cues = cues)
            }
            StepKind.RUN -> {
                if (elapsed < 90) return
                if (s.zone == PaceZone.EASY || s.zone == PaceZone.LONG) {
                    // en suave solo importa no pasarse
                    paceCheck(s, clock, window = 30, slowEvery = Int.MAX_VALUE, fastEvery = 90, slowTol = 99.0, fastTol = 0.93, cues = cues)
                } else {
                    paceCheck(s, clock, window = 20, slowEvery = 25, fastEvery = 45, slowTol = 1.03, fastTol = 0.94, cues = cues)
                }
            }
            else -> {}
        }
    }

    private fun currentPace(clock: Int, window: Int): Double {
        val old = history.lastOrNull { clock - it.first >= window } ?: history.firstOrNull() ?: return 0.0
        val now = history.last()
        val dd = now.second - old.second
        val dt = now.first - old.first
        return if (dd > 5 && dt > 0) dt / (dd / 1000.0) else 0.0
    }

    private fun paceCheck(
        s: WorkoutStep, clock: Int, window: Int, slowEvery: Int, fastEvery: Int, slowTol: Double, fastTol: Double,
        cues: MutableList<Cue>,
    ) {
        val t = target(s)
        if (t <= 0) return
        val p = currentPace(clock, window)
        val status = when {
            p <= 0 || p > t * slowTol -> PaceStatus.SLOW
            p < t * fastTol -> PaceStatus.FAST
            else -> PaceStatus.OK
        }
        lastStatus = status
        val since = clock - lastPaceCue
        when (status) {
            PaceStatus.SLOW -> if (since >= slowEvery) {
                lastPaceCue = clock
                // primero el aviso completo; después, más corto para no saturar
                cues += Cue(
                    if (slowCount++ % 3 == 0) "Sube el ritmo. Objetivo ${VoiceCoach.spokenPace(t.toDouble())}" +
                        (if (p > 0) ", vas a ${VoiceCoach.spokenPace(p)}." else ".")
                    else "Más rápido." + if (p > 0) " Vas a ${VoiceCoach.spokenPace(p)}." else "",
                )
            }
            PaceStatus.FAST -> if (since >= fastEvery) {
                lastPaceCue = clock
                cues += Cue(
                    if (s.zone == PaceZone.EASY || s.zone == PaceZone.LONG) "Más despacio, hoy toca suave. Objetivo ${VoiceCoach.spokenPace(t.toDouble())}."
                    else "Demasiado rápido, controla. Objetivo ${VoiceCoach.spokenPace(t.toDouble())}.",
                )
            }
            PaceStatus.OK -> if (slowCount > 0 && s.kind == StepKind.WORK) {
                slowCount = 0
                okAnnounced = true
                lastPaceCue = clock
                cues += Cue("¡Eso es! Ritmo objetivo alcanzado. Mantenlo.")
            } else if (!okAnnounced && s.kind == StepKind.WORK) {
                okAnnounced = true
                lastPaceCue = clock
                cues += Cue("Ritmo correcto. Mantenlo.")
            }
            PaceStatus.NONE -> {}
        }
    }

    private fun summary(): String {
        if (results.isEmpty() || workout.sprint) return ""
        val avg = results.map { it.pace }.filter { it > 0 }.average()
        return if (avg.isNaN()) "" else "Ritmo medio de las series ${VoiceCoach.spokenPace(avg)}. "
    }

    private fun live(clock: Int, distM: Double): WorkoutLive {
        val s = step ?: workout.steps.last()
        val t = target(s)
        val elapsed = clock - stepStartClock
        val label = when (s.kind) {
            StepKind.WARMUP -> "CALENTAMIENTO"
            StepKind.RUN -> s.zone.label.uppercase()
            StepKind.WORK -> "${if (workout.sprint) "SPRINT" else "SERIE"} ${s.rep}/${s.reps}"
            StepKind.RECOVER -> if (s.rep == 0) "PREPÁRATE" else "DESCANSO"
            StepKind.COOLDOWN -> "VUELTA A LA CALMA"
        }
        return WorkoutLive(
            title = workout.title,
            stepIndex = index.coerceAtLeast(0),
            stepCount = workout.steps.size,
            kind = s.kind,
            label = if (finished) "COMPLETADO" else label,
            remainingM = if (s.distanceM > 0) (s.distanceM - (distM - stepStartDist)).coerceAtLeast(0.0) else 0.0,
            remainingS = if (s.seconds > 0) (s.seconds - elapsed).coerceAtLeast(0) else 0,
            targetPace = if (s.kind == StepKind.RECOVER) 0 else t,
            currentPace = currentPace(clock, if (s.kind == StepKind.WORK) 10 else 20),
            status = lastStatus,
            results = results.toList(),
            finished = finished,
        )
    }

    private fun dist(m: Double): String =
        if (m >= 1000) "${VoiceCoach.spokenKm((m / 100).roundToInt() / 10.0)} kilómetros" else "${m.roundToInt()} metros"
}
