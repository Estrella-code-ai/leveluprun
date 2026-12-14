package com.leveluprun.app.training

import com.leveluprun.app.system.DailyQuest
import com.leveluprun.app.system.QuestItem
import com.leveluprun.app.system.QuestKind
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Construye la sesión (y misión diaria) de cada día según el tipo de día del calendario,
 * tu rango y el plan activo.
 *
 * Basado en: técnica antes de correr (drills de Chari Hawkins: skipping A/B, talones,
 * skipping bajo, drill de pared, pierna rápida, rectas), 80 % suave / 20 % intenso,
 * fuerza y pliometría para la economía de carrera y progresión gradual.
 */
object DailyPlanner {
    /** Ritmo suave estimado por rango (min/km) para convertir minutos del plan en distancia. */
    private val easyPace = listOf(7.5, 6.8, 6.2, 5.7, 5.2, 4.8)

    val defaultReps = mapOf(
        "ex-squat" to 12, "ex-lunge" to 10, "ex-pushup-knees" to 8, "ex-pushup" to 10,
        "ex-glute-bridge" to 15, "ex-calf-raise" to 20, "ex-plank" to 30, "ex-mountain-climber" to 20,
        "ex-crunch" to 15, "ex-single-leg-calf" to 12,
    )

    fun repsFor(id: String, training: TrainingState): Int = training.bodyweightReps[id] ?: defaultReps[id] ?: 10

    /**
     * Sesión de carrera que toca en [date]. Con plan de carrera (fechado), la n-ésima sesión de la
     * semana del plan cae en el n-ésimo día de "Cardio + técnica" de esa semana. Con un plan normal,
     * es la siguiente sesión pendiente.
     */
    fun runFor(date: LocalDate, training: TrainingState, typeOf: (LocalDate) -> DayType): Pair<PlanWeek, PlanDay>? {
        val plan = training.plans.firstOrNull { it.id == training.activePlanId } ?: return null
        val start = plan.startDate?.let { LocalDate.parse(it) } ?: run {
            // Plan sin fechas: las sesiones pendientes se reparten en los próximos días de cardio
            val today = LocalDate.now()
            if (date.isBefore(today)) return null
            val pending = plan.weeks.flatMap { w -> w.days.filter { (it.kind == DayKind.RUN || it.kind == DayKind.RACE) && it.id !in training.completedDays }.map { w to it } }
            var n = 0
            var d = today
            while (d.isBefore(date)) {
                if (typeOf(d) == DayType.CARDIO_TECH) n++
                d = d.plusDays(1)
            }
            return pending.getOrNull(n)
        }
        if (date.isBefore(start)) return null
        val weekIdx = (java.time.temporal.ChronoUnit.DAYS.between(start, date) / 7).toInt()
        val week = plan.weeks.getOrNull(weekIdx) ?: return null
        val monday = start.plusWeeks(weekIdx.toLong())
        var nth = 0
        var d = monday
        while (d.isBefore(date)) {
            if (typeOf(d) == DayType.CARDIO_TECH) nth++
            d = d.plusDays(1)
        }
        val runs = week.days.filter { it.kind == DayKind.RUN }
        return runs.getOrNull(nth)?.let { week to it }
    }

