package com.rewised.launcher.data

import android.util.AtomicFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicLong

object Ids {
    private val counter = AtomicLong(System.currentTimeMillis())
    fun next(): Long = counter.incrementAndGet()

    /** After an import, make sure new ids never collide with imported ones. */
    fun movePast(max: Long) = counter.updateAndGet { maxOf(it, max) }
}

/**
 * Everything the launcher knows lives in one JSON file on the phone.
 * Reads are instant (in memory); writes are conflated onto a background thread.
 */
class Store(file: File, scope: CoroutineScope) {
    companion object {
        /** A one-off read for code outside the app's screens (the reminder alarm). */
        fun read(file: File): AppData? = runCatching {
            if (!file.exists()) return null
            Json { ignoreUnknownKeys = true }.decodeFromString(AppData.serializer(), AtomicFile(file).readFully().decodeToString())
        }.getOrNull()
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val atomic = AtomicFile(file)
    private val _state = MutableStateFlow(seed(load(file)))
    val state: StateFlow<AppData> = _state
    private val writes = Channel<AppData>(Channel.CONFLATED)

    init {
        scope.launch(Dispatchers.IO) {
            for (snapshot in writes) save(snapshot)
        }
        writes.trySend(_state.value)
    }

    fun update(transform: (AppData) -> AppData) {
        _state.update(transform)
        writes.trySend(_state.value)
    }

    /** Replaces everything at once (used by import). */
    fun replace(data: AppData) {
        _state.value = data
        writes.trySend(data)
    }

    fun exportText(): String =
        pretty.encodeToString(Backup.serializer(), Backup(exportedAt = System.currentTimeMillis(), data = _state.value))

    /** Reads an export file. Also accepts a bare data file. Null if it isn't a ReWised backup. */
    fun parseBackup(text: String): Backup? {
        runCatching { json.decodeFromString(Backup.serializer(), text) }.getOrNull()
            ?.takeIf { it.app == "ReWised" }?.let { return it }
        return runCatching { json.decodeFromString(AppData.serializer(), text) }.getOrNull()
            ?.takeIf { it.seeded || it.tasks.isNotEmpty() || it.habits.isNotEmpty() || it.notes.isNotEmpty() }
            ?.let { Backup(data = it) }
    }

    private val pretty = Json { encodeDefaults = true; prettyPrint = true }

    private fun load(file: File): AppData {
        if (!file.exists()) return AppData()
        return try {
            json.decodeFromString(AppData.serializer(), atomic.readFully().decodeToString())
        } catch (e: Exception) {
            // Keep the unreadable file aside rather than silently losing it.
            runCatching { file.copyTo(File(file.parentFile, file.name + ".bad"), overwrite = true) }
            AppData()
        }
    }

    private fun save(data: AppData) {
        val out = atomic.startWrite()
        try {
            out.write(json.encodeToString(AppData.serializer(), data).encodeToByteArray())
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
        }
    }

    private fun seed(data: AppData): AppData {
        if (data.seeded) return data
        val today = LocalDate.now().toString()
        return data.copy(
            seeded = true,
            habits = listOf(
                Habit(Ids.next(), "Sleep", HabitKind.SLEEP, goal = 7f, unit = "h", created = today),
                Habit(Ids.next(), "Water", HabitKind.WATER, goal = 8f, unit = "glasses", created = today),
                Habit(Ids.next(), "Workout", HabitKind.WORKOUT, created = today, options = listOf("Push", "Pull", "Legs", "Cardio")),
            ),
            lists = listOf(
                BucketList(Ids.next(), "Places to visit"),
                BucketList(Ids.next(), "Dishes to eat"),
            ),
        )
    }
}
