package com.rewised.launcher.ui.plan

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.Overlay
import com.rewised.launcher.data.AppData
import com.rewised.launcher.ui.PageTab
import com.rewised.launcher.ui.PlainIcon
import com.rewised.launcher.ui.dates.DatesTab
import com.rewised.launcher.ui.workout.WorkoutTab

/** The page right of home: things on a calendar. Workout (default) and Dates. */
@Composable
fun PlanPage(vm: LauncherViewModel, data: AppData, now: Long) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Spacer(Modifier.height(36.dp))
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp), verticalAlignment = Alignment.Bottom) {
            PageTab("Workout", vm.planTab == 0) { vm.planTab = 0 }
            Spacer(Modifier.width(18.dp))
            PageTab("Dates", vm.planTab == 1) { vm.planTab = 1 }
            Spacer(Modifier.weight(1f))
            if (vm.planTab == 0) PlainIcon(Icons.Filled.Add, "New workout") { vm.open(Overlay.EditWorkout(null, vm.today().dayOfWeek.value)) }
            else PlainIcon(Icons.Filled.Add, "Add a date") { vm.open(Overlay.EditDate(null)) }
        }
        Spacer(Modifier.height(16.dp))
        if (vm.planTab == 0) WorkoutTab(vm, data, now, Modifier.weight(1f))
        else DatesTab(vm, data, now, Modifier.weight(1f))
    }
}
