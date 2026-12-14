package com.leveluprun.app.training

import android.content.Context
import com.leveluprun.app.data.JsonFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.io.File
import java.util.UUID

@Serializable
enum class Level(val label: String, val rank: String) {
    BEGINNER("Principiante", "E"),
    INTERMEDIATE("Intermedio", "C"),
    ADVANCED("Avanzado", "A"),
    PRO("Profesional", "S"),
}

@Serializable
enum class ExerciseCategory(val label: String) {
    RUN("Carrera"),
    STRENGTH("Fuerza"),
    CORE("Core"),
    MOBILITY("Movilidad"),
    DRILLS("Técnica"),
}

@Serializable
data class Exercise(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: ExerciseCategory,
    val level: Level,
    /** Ej.: "3 × 12", "4 × 30 s", "20 min" */
    val dose: String,
    val description: String,
    val custom: Boolean = false,
    /** Enlace a un vídeo demostrativo. Vacío = búsqueda automática en YouTube. */
    val videoUrl: String = "",
    /** Texto para buscar el vídeo si no hay enlace (mejor en inglés para técnica). */
    val videoQuery: String = "",
) {
    fun videoLink(): String = videoUrl.ifBlank {
        val q = videoQuery.ifBlank { "$name ejercicio running" }
        "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode(q, "UTF-8")
    }
}

@Serializable
enum class DayKind(val label: String) { RUN("Carrera"), STRENGTH("Fuerza"), REST("Descanso"), RACE("Carrera objetivo") }

@Serializable
data class PlanDay(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val kind: DayKind,
    val details: String,
    val minutes: Int = 0,
    /** Distancia objetivo en km (0 = se calcula a partir de los minutos) */
    val km: Double = 0.0,
    /** Entrenamiento estructurado (series, sprints, tempo) guiado por voz */
    val workout: Workout? = null,
)

@Serializable
data class PlanWeek(val number: Int, val focus: String, val days: List<PlanDay>)

@Serializable
data class TrainingPlan(
    val id: String,
    val name: String,
    val level: Level,
    val goal: String,
    val weeks: List<PlanWeek>,
    /** Si tiene fecha de inicio (lunes ISO), cada semana del plan cae en una semana real del calendario */
    val startDate: String? = null,
    /** Versión del generador (para regenerar planes antiguos con las mejoras nuevas) */
    val version: Int = 1,
)

@Serializable
data class RaceGoal(
    val name: String,
    /** Fecha ISO */
    val date: String,
    val distanceKm: Double,
    /** Tiempo objetivo en segundos (0 = solo terminarla) */
    val targetSeconds: Int = 0,
    /** VDOT estimado al crear el plan (punto de partida de la progresión de ritmos) */
    val startVdot: Double = 0.0,
)

@Serializable
data class TrainingState(
    val exercises: List<Exercise> = DefaultContent.exercises(),
    val plans: List<TrainingPlan> = DefaultContent.plans(),
    val activePlanId: String? = DefaultContent.BEGINNER_10K,
    val completedDays: Set<String> = emptySet(),
    /** Ejercicios por defecto que el usuario ha borrado (para no volver a añadirlos). */
    val deletedDefaultIds: Set<String> = emptySet(),
    /** Repeticiones actuales por ejercicio de peso corporal (las vas subiendo tú) */
    val bodyweightReps: Map<String, Int> = emptyMap(),
    /** Antiguo: una sola carrera (se migra a [races]) */
    val race: RaceGoal? = null,
    /** Carreras objetivo (puedes tener varias) */
    val races: List<RaceGoal> = emptyList(),
) {
    /** Todas las carreras ordenadas por fecha. */
    fun allRaces(): List<RaceGoal> = (races + listOfNotNull(race)).distinctBy { it.date + it.name }.sortedBy { it.date }

    /** La próxima carrera desde [from] (incluido ese día). */
    fun nextRace(from: java.time.LocalDate = java.time.LocalDate.now()): RaceGoal? =
        allRaces().firstOrNull { !java.time.LocalDate.parse(it.date).isBefore(from) }

    fun raceOn(date: java.time.LocalDate): RaceGoal? = allRaces().firstOrNull { it.date == date.toString() }
}

