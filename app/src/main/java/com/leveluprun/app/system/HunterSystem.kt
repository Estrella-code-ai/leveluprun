package com.leveluprun.app.system

import android.content.Context
import com.leveluprun.app.data.ActivityRecord
import com.leveluprun.app.data.ActivitySummary
import com.leveluprun.app.data.JsonFile
import com.leveluprun.app.analysis.Analysis
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

enum class Stat(val short: String, val label: String, val description: String) {
    STR("FUE", "Fuerza", "Aumenta con tus sesiones de fuerza"),
    VIT("VIT", "Vitalidad", "Más HP. Resistencia a la fatiga"),
    AGI("AGI", "Agilidad", "Velocidad y ritmo"),
    INT("INT", "Inteligencia", "Estrategia de entrenamiento"),
    SEN("SEN", "Percepción", "Escucha a tu cuerpo"),
}

enum class Rank(val letter: String, val minLevel: Int, val title: String) {
    E("E", 1, "Cazador de rango E"),
    D("D", 10, "Cazador de rango D"),
    C("C", 20, "Cazador de rango C"),
    B("B", 30, "Cazador de rango B"),
    A("A", 40, "Cazador de rango A"),
    S("S", 50, "Cazador de rango S"),
    ;

    companion object {
        fun forLevel(level: Int): Rank = entries.last { level >= it.minLevel }
    }
}

@Serializable
data class QuestProgress(
    /** id del objetivo -> cantidad hecha */
    val counts: Map<String, Int> = emptyMap(),
    val rewarded: Boolean = false,
)

@Serializable
data class PlayerState(
    val totalXp: Int = 0,
    val spentPoints: Int = 0,
    val stats: Map<String, Int> = Stat.entries.associate { it.name to 10 },
    /** Fecha ISO (yyyy-MM-dd) -> progreso de la misión diaria */
    val quests: Map<String, QuestProgress> = emptyMap(),
    val strengthSessions: Int = 0,
    val penaltyAcknowledged: String? = null,
)

enum class QuestKind { WARMUP, DRILL, RUN, BODYWEIGHT, RECOVERY }

data class QuestItem(
    val id: String,
    val label: String,
    /** Series / rectas / minutos a completar */
    val target: Int,
    val unit: String,
    val step: Int,
    /** Ejercicio de la biblioteca con explicación, 3D y vídeo */
    val exerciseId: String?,
    val kind: QuestKind = QuestKind.DRILL,
    /** Repeticiones (o segundos) por serie en los días de peso corporal */
    val reps: Int = 0,
    val repsUnit: String = "",
    val adjustable: Boolean = false,
    val detail: String = "",
)

data class DailyQuest(
    val dayType: com.leveluprun.app.training.DayType,
    val focus: String,
    val items: List<QuestItem>,
    val runKm: Double,
    /** Sesión del plan que se completa al cumplir la distancia */
    val planDayId: String? = null,
    /** Ritmo objetivo principal del día (s/km, 0 = sin objetivo) */
    val paceGoal: Int = 0,
    val paceZone: com.leveluprun.app.training.PaceZone? = null,
    /** Entrenamiento guiado por voz del día */
    val workout: com.leveluprun.app.training.Workout? = null,
)

sealed class SystemEvent {
    data class LevelUp(val newLevel: Int, val rankChanged: Boolean, val rank: Rank) : SystemEvent()
    data class XpGained(val amount: Int, val reason: String) : SystemEvent()
    data object QuestCompleted : SystemEvent()
}

/**
 * El "Sistema" inspirado en Solo Leveling: nivel, XP, rangos E→S, estadísticas
 * asignables y la Misión Diaria "Preparación para volverse fuerte".
 */
class HunterSystem(context: Context) {
    private val store = JsonFile(File(context.filesDir, "system.json"), PlayerState.serializer()) { PlayerState() }
    private val _state = MutableStateFlow(store.read())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<SystemEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SystemEvent> = _events.asSharedFlow()

    private fun update(f: (PlayerState) -> PlayerState) {
        val v = f(_state.value)
        _state.value = v
        store.write(v)
    }

    companion object {
        /** XP necesaria para pasar del nivel n al n+1. */
        fun xpToNext(level: Int): Int = 60 + 30 * level

        fun levelFor(totalXp: Int): Int {
            var lvl = 1
            var remaining = totalXp
            while (remaining >= xpToNext(lvl)) {
                remaining -= xpToNext(lvl); lvl++
            }
            return lvl
        }

        fun xpIntoLevel(totalXp: Int): Pair<Int, Int> {
            var lvl = 1
            var remaining = totalXp
            while (remaining >= xpToNext(lvl)) {
                remaining -= xpToNext(lvl); lvl++
            }
            return remaining to xpToNext(lvl)
        }

        fun today(): String = LocalDate.now().toString()

        fun dateOf(epochMs: Long): String =
            Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().toString()

        /** XP por actividad: km × factor del modo + desnivel + minutos. */
        fun xpFor(record: ActivityRecord): Int {
            val s = Analysis.summary(record)
            val km = s.distanceM / 1000.0
            return (km * record.type.xpPerKm + s.elevationGainM / 10.0 + s.movingTimeS / 120.0).roundToInt()
        }

        const val QUEST_XP = 40
    }

    val level: Int get() = levelFor(_state.value.totalXp)

    fun availablePoints(s: PlayerState = _state.value): Int = (levelFor(s.totalXp) - 1) * 3 - s.spentPoints

