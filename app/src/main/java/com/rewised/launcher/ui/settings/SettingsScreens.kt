package com.rewised.launcher.ui.settings

import android.Manifest
import android.os.Build
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.Overlay
import com.rewised.launcher.data.Backup
import com.rewised.launcher.data.Day
import com.rewised.launcher.data.Settings
import com.rewised.launcher.system.AppEntry
import com.rewised.launcher.system.Intents
import com.rewised.launcher.system.Reminders
import com.rewised.launcher.system.Usage
import com.rewised.launcher.ui.Divider
import com.rewised.launcher.ui.Field
import com.rewised.launcher.ui.GhostButton
import com.rewised.launcher.ui.Label
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.PrimaryButton
import com.rewised.launcher.ui.SettingRow
import com.rewised.launcher.ui.Stepper
import com.rewised.launcher.ui.TopBar
import com.rewised.launcher.ui.search.AppSearch

private fun hourLabel(h: Int): String {
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "$h12 ${if (h < 12) "am" else "pm"}"
}

@Composable
private fun rememberHomeRoleLauncher(onResult: () -> Unit) =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onResult() }

@Composable
fun SettingsScreen(vm: LauncherViewModel, s: Settings, apps: List<AppEntry>) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val isHome = remember(refresh) { Intents.isDefaultHome(context) }
    val hasUsage = remember(refresh) { Usage.hasAccess(context) }
    val roleLauncher = rememberHomeRoleLauncher { refresh++ }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportTo(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.readImport(uri)
    }
    var askedNotify by remember { mutableStateOf(false) }
    // Coming back from Android's settings: re-check what's allowed.
    LifecycleResumeEffect(Unit) { refresh++; onPauseOrDispose { } }
    val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    Column(
        Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 18.dp).verticalScroll(rememberScrollState()),
    ) {
        TopBar("Settings", onBack = vm::close)
        Column(Modifier.padding(horizontal = 8.dp)) {
            Label("Home screen", Modifier.padding(top = 12.dp, bottom = 4.dp))
            SettingRow("Essential apps", "${s.essentials.size} of 7", "Shown as plain text on the home screen") {
                vm.open(Overlay.PickApps(distracting = false))
            }
            SettingRow("Distracting apps", "${s.distracting.size}", "Open after a short breathing pause") {
                vm.open(Overlay.PickApps(distracting = true))
            }
            SettingRow("Screen time on home", if (s.showScreenTime) "On" else "Off") {
                vm.setSettings { it.copy(showScreenTime = !it.showScreenTime) }
            }
            SettingRow("Add a habit", "", "To edit, reorder or remove one, open it on the Life page") {
                vm.open(Overlay.EditHabit(null))
            }

            Divider()
            Label("Your day", Modifier.padding(top = 18.dp, bottom = 4.dp))
            SettingRow(
                "Evening review", if (s.eveningReview) "On" else "Off",
                "A one-line look back each evening, kept in Notes › Daily review, by month",
            ) { vm.setEveningReview(!s.eveningReview) }
            Stepper("Day starts at", hourLabel(s.dayStartHour),
                onMinus = { vm.setSettings { it.copy(dayStartHour = (it.dayStartHour - 1).coerceIn(0, 11)) } },
                onPlus = { vm.setSettings { it.copy(dayStartHour = (it.dayStartHour + 1).coerceIn(0, 11)) } })
            Stepper("Evening starts at", hourLabel(s.eveningHour),
                onMinus = { vm.setSettings { it.copy(eveningHour = (it.eveningHour - 1).coerceIn(15, 23)) } },
                onPlus = { vm.setSettings { it.copy(eveningHour = (it.eveningHour + 1).coerceIn(15, 23)) } })
            Stepper("Task nudge after", if (s.taskCap == 0) "Off" else "${s.taskCap} tasks",
                onMinus = { vm.setSettings { it.copy(taskCap = (it.taskCap - 1).coerceIn(0, 15)) } },
                onPlus = { vm.setSettings { it.copy(taskCap = (it.taskCap + 1).coerceIn(0, 15)) } })
            Stepper("Pause before apps", "${s.pauseSeconds}s",
                onMinus = { vm.setSettings { it.copy(pauseSeconds = (it.pauseSeconds - 1).coerceIn(3, 30)) } },
                onPlus = { vm.setSettings { it.copy(pauseSeconds = (it.pauseSeconds + 1).coerceIn(3, 30)) } })
            Text(
                "After the evening hour the screen dims a little and the pause doubles.",
                color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 12.dp),
            )

            Divider()
            Label("Dates", Modifier.padding(top = 18.dp, bottom = 4.dp))
            val canNotify = remember(refresh) { Reminders.canNotify(context) }
            SettingRow(
                "Birthday reminders",
                when { !s.dateReminders -> "Off"; !canNotify -> "Allow"; else -> "On" },
                if (s.dateReminders && !canNotify) "Notifications are off for ReWised. Tap to allow them." else "A notification on the morning of each date",
            ) {
                if (s.dateReminders && !canNotify) {
                    if (Build.VERSION.SDK_INT >= 33 && !askedNotify) { askedNotify = true; notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    else Intents.notificationSettings(context)
                } else {
                    vm.setSettings { it.copy(dateReminders = !it.dateReminders) }
                }
            }
            if (s.dateReminders) {
                Stepper("Remind at", hourLabel(s.reminderHour),
                    onMinus = { vm.setSettings { it.copy(reminderHour = (it.reminderHour - 1).coerceIn(5, 22)) } },
                    onPlus = { vm.setSettings { it.copy(reminderHour = (it.reminderHour + 1).coerceIn(5, 22)) } })
                SettingRow("Also the day before", if (s.remindDayBefore) "On" else "Off") {
                    vm.setSettings { it.copy(remindDayBefore = !it.remindDayBefore) }
                }
            }

            Divider()
            Label("Access", Modifier.padding(top = 18.dp, bottom = 4.dp))
            SettingRow("Default home app", if (isHome) "Yes" else "Set") {
                val req = Intents.homeRoleRequest(context)
                if (req != null) roleLauncher.launch(req) else Intents.homeSettings(context)
            }
            SettingRow("Usage access", if (hasUsage) "On" else "Off", "Needed for the screen-time line and minutes on the pause screen") {
                if (hasUsage) Intents.usageAccessSettings(context) else vm.open(Overlay.UsageExplainer)
            }

            Divider()
            Label("Your data", Modifier.padding(top = 18.dp, bottom = 4.dp))
            SettingRow("Export everything", "", "Tasks, habits, trackers, bucket lists, workouts, dates, notes and settings, saved as one file") {
                exportLauncher.launch(vm.backupFileName())
            }
            SettingRow("Import from a file", "", "Moving phones? Pick the file you exported. It replaces what's here.") {
                importLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
            }

            Spacer(Modifier.height(28.dp))
            Text(
                "Everything stays on this phone. No account, no server, no ads.",
                color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp),
            )
            Spacer(Modifier.height(32.dp))
        }
    }
    vm.pendingImport?.let { b -> ImportDialog(b, onConfirm = vm::confirmImport, onCancel = vm::cancelImport) }
}

