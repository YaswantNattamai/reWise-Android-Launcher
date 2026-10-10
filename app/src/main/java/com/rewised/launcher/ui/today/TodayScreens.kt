@file:OptIn(ExperimentalLayoutApi::class)

package com.rewised.launcher.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.Overlay
import com.rewised.launcher.data.AppData
import com.rewised.launcher.data.Day
import com.rewised.launcher.data.Fmt
import com.rewised.launcher.data.Task
import com.rewised.launcher.data.TaskParser
import com.rewised.launcher.system.UsageSummary
import com.rewised.launcher.ui.Chip
import com.rewised.launcher.ui.Field
import com.rewised.launcher.ui.GhostButton
import com.rewised.launcher.ui.Label
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.PlainIcon
import com.rewised.launcher.ui.PrimaryButton
import com.rewised.launcher.ui.Sheet
import com.rewised.launcher.ui.home.TaskRow
import kotlinx.coroutines.delay
import java.time.LocalDate

/** "Sure? Shorter lists get finished." You can always add it anyway. */
@Composable
fun CapDialog(onAdd: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = P.surface2,
        title = { Text("Sure?", color = P.text) },
        text = { Text("Shorter lists get finished.", color = P.dim) },
        confirmButton = { TextButton(onClick = onAdd) { Text("Add anyway", color = P.accent) } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Keep it short", color = P.dim) } },
    )
}

private fun overCap(vm: LauncherViewModel, data: AppData): Boolean {
    val cap = data.settings.taskCap
    return cap > 0 && vm.openTasks(data).size >= cap
}

@Composable
private fun AutoFocus(focus: FocusRequester) {
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
}

/* ---------- quick add (swipe down on home) ---------- */

