@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.rewised.launcher.ui.dates

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.Overlay
import com.rewised.launcher.data.AppData
import com.rewised.launcher.data.DateKind
import com.rewised.launcher.data.Dates
import com.rewised.launcher.data.Day
import com.rewised.launcher.data.Ids
import com.rewised.launcher.data.ImportantDate
import com.rewised.launcher.ui.Chip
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

/** Birthdays, anniversaries, deadlines: nearest first. One-time dates that have passed fold away under Past. */
@Composable
fun DatesTab(vm: LauncherViewModel, data: AppData, now: Long, modifier: Modifier) {
    val today = Day.logicalToday(now, data.settings.dayStartHour)
    val all = data.dates.map { it to Dates.daysUntil(it, today) }
    val upcoming = all.filter { it.second >= 0 }.sortedWith(compareBy({ it.second }, { it.first.name.lowercase() }))
    val past = all.filter { it.second < 0 }.sortedByDescending { it.second }
    var showPast by rememberSaveable { mutableStateOf(false) }

    if (all.isEmpty()) {
        Column(modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
            Text(
                "Birthdays and anniversaries that come round every year, and one-time dates like deadlines. The next one is always on top.",
                color = P.dim, fontSize = 14.sp, lineHeight = 20.sp,
            )
            Spacer(Modifier.height(18.dp))
            PrimaryButton("Add a date") { vm.open(Overlay.EditDate(null)) }
        }
        return
    }

    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
        val first = upcoming.firstOrNull()
        if (first == null) item(key = "none") {
            Text("Nothing coming up.", color = P.dim, fontSize = 15.sp, modifier = Modifier.padding(bottom = 6.dp))
        } else item(key = "next") {
            // The nearest one, given a little more room.
            val (d, days) = first
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(P.surface)
                    .border(1.dp, P.line, RoundedCornerShape(22.dp))
                    .clickable { vm.open(Overlay.EditDate(d.id)) }
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                Label("Next up")
                Spacer(Modifier.height(10.dp))
                Text(d.name, color = P.text, fontSize = 22.sp, fontWeight = FontWeight.Light, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subline(d, today), color = P.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(14.dp))
                Text(
                    Dates.whenText(days),
                    color = if (urgent(d, days)) P.warm else P.accent,
                    style = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Light, fontFeatureSettings = "tnum"),
                )
            }
            Spacer(Modifier.height(14.dp))
        }
        items(upcoming.drop(1), key = { it.first.id }) { (d, days) ->
            Column(Modifier.animateItem()) {
                DateRow(d, days, today) { vm.open(Overlay.EditDate(d.id)) }
                Divider()
            }
        }
        item(key = "add") {
            Text(
                "+  add a date", color = P.faint, fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .clickable { vm.open(Overlay.EditDate(null)) }.padding(vertical = 14.dp),
            )
        }
        if (past.isNotEmpty()) {
            item(key = "pastToggle") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(10.dp))
                        .clickable { showPast = !showPast }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Label("Past · ${past.size}", Modifier.weight(1f))
                    Icon(
                        if (showPast) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        if (showPast) "Hide past dates" else "Show past dates", tint = P.faint, modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (showPast) items(past, key = { "p" + it.first.id }) { (d, days) ->
                Column(Modifier.animateItem()) {
                    DateRow(d, days, today, dim = true) { vm.open(Overlay.EditDate(d.id)) }
                    Divider()
                }
            }
        }
        item(key = "end") { Spacer(Modifier.height(40.dp)) }
    }
}

/** Soon enough to stand out: today or tomorrow, or a deadline within three days. */
private fun urgent(d: ImportantDate, days: Long) = days in 0..1 || (d.kind == DateKind.DEADLINE && days in 0..3)

private fun subline(d: ImportantDate, today: LocalDate): String =
    listOfNotNull(Dates.kindLabel(d.kind), Dates.shortText(d, today), Dates.milestone(d, today)).joinToString(" · ")

@Composable
private fun DateRow(d: ImportantDate, days: Long, today: LocalDate, dim: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 13.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(d.name, color = if (dim) P.dim else P.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subline(d, today), color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            Dates.whenText(days),
            color = when { dim -> P.faint; urgent(d, days) -> P.warm; else -> P.dim },
            style = TextStyle(fontSize = 14.sp, fontFeatureSettings = "tnum"),
        )
    }
}

