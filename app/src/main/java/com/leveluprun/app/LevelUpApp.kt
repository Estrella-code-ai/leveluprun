package com.leveluprun.app

import android.app.Application
import com.leveluprun.app.ble.HeartRateManager
import com.leveluprun.app.data.ActivityRecord
import com.leveluprun.app.data.ActivityRepository
import com.leveluprun.app.data.ProfileRepository
import com.leveluprun.app.system.HunterSystem
import com.leveluprun.app.tracking.TrackingService
import com.leveluprun.app.tracking.Tracker
import com.leveluprun.app.training.TrainingRepository
import org.osmdroid.config.Configuration
import java.io.File

class LevelUpApp : Application() {
    lateinit var activities: ActivityRepository
    lateinit var profile: ProfileRepository
    lateinit var system: HunterSystem
    lateinit var training: TrainingRepository
    lateinit var heartRate: HeartRateManager
    val tracker = Tracker()

    override fun onCreate() {
        super.onCreate()
        activities = ActivityRepository(this)
        profile = ProfileRepository(this)
        system = HunterSystem(this)
        training = TrainingRepository(this)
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

    /** Guarda una actividad, concede XP del Sistema y devuelve el XP ganado. */
    suspend fun saveWithXp(record: ActivityRecord): Int {
        val xp = HunterSystem.xpFor(record)
        activities.save(record.copy(xpAwarded = xp))
        system.addXp(xp, record.name)
        val today = HunterSystem.today()
        val todayKm = activities.summaries.value
            .filter { HunterSystem.dateOf(it.startTime) == today }
            .sumOf { it.distanceM } / 1000.0
        system.checkQuest(todayKm)
        return xp
    }

    fun todayKm(): Double {
        val today = HunterSystem.today()
        return activities.summaries.value.filter { HunterSystem.dateOf(it.startTime) == today }.sumOf { it.distanceM } / 1000.0
    }
}
