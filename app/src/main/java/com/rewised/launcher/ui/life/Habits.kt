@file:OptIn(ExperimentalLayoutApi::class)

package com.rewised.launcher.ui.life

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.Overlay
import com.rewised.launcher.data.AppData
import com.rewised.launcher.data.Fmt
import com.rewised.launcher.data.Habit
import com.rewised.launcher.data.HabitKind
import com.rewised.launcher.data.HabitLog
import com.rewised.launcher.data.HabitStats
import com.rewised.launcher.data.Ids
import com.rewised.launcher.data.valuesFor
import com.rewised.launcher.ui.Chip
import com.rewised.launcher.ui.Field
import com.rewised.launcher.ui.GhostButton
import com.rewised.launcher.ui.Label
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.Panel
import com.rewised.launcher.ui.PlainIcon
import com.rewised.launcher.ui.PrimaryButton
import com.rewised.launcher.ui.RoundButton
import com.rewised.launcher.ui.Sheet
import com.rewised.launcher.ui.TopBar
import java.time.LocalDate

/** The control used to log a habit for today, shared by the quick sheet and the detail screen. */
@Composable
fun LogControl(vm: LauncherViewModel, h: Habit, log: HabitLog?) {
    when (h.kind) {
        HabitKind.SLEEP -> HoursEntry(vm, h, log)
        HabitKind.WORKOUT -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val opts = h.options.ifEmpty { listOf("Done") }
            opts.forEach { o -> Chip(o, selected = log?.tag == o) { vm.logHabit(h.id, 1f, o) } }
            if (log != null) Chip("Clear") { vm.logHabit(h.id, null) }
        }
        HabitKind.CHECK -> Row {
            Chip(if (log != null) "Done today ✓" else "Mark done today", selected = log != null) {
                vm.logHabit(h.id, if (log == null) 1f else null)
            }
        }
        HabitKind.STREAK -> Row(verticalAlignment = Alignment.CenterVertically) {
            val logs = vm.data.collectAsStateWithLifecycle().value.valuesFor(h.id)
            Text(
                "${HabitStats.streak(logs, vm.today())}", color = P.text, fontSize = 30.sp, fontWeight = FontWeight.Light,
                modifier = Modifier.padding(end = 14.dp),
            )
            Chip(if (log != null) "Counted today ✓" else "+1 for today", selected = log != null) {
                vm.logHabit(h.id, if (log == null) 1f else null)
            }
        }
        HabitKind.WATER, HabitKind.COUNT -> Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton("−", { vm.bumpHabit(h.id, -1f) }, size = 46)
            Column(Modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.number(log?.value ?: 0f), color = P.text, fontSize = 30.sp, fontWeight = FontWeight.Light)
                val goal = if (h.goal > 0) "of ${Fmt.number(h.goal)} ${h.unit}".trim() else h.unit
                if (goal.isNotEmpty()) Text(goal, color = P.faint, fontSize = 12.sp)
            }
            RoundButton("+", { vm.bumpHabit(h.id, 1f) }, size = 46)
        }
    }
}

/** Exact hours: step in 15-minute increments or type the value. Nothing is logged until you save. */
@Composable
private fun HoursEntry(vm: LauncherViewModel, h: Habit, log: HabitLog?) {
    val data by vm.data.collectAsStateWithLifecycle()
    val logs = data.valuesFor(h.id)
    var value by remember(log?.value) { mutableStateOf(log?.value ?: HabitStats.typicalSleep(h, logs)) }
    var typed by remember { mutableStateOf("") }
    val parsed = Fmt.parseHours(typed)
    val shown = parsed ?: value
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton("−", { typed = ""; value = (shown - 0.25f).coerceAtLeast(0f) }, size = 46)
            Column(Modifier.width(140.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.hours(shown), color = if (log == null && parsed == null) P.dim else P.text, fontSize = 30.sp, fontWeight = FontWeight.Light)
                Text(if (log != null) "logged" else "not logged yet", color = P.faint, fontSize = 12.sp)
            }
            RoundButton("+", { typed = ""; value = (shown + 0.25f).coerceAtMost(24f) }, size = 46)
        }
        Spacer(Modifier.height(12.dp))
        Field(typed, { typed = it }, "Or type it: 6:45, 6.5 or 6h 45m", onSubmit = {
            parsed?.let { vm.logHabit(h.id, it); typed = "" }
        })
        if (typed.isNotBlank() && parsed == null) {
            Text("Try 6:45, 6.5 or 6h 45m", color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(if (log?.value == shown) "Saved ✓" else "Save ${Fmt.hours(shown)}", selected = true) {
                vm.logHabit(h.id, shown); typed = ""
            }
            if (log != null) Chip("Clear") { vm.logHabit(h.id, null) }
        }
    }
}

