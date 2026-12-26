package com.rewised.launcher.data

import kotlinx.serialization.Serializable

/** One line in the Today diary. [date] is the logical day (ISO yyyy-MM-dd) it belongs to. */
@Serializable
data class Task(
    val id: Long,
    val text: String,
    val date: String,
    val done: Boolean = false,
    val doneAt: Long? = null,
    val highlight: Boolean = false,
    /** "HH:mm", picked up from text like "DSA 7pm". */
    val time: String? = null,
    /** The if-then "when?" part, e.g. "after dinner". */
    val plan: String = "",
    /** How many days in a row this has been carried over. */
    val carried: Int = 0,
    /** Set when the task was carried to a later day or let go, so it isn't offered again. */
    val movedOn: Boolean = false,
)

/**
 * How a habit is logged. Every habit (including the starter ones) is fully editable.
 * CHECK = yes/no, COUNT = tap to add one, SLEEP = hours, WATER = counter toward a goal,
 * WORKOUT = pick one of the habit's own [Habit.options] (e.g. Push / Pull / Legs).
 */
@Serializable
enum class HabitKind { CHECK, COUNT, SLEEP, WATER, WORKOUT }

@Serializable
data class Habit(
    val id: Long,
    val name: String,
    val kind: HabitKind,
    val goal: Float = 0f,
    val unit: String = "",
    /** Anchor, e.g. "after brushing teeth". */
    val cue: String = "",
    /** Graduated habits are "automatic" and leave the home screen. */
    val graduated: Boolean = false,
    val created: String,
    /** Choices for option habits (WORKOUT kind), editable by the user. */
    val options: List<String> = emptyList(),
    /** Show as a chip on the home screen. */
    val onHome: Boolean = true,
) {
    val isNumeric: Boolean get() = kind == HabitKind.COUNT || kind == HabitKind.SLEEP || kind == HabitKind.WATER
}

@Serializable
data class HabitLog(
    val habitId: Long,
    val date: String,
    val value: Float,
    /** Workout split (Push / Pull / Legs ...). */
    val tag: String = "",
)

@Serializable
data class BucketList(val id: Long, val name: String)

@Serializable
data class BucketItem(
    val id: Long,
    val listId: Long,
    val name: String,
    val note: String = "",
    /** "someday" or a target year. */
    val target: String = "",
    val done: Boolean = false,
    val doneDate: String? = null,
)

/** A note. [created] and [updated] are epoch millis; [updated] changes on every edit. */
@Serializable
data class Note(
    val id: Long,
    val title: String = "",
    val body: String = "",
    val created: Long,
    val updated: Long,
    val folderId: Long? = null,
    val tags: List<String> = emptyList(),
    /** Set on the note an evening review writes, so the same day's note is updated, not duplicated. */
    val reviewDate: String? = null,
)

@Serializable
data class Folder(
    val id: Long,
    val name: String,
    /** The folder this one sits in; null = top level. */
    val parentId: Long? = null,
    /** Set on folders the app makes itself: "review" and "review:2026-12". */
    val key: String? = null,
)

@Serializable
enum class DateKind { BIRTHDAY, ANNIVERSARY, DEADLINE, OTHER }

/** A date that comes back every year. year = null when you don't know it. */
@Serializable
data class ImportantDate(
    val id: Long,
    val name: String,
    val kind: DateKind = DateKind.BIRTHDAY,
    val month: Int,
    val day: Int,
    val year: Int? = null,
    /** A one-time date (an exam, an appointment). Deadlines are always one-time. */
    val once: Boolean = false,
) {
    /** Comes back every year (birthdays, anniversaries, yearly "other" dates). */
    val repeats: Boolean get() = !once && kind != DateKind.DEADLINE
}

/** A streak that counts up by itself, e.g. "No sugar · 23 days". Reset when you slip. */
@Serializable
data class Tracker(
    val id: Long,
    val name: String,
    /** The day the current streak started. */
    val since: String,
    /** Longest streak so far, in days. */
    val best: Int = 0,
    /** Days you started again. */
    val slips: List<String> = emptyList(),
)

@Serializable
enum class ExerciseMode { REPS, TIME }

/** One exercise in a workout: sets of reps, or sets of a timed hold. */
@Serializable
data class Exercise(
    val id: Long,
    val name: String,
    val sets: Int = 3,
    val mode: ExerciseMode = ExerciseMode.REPS,
    val reps: Int = 10,
    /** Hold length for TIME exercises, in seconds. */
    val seconds: Int = 30,
    /** Free text, e.g. "20 kg"; blank for bodyweight. */
    val weight: String = "",
)

/** A workout you can put on any days of the week. days: 1 = Monday … 7 = Sunday. */
@Serializable
data class Workout(
    val id: Long,
    val name: String,
    val days: List<Int> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
)

@Serializable
data class Settings(
    /** Essentials row, as [com.rewised.launcher.system.AppEntry.key]. */
    val essentials: List<String> = emptyList(),
    /** Package names of apps marked distracting. */
    val distracting: List<String> = emptyList(),
    val dayStartHour: Int = 5,
    val eveningHour: Int = 21,
    val pauseSeconds: Int = 5,
    /** Soft cap on today's tasks; 0 turns the nudge off. */
    val taskCap: Int = 5,
    val lastPlanDate: String? = null,
    val launches: Map<String, Int> = emptyMap(),
    val onboarded: Boolean = false,
    val showScreenTime: Boolean = true,
    /** The user has seen and accepted the usage-access explanation. */
    val usageExplained: Boolean = false,
    val dateReminders: Boolean = true,
    /** Evening review prompt; when on, each review is also kept in Notes › Daily review. */
    val eveningReview: Boolean = false,
    val reminderHour: Int = 9,
    val remindDayBefore: Boolean = true,
)

@Serializable
data class AppData(
    val tasks: List<Task> = emptyList(),
    val reflections: Map<String, String> = emptyMap(),
    val habits: List<Habit> = emptyList(),
    val logs: List<HabitLog> = emptyList(),
    val lists: List<BucketList> = emptyList(),
    val items: List<BucketItem> = emptyList(),
    val notes: List<Note> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val dates: List<ImportantDate> = emptyList(),
    val workouts: List<Workout> = emptyList(),
    val trackers: List<Tracker> = emptyList(),
    /** Ticked sets per day: "2026-12-20" -> ["<exerciseId>:<setIndex>", …]. Only recent days are kept. */
    val workoutTicks: Map<String, List<String>> = emptyMap(),
    val settings: Settings = Settings(),
    val seeded: Boolean = false,
)

/** What an export file holds: everything, plus a little about where it came from. */
@Serializable
data class Backup(
    val app: String = "ReWised",
    val version: Int = 1,
    val exportedAt: Long = 0,
    val data: AppData = AppData(),
)
