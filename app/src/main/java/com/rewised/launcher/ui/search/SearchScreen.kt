@file:OptIn(ExperimentalFoundationApi::class)

package com.rewised.launcher.ui.search

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.Overlay
import com.rewised.launcher.data.Settings
import com.rewised.launcher.system.AppEntry
import com.rewised.launcher.system.Intents
import com.rewised.launcher.ui.Field
import com.rewised.launcher.ui.Label
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.PlainIcon
import kotlinx.coroutines.delay

object AppSearch {
    /** Lower is better; null = no match. */
    fun score(label: String, query: String): Int? {
        val l = label.lowercase()
        val q = query.lowercase().trim()
        if (q.isEmpty()) return 10
        if (l == q) return 0
        if (l.startsWith(q)) return 1
        val words = l.split(' ', '-', '.', '_').filter { it.isNotEmpty() }
        if (words.any { it.startsWith(q) }) return 2
        if (words.joinToString("") { it.take(1) }.startsWith(q.replace(" ", ""))) return 3
        if (l.contains(q)) return 4
        var i = 0
        for (c in l) if (i < q.length && c == q[i]) i++
        return if (i == q.length && q.length >= 3) 5 else null
    }

    /** Every app is searchable; distracting ones simply open after a pause. */
    fun filter(apps: List<AppEntry>, query: String, distracting: Set<String>, launches: Map<String, Int>): List<AppEntry> {
        val q = query.trim()
        return apps.mapNotNull { app ->
            score(app.label, q)?.let { app to it }
        }.sortedWith(
            compareBy<Pair<AppEntry, Int>> { it.second }
                .thenByDescending { if (q.isEmpty()) 0 else launches[it.first.key] ?: 0 }
                .thenBy { it.first.label.lowercase() },
        ).map { it.first }
    }
}

@Composable
fun SearchScreen(vm: LauncherViewModel, apps: List<AppEntry>, settings: Settings) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val distracting = remember(settings.distracting) { settings.distracting.toSet() }
    val results = remember(query, apps, distracting) { AppSearch.filter(apps, query, distracting, settings.launches) }
    val showSettings = query.isNotBlank() && listOf("settings", "launcher", "rewised", "preferences", "export", "import", "backup").any { it.startsWith(query.trim().lowercase()) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        delay(60)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    LaunchedEffect(query) { listState.scrollToItem(0) }

    fun openFirst() {
        when {
            results.isNotEmpty() -> vm.launch(results.first())
            showSettings -> vm.open(Overlay.Prefs)
            query.isNotBlank() -> { Intents.webSearch(context, query); vm.close() }
        }
    }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().imePadding().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(P.surface).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, null, tint = P.faint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f).padding(vertical = 16.dp)) {
                Field(
                    query, { query = it }, "Type an app name",
                    textStyle = TextStyle(fontSize = 18.sp),
                    imeAction = ImeAction.Go,
                    capitalization = KeyboardCapitalization.None,
                    focusRequester = focus, boxed = false,
                    onSubmit = ::openFirst,
                )
            }
            if (query.isNotEmpty()) PlainIcon(Icons.Filled.Close, "Clear") { query = "" }
            else PlainIcon(Icons.Filled.Close, "Close", tint = P.faint) { vm.close() }
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
            if (query.isBlank()) item { Label("All apps", Modifier.padding(start = 6.dp, top = 14.dp, bottom = 6.dp)) }
            if (showSettings) item {
                ResultRow("Launcher settings", hint = "ReWised", first = results.isEmpty()) { vm.open(Overlay.Prefs) }
            }
            items(results, key = { it.key }) { app ->
                AppRow(vm, app, first = query.isNotBlank() && app == results.first(), settings)
            }
            if (results.isEmpty() && query.isNotBlank()) item {
                ResultRow("Search the web for “${query.trim()}”", first = !showSettings) {
                    Intents.webSearch(context, query.trim()); vm.close()
                }
            }
        }
    }
}

@Composable
private fun ResultRow(text: String, hint: String = "", first: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (first) P.surface else P.bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = P.text, fontSize = 17.sp, modifier = Modifier.weight(1f))
        if (hint.isNotEmpty()) Text(hint, color = P.faint, fontSize = 12.sp)
    }
}

@Composable
private fun AppRow(vm: LauncherViewModel, app: AppEntry, first: Boolean, settings: Settings) {
    var menu by remember { mutableStateOf(false) }
    val isEssential = app.key in settings.essentials
    val isDistracting = app.pkg in settings.distracting
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (first) P.surface else P.bg)
                .combinedClickable(onClick = { vm.launch(app) }, onLongClick = { menu = true })
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(app.label, color = P.text, fontSize = 17.sp, modifier = Modifier.weight(1f), maxLines = 1)
            if (isDistracting) Text("distracting", color = P.faint, fontSize = 12.sp)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            val essentialsFull = !isEssential && settings.essentials.size >= 7
            DropdownMenuItem(
                text = {
                    Column {
                        Text(if (isEssential) "Remove from essentials" else "Add to essentials")
                        if (essentialsFull) Text("Essentials full (7 of 7)", fontSize = 12.sp)
                    }
                },
                enabled = !essentialsFull,
                onClick = { vm.toggleEssential(app.key); menu = false },
            )
            DropdownMenuItem(
                text = { Text(if (isDistracting) "Not distracting" else "Mark as distracting") },
                onClick = { vm.toggleDistracting(app.pkg); menu = false },
            )
            DropdownMenuItem(
                text = { Text("App info / uninstall") },
                onClick = { vm.appDetails(app); menu = false },
            )
        }
    }
}