@Composable
fun LogHabitSheet(vm: LauncherViewModel, data: AppData, id: Long) {
    val h = data.habits.firstOrNull { it.id == id }
    if (h == null) { LaunchedEffect(Unit) { vm.close() }; return }
    val log = data.valuesFor(id)[vm.today().toString()]
    Sheet(onDismiss = vm::close) {
        Label(h.name)
        if (h.cue.isNotBlank()) Text(h.cue, color = P.faint, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(16.dp))
        LogControl(vm, h, log)
        Spacer(Modifier.height(18.dp))
        Row {
            GhostButton("See history") { vm.open(Overlay.HabitDetail(id)) }
            Spacer(Modifier.weight(1f))
            PrimaryButton("Done") { vm.close() }
        }
    }
}

private enum class Range { Week, Month, Year }

private fun series(logs: Map<String, HabitLog>, today: LocalDate, range: Range): List<Float?> = when (range) {
    Range.Week -> HabitStats.lastDays(today, 7).map { logs[it.toString()]?.value }
    Range.Month -> HabitStats.lastDays(today, 30).map { logs[it.toString()]?.value }
    Range.Year -> (51 downTo 0).map { w ->
        val end = today.minusDays(w * 7L)
        HabitStats.lastDays(end, 7).mapNotNull { logs[it.toString()]?.value }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
    }
}

@Composable
private fun RangeChart(h: Habit, logs: Map<String, HabitLog>, today: LocalDate, range: Range) {
    val values = series(logs, today, range)
    val goal = h.goal.takeIf { it > 0 }
    when (range) {
        Range.Week -> BarChart(values, goal, labels = HabitStats.lastDays(today, 7).map { it.dayOfWeek.name.take(1) })
        Range.Month -> BarChart(values, goal)
        Range.Year -> LineChart(values, goal)
    }
}

