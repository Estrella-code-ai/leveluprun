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
import java.time.DayOfWeek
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

data class QuestItem(
    val id: String,
    val label: String,
    val target: Int,
    val unit: String,
    val step: Int,
    /** Ejercicio de la biblioteca con explicación y vídeo */
    val exerciseId: String?,
)

data class DailyQuest(
    val focus: String,
    val items: List<QuestItem>,
    val runKm: Double,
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

        /**
         * Misión diaria centrada en running. Cada día de la semana tiene un foco
         * (técnica, velocidad, fuerza de corredor, cadencia, potencia, movilidad)
         * y todo escala con tu rango hasta llegar a 10 km diarios en rango S.
         */
        fun questFor(level: Int, date: LocalDate = LocalDate.now()): DailyQuest {
            val tier = Rank.forLevel(level).ordinal
            val sets = 3 + tier / 2
            val reps = 20 + 15 * tier
            val strides = 4 + tier
            val minutes = 5 + tier
            val km = listOf(1.0, 2.0, 3.0, 5.0, 7.0, 10.0)[tier]
            fun drill(id: String, label: String, target: Int, unit: String, step: Int = 1) =
                QuestItem(id, label, target, unit, step, "ex-$id")
            return when (date.dayOfWeek) {
                DayOfWeek.MONDAY -> DailyQuest("Técnica: elevación de rodilla", listOf(
                    drill("a-skip", "Skipping A (20 m)", sets, "series"),
                    drill("butt-kicks", "Talones al glúteo (20 m)", sets, "series"),
                ), km)
                DayOfWeek.TUESDAY -> DailyQuest("Velocidad", listOf(
                    drill("strides", "Rectas progresivas (80 m)", strides, "rectas"),
                    drill("fast-feet", "Pies rápidos (10 s)", sets + 1, "series"),
                ), km)
                DayOfWeek.WEDNESDAY -> DailyQuest("Fuerza de corredor", listOf(
                    drill("calf-raise", "Elevación de gemelos", reps, "reps", 5),
                    drill("glute-bridge", "Puente de glúteo", reps, "reps", 5),
                ), km)
                DayOfWeek.THURSDAY -> DailyQuest("Técnica: apoyo activo", listOf(
                    if (tier >= 1) drill("b-skip", "Skipping B (20 m)", sets, "series")
                    else drill("a-march", "Marcha A (20 m)", sets, "series"),
                    drill("ankling", "Skipping bajo (20 m)", sets, "series"),
                ), km)
                DayOfWeek.FRIDAY -> DailyQuest("Cadencia", listOf(
                    drill("cadence-run", "Carrera a 170–180 ppm (1 min)", sets + 2, "bloques"),
                    drill("high-knees", "Rodillas arriba (15 m)", sets, "series"),
                ), km)
                DayOfWeek.SATURDAY -> DailyQuest("Potencia", listOf(
                    if (tier >= 2) drill("bounding", "Multisaltos (30 m)", sets, "series")
                    else drill("carioca", "Carioca (20 m por lado)", sets, "series"),
                    if (tier >= 2) drill("hill-sprints", "Sprints en cuesta (10 s)", strides, "sprints")
                    else drill("squat", "Sentadillas", reps, "reps", 5),
                ), km)
                else -> DailyQuest("Movilidad y recuperación", listOf(
                    drill("hip-mob", "Movilidad de cadera", minutes, "min"),
                    drill("arm-swing", "Braceo (30 s)", sets, "series"),
                ), (km / 2).coerceAtLeast(1.0))
            }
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

    /** Comprueba si la misión diaria de hoy está completa y entrega la recompensa una vez. */
    fun checkQuest(todayKm: Double) {
        val q = questFor(level)
        val p = questProgress()
        val allDone = q.items.all { (p.counts[it.id] ?: 0) >= it.target }
        if (!p.rewarded && allDone && todayKm >= q.runKm) {
            update { it.copy(quests = it.quests + (today() to p.copy(rewarded = true))) }
            _events.tryEmit(SystemEvent.QuestCompleted)
            addXp(QUEST_XP, "Misión diaria completada")
            // Recompensa clásica: +1 punto de VIT y AGI no asignable
            update {
                val m = it.stats.toMutableMap()
                m[Stat.VIT.name] = (m[Stat.VIT.name] ?: 10) + 1
                it.copy(stats = m)
            }
        }
    }

    /** ¿Ayer quedó la misión sin completar (y aún no se avisó)? */
    fun pendingPenalty(): Boolean {
        val y = LocalDate.now().minusDays(1).toString()
        val s = _state.value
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