    fun addXp(amount: Int, reason: String) {
        if (amount <= 0) return
        val before = levelFor(_state.value.totalXp)
        update { it.copy(totalXp = it.totalXp + amount) }
        val after = levelFor(_state.value.totalXp)
        _events.tryEmit(SystemEvent.XpGained(amount, reason))
        if (after > before) {
            val rankChanged = Rank.forLevel(after) != Rank.forLevel(before)
            _events.tryEmit(SystemEvent.LevelUp(after, rankChanged, Rank.forLevel(after)))
        }
    }

    fun allocate(stat: Stat) {
        if (availablePoints() <= 0) return
        update {
            val m = it.stats.toMutableMap()
            m[stat.name] = (m[stat.name] ?: 10) + 1
            it.copy(stats = m, spentPoints = it.spentPoints + 1)
        }
    }

    fun questProgress(date: String = today()): QuestProgress = _state.value.quests[date] ?: QuestProgress()

    fun setQuestCount(itemId: String, value: Int) {
        val d = today()
        update {
            val cur = it.quests[d] ?: QuestProgress()
            it.copy(quests = it.quests + (d to cur.copy(counts = cur.counts + (itemId to value.coerceAtLeast(0)))))
        }
    }

    fun isDone(item: QuestItem, p: QuestProgress, todayKm: Double, quest: DailyQuest): Boolean =
        if (item.kind == QuestKind.RUN) todayKm >= quest.runKm else (p.counts[item.id] ?: 0) >= item.target

    /** Comprueba si la misión diaria de hoy está completa y entrega la recompensa una vez. */
    fun checkQuest(quest: DailyQuest, todayKm: Double): Boolean {
        val p = questProgress()
        val allDone = quest.items.all { isDone(it, p, todayKm, quest) } && todayKm >= quest.runKm
        if (!p.rewarded && allDone) {
            update { it.copy(quests = it.quests + (today() to p.copy(rewarded = true))) }
            _events.tryEmit(SystemEvent.QuestCompleted)
            val rest = quest.dayType == com.leveluprun.app.training.DayType.REST
            val race = quest.dayType == com.leveluprun.app.training.DayType.RACE
            addXp(if (rest) 15 else if (race) 200 else QUEST_XP, if (race) "¡Carrera completada!" else "Misión diaria completada")
            update {
                val m = it.stats.toMutableMap()
                val stat = when (quest.dayType) {
                    com.leveluprun.app.training.DayType.CARDIO_TECH -> Stat.VIT
                    com.leveluprun.app.training.DayType.TECH -> Stat.AGI
                    com.leveluprun.app.training.DayType.BODYWEIGHT -> Stat.STR
                    com.leveluprun.app.training.DayType.REST -> Stat.SEN
                    com.leveluprun.app.training.DayType.RACE -> Stat.AGI
                }
                m[stat.name] = (m[stat.name] ?: 10) + 1
                it.copy(stats = m)
            }
            return true
        }
        return false
    }

    /** ¿Ayer quedó la misión sin completar (y aún no se avisó)? Los días de descanso no penalizan. */
    fun pendingPenalty(yesterdayWasRest: Boolean): Boolean {
        val y = LocalDate.now().minusDays(1).toString()
        val s = _state.value
        if (yesterdayWasRest) return false
        if (s.penaltyAcknowledged == today()) return false
        if (s.quests.isEmpty()) return false
        return s.quests[y]?.rewarded != true
    }

    fun acknowledgePenalty() = update { it.copy(penaltyAcknowledged = today()) }

    fun recordStrengthSession() {
        update {
            val m = it.stats.toMutableMap()
            m[Stat.STR.name] = (m[Stat.STR.name] ?: 10) + 1
            it.copy(strengthSessions = it.strengthSessions + 1, stats = m)
        }
        addXp(25, "Sesión de fuerza")
    }

    /** Títulos desbloqueados según tu historial. */
    fun titles(history: List<ActivitySummary>): List<String> {
        val out = mutableListOf("El que despertó")
        val longest = history.maxOfOrNull { it.distanceM } ?: 0.0
        val total = history.sumOf { it.distanceM } / 1000.0
        if (history.isNotEmpty()) out += "El que dio el primer paso"
        if (longest >= 5000) out += "Superviviente del 5K"
        if (longest >= 10000) out += "Conquistador del 10K"
        if (longest >= 21097) out += "Señor de la media maratón"
        if (total >= 100) out += "Caminante de 100 km"
        if (total >= 500) out += "Monarca de los caminos"
        if (history.any { it.elevationGainM >= 500 }) out += "Escalador de mazmorras"
        return out
    }

    /** Fatiga (0-100) según la carga de los últimos 3 días. */
    fun fatigue(history: List<ActivitySummary>): Int {
        val since = System.currentTimeMillis() - 3L * 24 * 3600 * 1000
        val load = history.filter { it.startTime >= since }.sumOf { it.movingTimeS / 60.0 }
        return (load / 2.4).roundToInt().coerceIn(0, 100)
    }

    fun streakDays(history: List<ActivitySummary>): Int {
        val days = history.map { dateOf(it.startTime) }.toSet() +
            _state.value.quests.filter { it.value.rewarded }.keys
        var d = LocalDate.now()
        if (!days.contains(d.toString())) d = d.minusDays(1)
        var n = 0
        while (days.contains(d.toString())) {
            n++; d = d.minusDays(1)
        }
        return n
    }
}
