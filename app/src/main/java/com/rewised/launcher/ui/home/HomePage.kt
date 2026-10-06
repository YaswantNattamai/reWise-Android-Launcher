@file:OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package com.rewised.launcher.ui.home

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.Overlay
import com.rewised.launcher.data.AppData
import com.rewised.launcher.data.Day
import com.rewised.launcher.data.Fmt
import com.rewised.launcher.data.Habit
import com.rewised.launcher.data.HabitKind
import com.rewised.launcher.data.HabitLog
import com.rewised.launcher.data.Task
import com.rewised.launcher.data.TaskParser
import com.rewised.launcher.system.AppEntry
import com.rewised.launcher.system.Intents
import com.rewised.launcher.system.UsageSummary
import com.rewised.launcher.ui.CheckBox
import com.rewised.launcher.ui.Chip
import com.rewised.launcher.ui.Label
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.Panel
import com.rewised.launcher.ui.StrikeText
import java.time.format.DateTimeFormatter

@Composable
fun HomePage(
    vm: LauncherViewModel,
    data: AppData,
    now: Long,
    apps: List<AppEntry>,
    usage: UsageSummary?,
) {
    val s = data.settings
    val today = Day.logicalToday(now, s.dayStartHour)
    val evening = vm.isEvening(now)
    var drag by remember { mutableFloatStateOf(0f) }

    Column(
        Modifier
            .fillMaxSize()
            .alpha(if (evening) 0.88f else 1f) // wind-down: the whole screen dims a little
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = {
                        when {
                            drag < -140f -> vm.open(Overlay.Search)
                            drag > 140f -> vm.open(Overlay.QuickAdd)
                        }
                        drag = 0f
                    },
                ) { _, dy -> drag += dy }
            },
    ) {
        Column(Modifier.weight(1f)) {
            // Settings, quietly in the top-right corner (long-pressing the clock still works too).
            Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.TopEnd) {
                Box(
                    Modifier.offset(x = 10.dp).size(40.dp).clip(CircleShape).clickable { vm.open(Overlay.Prefs) },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Settings, "Settings", tint = P.faint, modifier = Modifier.size(20.dp)) }
            }
            Clock(vm, now)
            Spacer(Modifier.height(26.dp))
            // Screen time, then today's list (which takes the spare space).
            ScreenTimeCard(vm, usage, s, Modifier)
            Spacer(Modifier.height(10.dp))
            TodayCard(vm, data, today.toString(), evening, Modifier.weight(1f))
            Spacer(Modifier.height(14.dp))
        }

        Essentials(vm, apps, s.essentials)
        Spacer(Modifier.height(14.dp))
        SearchPill { vm.open(Overlay.Search) }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun Clock(vm: LauncherViewModel, now: Long) {
    val context = LocalContext.current
    val dt = Day.dateTime(now)
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = null, indication = null,
                onClick = { Intents.alarms(context) },
                onLongClick = { vm.open(Overlay.Prefs) },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            dt.format(DateTimeFormatter.ofPattern(pattern)),
            style = TextStyle(fontSize = 68.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp, fontFeatureSettings = "tnum"),
            color = P.text,
        )
        Text(dt.format(Day.long), color = P.dim, fontSize = 14.sp)
    }
}

@Composable
private fun TodayCard(vm: LauncherViewModel, data: AppData, today: String, evening: Boolean, modifier: Modifier) {
    val tasks = vm.activeTasks(data)
    val doneCount = tasks.count { it.done }
    val reflection = data.reflections[today]
    val shown = rememberTaskOrder(tasks)
    val listState = rememberLazyListState()

    Panel(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Tap the header to open the whole list.
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { vm.open(Overlay.Tasks) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Today", color = P.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                if (tasks.isNotEmpty()) Text("  ·  $doneCount of ${tasks.size} done", color = P.dim, fontSize = 13.sp)
                Icon(Icons.Filled.KeyboardArrowRight, "See all tasks", tint = P.faint, modifier = Modifier.size(18.dp))
            }
            if (tasks.any { !it.done }) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { vm.open(Overlay.Focus) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.PlayArrow, null, tint = P.faint, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Focus", color = P.faint, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        if (tasks.isEmpty()) {
            Text(
                "Nothing planned yet. What's today?",
                color = P.dim, fontSize = 15.sp,
                modifier = Modifier.fillMaxWidth().clickable { vm.open(Overlay.MorningPlan) }.padding(vertical = 10.dp),
            )
        }
        LazyColumn(
            Modifier.weight(1f, fill = false),
            state = listState,
            // Only scroll when the list overflows, so short lists keep the home swipe gestures.
            userScrollEnabled = listState.canScrollForward || listState.canScrollBackward,
        ) {
            items(shown, key = { it.id }) { t ->
                TaskRow(
                    t,
                    onToggle = { vm.toggleTask(t.id) },
                    onEdit = { vm.open(Overlay.EditTask(t.id)) },
                    modifier = Modifier.animateItem(fadeInSpec = tween(220), placementSpec = tween(420), fadeOutSpec = tween(180)),
                )
            }
        }

        Text(
            "+  add a task",
            color = P.faint, fontSize = 14.sp,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { vm.open(Overlay.QuickAdd) }
                .padding(vertical = 10.dp),
        )

        if (evening && data.settings.eveningReview) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(P.line))
            if (reflection != null) {
                Text(
                    "“$reflection”", color = P.dim, fontSize = 14.sp, fontStyle = FontStyle.Italic,
                    modifier = Modifier.fillMaxWidth().clickable { vm.open(Overlay.EveningReview) }.padding(top = 12.dp, bottom = 2.dp),
                )
            } else {
                Text(
                    "Review your day  →", color = P.accent, fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().clickable { vm.open(Overlay.EveningReview) }.padding(top = 12.dp, bottom = 2.dp),
                )
            }
        }
    }
}

