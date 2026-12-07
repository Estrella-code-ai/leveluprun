package com.leveluprun.app.data

import android.content.Context
import com.leveluprun.app.analysis.Analysis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    allowSpecialFloatingPointValues = true
}

/** Guarda un objeto en un fichero JSON de forma atómica. */
class JsonFile<T>(private val file: File, private val serializer: KSerializer<T>, private val default: () -> T) {
    @Synchronized
    fun read(): T = try {
        if (file.exists()) AppJson.decodeFromString(serializer, file.readText()) else default()
    } catch (e: Exception) {
        default()
    }

    @Synchronized
    fun write(value: T) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(AppJson.encodeToString(serializer, value))
        if (!tmp.renameTo(file)) {
            file.delete(); tmp.renameTo(file)
        }
    }
}

class ActivityRepository(context: Context) {
    private val dir = File(context.filesDir, "activities").apply { mkdirs() }
    private val index = JsonFile(File(dir, "index.json"), ListSerializer(ActivitySummary.serializer())) { emptyList() }

    private val _summaries = MutableStateFlow(index.read().sortedByDescending { it.startTime })
    val summaries: StateFlow<List<ActivitySummary>> = _summaries.asStateFlow()

    private fun fileFor(id: String) = File(dir, "$id.json")

    suspend fun save(record: ActivityRecord): ActivitySummary = withContext(Dispatchers.IO) {
        JsonFile(fileFor(record.id), ActivityRecord.serializer()) { record }.write(record)
        val summary = Analysis.summary(record)
        val list = index.read().filter { it.id != record.id } + summary
        val sorted = list.sortedByDescending { it.startTime }
        index.write(sorted)
        _summaries.value = sorted
        summary
    }

    suspend fun load(id: String): ActivityRecord? = withContext(Dispatchers.IO) {
        val f = fileFor(id)
        if (!f.exists()) null else try {
            AppJson.decodeFromString(ActivityRecord.serializer(), f.readText())
        } catch (e: Exception) {
            null
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        fileFor(id).delete()
        val list = index.read().filter { it.id != id }
        index.write(list)
        _summaries.value = list
    }

    suspend fun rename(id: String, name: String, type: ActivityType, notes: String) {
        val r = load(id) ?: return
        save(r.copy(name = name, type = type, notes = notes))
    }
}

class ProfileRepository(context: Context) {
    private val store = JsonFile(File(context.filesDir, "profile.json"), UserProfile.serializer()) { UserProfile() }
    private val _profile = MutableStateFlow(store.read())
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    fun update(transform: (UserProfile) -> UserProfile) {
        val v = transform(_profile.value)
        _profile.value = v
        store.write(v)
    }
}
