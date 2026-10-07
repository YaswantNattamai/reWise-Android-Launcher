package com.rewised.launcher.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.data.Fmt
import com.rewised.launcher.data.HabitStats
import com.rewised.launcher.ui.life.BarChart
import com.rewised.launcher.data.Settings
import com.rewised.launcher.system.AppEntry
import com.rewised.launcher.system.UsageSummary
import com.rewised.launcher.ui.Label
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.Sheet

/** Today's time per app. Read-only on purpose: rows don't open the apps. */
@Composable
fun ScreenTimeSheet(vm: LauncherViewModel, apps: List<AppEntry>, usage: UsageSummary?, s: Settings, week: List<Long>) {
    if (usage == null) { LaunchedEffect(Unit) { vm.close() }; return }
    val labels = apps.associate { it.pkg to it.label }
    val distracting = s.distracting.toSet()
    val perApp = usage.perApp.entries
        .filter { it.key in labels && it.value >= 60_000 }
        .sortedByDescending { it.value }
    val longest = perApp.firstOrNull()?.value?.coerceAtLeast(1) ?: 1L

    val showWeek = distracting.isNotEmpty() && week.size == 7
    val today = vm.today()

    Sheet(onDismiss = vm::close, tall = showWeek || perApp.size > 6) {
        Label("Screen time today")
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Stat(Fmt.duration(usage.totalMs), "on phone", Modifier.weight(1.3f), big = true)
            if (distracting.isNotEmpty()) {
                StatDivider()
                Stat(Fmt.duration(usage.distractingMs), "distracting", Modifier.weight(1f))
            }
            StatDivider()
            Stat(usage.unlocks.toString(), if (usage.unlocks == 1) "unlock" else "unlocks", Modifier.weight(1f))
        }
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.line))
        Spacer(Modifier.height(6.dp))

        // Stats above stay put; the week chart and the apps scroll together below them.
        LazyColumn(Modifier.weight(1f, fill = false)) {
            if (showWeek) item {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Distracting apps this week", color = P.soft, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text("${Fmt.duration(week.sum() / 7)} a day", color = P.faint, fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                BarChart(
                    week.map { it / 60_000f },
                    goal = null,
                    labels = HabitStats.lastDays(today, 7).map { it.dayOfWeek.name.take(1) },
                )
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.line))
                Spacer(Modifier.height(14.dp))
                Text("Apps today", color = P.soft, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
            }
            if (perApp.isEmpty()) item {
                Text(
                    "No app has passed a minute yet today.",
                    color = P.faint, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp),
                )
            }
            items(perApp, key = { it.key }) { (pkg, ms) ->
                val isDistracting = pkg in distracting
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(labels.getValue(pkg), color = P.soft, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(7.dp))
                        Box(
                            Modifier.fillMaxWidth(ms.toFloat() / longest).height(3.dp).clip(CircleShape)
                                .background(if (isDistracting) P.warm.copy(alpha = 0.7f) else P.accent.copy(alpha = 0.55f)),
                        )
                    }
                    Spacer(Modifier.width(18.dp))
                    Text(
                        Fmt.duration(ms), color = P.dim,
                        style = TextStyle(fontSize = 14.sp, fontFeatureSettings = "tnum"),
                        textAlign = TextAlign.End, modifier = Modifier.width(60.dp),
                    )
                }
            }
        }
        if (distracting.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(P.warm))
                Spacer(Modifier.width(6.dp))
                Text("Apps you marked distracting", color = P.faint, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
