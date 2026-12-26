@file:OptIn(ExperimentalMaterial3Api::class)

package com.rewised.launcher.ui.life

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.data.AppData
import com.rewised.launcher.data.Day
import com.rewised.launcher.data.Ids
import com.rewised.launcher.data.Streaks
import com.rewised.launcher.data.Tracker
import com.rewised.launcher.ui.DeleteAction
import com.rewised.launcher.ui.Divider
import com.rewised.launcher.ui.Field
import com.rewised.launcher.ui.Label
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.PrimaryButton
import com.rewised.launcher.ui.Sheet
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Start a tracker, or look at one: rename it, fix its start date, start again, or delete it. */
@Composable
fun TrackerSheet(vm: LauncherViewModel, data: AppData, id: Long?) {
    val existing = id?.let { tid -> data.trackers.firstOrNull { it.id == tid } }
    val today = vm.today()
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var since by remember { mutableStateOf(existing?.let { LocalDate.parse(it.since) } ?: today) }
    var picking by remember { mutableStateOf(false) }
    var confirmSlip by remember { mutableStateOf(false) }

    fun save() {
        if (name.isBlank()) return
        vm.saveTracker(
            existing?.copy(name = name.trim(), since = since.toString())
                ?: Tracker(Ids.next(), name.trim(), since = since.toString()),
        )
        vm.close()
    }

    Sheet(onDismiss = vm::close) {
        Label(if (existing == null) "New tracker" else "Tracker")
        if (existing != null) {
            val days = Streaks.current(existing, today)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "$days", color = P.text,
                    style = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Light, fontFeatureSettings = "tnum"),
                )
                Text(
                    if (days == 1) " day" else " days", color = P.dim, fontSize = 16.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Text(
                listOfNotNull(
                    "Best ${Streaks.daysText(Streaks.best(existing, today))}",
                    when (existing.slips.size) {
                        0 -> null
                        1 -> "started again once"
                        else -> "started again ${existing.slips.size} times"
                    },
                ).joinToString(" · "),
                color = P.faint, fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(16.dp))
        Field(name, { name = it }, "What are you keeping up? e.g. No sugar", onSubmit = ::save)
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.surface2)
                .clickable { picking = true }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Started", color = P.dim, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(if (since == today) "Today" else since.format(Day.withYear), color = P.text, fontSize = 15.sp)
            Icon(Icons.Filled.KeyboardArrowRight, null, tint = P.faint, modifier = Modifier.size(18.dp))
        }
        if (existing == null) {
            Text(
                "Already going? Pick the day you started.",
                color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton(if (existing == null) "Start" else "Save", Modifier.fillMaxWidth(), enabled = name.isNotBlank(), onClick = ::save)
        if (existing != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, P.line, RoundedCornerShape(16.dp))
                    .clickable { confirmSlip = true }.padding(vertical = 14.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) { Text("I slipped · start again", color = P.warm, fontSize = 15.sp) }
            Spacer(Modifier.height(14.dp))
            Divider()
            DeleteAction("Delete tracker", "Delete this tracker?") { vm.deleteTracker(existing.id); vm.close() }
        }
        Spacer(Modifier.height(4.dp))
    }

    if (confirmSlip && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmSlip = false },
            containerColor = P.surface2,
            title = { Text("Start again from today?", color = P.text) },
            text = {
                Text(
                    "Your best (${Streaks.daysText(Streaks.best(existing, today))}) is kept. One slip doesn't undo the days you've done.",
                    color = P.dim,
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmSlip = false; vm.restartTracker(existing.id); vm.close() }) {
                    Text("Start again", color = P.warm)
                }
            },
            dismissButton = { TextButton(onClick = { confirmSlip = false }) { Text("Cancel", color = P.dim) } },
        )
    }

    if (picking) {
        val todayUtc = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = since.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayUtc
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { since = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    picking = false
                }) { Text("OK", color = P.accent) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel", color = P.dim) } },
        ) { DatePicker(state = state) }
    }
}