/* ---------- add / edit ---------- */

@Composable
fun EditDateSheet(vm: LauncherViewModel, data: AppData, id: Long?) {
    val existing = id?.let { did -> data.dates.firstOrNull { it.id == did } }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var kind by remember { mutableStateOf(existing?.kind ?: DateKind.BIRTHDAY) }
    var date by remember {
        mutableStateOf(existing?.let { LocalDate.of(it.year ?: 2000, it.month, it.day) })
    }
    var yearKnown by remember { mutableStateOf(existing?.year != null || existing == null) }
    // Only "Other" lets you choose; birthdays and anniversaries repeat, deadlines happen once.
    var everyYear by remember { mutableStateOf(existing?.once != true) }
    val repeats = when (kind) {
        DateKind.BIRTHDAY, DateKind.ANNIVERSARY -> true
        DateKind.DEADLINE -> false
        DateKind.OTHER -> everyYear
    }
    var picking by remember { mutableStateOf(false) }
    val canSave = name.isNotBlank() && date != null
    val context = LocalContext.current
    // Reminders need the notification permission on Android 13+; ask the first time a date is saved.
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.close() }

    fun build(d: LocalDate, idValue: Long) = ImportantDate(
        id = idValue, name = name.trim(), kind = kind,
        month = d.monthValue, day = d.dayOfMonth,
        year = if (!repeats || yearKnown) d.year else null,
        once = !repeats,
    )

    fun save() {
        val d = date ?: return
        if (name.isBlank()) return
        vm.saveDate(build(d, existing?.id ?: Ids.next()))
        val needsAsk = data.settings.dateReminders && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsAsk) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.close()
    }

    Sheet(onDismiss = vm::close) {
        Label(if (existing == null) "Add a date" else "Edit date")
        Spacer(Modifier.height(12.dp))
        Field(
            name, { name = it },
            when (kind) {
                DateKind.BIRTHDAY -> "Whose? e.g. Mom, Arjun"
                DateKind.ANNIVERSARY -> "e.g. Parents, Our wedding"
                DateKind.DEADLINE -> "What's due? e.g. Thesis draft, Tax return"
                DateKind.OTHER -> "What's the day? e.g. Dentist, Exam"
            },
            onSubmit = ::save,
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DateKind.entries.forEach { k -> Chip(if (k == DateKind.OTHER) "Other" else Dates.kindLabel(k), selected = kind == k) { kind = k } }
        }
        Spacer(Modifier.height(14.dp))
        // The date itself.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.surface2)
                .clickable { picking = true }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val d = date
            Text(
                if (d == null) "Pick the date" else Dates.dayText(build(d, 0)),
                color = if (d == null) P.faint else P.text, fontSize = 17.sp, modifier = Modifier.weight(1f),
            )
            Icon(Icons.Filled.KeyboardArrowRight, null, tint = P.faint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (kind == DateKind.OTHER) Chip("Every year", selected = everyYear) { everyYear = !everyYear }
            if (repeats) Chip("I don't know the year", selected = !yearKnown) { yearKnown = !yearKnown }
        }
        date?.let { d ->
            val preview = build(d, 0)
            val today = vm.today()
            val days = Dates.daysUntil(preview, today)
            val line = when {
                repeats -> Dates.milestone(preview, today)?.let { "Next one: $it, ${Dates.whenText(days).lowercase()}" }
                days < 0 -> "That date has passed."
                else -> "That's ${Dates.whenText(days).lowercase()}."
            }
            line?.let { Text(it, color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) }
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Save", Modifier.fillMaxWidth(), enabled = canSave, onClick = ::save)
        if (existing != null) {
            Spacer(Modifier.height(14.dp))
            Divider()
            DeleteAction("Delete date", "Delete this date?") { vm.deleteDate(existing.id); vm.close() }
        }
        Spacer(Modifier.height(4.dp))
    }

    if (picking) {
        val start = date ?: LocalDate.now()
        val state = rememberDatePickerState(initialSelectedDateMillis = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    picking = false
                }) { Text("OK", color = P.accent) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel", color = P.dim) } },
        ) { DatePicker(state = state) }
    }
}
