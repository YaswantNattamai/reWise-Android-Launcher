package com.rewised.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.Overlay
import com.rewised.launcher.ui.focus.FocusScreen
import com.rewised.launcher.ui.focus.PauseScreen
import com.rewised.launcher.ui.home.HomePage
import com.rewised.launcher.ui.dates.EditDateSheet
import com.rewised.launcher.ui.notes.EditFolderSheet
import com.rewised.launcher.ui.notes.FolderScreen
import com.rewised.launcher.ui.notes.LeftPage
import com.rewised.launcher.ui.notes.NoteScreen
import com.rewised.launcher.ui.home.ScreenTimeSheet
import com.rewised.launcher.ui.life.MemorySheet
import com.rewised.launcher.ui.life.EditItemSheet
import com.rewised.launcher.ui.life.HabitDetailScreen
import com.rewised.launcher.ui.life.LifePage
import com.rewised.launcher.ui.life.LogHabitSheet
import com.rewised.launcher.ui.life.HabitEditorSheet
import com.rewised.launcher.ui.life.ListEditorSheet
import com.rewised.launcher.ui.life.BucketListSheet
import com.rewised.launcher.ui.search.SearchScreen
import com.rewised.launcher.ui.settings.AppPickerScreen
import com.rewised.launcher.ui.settings.SettingsScreen
import com.rewised.launcher.ui.settings.UsageExplainerScreen
import com.rewised.launcher.ui.settings.WelcomeScreen
import com.rewised.launcher.ui.today.EditTaskSheet
import com.rewised.launcher.ui.today.EveningReviewScreen
import com.rewised.launcher.ui.today.MorningPlanScreen
import com.rewised.launcher.ui.today.QuickAddSheet
import com.rewised.launcher.ui.today.TasksScreen
import com.rewised.launcher.ui.workout.WorkoutEditor
import com.rewised.launcher.ui.life.TrackerSheet
import kotlinx.coroutines.launch

private const val LEFT = 0
private const val HOME = 1
private const val LIFE = 2

@Composable
fun LauncherRoot(vm: LauncherViewModel) {
    val data by vm.data.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    val week by vm.week.collectAsStateWithLifecycle()
    val pager = rememberPagerState(initialPage = HOME) { 3 }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        vm.homeEvents.collect { animate -> if (animate) pager.animateScrollToPage(HOME) else pager.scrollToPage(HOME) }
    }
    LaunchedEffect(vm.pageRequest) {
        vm.pageRequest?.let { pager.animateScrollToPage(it); vm.pageRequest = null }
    }

    // A launcher never "exits" on back: close what's open, or return to the home page.
    BackHandler {
        when {
            vm.overlay != null -> vm.close()
            pager.currentPage != HOME -> scope.launch { pager.animateScrollToPage(HOME) }
        }
    }

    Box(Modifier.fillMaxSize().background(P.bg)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 2) { page ->
            when (page) {
                LEFT -> LeftPage(vm, data, now)
                HOME -> HomePage(vm, data, now, apps, usage)
                LIFE -> LifePage(vm, data, now)
            }
        }

        // Three quiet page dots.
        Row(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(3) { i ->
                Box(
                    Modifier.size(4.dp).clip(CircleShape)
                        .background(if (pager.currentPage == i) P.dim else P.line),
                )
            }
        }

        AnimatedContent(
            targetState = vm.overlay,
            transitionSpec = {
                (fadeIn(tween(200)) + slideInVertically(tween(260)) { it / 14 }) togetherWith fadeOut(tween(150))
            },
            contentKey = { it?.let { o -> o::class } },
            label = "overlay",
        ) { o ->
            // Any open overlay swallows touches, so taps on its empty areas never reach the home screen behind it.
            if (o != null) {
                Box(
                    Modifier.fillMaxSize().clickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = null,
                    ) {},
                )
            }
            when (o) {
                null -> Box(Modifier)
                Overlay.Welcome -> WelcomeScreen(vm)
                Overlay.Search -> SearchScreen(vm, apps, data.settings)
                Overlay.QuickAdd -> QuickAddSheet(vm, data)
                is Overlay.EditTask -> EditTaskSheet(vm, data, o.id)
                Overlay.MorningPlan -> MorningPlanScreen(vm, data)
                Overlay.EveningReview -> EveningReviewScreen(vm, data, usage)
                is Overlay.HabitDetail -> HabitDetailScreen(vm, data, o.id)
                is Overlay.LogHabit -> LogHabitSheet(vm, data, o.id)
                is Overlay.EditHabit -> HabitEditorSheet(vm, data, o.id)
                is Overlay.EditList -> ListEditorSheet(vm, data, o.id)
                is Overlay.BucketList -> BucketListSheet(vm, data, o.id)
                is Overlay.EditItem -> EditItemSheet(vm, data, o.listId, o.id)
                is Overlay.Memory -> MemorySheet(vm, data, o.id)
                is Overlay.Pause -> PauseScreen(vm, o.app, usage)
                Overlay.Focus -> FocusScreen(vm, data)
                Overlay.Prefs -> SettingsScreen(vm, data.settings, apps)
                is Overlay.PickApps -> AppPickerScreen(vm, apps, data.settings, o.distracting)
                Overlay.UsageExplainer -> UsageExplainerScreen(vm)
                Overlay.ScreenTime -> ScreenTimeSheet(vm, apps, usage, data.settings, week)
                Overlay.Tasks -> TasksScreen(vm, data)
                is Overlay.Note -> NoteScreen(vm, data, o.id, o.folderId)
                is Overlay.NoteFolder -> FolderScreen(vm, data, o.id)
                is Overlay.EditFolder -> EditFolderSheet(vm, data, o.id)
                is Overlay.EditDate -> EditDateSheet(vm, data, o.id)
                is Overlay.EditWorkout -> WorkoutEditor(vm, data, o.id, o.day)
                is Overlay.EditTracker -> TrackerSheet(vm, data, o.id)
            }
        }
    }
}
