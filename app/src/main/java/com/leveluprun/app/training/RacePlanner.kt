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
    const val VERSION = 3

    data class Result(val plan: TrainingPlan, val warning: String?, val peakLong: Double = 0.0)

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
     * @param currentVdot forma actual estimada con tus carreras recientes
     * @param fixedStart lunes de inicio (para regenerar un plan existente sin moverlo)
     */
    fun generate(
        race: RaceGoal, today: LocalDate, currentLongKm: Double, runsPerWeek: Int,
        currentVdot: Double = Paces.DEFAULT_VDOT, fixedStart: LocalDate? = null,
        /** Prefijo de los ids de las sesiones (para encadenar varias carreras sin repetir ids) */
        idPrefix: String = "",
    ): Result {
        val d = race.distanceKm
        val raceDate = LocalDate.parse(race.date)
        val start = fixedStart ?: today.with(DayOfWeek.MONDAY)
        // Objetivo de tiempo: cuánto hay que mejorar respecto a la forma actual
        val goalVdot = if (race.targetSeconds > 0) Paces.vdot(d * 1000, race.targetSeconds.toDouble()) else 0.0
        val gap = if (goalVdot > 0) goalVdot - currentVdot else 0.0
        val raceMonday = raceDate.with(DayOfWeek.MONDAY)
        val weeks = max(1, (ChronoUnit.WEEKS.between(start, raceMonday) + 1).toInt())
        val k = runsPerWeek.coerceIn(2, 5)
        val taper = if (d >= 20) 2 else 1
        val train = weeks - 1                       // semanas antes de la de la carrera
        val build = max(1, train - taper)
        val startLong = max(2.0, currentLongKm)
        val peak = peakLong(d)
        val beginner = startLong < 4.0
        // Con objetivo exigente se añade una segunda sesión de calidad (si hay ≥ 4 días de carrera)
        val ambitious = gap > 1.5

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
            out += PlanWeek(i + 1, "$phase · tirada larga ${fmt(long)} km", weekRuns(i + 1, k, long, d, phase, beginner, ambitious, race.targetSeconds > 0, idPrefix))
        }
        // Semana de la carrera
        val raceDays = ArrayList<PlanDay>()
        val easy = r05(min(5.0, max(2.0, d * 0.3)))
        raceDays += PlanDay("${idPrefix}race-w$weeks-r1", "Rodaje de activación", DayKind.RUN,
            "Rodaje muy suave de ${fmt(easy)} km + 4 sprints cortos. Piernas frescas.", 0, easy,
            Workout.runPlusSprints("Activación", easy, 4, 80.0, 60))
        if (k >= 3) {
            raceDays += PlanDay("${idPrefix}race-w$weeks-r2", "Soltar piernas", DayKind.RUN,
                "2 km muy suaves + 3 rectas. Revisa zapatillas, ropa y dorsal.", 0, 2.0)
        }
        val raceWorkout = Workout(race.name, listOf(WorkoutStep(StepKind.RUN, distanceM = d * 1000, zone = PaceZone.RACE)))
        raceDays += PlanDay(raceDayId(race), "🏁 ${race.name}", DayKind.RACE,
            "Calienta 10 min suave + drills. Sal más lento de lo que crees el primer cuarto, mantén en la mitad y aprieta en el último cuarto. ¡A por ello, cazador!",
            0, d, raceWorkout)
        out += PlanWeek(weeks, "Semana de carrera", raceDays)

        val goalWarning = if (goalVdot > 0) {
            // Mejora realista: ~0,4 puntos VDOT por semana entrenando (más al empezar)
            val reachable = currentVdot + 1.0 + train * 0.4
            if (goalVdot > reachable) {
                val realistic = Paces.raceSeconds(reachable, d * 1000).toInt()
                "Tu objetivo de ${Paces.fmtTime(race.targetSeconds)} es muy ambicioso para tu forma actual. " +
                    "Un objetivo realista sería ~${Paces.fmtTime(realistic)}. El plan sube los ritmos poco a poco; ajústalo si lo ves muy duro."
            } else null
        } else null
        val warning = goalWarning ?: when {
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
            version = VERSION,
        )
        return Result(plan, warning, reachedPeak)
    }

    fun raceDayId(race: RaceGoal) = "race-day-${race.date}"

    /**
     * Varias carreras: un bloque de preparación por carrera, uno detrás de otro. Cada bloque empieza
     * la semana siguiente a la carrera anterior, con la tirada larga reducida para recuperar.
     */
    fun generateMulti(
        races: List<RaceGoal>, today: LocalDate, currentLongKm: Double, runsPerWeek: Int,
        currentVdot: Double, fixedStart: LocalDate? = null,
    ): Result {
        val sorted = races.sortedBy { it.date }
        if (sorted.size == 1) {
            return generate(sorted[0], today, currentLongKm, runsPerWeek, sorted[0].startVdot.takeIf { it > 0 } ?: currentVdot, fixedStart)
        }
        val weeks = ArrayList<PlanWeek>()
        val warnings = ArrayList<String>()
        var start = fixedStart ?: today.with(DayOfWeek.MONDAY)
        val planStart = start
        var long = currentLongKm
        var lastPeak = 0.0
        sorted.forEachIndexed { i, race ->
            val raceMonday = LocalDate.parse(race.date).with(DayOfWeek.MONDAY)
            if (raceMonday.isBefore(start)) {
                warnings += "${race.name} cae en la misma semana que la carrera anterior: no tiene bloque propio, solo el día de carrera."
                return@forEachIndexed
            }
            val vdot = race.startVdot.takeIf { it > 0 } ?: currentVdot
            val res = generate(race, today, long, runsPerWeek, vdot, start, if (i == 0) "" else "c${i + 1}-")
            val offset = weeks.size
            res.plan.weeks.forEach { w ->
                val tag = if (sorted.size > 1) "${race.name} · " else ""
                weeks += w.copy(number = offset + w.number, focus = tag + w.focus)
            }
            res.warning?.let { warnings += "${race.name}: $it" }
            lastPeak = res.peakLong
            // tras la carrera: recuperar y volver a construir desde una tirada más corta
            long = max(2.0, res.peakLong * 0.65)
            start = raceMonday.plusWeeks(1)
        }
        val first = sorted.first()
        val plan = TrainingPlan(
            id = PLAN_ID,
            name = "${sorted.size} carreras: " + sorted.joinToString(" → ") { "${label(it.distanceKm)} ${it.name}" },
            level = if (currentLongKm < 4.0) Level.BEGINNER else Level.INTERMEDIATE,
            goal = "Preparación encadenada: " + sorted.joinToString(", ") { "${it.name} el ${it.date}" } +
                ". Después de cada carrera, una semana más suave y vuelta a construir hacia la siguiente.",
            weeks = weeks,
            startDate = planStart.toString(),
            version = VERSION,
        )
        return Result(plan, warnings.joinToString("\n").ifBlank { null }, lastPeak)
    }

    private fun fmt(x: Double) = if (x % 1.0 == 0.0) "${x.toInt()}" else "%.1f".format(x)

    private fun weekRuns(
        n: Int, k: Int, long: Double, d: Double, phase: String, beginner: Boolean, ambitious: Boolean, hasGoal: Boolean,
        idPrefix: String = "",
    ): List<PlanDay> {
        val easy = max(1.5, (long * 0.55 * 2).roundToInt() / 2.0)
        val qualityKm = max(2.0, (long * 0.6 * 2).roundToInt() / 2.0)
        val warm = if (qualityKm >= 4) 1.5 else 1.0
        val walkNote = if (beginner) " Si lo necesitas, alterna 2 min trote / 1 min caminando." else ""
        val sprints = if (beginner) 6 else 8
        val quality: Pair<String, Workout> = when (phase) {
            "Base aeróbica", "Descarga" -> "Sprints: ${fmt(easy)} km suaves y luego $sprints sprints de 80 m (descanso 90 s caminando)." to
                Workout.runPlusSprints("Rodaje + sprints", easy, sprints, 80.0, 90)
            "Puesta a punto" -> "3 × 1 km a ritmo de carrera (2 min suave entre medias)." to
                Workout.intervals("3 × 1 km ritmo carrera", qualityKm, warm, 3, 1000.0, PaceZone.RACE, 120)
            "Pico" -> if (d <= 10.5) {
                val reps = max(3, (d * 0.6).roundToInt())
                "$reps × 500 m algo más rápido que el ritmo de carrera (rec. 90 s trotando)." to
                    Workout.intervals("$reps × 500 m", qualityKm, warm, reps, 500.0, PaceZone.INTERVAL, 90)
            } else {
                val block = r05(qualityKm * 0.6)
                "${fmt(block)} km continuos a ritmo de carrera." to
                    Workout.tempo("${fmt(block)} km a ritmo carrera", qualityKm, warm, block, PaceZone.RACE)
            }
            else -> if (d <= 10.5) {
                val reps = max(3, (qualityKm * 1.2).roundToInt()).coerceAtMost(10)
                "$reps × 400 m a ritmo de series (rec. 90 s trotando)." to
                    Workout.intervals("$reps × 400 m", qualityKm, warm, reps, 400.0, PaceZone.INTERVAL, 90)
            } else {
                val block = r05(qualityKm * 0.4)
                "${fmt(block)} km a ritmo umbral (cómodamente duro)." to
                    Workout.tempo("${fmt(block)} km umbral", qualityKm, warm, block, PaceZone.TEMPO)
            }
        }
        // Segunda sesión de calidad si el objetivo de tiempo es exigente
        val second: Pair<String, Workout>? = if (ambitious && k >= 4 && phase != "Puesta a punto" && phase != "Descarga") {
            if (phase == "Base aeróbica") {
                "Rodaje con sprints: ${fmt(easy)} km + 6 × 100 m rápidos (descanso 90 s)." to
                    Workout.runPlusSprints("Rodaje + 6 × 100 m", easy, 6, 100.0, 90)
            } else {
                val block = r05(max(1.0, easy * 0.4))
                "${fmt(block)} km a ritmo umbral dentro de un rodaje de ${fmt(easy)} km." to
                    Workout.tempo("Umbral ${fmt(block)} km", easy, 1.0, block, PaceZone.TEMPO)
            }
        } else null

        val runs = ArrayList<PlanDay>()
        runs += PlanDay("${idPrefix}race-w$n-r1", "Rodaje suave", DayKind.RUN,
            "${fmt(easy)} km a ritmo conversacional (zona 2).$walkNote", 0, easy, Workout.easy(easy))
        runs += PlanDay("${idPrefix}race-w$n-r2", "Calidad", DayKind.RUN, quality.first, 0, qualityKm, quality.second)
        for (extra in 0 until k - 3) {
            if (extra == 0 && second != null) {
                runs += PlanDay("${idPrefix}race-w$n-x$extra", "Calidad 2", DayKind.RUN, second.first, 0, easy, second.second)
            } else {
                runs += PlanDay("${idPrefix}race-w$n-x$extra", "Rodaje extra", DayKind.RUN, "${fmt(easy)} km muy suaves. Recuperación activa.", 0, easy, Workout.easy(easy))
            }
        }
        val longWorkout = if (hasGoal && phase == "Pico" && d >= 10 && long >= 8) {
            // Últimos km de la tirada larga a ritmo de carrera
            val fast = r05(min(3.0, long * 0.25))
            Workout(
                "Tirada larga con final a ritmo",
                listOf(
                    WorkoutStep(StepKind.RUN, distanceM = (long - fast) * 1000, zone = PaceZone.LONG),
                    WorkoutStep(StepKind.RUN, distanceM = fast * 1000, zone = PaceZone.RACE),
                ),
            )
        } else Workout.easy(long, PaceZone.LONG, "Tirada larga")
        runs += PlanDay("${idPrefix}race-w$n-long", "Tirada larga", DayKind.RUN,
            "${fmt(long)} km suaves. Es la sesión más importante de la semana.$walkNote", 0, long, longWorkout)
        if (k == 2) runs.removeAt(0)
        return runs
    }
}
