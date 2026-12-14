package com.leveluprun.app

import android.app.Application
import com.leveluprun.app.ble.HeartRateManager
import com.leveluprun.app.data.ActivityRecord
import com.leveluprun.app.data.ActivityRepository
import com.leveluprun.app.data.ProfileRepository
import com.leveluprun.app.system.DailyQuest
import com.leveluprun.app.system.HunterSystem
import com.leveluprun.app.system.Rank
import com.leveluprun.app.training.DailyPlanner
import com.leveluprun.app.training.DayType
import com.leveluprun.app.training.ScheduleRepository
import com.leveluprun.app.tracking.TrackingService
import com.leveluprun.app.tracking.Tracker
import com.leveluprun.app.training.TrainingRepository
import org.osmdroid.config.Configuration
import java.io.File
import java.time.LocalDate

class LevelUpApp : Application() {
    lateinit var activities: ActivityRepository
    lateinit var profile: ProfileRepository
    lateinit var system: HunterSystem
    lateinit var training: TrainingRepository
    lateinit var schedule: ScheduleRepository
    lateinit var heartRate: HeartRateManager
    val tracker = Tracker()

    override fun onCreate() {
        super.onCreate()
        activities = ActivityRepository(this)
        profile = ProfileRepository(this)
        system = HunterSystem(this)
        training = TrainingRepository(this)
        schedule = ScheduleRepository(this)
        heartRate = HeartRateManager(this)
        TrackingService.createChannel(this)

        // OpenStreetMap: caché de teselas grande y duradera para usar el mapa sin cobertura
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = packageName
        cfg.osmdroidBasePath = File(filesDir, "osmdroid")
        cfg.osmdroidTileCache = File(cacheDir.parentFile, "osm-tiles").apply { mkdirs() }
        cfg.tileFileSystemCacheMaxBytes = 600L * 1024 * 1024
        cfg.tileFileSystemCacheTrimBytes = 500L * 1024 * 1024
        // Considera válidas las teselas guardadas durante 60 días (se usan sin red)
        cfg.expirationOverrideDuration = 60L * 24 * 3600 * 1000
        upgradeRacePlan()
        try {
            if (guideFile.exists()) tracker.setGuide(
                guideFile.readLines().mapNotNull { l -> l.split(",").takeIf { it.size == 2 }?.let { it[0].toDouble() to it[1].toDouble() } },
            )
        } catch (_: Exception) {
        }
    }

    private val guideFile get() = File(filesDir, "guide-route.txt")

    /** Guarda la ruta propuesta elegida (se ve en el mapa al correr, también sin internet). */
    fun setGuide(points: List<Pair<Double, Double>>) {
        tracker.setGuide(points)
        try {
            if (points.isEmpty()) guideFile.delete() else guideFile.writeText(points.joinToString("\n") { "${it.first},${it.second}" })
        } catch (_: Exception) {
        }
    }

    /** Regenera el plan de carrera creado con una versión anterior sin moverlo de fecha (y migra a varias carreras). */
    private fun upgradeRacePlan() {
        val s = training.state.value
        val races = s.allRaces()
        if (races.isEmpty()) return
        val plan = s.plans.firstOrNull { it.id == com.leveluprun.app.training.RacePlanner.PLAN_ID } ?: return
        if (plan.version >= com.leveluprun.app.training.RacePlanner.VERSION && s.race == null) return
        try {
            val withVdot = races.map { if (it.startVdot > 0) it else it.copy(startVdot = currentVdot()) }
            val runsPerWeek = schedule.state.value.week.values.count { it == DayType.CARDIO_TECH }
            val res = com.leveluprun.app.training.RacePlanner.generateMulti(
                withVdot, LocalDate.now(), recentLongestKm(), runsPerWeek, currentVdot(), plan.startDate?.let { LocalDate.parse(it) },
            )
            training.setRaces(withVdot, res.plan)
        } catch (_: Exception) {
        }
    }

    /** Misión / sesión de hoy según el calendario, tu rango y el plan activo. */
    fun questFor(date: LocalDate = LocalDate.now()): DailyQuest {
        val tier = Rank.forLevel(system.level).ordinal
        return DailyPlanner.build(date, schedule.typeFor(date), tier, training.state.value, { schedule.typeFor(it) }, pacesFor(date))
    }

    /** Forma actual (VDOT) estimada con tus carreras de las últimas 8 semanas. */
    fun currentVdot(): Double {
        val since = System.currentTimeMillis() - 56L * 24 * 3600 * 1000
        return activities.summaries.value
            .filter { it.type == com.leveluprun.app.data.ActivityType.RUN && it.startTime >= since && it.distanceM >= 1000 && it.movingTimeS > 0 }
            .maxOfOrNull { com.leveluprun.app.training.Paces.vdot(it.distanceM, it.movingTimeS.toDouble()) }
            ?.coerceIn(20.0, 75.0) ?: com.leveluprun.app.training.Paces.DEFAULT_VDOT
    }

