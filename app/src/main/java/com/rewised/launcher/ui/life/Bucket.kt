@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.rewised.launcher.ui.life

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.Overlay
import com.rewised.launcher.data.AppData
import com.rewised.launcher.data.BucketItem
import com.rewised.launcher.data.Day
import com.rewised.launcher.data.Ids
import com.rewised.launcher.ui.DeleteAction
import com.rewised.launcher.ui.Divider
import com.rewised.launcher.ui.Field
import com.rewised.launcher.ui.GhostButton
import com.rewised.launcher.ui.Label
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.PlainIcon
import com.rewised.launcher.ui.PrimaryButton
import com.rewised.launcher.ui.Sheet
import com.rewised.launcher.ui.Chip
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/* ---------- the bucket list section of the Life page ---------- */

fun LazyListScope.bucketSection(vm: LauncherViewModel, data: AppData) {
    item {
        Spacer(Modifier.height(30.dp))
        Label("Bucket lists")
        Spacer(Modifier.height(12.dp))
    }
    if (data.lists.isEmpty()) item {
        Text("Make your first list: places to visit, dishes to eat, books to read.", color = P.dim, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
    }
    items(data.lists, key = { it.id }) { l ->
        val open = data.items.count { it.listId == l.id && !it.done }
        val done = data.items.count { it.listId == l.id && it.done }
        val summary = when {
            open == 0 && done == 0 -> "Empty"
            done == 0 -> "$open to go"
            open == 0 -> "All $done done"
            else -> "$open to go · $done done"
        }
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp).animateItem()
                .clip(RoundedCornerShape(18.dp)).background(P.surface)
                .border(1.dp, P.line, RoundedCornerShape(18.dp))
                .clickable { vm.open(Overlay.BucketList(l.id)) }
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(l.name, color = P.text, fontSize = 16.sp)
                Text(summary, color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Icon(Icons.Filled.KeyboardArrowRight, null, tint = P.faint, modifier = Modifier.size(20.dp))
        }
    }
    item {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.open(Overlay.EditList(null)) }
                .padding(horizontal = 4.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Add, null, tint = P.faint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("New list", color = P.faint, fontSize = 14.sp)
        }
    }
}

/** One list, opened as a tall popup: items scroll, the add field stays pinned above the keyboard. */
@Composable
fun BucketListSheet(vm: LauncherViewModel, data: AppData, id: Long) {
    val list = data.lists.firstOrNull { it.id == id }
    if (list == null) { LaunchedEffect(Unit) { vm.close() }; return }
    val open = data.items.filter { it.listId == id && !it.done }
    val done = data.items.filter { it.listId == id && it.done }.sortedByDescending { it.doneDate }
    var showDone by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    fun add() {
        if (text.isBlank()) return
        vm.saveItem(BucketItem(Ids.next(), id, text.trim()))
        text = ""
    }
    LaunchedEffect(open.size) { if (open.isNotEmpty()) listState.animateScrollToItem(0) }

    Sheet(onDismiss = vm::close, tall = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(list.name, color = P.text, fontSize = 24.sp)
                Text(
                    if (open.isEmpty() && done.isEmpty()) "One line each, as many as you like."
                    else "${open.size} to go" + if (done.isNotEmpty()) " · ${done.size} done" else "",
                    color = P.faint, fontSize = 13.sp,
                )
            }
            PlainIcon(Icons.Filled.MoreVert, "List options", tint = P.faint) { vm.open(Overlay.EditList(id)) }
        }
        Spacer(Modifier.height(10.dp))

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
            if (open.isEmpty()) item {
                Text(
                    if (done.isEmpty()) "Nothing here yet. Add the first one below." else "All done. Add the next one below.",
                    color = P.faint, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
                )
            }
            items(open.reversed(), key = { it.id }) { item -> OpenItemRow(vm, item, Modifier.animateItem()) }
            if (done.isNotEmpty()) {
                item(key = "done-toggle") {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp))
                            .clickable { showDone = !showDone }.padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Done · ${done.size}", color = P.dim, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Icon(if (showDone) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowRight, null, tint = P.faint, modifier = Modifier.size(18.dp))
                    }
                }
                if (showDone) items(done, key = { it.id }) { item -> DoneItemRow(vm, item, Modifier.animateItem()) }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(P.surface2).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Add, null, tint = P.faint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f).padding(vertical = 15.dp)) {
                Field(text, { text = it }, "Add to ${list.name.lowercase()}", boxed = false, textStyle = TextStyle(fontSize = 16.sp), onSubmit = ::add)
            }
            if (text.isNotBlank()) GhostButton("Add", color = P.accent, onClick = ::add)
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun DoneItemRow(vm: LauncherViewModel, item: BucketItem, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .clickable { vm.open(Overlay.Memory(item.id)) }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(horizontal = 8.dp).size(20.dp).clip(CircleShape).background(P.surface3), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, null, tint = P.dim, modifier = Modifier.size(13.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(item.name, color = P.dim, fontSize = 15.sp, modifier = Modifier.weight(1f))
        item.doneDate?.let { Text(LocalDate.parse(it).format(Day.withYear), color = P.faint, fontSize = 12.sp) }
    }
}

