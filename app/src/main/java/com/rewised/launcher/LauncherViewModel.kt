package com.rewised.launcher

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rewised.launcher.data.AppData
import com.rewised.launcher.data.Backup
import com.rewised.launcher.data.BucketItem
import com.rewised.launcher.data.BucketList
import com.rewised.launcher.data.Day
import com.rewised.launcher.data.Habit
import com.rewised.launcher.data.HabitKind
import com.rewised.launcher.data.HabitLog
import com.rewised.launcher.data.Ids
import com.rewised.launcher.data.Settings
import com.rewised.launcher.data.Store
import com.rewised.launcher.data.Task
import com.rewised.launcher.system.AppEntry
import com.rewised.launcher.system.AppRepository
import com.rewised.launcher.system.Usage
import com.rewised.launcher.system.UsageSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

sealed interface Overlay {
    data object Welcome : Overlay
    data object Search : Overlay
    data object QuickAdd : Overlay
    data class EditTask(val id: Long) : Overlay
    data object MorningPlan : Overlay
    data object EveningReview : Overlay
    data class HabitDetail(val id: Long) : Overlay
    data class LogHabit(val id: Long) : Overlay
    data class EditHabit(val id: Long?) : Overlay
    data class EditList(val id: Long?) : Overlay
    /** One bucket list, opened as a tall popup. */
    data class BucketList(val id: Long) : Overlay
    data class EditItem(val listId: Long, val id: Long?) : Overlay
    /** A finished bucket item: when it was done, move it back, or delete it. */
    data class Memory(val id: Long) : Overlay
    data class Pause(val app: AppEntry) : Overlay
    data object Focus : Overlay
    data object Prefs : Overlay
    data class PickApps(val distracting: Boolean) : Overlay
    data object UsageExplainer : Overlay
    /** Per-app screen time for today, opened from the home card. */
    data object ScreenTime : Overlay
    /** The whole task list, full screen. */
    data object Tasks : Overlay
    /** One note; null id = a new one (created in folderId, if given). */
    data class Note(val id: Long?, val folderId: Long? = null) : Overlay
    /** A notes folder, full screen. */
    data class NoteFolder(val id: Long) : Overlay
    /** Rename or delete a folder; null = a new folder. */
    data class EditFolder(val id: Long?) : Overlay
    /** Add or edit an important date. */
    data class EditDate(val id: Long?) : Overlay
    /** Start, edit, reset or delete a streak tracker; null = a new one. */
    data class EditTracker(val id: Long?) : Overlay
    /** Create or edit a workout; day pre-ticks a weekday (1 = Monday) for a new one. */
    data class EditWorkout(val id: Long?, val day: Int? = null) : Overlay
}

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Application get() = getApplication()
    private val store = Store(File(app.filesDir, "rewised.json"), viewModelScope)
    private val appsRepo = AppRepository(app)

    val data: StateFlow<AppData> = store.state
    val apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val usage = MutableStateFlow<UsageSummary?>(null)
    /** Distracting minutes per day for the last 7 logical days, oldest first. */
    val week = MutableStateFlow<List<Long>>(emptyList())
    val now = MutableStateFlow(System.currentTimeMillis())

    var overlay by mutableStateOf<Overlay?>(null)
        private set
    var focusEndsAt by mutableLongStateOf(0L)
        private set
    var focusStartedAt by mutableLongStateOf(0L)
        private set
    /** The task the current focus session is for (0 = none chosen). */
    var focusTaskId by mutableLongStateOf(0L)
        private set

    /** true = animate back to the home page, false = jump (used when another app opens). */
    val homeEvents = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)
    /** A page the pager should move to (0 = left page, 1 = home, 2 = Life); cleared once done. */
    var pageRequest by mutableStateOf<Int?>(null)

    /** Opened from a reminder notification. */
    fun openDates() {
        backStack.clear()
        if (!(overlay is Overlay.Focus && focusEndsAt > 0)) overlay = null
        leftTab = 1
        pageRequest = 0
        skipPlanOnce = true
    }
    private var skipPlanOnce = false
    /** Left page tab: 0 = Workout (default), 1 = Dates, 2 = Notes. */
    var leftTab by mutableIntStateOf(0)
    /** Life page tab: 0 = Habits, 1 = Trackers, 2 = Lists. */
    var lifeTab by mutableIntStateOf(0)
    /** Whether the Workout tab's "This week" section is open. */
    var workoutWeekOpen by mutableStateOf(false)

    private val settings: Settings get() = data.value.settings

    init {
        viewModelScope.launch {
            while (true) {
                val t = System.currentTimeMillis()
                now.value = t
                delay(60_000 - t % 60_000 + 25)
            }
        }
        refreshApps()
        // Keep the daily reminder check in step with your dates and settings.
        viewModelScope.launch {
            data.map { Triple(it.dates.isEmpty(), it.settings.dateReminders, it.settings.reminderHour) }
                .distinctUntilChanged()
                .collect {
                    val snapshot = data.value
                    withContext(Dispatchers.IO) { com.rewised.launcher.system.Reminders.schedule(ctx, snapshot) }
                }
        }
        // Photos were removed from the app; clear any left over from earlier versions.
        viewModelScope.launch(Dispatchers.IO) { runCatching { File(app.filesDir, "photos").deleteRecursively() } }
    }

    fun today(): LocalDate = Day.logicalToday(System.currentTimeMillis(), settings.dayStartHour)

    fun isEvening(millis: Long = System.currentTimeMillis()): Boolean {
        val h = Day.dateTime(millis).hour
        return h >= settings.eveningHour || h < settings.dayStartHour
    }

    /* ---------- lifecycle and navigation ---------- */

    fun onResume() {
        now.value = System.currentTimeMillis()
        refreshApps()
        refreshUsage()
        if (focusEndsAt in 1..System.currentTimeMillis()) overlay = Overlay.Focus
        val s = settings
        val h = Day.dateTime(System.currentTimeMillis()).hour
        if (skipPlanOnce) { skipPlanOnce = false; return }
        when {
            !s.onboarded -> if (overlay == null) overlay = Overlay.Welcome
            overlay == null && focusEndsAt == 0L && s.lastPlanDate != today().toString() &&
                h >= s.dayStartHour && h < s.eveningHour -> overlay = Overlay.MorningPlan
        }
    }

    fun onHomePressed() {
        backStack.clear()
        if (!(overlay is Overlay.Focus && focusEndsAt > 0)) dismissOverlay()
        homeEvents.tryEmit(true)
    }

    /** Overlays to return to when the current one closes (e.g. an item opened from a list). */
    private val backStack = mutableListOf<Overlay>()

    fun open(o: Overlay) {
        val current = overlay
        val returnable = current is Overlay.BucketList || current is Overlay.Tasks || current is Overlay.NoteFolder
        if (returnable && o != current) backStack.add(current!!)
        overlay = o
    }

    fun close() {
        if (overlay is Overlay.Focus && focusEndsAt > 0) return
        dismissOverlay()
    }

    private fun dismissOverlay() {
        when (overlay) {
            Overlay.MorningPlan -> markPlanned()
            Overlay.Welcome -> setSettings { it.copy(onboarded = true) }
            else -> {}
        }
        overlay = backStack.removeLastOrNull()
    }

    /* ---------- apps ---------- */

    fun refreshApps() {
        viewModelScope.launch { apps.value = appsRepo.load() }
    }

    fun refreshUsage() {
        if (!Usage.hasAccess(ctx)) {
            usage.value = null
            week.value = emptyList()
            return
        }
        val s = settings
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val distracting = s.distracting.toSet()
                    val today = today()
                    val nowMs = System.currentTimeMillis()
                    val todayUsage = Usage.query(ctx, Day.startMillis(today, s.dayStartHour), nowMs, distracting)
                    val days = (6 downTo 1).map { back ->
                        val d = today.minusDays(back.toLong())
                        Usage.query(ctx, Day.startMillis(d, s.dayStartHour), Day.startMillis(d.plusDays(1), s.dayStartHour), distracting).distractingMs
                    } + todayUsage.distractingMs
                    todayUsage to days
                }.getOrNull()
            }
            usage.value = result?.first
            week.value = result?.second ?: emptyList()
        }
    }

    fun launch(app: AppEntry) {
        if (app.pkg in settings.distracting) overlay = Overlay.Pause(app) else launchNow(app)
    }

    fun launchNow(app: AppEntry) {
        appsRepo.launch(app)
        setSettings { s -> s.copy(launches = s.launches + (app.key to ((s.launches[app.key] ?: 0) + 1))) }
        backStack.clear()
        overlay = null
        homeEvents.tryEmit(false)
    }

    fun appDetails(app: AppEntry) = appsRepo.openDetails(app)

    fun pauseSeconds(): Int = if (isEvening()) settings.pauseSeconds * 2 else settings.pauseSeconds

    fun toggleEssential(key: String): Boolean {
        val current = settings.essentials
        if (key !in current && current.size >= 7) return false
        setSettings { s -> s.copy(essentials = if (key in s.essentials) s.essentials - key else s.essentials + key) }
        return true
    }

    fun toggleDistracting(pkg: String) {
        setSettings { s -> s.copy(distracting = if (pkg in s.distracting) s.distracting - pkg else s.distracting + pkg) }
        refreshUsage()
    }

    /* ---------- export / import ---------- */

    /** A backup that's been read and is waiting for "Replace everything?" to be confirmed. */
    var pendingImport by mutableStateOf<Backup?>(null)
        private set

    fun backupFileName(): String = "ReWised backup ${LocalDate.now()}.json"

    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(store.exportText().encodeToByteArray()) }
                }.isSuccess
            }
            toast(if (ok) "Exported. Keep the file somewhere safe." else "Couldn't save the file.")
        }
    }

    fun readImport(uri: Uri) {
        viewModelScope.launch {
            val backup = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                }.getOrNull()?.let { store.parseBackup(it) }
            }
            if (backup == null) toast("That file isn't a ReWised backup.") else pendingImport = backup
        }
    }

    fun cancelImport() { pendingImport = null }

    fun confirmImport() {
        val b = pendingImport ?: return
        pendingImport = null
        val here = settings
        val d = b.data
        val maxId = (d.tasks.map { it.id } + d.habits.map { it.id } + d.lists.map { it.id } +
            d.items.map { it.id } + d.notes.map { it.id } + d.folders.map { it.id } + d.dates.map { it.id } +
            d.workouts.map { it.id } + d.workouts.flatMap { w -> w.exercises.map { it.id } } + d.trackers.map { it.id }).maxOrNull() ?: 0L
        Ids.movePast(maxId)
        store.replace(
            d.copy(
                seeded = true,
                // Things that belong to this phone, not the old one.
                settings = d.settings.copy(onboarded = true, usageExplained = here.usageExplained),
            ),
        )
        refreshUsage()
        toast("Imported. Everything from the backup is here now.")
    }

    private fun toast(msg: String) = android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()

    fun setSettings(f: (Settings) -> Settings) = store.update { it.copy(settings = f(it.settings)) }

    /* ---------- Today ---------- */

    /** The logical day a task was ticked off (falls back to its own date for old data). */
    fun doneDay(t: Task, dayStartHour: Int = settings.dayStartHour): String =
        t.doneAt?.let { Day.logicalToday(it, dayStartHour).toString() } ?: t.date

    /**
     * Tasks that belong on the list today. Nothing expires: an open task stays until you
     * tick it, whenever it was written. A ticked task stays (crossed out) for the rest of
     * the day it was ticked, then moves to Past days. "Move to tomorrow" hides it till then.
     */
    fun activeTasks(d: AppData = data.value, today: LocalDate = today()): List<Task> {
        val t = today.toString()
        return d.tasks.filter { task ->
            !task.movedOn && task.date <= t && (!task.done || doneDay(task, d.settings.dayStartHour) == t)
        }
    }

    fun openTasks(d: AppData = data.value): List<Task> = activeTasks(d).filter { !it.done }

    fun addTask(text: String, time: String?, plan: String, highlight: Boolean, date: LocalDate = today()) {
        if (text.isBlank()) return
        val id = Ids.next()
        store.update { d ->
            val tasks = if (highlight) d.tasks.map { it.copy(highlight = false) } else d.tasks
            d.copy(tasks = tasks + Task(id, text.trim(), date.toString(), time = time, plan = plan.trim(), highlight = highlight))
        }
    }

    fun toggleTask(id: Long) = updateTask(id) { it.copy(done = !it.done, doneAt = if (!it.done) System.currentTimeMillis() else null) }

    fun setHighlight(id: Long, on: Boolean) = store.update { d ->
        d.copy(tasks = d.tasks.map {
            when {
                it.id == id -> it.copy(highlight = on)
                on -> it.copy(highlight = false)
                else -> it
            }
        })
    }

    fun updateTask(id: Long, f: (Task) -> Task) = store.update { d -> d.copy(tasks = d.tasks.map { if (it.id == id) f(it) else it }) }

    fun deleteTask(id: Long) = store.update { d -> d.copy(tasks = d.tasks.filterNot { it.id == id }) }

    fun moveToTomorrow(id: Long) = updateTask(id) {
        it.copy(date = today().plusDays(1).toString(), highlight = false, done = false, doneAt = null)
    }

    fun markPlanned() = setSettings { it.copy(lastPlanDate = today().toString()) }

    fun finishMorningPlan() {
        markPlanned()
        overlay = null
    }

    fun setReflection(date: LocalDate, text: String) = store.update { d ->
        val withLine = d.copy(reflections = if (text.isBlank()) d.reflections - date.toString() else d.reflections + (date.toString() to text.trim()))
        if (d.settings.eveningReview) withLine.withReviewNote(date.toString()) else withLine
    }

    /** Turning reviews on files every past review into Notes › Daily review › month. */
    fun setEveningReview(on: Boolean) = store.update { d ->
        val next = d.copy(settings = d.settings.copy(eveningReview = on))
        if (!on) next else next.reflections.keys.sorted().fold(next) { acc, date -> acc.withReviewNote(date) }
    }

    /** Creates or updates the review note for [date], making the folders if needed. */
    private fun AppData.withReviewNote(date: String): AppData {
        val line = reflections[date].orEmpty()
        val done = tasks.filter { it.done && doneDay(it, settings.dayStartHour) == date }.sortedBy { it.doneAt ?: 0L }
        val existing = notes.firstOrNull { it.reviewDate == date }
        if (line.isBlank() && done.isEmpty()) {
            return if (existing == null) this else copy(notes = notes - existing)
        }

        var fs = folders
        val root = fs.firstOrNull { it.key == "review" }
            ?: com.rewised.launcher.data.Folder(Ids.next(), "Daily review", key = "review").also { fs = fs + it }
        val monthKey = "review:" + date.take(7)
        val day = LocalDate.parse(date)
        val month = fs.firstOrNull { it.key == monthKey }
            ?: com.rewised.launcher.data.Folder(
                Ids.next(),
                day.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.getDefault())),
                parentId = root.id, key = monthKey,
            ).also { fs = fs + it }

        val body = buildString {
            if (line.isNotBlank()) append(line.trim())
            if (done.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append("Done\n")
                append(done.joinToString("\n") { "• " + it.text })
            }
        }
        val title = day.format(Day.long)
        val now = System.currentTimeMillis()
        val note = existing?.copy(title = title, body = body, updated = now)
            ?: com.rewised.launcher.data.Note(
                Ids.next(), title, body, created = now, updated = now, folderId = month.id, reviewDate = date,
            )
        return copy(folders = fs, notes = notes.filterNot { it.id == note.id } + note)
    }

    /* ---------- Life: habits ---------- */

    fun logHabit(id: Long, value: Float?, tag: String = "", date: LocalDate = today()) = store.update { d ->
        val rest = d.logs.filterNot { it.habitId == id && it.date == date.toString() }
        d.copy(logs = if (value == null) rest else rest + HabitLog(id, date.toString(), value, tag))
    }

    fun bumpHabit(id: Long, delta: Float) {
        val today = today().toString()
        val current = data.value.logs.firstOrNull { it.habitId == id && it.date == today }?.value ?: 0f
        val next = (current + delta).coerceAtLeast(0f)
        logHabit(id, if (next == 0f) null else next)
    }

    /** One-tap action from the home chip. */
    fun quickLog(h: Habit) {
        val logged = data.value.logs.firstOrNull { it.habitId == h.id && it.date == today().toString() }
        when (h.kind) {
            HabitKind.WATER, HabitKind.COUNT -> bumpHabit(h.id, 1f)
            HabitKind.CHECK -> logHabit(h.id, if (logged == null) 1f else null)
            HabitKind.SLEEP, HabitKind.WORKOUT -> open(Overlay.LogHabit(h.id))
        }
    }

    fun addHabit(h: Habit) = store.update { it.copy(habits = it.habits + h) }
    fun updateHabit(id: Long, f: (Habit) -> Habit) = store.update { d -> d.copy(habits = d.habits.map { if (it.id == id) f(it) else it }) }
    fun moveHabit(id: Long, delta: Int) = store.update { d ->
        val i = d.habits.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in d.habits.indices) return@update d
        val list = d.habits.toMutableList()
        list.add(j, list.removeAt(i))
        d.copy(habits = list)
    }

    fun deleteHabit(id: Long) = store.update { d ->
        d.copy(habits = d.habits.filterNot { it.id == id }, logs = d.logs.filterNot { it.habitId == id })
    }

    /* ---------- Life: bucket lists ---------- */

    fun addList(name: String): Long {
        val id = Ids.next()
        if (name.isNotBlank()) store.update { it.copy(lists = it.lists + BucketList(id, name.trim())) }
        return id
    }

    fun renameList(id: Long, name: String) {
        if (name.isNotBlank()) store.update { d -> d.copy(lists = d.lists.map { if (it.id == id) it.copy(name = name.trim()) else it }) }
    }

    fun deleteList(id: Long) = store.update { d ->
        d.copy(lists = d.lists.filterNot { it.id == id }, items = d.items.filterNot { it.listId == id })
    }

    fun saveItem(item: BucketItem) = store.update { d ->
        if (d.items.any { it.id == item.id }) d.copy(items = d.items.map { if (it.id == item.id) item else it })
        else d.copy(items = d.items + item)
    }

    fun completeItem(id: Long) = store.update { d ->
        d.copy(items = d.items.map { if (it.id == id) it.copy(done = true, doneDate = today().toString()) else it })
    }

    fun reopenItem(id: Long) = store.update { d ->
        d.copy(items = d.items.map { if (it.id == id) it.copy(done = false, doneDate = null) else it })
    }

    /* ---------- notes ---------- */

    /** Creates the note on first write; every save stamps [com.rewised.launcher.data.Note.updated]. */
    fun saveNote(id: Long, title: String, body: String, folderId: Long?, tags: List<String>) = store.update { d ->
        val now = System.currentTimeMillis()
        val existing = d.notes.firstOrNull { it.id == id }
        when {
            existing == null && title.isBlank() && body.isBlank() -> d
            existing == null -> d.copy(
                notes = d.notes + com.rewised.launcher.data.Note(id, title, body, created = now, updated = now, folderId = folderId, tags = tags),
            )
            existing.title == title && existing.body == body && existing.folderId == folderId && existing.tags == tags -> d
            else -> d.copy(notes = d.notes.map {
                if (it.id == id) it.copy(title = title, body = body, folderId = folderId, tags = tags, updated = now) else it
            })
        }
    }

    /* ---------- notes folders ---------- */

    fun addFolder(name: String): Long {
        val id = Ids.next()
        if (name.isNotBlank()) store.update { d -> d.copy(folders = d.folders + com.rewised.launcher.data.Folder(id, name.trim())) }
        return id
    }

    fun renameFolder(id: Long, name: String) = store.update { d ->
        d.copy(folders = d.folders.map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    /** Deleting a folder keeps what's inside: its notes and folders move up one level. */
    fun deleteFolder(id: Long) = store.update { d ->
        val gone = d.folders.firstOrNull { it.id == id } ?: return@update d
        d.copy(
            folders = d.folders.filterNot { it.id == id }.map { if (it.parentId == id) it.copy(parentId = gone.parentId) else it },
            notes = d.notes.map { if (it.folderId == id) it.copy(folderId = gone.parentId) else it },
        )
    }

    /* ---------- important dates ---------- */

    fun saveDate(date: com.rewised.launcher.data.ImportantDate) = store.update { d ->
        d.copy(dates = if (d.dates.any { it.id == date.id }) d.dates.map { if (it.id == date.id) date else it } else d.dates + date)
    }

    /* ---------- workouts ---------- */

    fun saveWorkout(w: com.rewised.launcher.data.Workout) = store.update { d ->
        d.copy(workouts = if (d.workouts.any { it.id == w.id }) d.workouts.map { if (it.id == w.id) w else it } else d.workouts + w)
    }

    /* ---------- trackers ---------- */

    fun saveTracker(t: com.rewised.launcher.data.Tracker) = store.update { d ->
        d.copy(trackers = if (d.trackers.any { it.id == t.id }) d.trackers.map { if (it.id == t.id) t else it } else d.trackers + t)
    }

    /** Start again from today, keeping the best streak and the day you slipped. */
    fun restartTracker(id: Long) = store.update { d ->
        val today = today()
        d.copy(trackers = d.trackers.map {
            if (it.id != id) it
            else it.copy(
                since = today.toString(),
                best = com.rewised.launcher.data.Streaks.best(it, today),
                slips = it.slips + today.toString(),
            )
        })
    }

    fun deleteTracker(id: Long) = store.update { d -> d.copy(trackers = d.trackers.filterNot { it.id == id }) }

    fun deleteWorkout(id: Long) = store.update { d -> d.copy(workouts = d.workouts.filterNot { it.id == id }) }

    /** Tick or untick one set for today. Ticks older than two weeks are dropped. */
    fun toggleSet(exerciseId: Long, set: Int) = store.update { d ->
        val day = today().toString()
        val key = "$exerciseId:$set"
        val current = d.workoutTicks[day].orEmpty()
        val next = if (key in current) current - key else current + key
        val oldest = today().minusDays(14).toString()
        d.copy(workoutTicks = (d.workoutTicks + (day to next)).filter { (k, v) -> k >= oldest && v.isNotEmpty() })
    }

    fun deleteDate(id: Long) = store.update { d -> d.copy(dates = d.dates.filterNot { it.id == id }) }

    fun deleteNote(id: Long) = store.update { d -> d.copy(notes = d.notes.filterNot { it.id == id }) }

    fun deleteItem(id: Long) = store.update { d ->
        d.copy(items = d.items.filterNot { it.id == id })
    }


    /* ---------- focus ---------- */

    /** Open the focus screen with [taskId] preselected. */
    fun focusOn(taskId: Long) {
        if (focusEndsAt == 0L) focusTaskId = taskId
        overlay = Overlay.Focus
    }

    fun startFocus(minutes: Int, taskId: Long) {
        focusTaskId = taskId
        focusStartedAt = System.currentTimeMillis()
        focusEndsAt = focusStartedAt + minutes * 60_000L
    }

    fun endFocus() {
        focusEndsAt = 0L
        focusStartedAt = 0L
        focusTaskId = 0L
        overlay = null
    }
}
