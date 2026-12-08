package com.leveluprun.app.training

import android.content.Context
import com.leveluprun.app.data.JsonFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

@Serializable
enum class DayType(val label: String, val short: String, val emoji: String) {
    CARDIO_TECH("Cardio + técnica", "C+T", "🏃"),
    TECH("Técnica", "TÉC", "🎯"),
    BODYWEIGHT("Peso corporal", "PC", "💪"),
    REST("Descanso", "DESC", "🛌"),
    RACE("Día de carrera", "RACE", "🏁"),
}

@Serializable
data class ScheduleState(
    /** Semana tipo: nombre del día (MONDAY…) -> tipo */
    val week: Map<String, DayType> = defaultWeek(),
    /** Cambios puntuales por fecha ISO */
    val overrides: Map<String, DayType> = emptyMap(),
)

/**
 * Semana tipo para principiante → 10K: 3 días de carrera con técnica, 1 de técnica,
 * 1 de peso corporal y 2 de descanso. Nunca dos días de carrera seguidos al principio.
 */
fun defaultWeek(): Map<String, DayType> = mapOf(
    DayOfWeek.MONDAY.name to DayType.CARDIO_TECH,
    DayOfWeek.TUESDAY.name to DayType.BODYWEIGHT,
    DayOfWeek.WEDNESDAY.name to DayType.REST,
    DayOfWeek.THURSDAY.name to DayType.CARDIO_TECH,
    DayOfWeek.FRIDAY.name to DayType.TECH,
    DayOfWeek.SATURDAY.name to DayType.CARDIO_TECH,
    DayOfWeek.SUNDAY.name to DayType.REST,
)

class ScheduleRepository(context: Context) {
    private val store = JsonFile(File(context.filesDir, "schedule.json"), ScheduleState.serializer()) { ScheduleState() }
    private val _state = MutableStateFlow(store.read())
    val state: StateFlow<ScheduleState> = _state.asStateFlow()

    private fun update(f: (ScheduleState) -> ScheduleState) {
        val v = f(_state.value)
        _state.value = v
        store.write(v)
    }

    fun typeFor(date: LocalDate, s: ScheduleState = _state.value): DayType =
        s.overrides[date.toString()] ?: s.week[date.dayOfWeek.name] ?: DayType.REST

    fun setWeekDay(day: DayOfWeek, type: DayType) = update { it.copy(week = it.week + (day.name to type)) }

    fun setDate(date: LocalDate, type: DayType) = update {
        val base = it.week[date.dayOfWeek.name]
        it.copy(overrides = if (base == type) it.overrides - date.toString() else it.overrides + (date.toString() to type))
    }

    fun clearDate(date: LocalDate) = update { it.copy(overrides = it.overrides - date.toString()) }

    /** Restaura la semana recomendada manteniendo los días de carrera. */
    fun resetWeek() = update { ScheduleState(overrides = it.overrides.filterValues { v -> v == DayType.RACE }) }
}