/** Prominent disclosure shown before sending the user to the Usage access settings page. */
@Composable
fun UsageExplainerScreen(vm: LauncherViewModel) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().padding(28.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Text("Screen time, kept private", color = P.text, fontSize = 28.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.height(16.dp))
        Text(
            "To show how long you've used your phone today, and how much of that was in apps you marked distracting, " +
                "ReWised needs Usage access.\n\n" +
                "It reads only which app was open and for how long. It never sees what's on your screen.\n\n" +
                "These numbers are calculated on this phone and never leave it. You can turn access off at any time in Settings.",
            color = P.dim, fontSize = 15.sp, lineHeight = 22.sp,
        )
        Spacer(Modifier.weight(1f))
        PrimaryButton("Continue to Settings", Modifier.fillMaxWidth()) {
            vm.setSettings { it.copy(usageExplained = true) }
            vm.close()
            Intents.usageAccessSettings(context)
        }
        Spacer(Modifier.height(8.dp))
        GhostButton("Not now", Modifier.fillMaxWidth()) { vm.close() }
    }
}

@Composable
fun AppPickerScreen(vm: LauncherViewModel, apps: List<AppEntry>, s: Settings, distracting: Boolean) {
    var query by remember { mutableStateOf("") }
    var limitHit by remember { mutableStateOf(false) }
    val shown = remember(query, apps) { if (query.isBlank()) apps else apps.filter { AppSearch.score(it.label, query) != null } }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 18.dp)) {
        TopBar(if (distracting) "Distracting apps" else "Essential apps", onBack = vm::close)
        Text(
            if (distracting) "These still show in search as usual, but open after a short breathing pause so you can choose."
            else if (s.essentials.size >= 7) "7 of 7 chosen. Remove one to pick another."
            else "Pick up to 7 apps you use with intent (${s.essentials.size} of 7). Everything else is one search away.",
            color = if (!distracting && s.essentials.size >= 7) P.accent else P.faint, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(12.dp))
        Field(query, { query = it }, "Filter apps")
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.key }) { app ->
                val on = if (distracting) app.pkg in s.distracting else app.key in s.essentials
                // With 7 essentials chosen, the rest are greyed out until one is removed.
                val locked = !distracting && !on && s.essentials.size >= 7
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !locked) {
                            if (distracting) vm.toggleDistracting(app.pkg)
                            else limitHit = !vm.toggleEssential(app.key)
                        }
                        .padding(horizontal = 10.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        app.label, fontSize = 16.sp, modifier = Modifier.weight(1f),
                        color = when { on -> P.text; locked -> P.faint.copy(alpha = 0.6f); else -> P.dim },
                    )
                    if (on) Icon(Icons.Filled.Check, null, tint = P.accent, modifier = Modifier.size(18.dp))
                }
            }
        }
        PrimaryButton("Done", Modifier.fillMaxWidth().padding(vertical = 10.dp)) { vm.close() }
    }
}