/**
 * Open tasks on top (main thing first), finished ones below in the order they were done.
 * Additions and removals show at once; a tick waits for the strike-through before the task slides down.
 */
@Composable
fun rememberTaskOrder(tasks: List<Task>): List<Task> {
    val sortedIds = tasks.sortedWith(
        compareBy<Task> { it.done }.thenByDescending { !it.done && it.highlight }.thenBy { it.doneAt ?: 0L },
    ).map { it.id }
    var order by remember { mutableStateOf(sortedIds) }
    LaunchedEffect(sortedIds) {
        if (order.toSet() == sortedIds.toSet()) delay(450)
        order = sortedIds
    }
    val byId = tasks.associateBy { it.id }
    return order.mapNotNull { byId[it] } + tasks.filter { it.id !in order }
}

@Composable
fun TaskRow(task: Task, onToggle: () -> Unit, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    val big = task.highlight && !task.done
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = onToggle, onLongClick = onEdit)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBox(task.done)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            StrikeText(
                task.text, task.done,
                style = TextStyle(fontSize = if (big) 18.sp else 15.sp, fontWeight = if (big) FontWeight.Medium else FontWeight.Normal),
                color = P.text,
            )
            val sub = listOfNotNull(task.time?.let { TaskParser.display(it) }, task.plan.ifBlank { null }).joinToString(" · ")
            if (sub.isNotEmpty() && !task.done) Text(sub, color = P.faint, fontSize = 12.sp)
        }
        if (task.highlight) Icon(Icons.Filled.Star, "Main thing", tint = if (task.done) P.faint else P.warm, modifier = Modifier.size(15.dp))
    }
}

/**
 * Screen-time card: a fixed summary (total, distracting, unlocks). Tap it for the per-app sheet.
 * Calm by design: one muted colour, warm for distracting apps, never red.
 */
@Composable
private fun ScreenTimeCard(
    vm: LauncherViewModel,
    usage: UsageSummary?,
    s: com.rewised.launcher.data.Settings,
    modifier: Modifier,
) {
    if (!s.showScreenTime) return
    if (usage == null) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, P.line, RoundedCornerShape(16.dp))
                .clickable { vm.open(Overlay.UsageExplainer) }.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("See your screen time here", color = P.dim, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("Turn on", color = P.accent, fontSize = 13.sp)
        }
        return
    }
    val distracting = s.distracting.toSet()

    Panel(modifier.clip(RoundedCornerShape(22.dp)).clickable { vm.open(Overlay.ScreenTime) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Screen time", color = P.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("today", color = P.faint, fontSize = 12.sp)
            Icon(Icons.Filled.KeyboardArrowRight, "See apps", tint = P.faint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(14.dp))

        // Fixed summary.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Stat(Fmt.duration(usage.totalMs), "on phone", Modifier.weight(1.3f), big = true)
            if (distracting.isNotEmpty()) {
                StatDivider()
                Stat(Fmt.duration(usage.distractingMs), "distracting", Modifier.weight(1f))
            }
            StatDivider()
            Stat(usage.unlocks.toString(), if (usage.unlocks == 1) "unlock" else "unlocks", Modifier.weight(1f))
        }

    }
}

@Composable
internal fun Stat(value: String, label: String, modifier: Modifier, big: Boolean = false, dot: androidx.compose.ui.graphics.Color? = null) {
    Column(modifier) {
        Text(
            value, color = P.text,
            style = TextStyle(fontSize = if (big) 24.sp else 19.sp, fontWeight = FontWeight.Light, fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (dot != null) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(5.dp))
            }
            Text(label, color = P.faint, fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
internal fun StatDivider() {
    Box(Modifier.padding(horizontal = 14.dp).width(1.dp).height(34.dp).background(P.line))
}

@Composable
private fun Essentials(vm: LauncherViewModel, apps: List<AppEntry>, keys: List<String>) {
    val chosen = keys.mapNotNull { k -> apps.firstOrNull { it.key == k } }
    if (chosen.isEmpty()) {
        Text(
            "Choose your essential apps",
            color = P.faint, fontSize = 14.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clickable { vm.open(Overlay.PickApps(distracting = false)) }.padding(8.dp),
        )
        return
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        chosen.forEachIndexed { i, app ->
            Text(
                app.label,
                color = P.soft, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .combinedClickable(onClick = { vm.launch(app) }, onLongClick = { vm.open(Overlay.PickApps(false)) })
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            )
            if (i < chosen.lastIndex) Text("·", color = P.faint, fontSize = 15.sp, modifier = Modifier.padding(vertical = 6.dp))
        }
    }
}

@Composable
private fun SearchPill(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(25.dp))
            .background(P.surface)
            .border(1.dp, P.line, RoundedCornerShape(25.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Search, null, tint = P.faint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text("Search apps", color = P.dim, fontSize = 15.sp)
    }
}
