@file:OptIn(ExperimentalLayoutApi::class)

package com.rewised.launcher.ui.life

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Add
import androidx.compose.ui.text.TextStyle
import com.rewised.launcher.data.Habit
import com.rewised.launcher.data.HabitKind
import com.rewised.launcher.data.HabitLog
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.Overlay
import com.rewised.launcher.data.AppData
import com.rewised.launcher.data.BucketItem
import com.rewised.launcher.data.Day
import com.rewised.launcher.data.Fmt
import com.rewised.launcher.data.HabitStats
import com.rewised.launcher.data.Ids
import com.rewised.launcher.data.valuesFor
import com.rewised.launcher.ui.Chip
import com.rewised.launcher.ui.Divider
import com.rewised.launcher.ui.Field
import com.rewised.launcher.ui.GhostButton
import com.rewised.launcher.ui.Label
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.Panel
import com.rewised.launcher.ui.PrimaryButton
import com.rewised.launcher.ui.Sheet
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun LifePage(vm: LauncherViewModel, data: AppData, now: Long) {
    val today = Day.logicalToday(now, data.settings.dayStartHour)
    val active = data.habits.filter { !it.graduated }
    val automatic = data.habits.filter { it.graduated }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(horizontal = 22.dp)) {
        item {
            Spacer(Modifier.height(36.dp))
            Label("Habits")
            Spacer(Modifier.height(4.dp))
        }

        item {
            Panel(Modifier.padding(top = 8.dp)) {
                active.forEachIndexed { i, h ->
                    HabitRow(vm, h, data.valuesFor(h.id), today)
                    Box(Modifier.fillMaxWidth().height(1.dp).background(P.line))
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

        bucketSection(vm, data)

        if (automatic.isNotEmpty()) item {
            Spacer(Modifier.height(24.dp))
            Label("Automatic now")
            Spacer(Modifier.height(8.dp))
            automatic.forEach { h ->
                Text(h.name, color = P.dim, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().clickable { vm.open(Overlay.HabitDetail(h.id)) }.padding(vertical = 8.dp))
            }
        }
        item { Spacer(Modifier.height(60.dp)) }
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
