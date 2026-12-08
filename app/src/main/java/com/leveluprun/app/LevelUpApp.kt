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
    }

    /** Misión / sesión de hoy según el calendario, tu rango y el plan activo. */
    fun questFor(date: LocalDate = LocalDate.now()): DailyQuest {
        val tier = Rank.forLevel(system.level).ordinal
        return DailyPlanner.build(date, schedule.typeFor(date), tier, training.state.value) { schedule.typeFor(it) }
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

    /** Configura la carrera objetivo: genera el plan, marca el día de carrera y el anterior de descanso. */
    fun setRace(race: com.leveluprun.app.training.RaceGoal): String? {
        training.state.value.race?.let { old ->
            val d = LocalDate.parse(old.date)
            schedule.clearDate(d); schedule.clearDate(d.minusDays(1))
        }
        val runsPerWeek = schedule.state.value.week.values.count { it == DayType.CARDIO_TECH }
        val res = com.leveluprun.app.training.RacePlanner.generate(race, LocalDate.now(), recentLongestKm(), runsPerWeek)
        training.setRace(race, res.plan)
        val d = LocalDate.parse(race.date)
        schedule.setDate(d, DayType.RACE)
        schedule.setDate(d.minusDays(1), DayType.REST)
        return res.warning
    }

    fun clearRace() {
        training.state.value.race?.let { old ->
            val d = LocalDate.parse(old.date)
            schedule.clearDate(d); schedule.clearDate(d.minusDays(1))
        }
        training.clearRace()
    }

    fun todayKm(): Double {
        val today = HunterSystem.today()
        return activities.summaries.value.filter { HunterSystem.dateOf(it.startTime) == today }.sumOf { it.distanceM } / 1000.0
    }
}
