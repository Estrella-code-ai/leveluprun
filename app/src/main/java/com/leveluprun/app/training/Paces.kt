package com.leveluprun.app.training

import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Zonas de ritmo de entrenamiento (modelo VDOT de Jack Daniels). */
@Serializable
enum class PaceZone(val label: String) {
    EASY("Suave"),
    LONG("Tirada larga"),
    MARATHON("Ritmo maratón"),
    TEMPO("Umbral"),
    INTERVAL("Series"),
    REPETITION("Sprint"),
    RACE("Ritmo de carrera"),
}

/** Ritmos en segundos por km. */
data class PaceSet(
    val vdot: Double,
    val easy: Int,
    val marathon: Int,
    val tempo: Int,
    val interval: Int,
    val repetition: Int,
    val race: Int,
) {
    fun of(z: PaceZone): Int = when (z) {
        PaceZone.EASY -> easy
        PaceZone.LONG -> easy + 10
        PaceZone.MARATHON -> marathon
        PaceZone.TEMPO -> tempo
        PaceZone.INTERVAL -> interval
        PaceZone.REPETITION -> repetition
        PaceZone.RACE -> race
    }
}

/**
 * VDOT (Daniels & Gilbert): a partir de una marca estima tu "VO2 efectivo" y de ahí
 * los ritmos de cada tipo de entrenamiento y tu marca previsible en otras distancias.
 */
object Paces {
    const val DEFAULT_VDOT = 30.0

    private fun vo2(vMetersPerMin: Double) = -4.60 + 0.182258 * vMetersPerMin + 0.000104 * vMetersPerMin * vMetersPerMin
    private fun pct(tMin: Double) = 0.8 + 0.1894393 * exp(-0.012778 * tMin) + 0.2989558 * exp(-0.1932605 * tMin)

    /** Velocidad (m/min) que corresponde a un consumo de oxígeno dado. */
    private fun velocity(vo2: Double): Double {
        val a = 0.000104; val b = 0.182258; val c = -(4.60 + vo2)
        return (-b + sqrt(b * b - 4 * a * c)) / (2 * a)
    }

    fun vdot(distM: Double, seconds: Double): Double {
        if (distM <= 0 || seconds <= 0) return DEFAULT_VDOT
        val t = seconds / 60.0
        return vo2(distM / t) / pct(t)
    }

    /** Tiempo previsto (s) en una distancia para un VDOT. */
    fun raceSeconds(vdot: Double, distM: Double): Double {
        var v = 200.0
        repeat(30) {
            val t = distM / v
            v = velocity(pct(t) * vdot)
        }
        return distM / v * 60.0
    }

    /** Ritmo (s/km) sostenible durante [minutes] minutos. */
    private fun paceForDuration(vdot: Double, minutes: Double): Double = 60000.0 / velocity(pct(minutes) * vdot)

    fun set(vdot: Double, raceDistKm: Double? = null, goalPace: Int? = null): PaceSet {
        val v = vdot.coerceIn(18.0, 85.0)
        val marathon = raceSeconds(v, 42195.0) / 42.195
        val easy = marathon * 1.17
        val tempo = paceForDuration(v, 55.0)
        val interval = paceForDuration(v, 11.0)
        val rep = interval - 15
        val race = goalPace?.toDouble() ?: raceDistKm?.let { raceSeconds(v, it * 1000) / it } ?: tempo
        return PaceSet(v, easy.roundToInt(), marathon.roundToInt(), tempo.roundToInt(), interval.roundToInt(), rep.roundToInt(), race.roundToInt())
    }

    fun fmt(secPerKm: Int): String = if (secPerKm <= 0) "--:--" else "%d:%02d".format(secPerKm / 60, secPerKm % 60)

