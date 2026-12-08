package com.leveluprun.app.training

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Genera un plan hacia atrás desde la fecha de la carrera:
 * base → desarrollo → pico → puesta a punto (taper) → carrera.
 *
 * Principios: la tirada larga crece de forma gradual (máx. ~1,5 km por semana),
 * semana de descarga cada 4, la mayoría de km suaves (80/20), un día de calidad
 * con ritmo de carrera en la fase de desarrollo y reducción de volumen antes de competir.
 */
object RacePlanner {
    const val PLAN_ID = "plan-carrera-objetivo"

    data class Result(val plan: TrainingPlan, val warning: String?)

    private fun r05(x: Double) = max(1.0, (x * 2).roundToInt() / 2.0)

    fun peakLong(d: Double): Double = when {
        d <= 5.5 -> max(6.0, d * 1.2)
        d <= 10.5 -> min(12.0, d * 1.15)
        d <= 22.0 -> min(18.0, d * 0.85)
        else -> min(32.0, d * 0.75)
    }

    fun label(d: Double): String = when {
        kotlin.math.abs(d - 5.0) < 0.05 -> "5K"
        kotlin.math.abs(d - 10.0) < 0.05 -> "10K"
        kotlin.math.abs(d - 21.1) < 0.1 -> "Media maratón"
        kotlin.math.abs(d - 42.2) < 0.1 -> "Maratón"
        else -> "%.1f km".format(d)
    }

    /**
     * @param currentLongKm tirada más larga reciente (últimas 4 semanas)
     * @param runsPerWeek días de "Cardio + técnica" de tu semana tipo
     */
    fun generate(race: RaceGoal, today: LocalDate, currentLongKm: Double, runsPerWeek: Int): Result {
        val d = race.distanceKm
        val raceDate = LocalDate.parse(race.date)
        val start = today.with(DayOfWeek.MONDAY)
        val raceMonday = raceDate.with(DayOfWeek.MONDAY)
        val weeks = max(1, (ChronoUnit.WEEKS.between(start, raceMonday) + 1).toInt())
        val k = runsPerWeek.coerceIn(2, 5)
        val taper = if (d >= 20) 2 else 1
        val train = weeks - 1                       // semanas antes de la de la carrera
        val build = max(1, train - taper)
        val startLong = max(2.0, currentLongKm)
        val peak = peakLong(d)
        val beginner = startLong < 4.0

        val out = ArrayList<PlanWeek>()
        var prevLong = startLong
        var reachedPeak = startLong
        for (i in 0 until train) {
            val inTaper = i >= build
            val f = if (build <= 1) 1.0 else i.toDouble() / (build - 1)
            var long = if (inTaper) {
                reachedPeak * if (i == train - 1) 0.6 else 0.75
            } else {
                min(startLong + (peak - startLong) * f, prevLong + 1.5)
            }
            val cutback = !inTaper && i % 4 == 3 && i != build - 1
            if (cutback) long *= 0.8
            long = r05(long)
            if (!inTaper && !cutback) {
                prevLong = long; reachedPeak = max(reachedPeak, long)
            }
            val phase = when {
                inTaper -> "Puesta a punto"
                cutback -> "Descarga"
                f < 0.35 -> "Base aeróbica"
                f < 0.75 -> "Desarrollo"
                else -> "Pico"
            }
            out += PlanWeek(i + 1, "$phase · tirada larga ${fmt(long)} km", weekRuns(i + 1, k, long, d, phase, beginner))
        }
        // Semana de la carrera
        val raceDays = ArrayList<PlanDay>()
        val easy = r05(min(5.0, max(2.0, d * 0.3)))
        raceDays += PlanDay("race-w$weeks-r1", "Rodaje de activación", DayKind.RUN,
            "Rodaje muy suave de ${fmt(easy)} km + 4 rectas progresivas. Piernas frescas.", 0, easy)
        if (k >= 3) {
            raceDays += PlanDay("race-w$weeks-r2", "Soltar piernas", DayKind.RUN,
                "2 km muy suaves + 3 rectas. Revisa zapatillas, ropa y dorsal.", 0, 2.0)
        }
        raceDays += PlanDay("race-day", "🏁 ${race.name}", DayKind.RACE,
            "Calienta 10 min suave + drills. Sal más lento de lo que crees el primer cuarto, mantén en la mitad y aprieta en el último cuarto. ¡A por ello, cazador!",
            0, d)
        out += PlanWeek(weeks, "Semana de carrera", raceDays)

        val warning = when {
            weeks < 3 -> "Queda muy poco tiempo: el plan prioriza llegar descansado, no mejorar la forma."
            reachedPeak < peak * 0.8 -> "Con las semanas disponibles la tirada larga llega a ${fmt(reachedPeak)} km " +
                "(lo ideal serían ${fmt(peak)}). Puedes completar la carrera, pero mejor con calma o alternando trote y caminata."
            else -> null
        }
        val plan = TrainingPlan(
            id = PLAN_ID,
            name = "${label(d)}: ${race.name}",
            level = if (beginner) Level.BEGINNER else Level.INTERMEDIATE,
            goal = "Carrera el ${race.date} (${fmt(d)} km). $weeks semanas, $k carreras por semana, adaptado a tu nivel actual.",
            weeks = out,
            startDate = start.toString(),
        )
        return Result(plan, warning)
    }