    fun build(
        date: LocalDate, type: DayType, tier: Int, training: TrainingState,
        typeOf: (LocalDate) -> DayType = { type }, paces: PaceSet? = null,
    ): DailyQuest {
        val sets = 2 + (tier + 1) / 2          // 2,3,3,4,4,5
        val strides = 4 + tier                 // 4..9
        val rot = date.dayOfYear % 3

        fun drill(id: String, label: String, target: Int, unit: String = "series", detail: String = "") =
            QuestItem("ex-$id", label, target, unit, 1, "ex-$id", QuestKind.DRILL, detail = detail)

        return when (type) {
            DayType.CARDIO_TECH -> {
                val next = runFor(date, training, typeOf)
                val minutes = next?.second?.minutes?.takeIf { it > 0 } ?: (25 + tier * 8)
                // Distancia objetivo: la del plan, o el tiempo de carrera a tu ritmo suave (redondeado a 0,5 km)
                val km = next?.second?.km?.takeIf { it > 0 }
                    ?: max(1.0, ((minutes * 0.75) / easyPace[tier] * 2).roundToInt() / 2.0)
                val workout = next?.second?.workout ?: Workout.easy(km)
                val zone = workout.mainZone
                val pace = paces?.of(zone) ?: 0
                val runDetail = (next?.second?.details ?: "Carrera continua suave (puedes hablar)") +
                    (if (pace > 0) "\nRitmo objetivo (${zone.label.lowercase()}): ${Paces.fmt(pace)} /km" else "") +
                    (if (workout.steps.size > 1) "\nGuiado por voz: ${workout.describe(paces)}" else "")
                val warm = when (rot) {
                    0 -> listOf(drill("ankling", "Skipping bajo (20 m)", sets), drill("a-skip", "Skipping A (20 m)", sets),
                        drill("butt-kicks", "Talones al glúteo (20 m)", sets))
                    1 -> listOf(
                        if (tier >= 1) drill("b-skip", "Skipping B (20 m)", sets) else drill("a-march", "Marcha A (20 m)", sets),
                        drill("high-knees", "Rodillas arriba (15 m)", sets), drill("carioca", "Carioca (20 m por lado)", sets))
                    else -> listOf(drill("wall-drill", "Drill de pared (10 cambios)", sets), drill("fast-feet", "Pies rápidos (10 s)", sets),
                        drill("a-skip", "Skipping A (20 m)", sets))
                }
                DailyQuest(
                    dayType = type,
                    focus = "Cardio + técnica",
                    items = listOf(
                        QuestItem("warmup", "Calentamiento: 5 min trote muy suave + movilidad", 1, "hecho", 1, "ex-hip-mob", QuestKind.WARMUP),
                    ) + warm + listOf(
                        QuestItem("run", workout.title.ifBlank { "Carrera" }, 1, "", 1, null, QuestKind.RUN, detail = runDetail),
                        drill("strides", "Rectas progresivas (80 m) al terminar", strides, "rectas"),
                        QuestItem("cooldown", "Vuelta a la calma: 5 min caminando + estirar gemelos", 1, "hecho", 1, "ex-calf-stretch", QuestKind.WARMUP),
                    ),
                    runKm = km,
                    planDayId = next?.second?.id,
                    paceGoal = pace,
                    paceZone = zone,
                    workout = workout,
                )
            }
            DayType.TECH -> DailyQuest(
                dayType = type,
                focus = "Escuela de técnica",
                items = listOf(
                    QuestItem("warmup", "Trote suave 10 min", 10, "min", 1, "ex-easy-run", QuestKind.WARMUP),
                    drill("arm-swing", "Braceo (30 s)", sets),
                    drill("ankling", "Skipping bajo (20 m)", sets),
                    if (tier >= 1) drill("b-skip", "Skipping B (20 m)", sets) else drill("a-march", "Marcha A (20 m)", sets),
                    drill("a-skip", "Skipping A (20 m)", sets),
                    drill("butt-kicks", "Talones al glúteo (20 m)", sets),
                    drill("wall-drill", "Drill de pared (10 cambios)", sets),
                    drill("fast-feet", "Pies rápidos / pierna rápida (10 s)", sets),
                    drill("strides", "Rectas progresivas (80 m)", strides, "rectas"),
                ),
                runKm = 0.0,
            )
            DayType.BODYWEIGHT -> {
                val list = buildList {
                    add("ex-squat" to "Sentadillas")
                    add("ex-lunge" to "Zancadas (por pierna)")
                    add(if (tier >= 1) "ex-pushup" to "Flexiones" else "ex-pushup-knees" to "Flexiones con rodillas")
                    add("ex-glute-bridge" to "Puente de glúteo")
                    add("ex-calf-raise" to "Elevación de gemelos")
                    add("ex-mountain-climber" to "Escaladores (total)")
                    add("ex-plank" to "Plancha")
                }
                DailyQuest(
                    dayType = type,
                    focus = "Fuerza con peso corporal",
                    items = list.map { (id, label) ->
                        val isPlank = id == "ex-plank"
                        QuestItem(
                            id, label, 3, "series", 1, id, QuestKind.BODYWEIGHT,
                            reps = repsFor(id, training), repsUnit = if (isPlank) "s" else "reps", adjustable = true,
                        )
                    },
                    runKm = 0.0,
                )
            }
            DayType.RACE -> {
                val race = training.raceOn(date) ?: training.nextRace(date)
                val km = race?.distanceKm ?: 10.0
                val pace = paces?.race ?: 0
                DailyQuest(
                    dayType = type,
                    focus = race?.name ?: "Carrera",
                    items = listOf(
                        QuestItem("warmup", "Calentamiento: 10 min suave + movilidad", 1, "hecho", 1, "ex-hip-mob", QuestKind.WARMUP),
                        drill("a-skip", "Skipping A (20 m)", 2),
                        drill("strides", "Rectas progresivas (80 m)", 3, "rectas"),
                        QuestItem("run", "¡Carrera!", 1, "", 1, null, QuestKind.RUN,
                            detail = "Sal controlado, mantén en la mitad y aprieta al final. Disfrútala." +
                                if (pace > 0) "\nRitmo objetivo: ${Paces.fmt(pace)} /km" + (race?.targetSeconds?.takeIf { it > 0 }?.let { " (meta ${Paces.fmtTime(it)})" } ?: "") else ""),
                    ),
                    runKm = km,
                    planDayId = race?.let { RacePlanner.raceDayId(it) } ?: "race-day",
                    paceGoal = pace,
                    paceZone = PaceZone.RACE,
                    workout = Workout(race?.name ?: "Carrera", listOf(WorkoutStep(StepKind.RUN, distanceM = km * 1000, zone = PaceZone.RACE))),
                )
            }
            DayType.REST -> DailyQuest(
                dayType = type,
                focus = "Descanso y recuperación",
                items = listOf(
                    QuestItem("ex-foot-roll", "Rodar la planta del pie con una pelota (1 min por pie)", 1, "hecho", 1, "ex-foot-roll", QuestKind.RECOVERY),
                    QuestItem("ex-calf-stretch", "Estiramiento de gemelo y sóleo", 1, "hecho", 1, "ex-calf-stretch", QuestKind.RECOVERY),
                    QuestItem("sleep", "Dormir 7–9 horas", 1, "hecho", 1, null, QuestKind.RECOVERY),
                ),
                runKm = 0.0,
            )
        }
    }

    /** Siguiente sesión de carrera pendiente del plan activo. */
    fun nextRun(training: TrainingState): Pair<PlanWeek, PlanDay>? {
        val plan = training.plans.firstOrNull { it.id == training.activePlanId } ?: return null
        for (w in plan.weeks) for (d in w.days) {
            if ((d.kind == DayKind.RUN || d.kind == DayKind.RACE) && d.id !in training.completedDays) return w to d
        }
        return null
    }

    fun nextStrength(training: TrainingState): PlanDay? {
        val plan = training.plans.firstOrNull { it.id == training.activePlanId } ?: return null
        return plan.weeks.flatMap { it.days }.firstOrNull { it.kind == DayKind.STRENGTH && it.id !in training.completedDays }
    }
}