@Composable
fun HabitDetailScreen(vm: LauncherViewModel, data: AppData, id: Long) {
    val h = data.habits.firstOrNull { it.id == id }
    if (h == null) { LaunchedEffect(Unit) { vm.close() }; return }
    val today = vm.today()
    val logs = data.valuesFor(id)
    var range by remember { mutableStateOf(Range.Week) }
    var compareId by remember { mutableStateOf<Long?>(null) }
    val others = data.habits.filter { it.isNumeric && it.id != id }

    Column(
        Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 18.dp).verticalScroll(rememberScrollState()),
    ) {
        TopBar(h.name, onBack = vm::close) {
            PlainIcon(Icons.Filled.Edit, "Edit habit") { vm.open(Overlay.EditHabit(id)) }
        }
        Column(Modifier.padding(horizontal = 6.dp)) {
            if (h.cue.isNotBlank()) Text("Cue: ${h.cue}", color = P.dim, fontSize = 14.sp)
            Spacer(Modifier.height(18.dp))
            Label("Today")
            Spacer(Modifier.height(10.dp))
            LogControl(vm, h, logs[today.toString()])
            if (HabitStats.missedTwice(h, logs, today)) {
                Spacer(Modifier.height(12.dp))
                Text("Two quiet days. A small one today keeps it going.", color = P.accent, fontSize = 13.sp)
            }
            Spacer(Modifier.height(24.dp))

            if (h.isNumeric) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Range.entries.forEach { r -> Chip(r.name, selected = range == r) { range = r } }
                }
                Spacer(Modifier.height(14.dp))
                Panel {
                    RangeChart(h, logs, today, range)
                    Spacer(Modifier.height(12.dp))
                    Text(HabitStats.weekSummary(h, logs, today), color = P.dim, fontSize = 13.sp)
                }
                if (others.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    Label("Compare with")
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        others.forEach { o -> Chip(o.name, selected = compareId == o.id) { compareId = if (compareId == o.id) null else o.id } }
                    }
                    others.firstOrNull { it.id == compareId }?.let { other ->
                        Spacer(Modifier.height(12.dp))
                        Panel {
                            Text(other.name, color = P.soft, fontSize = 14.sp)
                            Spacer(Modifier.height(10.dp))
                            RangeChart(other, data.valuesFor(other.id), today, range)
                        }
                    }
                }
            } else {
                Label("Last 12 months")
                Spacer(Modifier.height(10.dp))
                Panel {
                    YearGrid(logs.keys, LocalDate.parse(h.created), today)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Logged ${HabitStats.consistency(logs, today, 30)} of the last 30 days.",
                        color = P.dim, fontSize = 13.sp,
                    )
                }
                val tags = logs.values.filter { it.tag.isNotBlank() }.groupingBy { it.tag }.eachCount()
                if (tags.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(tags.entries.sortedByDescending { it.value }.joinToString("  ·  ") { "${it.key} ${it.value}" }, color = P.faint, fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(24.dp))
            if (HabitStats.readyToGraduate(h, logs, today)) {
                Panel {
                    Text("This one looks automatic.", color = P.text, fontSize = 16.sp)
                    Text(
                        "66 days in and mostly consistent. Move it off the home screen to make room for a new habit?",
                        color = P.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                    )
                    Chip("Mark as automatic", selected = true) { vm.updateHabit(id) { it.copy(graduated = true) } }
                }
            } else if (h.graduated) {
                Chip("Bring back to my habits") { vm.updateHabit(id) { it.copy(graduated = false) } }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/* ---------- create / edit any habit ---------- */

private enum class HabitType(val label: String, val hint: String) {
    Check("Yes / no", "One tap marks it done for the day."),
    Streak("Streak", "A number that grows by one each day you tap it. Tap again the same day to take it back."),
    Counter("Counter", "Each tap adds one. Set a goal if you like, e.g. 8 glasses."),
    Hours("Hours", "Log hours, like sleep."),
    Options("Options", "Pick one of your own choices each day, e.g. Push / Pull / Legs."),
}

private fun typeOf(k: HabitKind) = when (k) {
    HabitKind.CHECK -> HabitType.Check
    HabitKind.STREAK -> HabitType.Streak
    HabitKind.COUNT, HabitKind.WATER -> HabitType.Counter
    HabitKind.SLEEP -> HabitType.Hours
    HabitKind.WORKOUT -> HabitType.Options
}

@Composable
fun HabitEditorSheet(vm: LauncherViewModel, data: AppData, id: Long?) {
    val existing = id?.let { i -> data.habits.firstOrNull { it.id == i } }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var type by remember { mutableStateOf(existing?.let { typeOf(it.kind) } ?: HabitType.Check) }
    var goal by remember { mutableStateOf(existing?.goal?.takeIf { it > 0 }?.let { Fmt.number(it) } ?: "") }
    var unit by remember { mutableStateOf(existing?.unit ?: "") }
    var cue by remember { mutableStateOf(existing?.cue ?: "") }
    var options by remember { mutableStateOf(existing?.options?.joinToString(", ") ?: "") }
    var onHome by remember { mutableStateOf(existing?.onHome ?: true) }

    fun save() {
        if (name.isBlank()) return
        val kind = when (type) {
            HabitType.Check -> HabitKind.CHECK
            HabitType.Streak -> HabitKind.STREAK
            HabitType.Counter -> if (existing?.kind == HabitKind.WATER) HabitKind.WATER else HabitKind.COUNT
            HabitType.Hours -> HabitKind.SLEEP
            HabitType.Options -> HabitKind.WORKOUT
        }
        val g = goal.replace(',', '.').toFloatOrNull() ?: 0f
        val opts = options.split(',', '/').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val habit = (existing ?: Habit(Ids.next(), name, kind, created = vm.today().toString())).copy(
            name = name.trim(), kind = kind,
            goal = if (type == HabitType.Counter || type == HabitType.Hours) g else 0f,
            unit = if (type == HabitType.Counter) unit.trim() else if (type == HabitType.Hours) "h" else "",
            cue = cue.trim(), options = opts, onHome = onHome,
        )
        if (existing == null) vm.addHabit(habit) else vm.updateHabit(habit.id) { habit }
        vm.close()
    }

    Sheet(onDismiss = vm::close) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Label(if (existing == null) "New habit" else "Edit habit")
            Spacer(Modifier.height(12.dp))
            Field(name, { name = it }, "Name, e.g. Read, No sugar, DSA", imeAction = ImeAction.Next)
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HabitType.entries.forEach { t -> Chip(t.label, selected = type == t) { type = t } }
            }
            Text(type.hint, color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
            Spacer(Modifier.height(12.dp))
            when (type) {
                HabitType.Counter -> Row {
                    Field(goal, { goal = it }, "Goal (optional)", Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Field(unit, { unit = it }, "Unit, e.g. glasses", Modifier.weight(1f))
                }
                HabitType.Hours -> Field(goal, { goal = it }, "Goal in hours (optional), e.g. 7")
                HabitType.Options -> Field(options, { options = it }, "Choices, comma separated: Push, Pull, Legs")
                HabitType.Check, HabitType.Streak -> {}
            }
            if (type != HabitType.Check && type != HabitType.Streak) Spacer(Modifier.height(10.dp))
            Field(cue, { cue = it }, "Cue (optional), e.g. after brushing teeth")
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (existing != null) {
                    Chip("Move up") { vm.moveHabit(existing.id, -1) }
                    Chip("Move down") { vm.moveHabit(existing.id, 1) }
                }
            }
            Spacer(Modifier.height(18.dp))
            PrimaryButton(if (existing == null) "Add habit" else "Save", Modifier.fillMaxWidth(), enabled = name.isNotBlank(), onClick = ::save)
            if (existing != null) {
                Spacer(Modifier.height(14.dp))
                com.rewised.launcher.ui.Divider()
                com.rewised.launcher.ui.DeleteAction("Delete habit", "Delete “${existing.name}”?", "Its whole history will be deleted too.") {
                    vm.deleteHabit(existing.id); vm.close()
                }
            } else {
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
