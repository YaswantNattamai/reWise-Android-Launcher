@file:OptIn(ExperimentalLayoutApi::class)

package com.rewised.launcher.ui.workout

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.Overlay
import com.rewised.launcher.data.AppData
import com.rewised.launcher.data.Day
import com.rewised.launcher.data.Exercise
import com.rewised.launcher.data.ExerciseMode
import com.rewised.launcher.data.Ids
import com.rewised.launcher.data.Workout
import com.rewised.launcher.ui.CheckBox
import com.rewised.launcher.ui.Chip
import com.rewised.launcher.ui.DeleteAction
import com.rewised.launcher.ui.Divider
import com.rewised.launcher.ui.Field
import com.rewised.launcher.ui.Label
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.Panel
import com.rewised.launcher.ui.PlainIcon
import com.rewised.launcher.ui.PrimaryButton
import com.rewised.launcher.ui.Stepper
import com.rewised.launcher.ui.TopBar
import java.time.DayOfWeek
import java.time.format.TextStyle as DayStyle
import java.util.Locale

/* ---------- small helpers ---------- */

private fun dayName(d: Int, full: Boolean = false): String =
    DayOfWeek.of(d).getDisplayName(if (full) DayStyle.FULL else DayStyle.SHORT, Locale.getDefault())

/** 45 -> "45s", 90 -> "1:30", 120 -> "2 min". */
fun holdText(seconds: Int): String = when {
    seconds < 60 -> "${seconds}s"
    seconds % 60 == 0 -> "${seconds / 60} min"
    else -> "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
}

/** What one set asks for: "12 reps" or "60s". */
private fun Exercise.perSet(): String = if (mode == ExerciseMode.TIME) holdText(seconds) else "$reps ${if (reps == 1) "rep" else "reps"}"

/** "3 × 12 · 20 kg" or "3 × 60s". */
fun Exercise.summary(): String {
    val each = if (mode == ExerciseMode.TIME) holdText(seconds) else "$reps"
    return "$sets × $each" + if (weight.isNotBlank()) " · ${weight.trim()}" else ""
}

/** "Mon, Thu" / "Every day" / "No days yet". */
private fun Workout.daysText(): String = when {
    days.isEmpty() -> "No days yet"
    days.size == 7 -> "Every day"
    else -> days.sorted().joinToString(", ") { dayName(it) }
}

/* ---------- the tab ---------- */

