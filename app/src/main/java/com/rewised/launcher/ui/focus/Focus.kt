package com.rewised.launcher.ui.focus

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.data.AppData
import com.rewised.launcher.data.Fmt
import com.rewised.launcher.system.AppEntry
import com.rewised.launcher.system.UsageSummary
import com.rewised.launcher.ui.Chip
import com.rewised.launcher.ui.GhostButton
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.PrimaryButton
import kotlinx.coroutines.delay
import java.util.Locale

/** A 5-second breathing pause before a distracting app, with an easy way back. */
@Composable
fun PauseScreen(vm: LauncherViewModel, app: AppEntry, usage: UsageSummary?) {
    var left by remember { mutableIntStateOf(vm.pauseSeconds()) }
    var breathingIn by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (left > 0) { delay(1000); left-- } }
    LaunchedEffect(Unit) { while (true) { delay(4000); breathingIn = !breathingIn } }
    val pulse = rememberInfiniteTransition(label = "breath")
    val scale by pulse.animateFloat(
        0.55f, 1f, infiniteRepeatable(tween(4000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "scale",
    )
    val minutes = usage?.perApp?.get(app.pkg)?.takeIf { it >= 60_000 }

    Column(
        Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                drawCircle(P.accent.copy(alpha = 0.10f), r * scale)
                drawCircle(P.accent.copy(alpha = 0.35f), r * scale, style = Stroke(1.5.dp.toPx()))
            }
            Text(if (breathingIn) "Breathe in" else "Breathe out", color = P.dim, fontSize = 15.sp)
        }
        Spacer(Modifier.height(36.dp))
        Text(
            "Still want to open ${app.label}?",
            color = P.text, fontSize = 24.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center,
        )
        if (minutes != null) {
            Text("${Fmt.duration(minutes)} here today.", color = P.faint, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton("No, go back", Modifier.fillMaxWidth().height(58.dp)) { vm.close() }
        Spacer(Modifier.height(8.dp))
        GhostButton(
            if (left > 0) "Open in ${left}s" else "Open ${app.label}",
            Modifier.fillMaxWidth(), color = P.faint, enabled = left == 0,
        ) { vm.launchNow(app) }
    }
}

/** Pick a task and a length, then everything but that task and the timer is hidden. */
@Composable
fun FocusScreen(vm: LauncherViewModel, data: AppData) {
    val open = vm.openTasks(data).sortedByDescending { it.highlight }
    var selectedId by remember {
        mutableLongStateOf(
            vm.focusTaskId.takeIf { id -> open.any { it.id == id } }
                ?: open.firstOrNull()?.id ?: 0L,
        )
    }
    var minutes by remember { mutableIntStateOf(25) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val active = vm.focusEndsAt > 0
    LaunchedEffect(active) { while (active) { nowMs = System.currentTimeMillis(); delay(250) } }
    val remaining = (vm.focusEndsAt - nowMs).coerceAtLeast(0)
    val finished = active && remaining == 0L
    val focusTask = data.tasks.firstOrNull { it.id == if (active) vm.focusTaskId else selectedId }

    Column(
        Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!active) {
            Spacer(Modifier.height(28.dp))
            Text("What do you want to focus on?", color = P.text, fontSize = 24.sp, fontWeight = FontWeight.Light, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(18.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (open.isEmpty()) item {
                    Text("No open tasks today. You can still run a timer.", color = P.dim, fontSize = 15.sp)
                }
                items(open, key = { it.id }) { t ->
                    val selected = t.id == selectedId
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(if (selected) P.surface2 else P.bg)
                            .border(1.dp, if (selected) P.accent.copy(alpha = 0.6f) else P.line, RoundedCornerShape(16.dp))
                            .clickable { selectedId = t.id }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(18.dp).clip(CircleShape)
                                .border(1.5.dp, if (selected) P.accent else P.faint, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) Box(Modifier.size(9.dp).clip(CircleShape).background(P.accent))
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(t.text, color = if (selected) P.text else P.soft, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        if (t.highlight) Icon(Icons.Filled.Star, "Main thing", tint = P.warm, modifier = Modifier.size(14.dp))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                listOf(15, 25, 50, 90).forEach { m -> Chip("$m min", selected = minutes == m) { minutes = m } }
            }
            Spacer(Modifier.height(18.dp))
            PrimaryButton("Start ${minutes} min", Modifier.fillMaxWidth()) { vm.startFocus(minutes, selectedId) }
            Spacer(Modifier.height(4.dp))
            GhostButton("Not now", Modifier.fillMaxWidth()) { vm.close() }
        } else {
            Spacer(Modifier.weight(1f))
            Text("Focusing on", color = P.faint, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                focusTask?.text ?: "One thing at a time",
                color = P.text, fontSize = 26.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(40.dp))
            val total = (vm.focusEndsAt - vm.focusStartedAt).coerceAtLeast(1)
            val progress = 1f - remaining.toFloat() / total
            Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 3.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(P.line, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    drawArc(P.accent, -90f, 360f * progress, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                val secs = (remaining + 999) / 1000
                Text(
                    if (finished) "Done" else String.format(Locale.ROOT, "%d:%02d", secs / 60, secs % 60),
                    style = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Light, fontFeatureSettings = "tnum"),
                    color = P.text,
                )
            }
            Spacer(Modifier.weight(1f))
            if (finished && focusTask != null && !focusTask.done) {
                PrimaryButton("Mark it done", Modifier.fillMaxWidth()) { vm.toggleTask(focusTask.id); vm.endFocus() }
                Spacer(Modifier.height(8.dp))
            }
            GhostButton(if (finished) "Close" else "End focus", Modifier.fillMaxWidth()) { vm.endFocus() }
        }
    }
}
