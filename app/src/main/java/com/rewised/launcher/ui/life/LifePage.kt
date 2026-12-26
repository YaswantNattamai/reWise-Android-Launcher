package com.rewised.launcher.ui.life

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.rewised.launcher.data.Fmt
import com.rewised.launcher.data.Habit
import com.rewised.launcher.data.HabitKind
import com.rewised.launcher.data.HabitLog
import com.rewised.launcher.data.HabitStats
import com.rewised.launcher.data.Streaks
import com.rewised.launcher.data.Tracker
import com.rewised.launcher.data.valuesFor
import com.rewised.launcher.ui.Divider
import com.rewised.launcher.ui.Label
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.PageTab
import com.rewised.launcher.ui.Panel
import com.rewised.launcher.ui.PlainIcon
import com.rewised.launcher.ui.PrimaryButton
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * The page right of home, in three tabs so no list grows endless: Habits (what's left today
 * first), Trackers (streaks that count themselves) and Lists (bucket lists).
 */
@Composable
fun LifePage(vm: LauncherViewModel, data: AppData, now: Long) {
    val today = Day.logicalToday(now, data.settings.dayStartHour)
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Spacer(Modifier.height(36.dp))
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp), verticalAlignment = Alignment.Bottom) {
            PageTab("Habits", vm.lifeTab == 0) { vm.lifeTab = 0 }
            Spacer(Modifier.width(18.dp))
            PageTab("Trackers", vm.lifeTab == 1) { vm.lifeTab = 1 }
            Spacer(Modifier.width(18.dp))
            PageTab("Lists", vm.lifeTab == 2) { vm.lifeTab = 2 }
            Spacer(Modifier.weight(1f))
            when (vm.lifeTab) {
                0 -> PlainIcon(Icons.Filled.Add, "New habit") { vm.open(Overlay.EditHabit(null)) }
                1 -> PlainIcon(Icons.Filled.Add, "New tracker") { vm.open(Overlay.EditTracker(null)) }
                else -> PlainIcon(Icons.Filled.Add, "New list") { vm.open(Overlay.EditList(null)) }
            }
        }
        Spacer(Modifier.height(16.dp))
        val list = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 22.dp)
        when (vm.lifeTab) {
            0 -> HabitsTab(vm, data, today, list)
            1 -> TrackersTab(vm, data, today, list)
            else -> LazyColumn(list) {
                bucketSection(vm, data)
                item { Spacer(Modifier.height(60.dp)) }
            }
        }
    }
}

/* ---------- habits ---------- */

/** Finished for today: a check or a value logged, or a counter that reached its goal. */
private fun doneToday(h: Habit, log: HabitLog?): Boolean = when (h.kind) {
    HabitKind.COUNT, HabitKind.WATER -> h.goal > 0 && (log?.value ?: 0f) >= h.goal
    else -> log != null
}

/** What's still to do today stays open; done habits and graduated ones fold away. */
@Composable
private fun HabitsTab(vm: LauncherViewModel, data: AppData, today: LocalDate, modifier: Modifier) {
    val active = data.habits.filter { !it.graduated }
    val automatic = data.habits.filter { it.graduated }
    val logsById = active.associate { it.id to data.valuesFor(it.id) }
    val doneIds = active.filter { doneToday(it, logsById.getValue(it.id)[today.toString()]) }.map { it.id }.toSet()
    // A habit you just finished stays put for a moment, so you see the tick, then folds away.
    var settled by remember { mutableStateOf(doneIds) }
    LaunchedEffect(doneIds) {
        if (doneIds != settled) {
            delay(600)
            settled = doneIds
        }
    }
    val pending = active.filter { it.id !in settled }
    val done = active.filter { it.id in settled }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var showAutomatic by rememberSaveable { mutableStateOf(false) }

    LazyColumn(modifier) {
        item(key = "pending") {
            Panel {
                if (pending.isEmpty() && active.isNotEmpty()) {
                    Text(
                        "All done for today.", color = P.warm, fontSize = 15.sp,
                        modifier = Modifier.padding(vertical = 14.dp),
                    )
                    Divider()
                }
                pending.forEach { h ->
                    HabitRow(vm, h, logsById.getValue(h.id), today)
                    Divider()
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable { vm.open(Overlay.EditHabit(null)) }.padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Add, null, tint = P.faint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("New habit", color = P.faint, fontSize = 14.sp)
                }
            }
        }
        if (done.isNotEmpty()) {
            item(key = "doneToggle") { Fold("Done today · ${done.size}", showDone) { showDone = !showDone } }
            if (showDone) item(key = "done") {
                Panel {
                    done.forEachIndexed { i, h ->
                        if (i > 0) Divider()
                        HabitRow(vm, h, logsById.getValue(h.id), today)
                    }
                }
            }
        }
        if (automatic.isNotEmpty()) {
            item(key = "autoToggle") { Fold("Automatic now · ${automatic.size}", showAutomatic) { showAutomatic = !showAutomatic } }
            if (showAutomatic) items(automatic, key = { "a" + it.id }) { h ->
                Text(
                    h.name, color = P.dim, fontSize = 15.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable { vm.open(Overlay.HabitDetail(h.id)) }.padding(vertical = 10.dp, horizontal = 4.dp),
                )
            }
        }
        item(key = "end") { Spacer(Modifier.height(60.dp)) }
    }
}