    fun fmtTime(seconds: Int): String {
        val h = seconds / 3600; val m = (seconds % 3600) / 60; val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}

@Serializable
enum class StepKind { WARMUP, RUN, WORK, RECOVER, COOLDOWN }

/** Paso de un entrenamiento: por distancia (distanceM > 0) o por tiempo (seconds > 0). */
@Serializable
data class WorkoutStep(
    val kind: StepKind,
    val distanceM: Double = 0.0,
    val seconds: Int = 0,
    val zone: PaceZone = PaceZone.EASY,
    /** Número de serie (1..reps) en los pasos WORK/RECOVER */
    val rep: Int = 0,
    val reps: Int = 0,
)

/** Entrenamiento estructurado que el Sistema guía por voz mientras grabas. */
@Serializable
data class Workout(
    val title: String,
    val steps: List<WorkoutStep>,
    /** Sprints: descanso caminando/parado, cuenta atrás y sin avisos de ritmo durante el esfuerzo */
    val sprint: Boolean = false,
) {
    /** Zona principal (la de las series, o la del rodaje). */
    val mainZone: PaceZone
        get() = steps.firstOrNull { it.kind == StepKind.WORK }?.zone ?: steps.firstOrNull { it.kind == StepKind.RUN }?.zone ?: PaceZone.EASY

    val workCount: Int get() = steps.count { it.kind == StepKind.WORK }

    /** Resumen legible, p. ej. "1,5 km suave + 6 × 400 m (rec. 90 s) + 1 km suave". */
    fun describe(paces: PaceSet? = null): String {
        val parts = ArrayList<String>()
        val work = steps.filter { it.kind == StepKind.WORK }
        steps.firstOrNull { it.kind == StepKind.WARMUP }?.let { parts += "${km(it.distanceM)} calentamiento suave" }
        steps.filter { it.kind == StepKind.RUN }.forEach { s ->
            parts += "${km(s.distanceM)} ${s.zone.label.lowercase()}" + (paces?.let { " (${Paces.fmt(it.of(s.zone))}/km)" } ?: "")
        }
        if (work.isNotEmpty()) {
            val w = work.first()
            val rec = steps.firstOrNull { it.kind == StepKind.RECOVER }?.seconds ?: 0
            parts += "${work.size} × ${dist(w)}" + (paces?.let { " a ${Paces.fmt(it.of(w.zone))}/km" } ?: " ${w.zone.label.lowercase()}") +
                if (rec > 0) " (descanso ${rec} s${if (sprint) " caminando" else " trotando"})" else ""
        }
        steps.lastOrNull { it.kind == StepKind.COOLDOWN }?.let { parts += "${km(it.distanceM)} vuelta a la calma" }
        return parts.joinToString(" + ")
    }

    companion object {
        private fun km(m: Double) = if (m >= 1000) "%.1f km".format(m / 1000).replace(".0 ", " ").replace(",0 ", " ") else "${m.toInt()} m"
        private fun dist(s: WorkoutStep) = if (s.distanceM > 0) km(s.distanceM) else "${s.seconds} s"

        fun easy(km: Double, zone: PaceZone = PaceZone.EASY, title: String = "Rodaje ${zone.label.lowercase()}") =
            Workout(title, listOf(WorkoutStep(StepKind.RUN, distanceM = km * 1000, zone = zone)))

        /** Calentamiento + N series + vuelta a la calma hasta completar [totalKm]. */
        fun intervals(
            title: String, totalKm: Double, warmKm: Double, reps: Int, workM: Double, zone: PaceZone,
            recoverSec: Int, sprint: Boolean = false,
        ): Workout {
            val steps = ArrayList<WorkoutStep>()
            if (warmKm > 0) steps += WorkoutStep(StepKind.WARMUP, distanceM = warmKm * 1000, zone = PaceZone.EASY)
            for (i in 1..reps) {
                steps += WorkoutStep(StepKind.WORK, distanceM = workM, zone = zone, rep = i, reps = reps)
                if (i < reps) steps += WorkoutStep(StepKind.RECOVER, seconds = recoverSec, rep = i, reps = reps)
            }
            // Distancia de recuperación estimada: trotando ~2,3 m/s, caminando ~1,2 m/s
            val recM = (reps - 1) * recoverSec * if (sprint) 1.2 else 2.3
            val cool = maxOf(500.0, totalKm * 1000 - warmKm * 1000 - reps * workM - recM)
            steps += WorkoutStep(StepKind.COOLDOWN, distanceM = (cool / 100).roundToInt() * 100.0, zone = PaceZone.EASY)
            return Workout(title, steps, sprint)
        }

        /** Rodaje suave y al final N sprints cortos con descanso caminando. */
        fun runPlusSprints(title: String, runKm: Double, reps: Int, sprintM: Double, restSec: Int): Workout {
            val steps = ArrayList<WorkoutStep>()
            steps += WorkoutStep(StepKind.RUN, distanceM = runKm * 1000, zone = PaceZone.EASY)
            steps += WorkoutStep(StepKind.RECOVER, seconds = 60, rep = 0, reps = reps)
            for (i in 1..reps) {
                steps += WorkoutStep(StepKind.WORK, distanceM = sprintM, zone = PaceZone.REPETITION, rep = i, reps = reps)
                if (i < reps) steps += WorkoutStep(StepKind.RECOVER, seconds = restSec, rep = i, reps = reps)
            }
            return Workout(title, steps, sprint = true)
        }

        /** Calentamiento + tramo continuo a un ritmo + vuelta a la calma. */
        fun tempo(title: String, totalKm: Double, warmKm: Double, blockKm: Double, zone: PaceZone): Workout {
            val cool = maxOf(0.5, totalKm - warmKm - blockKm)
            return Workout(
                title,
                listOf(
                    WorkoutStep(StepKind.WARMUP, distanceM = warmKm * 1000, zone = PaceZone.EASY),
                    WorkoutStep(StepKind.RUN, distanceM = blockKm * 1000, zone = zone),
                    WorkoutStep(StepKind.COOLDOWN, distanceM = cool * 1000, zone = PaceZone.EASY),
                ),
            )
        }
    }
}