@Composable
fun QuickAddSheet(vm: LauncherViewModel, data: AppData) {
    var text by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf("") }
    var showPlan by remember { mutableStateOf(false) }
    var star by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val parsed = remember(text) { TaskParser.parse(text) }
    val focus = remember { FocusRequester() }
    AutoFocus(focus)

    fun add() {
        vm.addTask(parsed.text, parsed.time, plan, star)
        vm.close()
    }

    fun submit() {
        if (parsed.text.isBlank()) return
        if (overCap(vm, data)) confirm = true else add()
    }

    Sheet(onDismiss = vm::close) {
        Label("Add to today")
        Spacer(Modifier.height(12.dp))
        Field(text, { text = it }, "What needs doing?  e.g. DSA 7pm", focusRequester = focus, onSubmit = ::submit)
        parsed.time?.let {
            Text("at ${TaskParser.display(it)}", color = P.accent, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
        }
        Spacer(Modifier.height(10.dp))
        if (showPlan) {
            Field(plan, { plan = it }, "When and where? e.g. after dinner, at my desk", onSubmit = ::submit)
        } else {
            Text(
                "+  add a when", color = P.faint, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { showPlan = true }.padding(6.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip("★  Main thing", selected = star) { star = !star }
            Spacer(Modifier.weight(1f))
            PrimaryButton("Add", enabled = parsed.text.isNotBlank(), onClick = ::submit)
        }
        Spacer(Modifier.height(8.dp))
    }
    if (confirm) CapDialog(onAdd = { confirm = false; add() }, onCancel = { confirm = false })
}

/* ---------- edit a task (long-press) ---------- */

@Composable
fun EditTaskSheet(vm: LauncherViewModel, data: AppData, id: Long) {
    val task = data.tasks.firstOrNull { it.id == id }
    if (task == null) {
        LaunchedEffect(Unit) { vm.close() }
        return
    }
    var text by remember { mutableStateOf(task.text) }
    var time by remember { mutableStateOf(task.time?.let { TaskParser.display(it) } ?: "") }
    var plan by remember { mutableStateOf(task.plan) }
    var star by remember { mutableStateOf(task.highlight) }

    fun save() {
        if (text.isBlank()) return
        val parsedTime = if (time.isBlank()) null else TaskParser.parse(time).time ?: task.time
        vm.updateTask(id) { it.copy(text = text.trim(), time = parsedTime, plan = plan.trim()) }
        if (star != task.highlight) vm.setHighlight(id, star)
        vm.close()
    }

    Sheet(onDismiss = vm::close) {
        Label("Edit task")
        Spacer(Modifier.height(12.dp))
        Field(text, { text = it }, "Task", onSubmit = ::save)
        Spacer(Modifier.height(10.dp))
        Field(time, { time = it }, "Time, e.g. 7pm (optional)", onSubmit = ::save)
        Spacer(Modifier.height(10.dp))
        Field(plan, { plan = it }, "When and where? (optional)", onSubmit = ::save)
        Spacer(Modifier.height(14.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("★  Main thing", selected = star) { star = !star }
            Chip(if (task.done) "Mark not done" else "Mark done") { vm.toggleTask(id); vm.close() }
            if (!task.done) Chip("Focus on this") { vm.focusOn(id) }
            Chip("Move to tomorrow") { vm.moveToTomorrow(id); vm.close() }
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Save", Modifier.fillMaxWidth(), enabled = text.isNotBlank(), onClick = ::save)
        Spacer(Modifier.height(14.dp))
        com.rewised.launcher.ui.Divider()
        com.rewised.launcher.ui.DeleteAction("Delete task", "Delete this task?") { vm.deleteTask(id); vm.close() }
    }
}

/* ---------- the whole list (tap the Today header) ---------- */

@Composable
fun TasksScreen(vm: LauncherViewModel, data: AppData) {
    val today = vm.today()
    val tasks = vm.activeTasks(data, today)
    val shown = com.rewised.launcher.ui.home.rememberTaskOrder(tasks)
    val open = tasks.count { !it.done }
    val done = tasks.size - open
    var input by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    fun add() {
        val p = TaskParser.parse(input)
        vm.addTask(p.text, p.time, "", highlight = false)
        input = ""
    }

    fun submit() {
        if (input.isBlank()) return
        if (overCap(vm, data)) confirm = true else add()
    }

    Column(
        Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 24.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Today", color = P.text, fontSize = 28.sp, fontWeight = FontWeight.Light, modifier = Modifier.weight(1f))
            PlainIcon(Icons.Filled.Close, "Close", tint = P.faint) { vm.close() }
        }
        Text(
            when {
                tasks.isEmpty() -> "Nothing on your list"
                done == 0 -> "$open to do"
                open == 0 -> "All done · $done finished today"
                else -> "$open to do · $done done today"
            },
            color = P.faint, fontSize = 13.sp,
        )
        Spacer(Modifier.height(16.dp))

        LazyColumn(Modifier.weight(1f), state = listState) {
            items(shown, key = { it.id }) { t ->
                Column(
                    Modifier.animateItem(
                        fadeInSpec = androidx.compose.animation.core.tween(220),
                        placementSpec = androidx.compose.animation.core.tween(420),
                        fadeOutSpec = androidx.compose.animation.core.tween(180),
                    ),
                ) {
                    TaskRow(t, onToggle = { vm.toggleTask(t.id) }, onEdit = { vm.open(Overlay.EditTask(t.id)) })
                    if (!t.done) sinceLabel(t, today)?.let {
                        Text(it, color = P.faint, fontSize = 11.sp, modifier = Modifier.padding(start = 40.dp, bottom = 4.dp))
                    }
                }
            }
            if (tasks.isEmpty()) item {
                Text("Add something below. Tasks stay here until you tick them off.", color = P.dim, fontSize = 15.sp)
            }
            if (tasks.isNotEmpty()) item {
                Text(
                    "Tap to tick off · hold to edit",
                    color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        // Pinned just above the keyboard.
        Field(input, { input = it }, "Add a task, e.g. DSA 7pm", onSubmit = ::submit)
        Spacer(Modifier.height(12.dp))
    }
    if (confirm) CapDialog(onAdd = { confirm = false; add() }, onCancel = { confirm = false })
}

/* ---------- morning plan ---------- */

@Composable
fun MorningPlanScreen(vm: LauncherViewModel, data: AppData) {
    val today = vm.today()
    val todays = vm.openTasks(data)
    var input by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val hour = Day.dateTime(System.currentTimeMillis()).hour
    val greeting = when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }

    fun add() {
        val p = TaskParser.parse(input)
        vm.addTask(p.text, p.time, "", highlight = false)
        input = ""
    }

    fun submit() {
        if (input.isBlank()) return
        if (overCap(vm, data)) confirm = true else add()
    }

    Column(
        Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 24.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PlainIcon(Icons.Filled.Close, "Skip", tint = P.faint) { vm.finishMorningPlan() }
        }
        Text(greeting, color = P.dim, fontSize = 15.sp)
        Text("What's today?", color = P.text, fontSize = 32.sp, fontWeight = FontWeight.Light)
        Text(today.format(Day.long), color = P.faint, fontSize = 14.sp)
        Spacer(Modifier.height(20.dp))

        val planList = rememberLazyListState()
        LaunchedEffect(todays.size) {
            if (todays.isNotEmpty()) planList.animateScrollToItem(planList.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
        }
        LazyColumn(Modifier.weight(1f), state = planList) {
            item { Label("On your list", Modifier.padding(bottom = 6.dp)) }
            items(todays, key = { it.id }) { t ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(P.accent))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.text, color = P.text, fontSize = 16.sp)
                        sinceLabel(t, today)?.let { Text(it, color = P.faint, fontSize = 12.sp) }
                    }
                    t.time?.let { Text(TaskParser.display(it), color = P.faint, fontSize = 12.sp) }
                    PlainIcon(Icons.Filled.Close, "Remove", tint = P.faint) { vm.deleteTask(t.id) }
                }
            }
            if (todays.isEmpty()) item {
                Text(
                    "Nothing yet. A short list gets finished; three to five is plenty.",
                    color = P.faint, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        // Pinned just above the keyboard, so you always see what you type.
        Field(input, { input = it }, if (todays.isEmpty()) "Add your first task, e.g. DSA 7pm" else "Add another", onSubmit = ::submit)
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Start the day", Modifier.fillMaxWidth()) {
            if (input.isNotBlank()) submit()
            vm.finishMorningPlan()
        }
        Spacer(Modifier.height(12.dp))
    }
    if (confirm) CapDialog(onAdd = { confirm = false; add() }, onCancel = { confirm = false })
}

/** "since Mon" for a task written on an earlier day; null for today's. */
fun sinceLabel(t: Task, today: LocalDate): String? {
    val d = runCatching { LocalDate.parse(t.date) }.getOrNull() ?: return null
    if (!d.isBefore(today)) return null
    val days = java.time.temporal.ChronoUnit.DAYS.between(d, today)
    return when {
        days == 1L -> "since yesterday"
        days < 7 -> "since " + d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
        else -> "since " + d.format(Day.short)
    }
}

/* ---------- evening review ---------- */

@Composable
fun EveningReviewScreen(vm: LauncherViewModel, data: AppData, usage: UsageSummary?) {
    val today = vm.today()
    val tasks = vm.activeTasks(data, today)
    val done = tasks.filter { it.done }.sortedBy { it.doneAt ?: 0L }
    val open = tasks.filter { !it.done }
    var line by remember { mutableStateOf(data.reflections[today.toString()] ?: "") }

    val summary = buildString {
        append("${done.size} ${if (done.size == 1) "task" else "tasks"} done")
        if (usage != null) append(" · ${Fmt.duration(usage.totalMs)} on phone, ${Fmt.duration(usage.distractingMs)} distracting")
    }

    Column(
        Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 24.dp).verticalScroll(rememberScrollState()),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PlainIcon(Icons.Filled.Close, "Close", tint = P.faint) { vm.close() }
        }
        Text("Tonight", color = P.dim, fontSize = 15.sp)
        Text("What moved forward today?", color = P.text, fontSize = 28.sp, fontWeight = FontWeight.Light, lineHeight = 34.sp)
        Spacer(Modifier.height(8.dp))
        Text(summary, color = P.faint, fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))

        Label("Done")
        Spacer(Modifier.height(8.dp))
        if (done.isEmpty()) {
            Text("Nothing crossed out today, and that's okay.", color = P.dim, fontSize = 15.sp)
        }
        done.forEach { t ->
            Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Check, null, tint = P.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(12.dp))
                Text(t.text, color = P.text, fontSize = 16.sp)
            }
        }
        if (open.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Label("Still open")
            Spacer(Modifier.height(6.dp))
            open.forEach { Text(it.text, color = P.dim, fontSize = 15.sp, modifier = Modifier.padding(vertical = 4.dp)) }
            Text("They'll still be on your list tomorrow.", color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }

        Spacer(Modifier.height(26.dp))
        Label("One line")
        Spacer(Modifier.height(8.dp))
        Field(line, { line = it }, "e.g. Finally fixed the login bug", singleLine = false, onSubmit = {
            vm.setReflection(today, line); vm.close()
        })
        Spacer(Modifier.height(20.dp))
        PrimaryButton("Save", Modifier.fillMaxWidth()) {
            vm.setReflection(today, line)
            vm.close()
        }
        Spacer(Modifier.height(16.dp))
    }
}