    private fun fmt(x: Double) = if (x % 1.0 == 0.0) "${x.toInt()}" else "%.1f".format(x)

    private fun weekRuns(n: Int, k: Int, long: Double, d: Double, phase: String, beginner: Boolean): List<PlanDay> {
        val easy = max(1.5, (long * 0.55 * 2).roundToInt() / 2.0)
        val qualityKm = max(2.0, (long * 0.6 * 2).roundToInt() / 2.0)
        val walkNote = if (beginner) " Si lo necesitas, alterna 2 min trote / 1 min caminando." else ""
        val quality = when (phase) {
            "Base aeróbica", "Descarga" -> "Rodaje suave de ${fmt(qualityKm)} km + 6 rectas progresivas de 80 m." + walkNote
            "Puesta a punto" -> "${fmt(qualityKm)} km con 3 × 1 km a ritmo de carrera (2 min suave entre medias)."
            "Pico" -> if (d <= 10.5) {
                "${fmt(qualityKm)} km: calienta 1,5 km, luego ${max(3, (d * 0.6).roundToInt())} × 500 m algo más rápido que el ritmo de carrera (rec. 90 s trotando), y suave hasta completar."
            } else {
                "${fmt(qualityKm)} km con ${fmt(r05(qualityKm * 0.6))} km continuos a ritmo de carrera."
            }
            else -> if (d <= 10.5) {
                "${fmt(qualityKm)} km: calienta 1,5 km, luego ${max(3, (qualityKm * 1.2).roundToInt())} × 400 m a ritmo de carrera objetivo (rec. 90 s), y suave hasta completar."
            } else {
                "${fmt(qualityKm)} km con un tramo de ${fmt(r05(qualityKm * 0.4))} km a ritmo tempo (cómodamente duro)."
            }
        }
        val runs = ArrayList<PlanDay>()
        runs += PlanDay("race-w$n-r1", "Rodaje suave", DayKind.RUN,
            "${fmt(easy)} km a ritmo conversacional (zona 2) + 4 rectas al final.$walkNote", 0, easy)
        runs += PlanDay("race-w$n-r2", "Calidad", DayKind.RUN, quality, 0, qualityKm)
        for (extra in 0 until k - 3) {
            runs += PlanDay("race-w$n-x$extra", "Rodaje extra", DayKind.RUN, "${fmt(easy)} km muy suaves. Recuperación activa.", 0, easy)
        }
        runs += PlanDay("race-w$n-long", "Tirada larga", DayKind.RUN,
            "${fmt(long)} km suaves, sin mirar el ritmo. Es la sesión más importante de la semana.$walkNote", 0, long)
        if (k == 2) runs.removeAt(0)
        return runs
    }
}