    /**
     * Ritmos para un día. Con tiempo objetivo, los ritmos avanzan poco a poco desde tu forma inicial
     * hasta la del objetivo el día de la carrera (sin bajar nunca de tu forma actual).
     */
    fun pacesFor(date: LocalDate = LocalDate.now()): com.leveluprun.app.training.PaceSet {
        val P = com.leveluprun.app.training.Paces
        val st = training.state.value
        val race = st.nextRace(date)
        val current = currentVdot()
        if (race == null) return P.set(current)
        if (race.targetSeconds <= 0) return P.set(current, race.distanceKm)
        val goal = P.vdot(race.distanceKm * 1000, race.targetSeconds.toDouble())
        // el bloque de esta carrera empieza el lunes siguiente a la carrera anterior (o al inicio del plan)
        val prev = st.allRaces().lastOrNull { it.date < race.date }
        val plan = st.plans.firstOrNull { it.id == com.leveluprun.app.training.RacePlanner.PLAN_ID }
        val start = prev?.let { LocalDate.parse(it.date).with(java.time.DayOfWeek.MONDAY).plusWeeks(1) }
            ?: plan?.startDate?.let { LocalDate.parse(it) } ?: LocalDate.now()
        val end = LocalDate.parse(race.date)
        val total = java.time.temporal.ChronoUnit.DAYS.between(start, end).coerceAtLeast(1)
        val f = (java.time.temporal.ChronoUnit.DAYS.between(start, date).toDouble() / total).coerceIn(0.0, 1.0)
        val from = if (race.startVdot > 0) race.startVdot else current
        val v = maxOf(current, from + (goal - from) * f).coerceAtMost(maxOf(goal, current))
        return P.set(v, race.distanceKm, (race.targetSeconds / race.distanceKm).toInt())
    }

    /** Intercambia el tipo de entrenamiento de dos días (p. ej. hoy no puedes y lo pasas a un descanso). */
    fun swapDays(a: LocalDate, b: LocalDate) {
        val ta = schedule.typeFor(a); val tb = schedule.typeFor(b)
        schedule.setDate(a, tb); schedule.setDate(b, ta)
    }

    /** Próximo día de descanso (sin contar la víspera de la carrera) en las 2 próximas semanas. */
    fun nextRestDay(from: LocalDate = LocalDate.now()): LocalDate? {
        val eves = training.state.value.allRaces().map { LocalDate.parse(it.date).minusDays(1) }.toSet()
        return (1..14).map { from.plusDays(it.toLong()) }
            .firstOrNull { schedule.typeFor(it) == DayType.REST && it !in eves }
    }

    /** Revisa la misión diaria y marca en el plan lo completado. */
    fun refreshQuest() {
        val q = questFor()
        val km = todayKm()
        if (q.planDayId != null && q.runKm > 0 && km >= q.runKm) training.markDayDone(q.planDayId)
        val rewarded = system.checkQuest(q, km)
        if (rewarded && q.dayType == DayType.BODYWEIGHT) {
            system.recordStrengthSession()
            DailyPlanner.nextStrength(training.state.value)?.let { training.markDayDone(it.id) }
        }
    }

    /** Guarda una actividad, concede XP del Sistema y devuelve el XP ganado. */
    suspend fun saveWithXp(record: ActivityRecord): Int {
        val xp = HunterSystem.xpFor(record)
        activities.save(record.copy(xpAwarded = xp))
        system.addXp(xp, record.name)
        refreshQuest()
        return xp
    }

    /** Tirada más larga de las últimas 4 semanas (km). */
    fun recentLongestKm(): Double {
        val since = System.currentTimeMillis() - 28L * 24 * 3600 * 1000
        return activities.summaries.value.filter { it.startTime >= since }.maxOfOrNull { it.distanceM / 1000.0 } ?: 0.0
    }

    /**
     * Guarda la lista de carreras objetivo: genera el plan encadenado, marca cada día de carrera
     * y deja de descanso el día anterior. Devuelve avisos para mostrar.
     */
    fun setRaces(list: List<com.leveluprun.app.training.RaceGoal>): String? {
        val old = training.state.value.allRaces()
        old.forEach { r -> val d = LocalDate.parse(r.date); schedule.clearDate(d); schedule.clearDate(d.minusDays(1)) }
        if (list.isEmpty()) {
            training.clearRace()
            return null
        }
        val vdot = currentVdot()
        val races = list.map { if (it.startVdot > 0) it else it.copy(startVdot = vdot) }.sortedBy { it.date }
        val runsPerWeek = schedule.state.value.week.values.count { it == DayType.CARDIO_TECH }
        // si ya había plan de carreras empezado, se mantiene su inicio para no perder lo hecho
        val existingStart = training.state.value.plans.firstOrNull { it.id == com.leveluprun.app.training.RacePlanner.PLAN_ID }
            ?.startDate?.let { LocalDate.parse(it) }
            ?.takeIf { old.isNotEmpty() && !LocalDate.parse(races.first().date).with(java.time.DayOfWeek.MONDAY).isBefore(it) }
        val res = com.leveluprun.app.training.RacePlanner.generateMulti(races, LocalDate.now(), recentLongestKm(), runsPerWeek, vdot, existingStart)
        training.setRaces(races, res.plan)
        val dates = races.map { LocalDate.parse(it.date) }.toSet()
        races.forEach { r ->
            val d = LocalDate.parse(r.date)
            schedule.setDate(d, DayType.RACE)
            if (d.minusDays(1) !in dates) schedule.setDate(d.minusDays(1), DayType.REST)
        }
        return res.warning
    }

    fun addRace(r: com.leveluprun.app.training.RaceGoal): String? = setRaces(training.state.value.allRaces() + r)

    fun replaceRace(old: com.leveluprun.app.training.RaceGoal, new: com.leveluprun.app.training.RaceGoal): String? =
        setRaces(training.state.value.allRaces().map { if (it == old) new.copy(startVdot = old.startVdot) else it })

    fun removeRace(r: com.leveluprun.app.training.RaceGoal): String? = setRaces(training.state.value.allRaces() - r)

    fun todayKm(): Double {
        val today = HunterSystem.today()
        return activities.summaries.value.filter { HunterSystem.dateOf(it.startTime) == today }.sumOf { it.distanceM } / 1000.0
    }
}