@Composable
fun WelcomeScreen(vm: LauncherViewModel) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val isHome = remember(refresh) { Intents.isDefaultHome(context) }
    val roleLauncher = rememberHomeRoleLauncher { refresh++ }

    Column(
        Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().padding(28.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Label("ReWised")
        Spacer(Modifier.height(14.dp))
        Text("Your plan and your life come before your apps.", color = P.text, fontSize = 30.sp, fontWeight = FontWeight.Light, lineHeight = 38.sp)
        Spacer(Modifier.height(28.dp))
        listOf(
            "Today" to "A short list you cross out. Swipe down to add.",
            "Life" to "Your habits and bucket lists. Swipe left.",
            "Apps" to "One search away. Swipe up or tap Search.",
        ).forEach { (title, body) ->
            Row(Modifier.padding(vertical = 8.dp)) {
                Text(title, color = P.accent, fontSize = 15.sp, modifier = Modifier.width(64.dp))
                Text(body, color = P.dim, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.weight(1.4f))
        if (!isHome) {
            PrimaryButton("Set as home screen", Modifier.fillMaxWidth()) {
                val req = Intents.homeRoleRequest(context)
                if (req != null) roleLauncher.launch(req) else Intents.homeSettings(context)
            }
            Spacer(Modifier.height(8.dp))
        }
        GhostButton("Choose essential apps", Modifier.fillMaxWidth()) {
            vm.setSettings { it.copy(onboarded = true) }
            vm.open(Overlay.PickApps(distracting = false))
        }
        Box(Modifier.fillMaxWidth()) {
            GhostButton("Begin", Modifier.fillMaxWidth(), color = if (isHome) P.text else P.dim) { vm.close() }
        }
    }
}

@Composable
private fun ImportDialog(b: Backup, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val d = b.data
    val from = if (b.exportedAt > 0) "Backup from ${Day.dateTime(b.exportedAt).format(Day.long)}" else "Backup file"
    fun n(count: Int, one: String, many: String) = "$count ${if (count == 1) one else many}"
    val counts = listOf(
        n(d.tasks.size, "task", "tasks"),
        n(d.habits.size, "habit", "habits"),
        n(d.items.size, "bucket item", "bucket items"),
        n(d.dates.size, "date", "dates"),
        n(d.notes.size, "note", "notes"),
        n(d.workouts.size, "workout", "workouts"),
        n(d.trackers.size, "tracker", "trackers"),
    ).joinToString(" · ")
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = P.surface2,
        title = { Text("Replace everything?", color = P.text) },
        text = {
            Column {
                Text(from, color = P.soft, fontSize = 14.sp)
                Text(counts, color = P.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                Text(
                    "What's on this phone now will be replaced by the backup. Export first if you want to keep it.",
                    color = P.faint, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Replace", color = P.danger) } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel", color = P.dim) } },
    )
}