/** Today's plan up top; the rest of the week folds open underneath. */
@Composable
fun WorkoutTab(vm: LauncherViewModel, data: AppData, now: Long, modifier: Modifier) {
    val today = Day.logicalToday(now, data.settings.dayStartHour)
    val dow = today.dayOfWeek.value
    val todays = data.workouts.filter { dow in it.days }
    val ticks = data.workoutTicks[today.toString()].orEmpty().toSet()
    val showWeek = vm.workoutWeekOpen

    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "today") { Label("Today · ${dayName(dow, full = true)}") }

        if (todays.isEmpty()) item(key = "rest") {
            Column(Modifier.padding(vertical = 4.dp)) {
                Text(
                    if (data.workouts.isEmpty()) "Plan your week: make a workout, pick its days, and today's shows up here."
                    else "Nothing planned for today. Rest days count too.",
                    color = P.dim, fontSize = 14.sp, lineHeight = 20.sp,
                )
                if (data.workouts.isEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    PrimaryButton("Plan a workout") { vm.open(Overlay.EditWorkout(null, dow)) }
                }
            }
        }
        items(todays, key = { "t" + it.id }) { w -> TodayWorkoutCard(vm, w, ticks) }

        if (data.workouts.isNotEmpty()) item(key = "weekToggle") {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp))
                    .clickable { vm.workoutWeekOpen = !showWeek }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label("This week", Modifier.weight(1f))
                Icon(
                    if (showWeek) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    if (showWeek) "Hide the week" else "Show the week", tint = P.faint, modifier = Modifier.size(20.dp),
                )
            }
        }
        if (showWeek) {
            item(key = "week") { WeekPanel(vm, data, dow) }
            val loose = data.workouts.filter { it.days.isEmpty() }
            if (loose.isNotEmpty()) item(key = "loose") {
                Label("Not on any day", Modifier.padding(top = 8.dp, bottom = 2.dp))
                Panel {
                    loose.forEachIndexed { i, w ->
                        if (i > 0) Divider()
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .clickable { vm.open(Overlay.EditWorkout(w.id)) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(w.name, color = P.soft, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Icon(Icons.Filled.KeyboardArrowRight, null, tint = P.faint, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        item(key = "end") { Spacer(Modifier.height(40.dp)) }
    }
}

/** One of today's workouts: exercises fold open to show a tick for every set. */
@Composable
private fun TodayWorkoutCard(vm: LauncherViewModel, w: Workout, ticks: Set<String>) {
    val total = w.exercises.sumOf { it.sets }
    val done = w.exercises.sumOf { e -> (0 until e.sets).count { "${e.id}:$it" in ticks } }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(w.name, color = P.text, fontSize = 18.sp, fontWeight = FontWeight.Light, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        total == 0 -> "No exercises yet"
                        done == total -> "All $total sets done"
                        else -> "$done of $total sets"
                    },
                    color = if (total > 0 && done == total) P.warm else P.faint, fontSize = 12.sp,
                )
            }
            PlainIcon(Icons.Filled.Edit, "Edit ${w.name}", tint = P.faint) { vm.open(Overlay.EditWorkout(w.id)) }
        }
        if (w.exercises.isNotEmpty()) Spacer(Modifier.height(6.dp))
        w.exercises.forEachIndexed { i, e ->
            key(e.id) {
                if (i > 0) Divider()
                ExerciseTicks(vm, e, ticks)
            }
        }
    }
}

@Composable
private fun ExerciseTicks(vm: LauncherViewModel, e: Exercise, ticks: Set<String>) {
    var open by rememberSaveable { mutableStateOf(false) }
    val doneSets = (0 until e.sets).count { "${e.id}:$it" in ticks }
    val complete = e.sets > 0 && doneSets == e.sets
    Column {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { open = !open }.padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(e.name, color = if (complete) P.dim else P.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(e.summary(), color = P.faint, fontSize = 12.sp)
            }
            if (complete) {
                Icon(Icons.Filled.Check, "All sets done", tint = P.accent, modifier = Modifier.size(16.dp))
            } else {
                Text("$doneSets/${e.sets}", color = P.faint, style = TextStyle(fontSize = 13.sp, fontFeatureSettings = "tnum"))
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                if (open) "Hide sets" else "Show sets", tint = P.faint, modifier = Modifier.size(18.dp),
            )
        }
        if (open) {
            FlowRow(
                Modifier.padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(e.sets) { s ->
                    val ticked = "${e.id}:$s" in ticks
                    Row(
                        Modifier.clip(CircleShape)
                            .background(if (ticked) P.surface3 else P.surface)
                            .border(1.dp, if (ticked) P.surface3 else P.line, CircleShape)
                            .clickable { vm.toggleSet(e.id, s) }
                            .padding(start = 8.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CheckBox(ticked)
                        Spacer(Modifier.width(8.dp))
                        Text(e.perSet(), color = if (ticked) P.dim else P.soft, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** Monday to Sunday. Open a day to see its plan, edit it, or add another workout to it. */
@Composable
private fun WeekPanel(vm: LauncherViewModel, data: AppData, today: Int) {
    var openDay by rememberSaveable { mutableStateOf<Int?>(null) }
    Panel {
        (1..7).forEach { d ->
            val plans = data.workouts.filter { d in it.days }
            if (d > 1) Divider()
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .clickable { openDay = if (openDay == d) null else d }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    dayName(d), color = if (d == today) P.accent else P.soft, fontSize = 15.sp,
                    fontWeight = if (d == today) FontWeight.Medium else FontWeight.Normal, modifier = Modifier.width(52.dp),
                )
                Text(
                    if (plans.isEmpty()) "Rest" else plans.joinToString(" · ") { it.name },
                    color = if (plans.isEmpty()) P.faint else P.dim, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Icon(
                    if (openDay == d) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    null, tint = P.faint, modifier = Modifier.size(18.dp),
                )
            }
            if (openDay == d) {
                Column(Modifier.padding(start = 52.dp, bottom = 10.dp)) {
                    plans.forEach { w ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(w.name, color = P.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Text(
                                "Edit", color = P.accent, fontSize = 13.sp,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                    .clickable { vm.open(Overlay.EditWorkout(w.id)) }.padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                        if (w.exercises.isEmpty()) {
                            Text("No exercises yet", color = P.faint, fontSize = 13.sp)
                        }
                        w.exercises.forEach { e ->
                            Row(Modifier.padding(vertical = 2.dp)) {
                                Text(e.name, color = P.dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                Text(e.summary(), color = P.faint, fontSize = 13.sp)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Text(
                        "+  add a workout on ${dayName(d, full = true)}", color = P.faint, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .clickable { vm.open(Overlay.EditWorkout(null, d)) }.padding(vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/* ---------- editor ---------- */

/** Name, days and exercises. Nothing is saved until you tap Save. */
@Composable
fun WorkoutEditor(vm: LauncherViewModel, data: AppData, id: Long?, presetDay: Int?) {
    val existing = id?.let { wid -> data.workouts.firstOrNull { it.id == wid } }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var days by remember { mutableStateOf(existing?.days?.toSet() ?: setOfNotNull(presetDay)) }
    val exercises = remember {
        mutableStateListOf<Exercise>().apply { addAll(existing?.exercises ?: listOf(Exercise(Ids.next(), ""))) }
    }

    fun save() {
        if (name.isBlank()) return
        vm.saveWorkout(
            Workout(
                id = existing?.id ?: Ids.next(),
                name = name.trim(),
                days = days.sorted(),
                exercises = exercises.filter { it.name.isNotBlank() }.map { it.copy(name = it.name.trim()) },
            ),
        )
        // Not on today? Open the week so you can see where it went.
        if (vm.today().dayOfWeek.value !in days) vm.workoutWeekOpen = true
        vm.close()
    }

    fun change(id: Long, f: (Exercise) -> Exercise) {
        val i = exercises.indexOfFirst { it.id == id }
        if (i >= 0) exercises[i] = f(exercises[i])
    }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Box(Modifier.padding(horizontal = 18.dp)) { TopBar(if (existing == null) "New workout" else "Edit workout", onBack = vm::close) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "name") {
                Field(name, { name = it }, "Name, e.g. Push day, Legs, Core")
                Spacer(Modifier.height(16.dp))
                Label("Days")
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    (1..7).forEach { d ->
                        val on = d in days
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .background(if (on) P.accent else P.surface2)
                                .clickable { days = if (on) days - d else days + d },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(dayName(d).take(1), color = if (on) P.bg else P.dim, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Text(
                    if (days.isEmpty()) "Pick the days this workout is on." else days.sorted().joinToString(", ") { dayName(it) },
                    color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
                Spacer(Modifier.height(14.dp))
                Label("Exercises")
            }
            items(exercises, key = { it.id }) { e ->
                ExerciseEditor(e, onChange = { f -> change(e.id, f) }, onRemove = { exercises.removeAll { it.id == e.id } })
            }
            item(key = "add") {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable { exercises.add(Exercise(Ids.next(), "")) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("+  add an exercise", color = P.faint, fontSize = 14.sp)
                }
                if (existing != null) {
                    Spacer(Modifier.height(8.dp))
                    Divider()
                    DeleteAction("Delete workout", "Delete this workout?") { vm.deleteWorkout(existing.id); vm.close() }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        Column(Modifier.padding(horizontal = 22.dp, vertical = 12.dp)) {
            if (name.isBlank()) {
                Text("Give it a name to save it.", color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            }
            PrimaryButton("Save", Modifier.fillMaxWidth(), enabled = name.isNotBlank(), onClick = ::save)
        }
    }
}

@Composable
private fun ExerciseEditor(e: Exercise, onChange: ((Exercise) -> Exercise) -> Unit, onRemove: () -> Unit) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Field(e.name, { v -> onChange { it.copy(name = v) } }, "Exercise, e.g. Push-ups, Plank", Modifier.weight(1f))
            PlainIcon(Icons.Filled.Close, "Remove exercise", tint = P.faint, onClick = onRemove)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Reps", selected = e.mode == ExerciseMode.REPS) { onChange { it.copy(mode = ExerciseMode.REPS) } }
            Chip("Timed hold", selected = e.mode == ExerciseMode.TIME) { onChange { it.copy(mode = ExerciseMode.TIME) } }
        }
        Spacer(Modifier.height(6.dp))
        Stepper("Sets", "${e.sets}",
            onMinus = { onChange { it.copy(sets = (it.sets - 1).coerceIn(1, 20)) } },
            onPlus = { onChange { it.copy(sets = (it.sets + 1).coerceIn(1, 20)) } })
        if (e.mode == ExerciseMode.REPS) {
            Stepper("Reps", "${e.reps}",
                onMinus = { onChange { it.copy(reps = (it.reps - 1).coerceIn(1, 200)) } },
                onPlus = { onChange { it.copy(reps = (it.reps + 1).coerceIn(1, 200)) } })
        } else {
            Stepper("Hold", holdText(e.seconds),
                onMinus = { onChange { it.copy(seconds = (it.seconds - 5).coerceIn(5, 1800)) } },
                onPlus = { onChange { it.copy(seconds = (it.seconds + 5).coerceIn(5, 1800)) } })
        }
        Spacer(Modifier.height(6.dp))
        Field(e.weight, { v -> onChange { it.copy(weight = v) } }, "Weight (optional), e.g. 20 kg")
    }
}