@Composable
private fun OpenItemRow(vm: LauncherViewModel, item: BucketItem, modifier: Modifier) {
    var ticking by remember { mutableStateOf(false) }
    val fill by animateColorAsState(if (ticking) P.accent else P.bg, tween(220), label = "tick")
    LaunchedEffect(ticking) {
        if (ticking) {
            delay(380) // let the check land before the item leaves the list
            vm.completeItem(item.id)
        }
    }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .clickable { vm.open(Overlay.EditItem(item.listId, item.id)) }
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable(enabled = !ticking) { ticking = true },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(20.dp).clip(CircleShape).background(fill)
                    .border(1.5.dp, if (ticking) P.accent else P.faint, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (ticking) Icon(Icons.Filled.Check, null, tint = P.bg, modifier = Modifier.size(13.dp))
            }
        }
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
            Text(item.name, color = if (ticking) P.dim else P.text, fontSize = 16.sp)
            val sub = listOf(item.note, item.target).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, color = P.faint, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/* ---------- an open item ---------- */

@Composable
fun EditItemSheet(vm: LauncherViewModel, data: AppData, listId: Long, id: Long?) {
    val existing = id?.let { i -> data.items.firstOrNull { it.id == i } }
    if (existing?.done == true) {
        MemorySheet(vm, data, existing.id)
        return
    }
    val listName = data.lists.firstOrNull { it.id == listId }?.name ?: "your list"
    val year = vm.today().year
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var target by remember { mutableStateOf(existing?.target ?: "") }

    fun build() = (existing ?: BucketItem(Ids.next(), listId, name)).copy(name = name.trim(), note = note.trim(), target = target.trim())

    fun save() {
        if (name.isNotBlank()) vm.saveItem(build())
        vm.close()
    }

    // Closing the sheet keeps your changes, like a notebook page.
    Sheet(onDismiss = ::save) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Label(listName)
            Spacer(Modifier.height(8.dp))
            Field(
                name, { name = it }, "Name it",
                textStyle = TextStyle(fontSize = 24.sp), boxed = false, imeAction = ImeAction.Next,
            )
            Spacer(Modifier.height(10.dp))
            Field(note, { note = it }, "Add a note, e.g. the place Rahul mentioned", textStyle = TextStyle(fontSize = 15.sp), boxed = false, singleLine = false)
            Spacer(Modifier.height(20.dp))

            Label("When")
            Spacer(Modifier.height(10.dp))
            val choices = listOf("Someday", "$year", "${year + 1}", "${year + 2}")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { c -> Chip(c, selected = target == c) { target = if (target == c) "" else c } }
                if (target.isNotBlank() && target !in choices) Chip(target, selected = true) { target = "" }
            }
            Spacer(Modifier.height(22.dp))

            if (existing == null) {
                PrimaryButton("Add to $listName", Modifier.fillMaxWidth(), enabled = name.isNotBlank(), onClick = ::save)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GhostButton("I've done this", color = P.accent) {
                        if (name.isNotBlank()) vm.saveItem(build())
                        vm.completeItem(existing.id)
                        vm.close()
                    }
                    Spacer(Modifier.weight(1f))
                    PrimaryButton("Save", enabled = name.isNotBlank(), onClick = ::save)
                }
                Spacer(Modifier.height(14.dp))
                Divider()
                DeleteAction("Delete from list", "Delete “${existing.name}”?") { vm.deleteItem(existing.id); vm.close() }
            }
        }
    }
}