/** A quiet section header that opens and closes what's under it. */
@Composable
private fun Fold(title: String, open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(title, Modifier.weight(1f))
        Icon(
            if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            if (open) "Hide" else "Show", tint = P.faint, modifier = Modifier.size(20.dp),
        )
    }
}

/** One habit: name, last 7 days as dots, one quiet detail line, and a compact control for today. */
@Composable
private fun HabitRow(vm: LauncherViewModel, h: Habit, logs: Map<String, HabitLog>, today: LocalDate) {
    val week = HabitStats.lastDays(today, 7)
    val logged = week.count { it.toString() in logs }
    val nudge = HabitStats.missedTwice(h, logs, today)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .clickable { vm.open(Overlay.HabitDetail(h.id)) }
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(h.name, color = P.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                week.forEach { d ->
                    val on = d.toString() in logs
                    val isToday = d == today
                    Box(
                        Modifier.padding(end = 5.dp).size(7.dp).clip(CircleShape)
                            .background(if (on) P.accent else if (isToday) P.surface else P.line)
                            .then(if (isToday && !on) Modifier.border(1.dp, P.faint, CircleShape) else Modifier),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        nudge -> "Two quiet days"
                        h.cue.isNotBlank() -> h.cue
                        else -> "$logged of 7 days"
                    },
                    color = if (nudge) P.accent else P.faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        TodayControl(vm, h, logs[today.toString()])
    }
}

/** Compact one-tap control: a round check, a "5/8" counter, or the logged value. */
@Composable
private fun TodayControl(vm: LauncherViewModel, h: Habit, log: HabitLog?) {
    when (h.kind) {
        HabitKind.CHECK -> Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(if (log != null) P.accent else P.bg)
                .border(1.5.dp, if (log != null) P.accent else P.faint, CircleShape)
                .clickable { vm.quickLog(h) },
            contentAlignment = Alignment.Center,
        ) {
            if (log != null) Icon(Icons.Filled.Check, "Done today", tint = P.bg, modifier = Modifier.size(18.dp))
        }
        else -> {
            val text = when (h.kind) {
                HabitKind.WATER, HabitKind.COUNT ->
                    if (h.goal > 0) "${Fmt.number(log?.value ?: 0f)}/${Fmt.number(h.goal)}" else Fmt.number(log?.value ?: 0f)
                HabitKind.SLEEP -> log?.let { Fmt.hours(it.value) } ?: "Log"
                else -> log?.tag?.ifBlank { "Done" } ?: "Log"
            }
            val active = log != null
            Box(
                Modifier.heightIn(min = 34.dp).clip(CircleShape)
                    .background(if (active) P.surface3 else P.bg)
                    .border(1.dp, if (active) P.surface3 else P.line, CircleShape)
                    .clickable { vm.quickLog(h) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text, color = if (active) P.text else P.dim, style = TextStyle(fontSize = 14.sp, fontFeatureSettings = "tnum"))
            }
        }
    }
}

/* ---------- trackers ---------- */

@Composable
private fun TrackersTab(vm: LauncherViewModel, data: AppData, today: LocalDate, modifier: Modifier) {
    // Longest-running streak first.
    val trackers = data.trackers.sortedByDescending { Streaks.current(it, today) }
    if (trackers.isEmpty()) {
        Column(modifier) {
            Text(
                "A tracker counts the days for you. No sugar, no smoking, no social media: start one, and tap \"I slipped\" only if you need to start again.",
                color = P.dim, fontSize = 14.sp, lineHeight = 20.sp,
            )
            Spacer(Modifier.height(18.dp))
            PrimaryButton("Start a tracker") { vm.open(Overlay.EditTracker(null)) }
        }
        return
    }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(trackers, key = { it.id }) { t -> TrackerCard(t, today, Modifier.animateItem()) { vm.open(Overlay.EditTracker(t.id)) } }
        item(key = "end") { Spacer(Modifier.height(60.dp)) }
    }
}

@Composable
private fun TrackerCard(t: Tracker, today: LocalDate, modifier: Modifier, onClick: () -> Unit) {
    val days = Streaks.current(t, today)
    val best = Streaks.best(t, today)
    val milestone = Streaks.milestone(days)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(P.surface)
            .border(1.dp, P.line, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(t.name, color = P.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    "Since " + LocalDate.parse(t.since).format(Day.short),
                    if (best > days) "best ${Streaks.daysText(best)}" else null,
                ).joinToString(" · "),
                color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp),
            )
            if (milestone != null) Text(milestone, color = P.warm, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                "$days", color = P.text,
                style = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Light, fontFeatureSettings = "tnum"),
            )
            Text(if (days == 1) "day" else "days", color = P.faint, fontSize = 12.sp)
        }
    }
}