class TrainingRepository(context: Context) {
    private val store = JsonFile(File(context.filesDir, "training.json"), TrainingState.serializer()) { TrainingState() }
    private val _state = MutableStateFlow(migrate(store.read()))

    /** Añade ejercicios nuevos de versiones posteriores y completa datos de vídeo de los existentes. */
    private fun migrate(s: TrainingState): TrainingState {
        val defaults = DefaultContent.exercises().associateBy { it.id }
        val updated = s.exercises.map { e ->
            val d = defaults[e.id]
            if (d != null && e.videoQuery.isBlank() && e.videoUrl.isBlank()) e.copy(videoQuery = d.videoQuery) else e
        }
        val missing = defaults.values.filter { d -> updated.none { it.id == d.id } && d.id !in s.deletedDefaultIds }
        return s.copy(exercises = updated + missing)
    }
    val state: StateFlow<TrainingState> = _state.asStateFlow()

    private fun update(f: (TrainingState) -> TrainingState) {
        val v = f(_state.value)
        _state.value = v
        store.write(v)
    }

    fun upsertExercise(e: Exercise) = update { s ->
        val exists = s.exercises.any { it.id == e.id }
        s.copy(exercises = if (exists) s.exercises.map { if (it.id == e.id) e else it } else s.exercises + e)
    }

    fun deleteExercise(id: String) = update { s ->
        s.copy(exercises = s.exercises.filterNot { it.id == id }, deletedDefaultIds = s.deletedDefaultIds + id)
    }

    fun exercise(id: String): Exercise? = _state.value.exercises.firstOrNull { it.id == id }

    fun resetExercises() = update {
        it.copy(exercises = DefaultContent.exercises() + it.exercises.filter { e -> e.custom }, deletedDefaultIds = emptySet())
    }

    fun setActivePlan(id: String) = update { it.copy(activePlanId = id) }

    /** Guarda las carreras objetivo, su plan encadenado y lo activa. */
    fun setRaces(races: List<RaceGoal>, plan: TrainingPlan) = update { s ->
        s.copy(
            race = null,
            races = races.sortedBy { it.date },
            plans = s.plans.filterNot { it.id == RacePlanner.PLAN_ID } + plan,
            activePlanId = plan.id,
        )
    }

    fun clearRace() = update { s ->
        s.copy(
            race = null,
            races = emptyList(),
            plans = s.plans.filterNot { it.id == RacePlanner.PLAN_ID },
            activePlanId = if (s.activePlanId == RacePlanner.PLAN_ID) DefaultContent.BEGINNER_10K else s.activePlanId,
        )
    }

    fun toggleDay(dayId: String) = update {
        it.copy(completedDays = if (dayId in it.completedDays) it.completedDays - dayId else it.completedDays + dayId)
    }

    fun setReps(exerciseId: String, reps: Int) = update {
        it.copy(bodyweightReps = it.bodyweightReps + (exerciseId to reps.coerceIn(1, 999)))
    }

    fun markDayDone(dayId: String) = update { it.copy(completedDays = it.completedDays + dayId) }

    fun updateDay(planId: String, day: PlanDay) = update { s ->
        s.copy(plans = s.plans.map { p ->
            if (p.id != planId) p else p.copy(weeks = p.weeks.map { w ->
                w.copy(days = w.days.map { if (it.id == day.id) day else it })
            })
        })
    }

    /** Siguiente sesión pendiente del plan activo. */
    fun nextSession(): Pair<PlanWeek, PlanDay>? {
        val s = _state.value
        val plan = s.plans.firstOrNull { it.id == s.activePlanId } ?: return null
        for (w in plan.weeks) for (d in w.days) {
            if (d.kind != DayKind.REST && d.id !in s.completedDays) return w to d
        }
        return null
    }
}