/* ---------- a finished item ---------- */

@Composable
fun MemorySheet(vm: LauncherViewModel, data: AppData, id: Long) {
    val item = data.items.firstOrNull { it.id == id }
    if (item == null) { LaunchedEffect(Unit) { vm.close() }; return }
    val today = vm.today()
    val listName = data.lists.firstOrNull { it.id == item.listId }?.name ?: ""
    var date by remember { mutableStateOf(item.doneDate?.let { LocalDate.parse(it) } ?: today) }
    var picking by remember { mutableStateOf(false) }

    fun save() {
        vm.saveItem(item.copy(done = true, doneDate = date.toString()))
        vm.close()
    }

    val dateLabel = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(Day.withYear)
    }

    Sheet(onDismiss = ::save) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(P.accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, null, tint = P.bg, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                if (listName.isNotEmpty()) Label(listName)
                Text(item.name, color = P.text, fontSize = 22.sp, fontWeight = FontWeight.Normal)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.surface2)
                .clickable { picking = true }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Done", color = P.faint, fontSize = 15.sp, modifier = Modifier.width(64.dp))
            Text(dateLabel, color = P.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text("Change", color = P.accent, fontSize = 13.sp)
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Save", Modifier.fillMaxWidth(), onClick = ::save)
        GhostButton("Move back to list", Modifier.fillMaxWidth(), color = P.dim) { vm.reopenItem(id); vm.close() }
        Spacer(Modifier.height(4.dp))
        Divider()
        DeleteAction("Delete for good", "Delete “${item.name}”?") { vm.deleteItem(id); vm.close() }
    }

    if (picking) {
        val todayUtc = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayUtc
            },
        )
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

/* ---------- a list ---------- */

@Composable
fun ListEditorSheet(vm: LauncherViewModel, data: AppData, id: Long?) {
    val existing = id?.let { i -> data.lists.firstOrNull { it.id == i } }
    var name by remember { mutableStateOf(existing?.name ?: "") }

    fun save() {
        if (name.isBlank()) return
        if (existing == null) vm.addList(name) else vm.renameList(existing.id, name)
        vm.close()
    }

    Sheet(onDismiss = vm::close) {
        Label(if (existing == null) "New list" else "Rename list")
        Spacer(Modifier.height(12.dp))
        Field(name, { name = it }, "e.g. Books, Movies, Treks", onSubmit = ::save)
        Spacer(Modifier.height(16.dp))
        PrimaryButton(if (existing == null) "Create list" else "Save", Modifier.fillMaxWidth(), enabled = name.isNotBlank(), onClick = ::save)
        if (existing != null) {
            val count = data.items.count { it.listId == existing.id }
            Spacer(Modifier.height(14.dp))
            Divider()
            DeleteAction(
                "Delete list", "Delete “${existing.name}”?",
                if (count == 0) "This list is empty." else "Its $count ${if (count == 1) "item goes" else "items go"} with it.",
            ) { vm.deleteList(existing.id); vm.close() }
        } else {
            Spacer(Modifier.height(8.dp))
        }
    }
}
