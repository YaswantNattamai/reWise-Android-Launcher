@file:OptIn(ExperimentalLayoutApi::class)

package com.rewised.launcher.ui.notes

import android.text.format.DateFormat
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rewised.launcher.LauncherViewModel
import com.rewised.launcher.Overlay
import com.rewised.launcher.data.AppData
import com.rewised.launcher.data.Fmt
import com.rewised.launcher.data.Folder
import com.rewised.launcher.data.Ids
import com.rewised.launcher.data.Note
import com.rewised.launcher.data.cleanTag
import com.rewised.launcher.ui.Chip
import com.rewised.launcher.ui.DeleteAction
import com.rewised.launcher.ui.Divider
import com.rewised.launcher.ui.Field
import com.rewised.launcher.ui.Label
import com.rewised.launcher.ui.P
import com.rewised.launcher.ui.Panel
import com.rewised.launcher.ui.PlainIcon
import com.rewised.launcher.ui.PrimaryButton
import com.rewised.launcher.ui.Sheet
import com.rewised.launcher.ui.TopBar
import com.rewised.launcher.ui.dates.DatesTab
import com.rewised.launcher.ui.workout.WorkoutTab
import kotlinx.coroutines.delay

/** First line worth showing as a heading: the title, else the start of the body. */
fun Note.heading(): String = title.ifBlank { body.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: "Untitled" }

/** Preview text under the heading (body without the line already used as heading). */
fun Note.preview(): String {
    val text = if (title.isBlank()) body.lineSequence().dropWhile { it.isBlank() }.drop(1).joinToString(" ") else body
    return text.replace(Regex("\\s+"), " ").trim()
}

/** An outlined folder; the core icon set doesn't include one. */
val FolderIcon: ImageVector by lazy {
    ImageVector.Builder("Folder", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes(
            "M9.17,6l2,2H20v10H4V6h5.17M10,4H4c-1.1,0-1.99,0.9-1.99,2L2,18c0,1.1,0.9,2,2,2h16c1.1,0,2-0.9,2-2V8c0-1.1-0.9-2-2-2h-8l-2-2z",
        ),
        fill = SolidColor(Color.Black),
        pathFillType = PathFillType.EvenOdd,
    ).build()
}

/* ---------- folder helpers (folders can sit inside folders) ---------- */

private fun AppData.topFolders(): List<Folder> {
    val ids = folders.map { it.id }.toSet()
    return folders.filter { it.parentId == null || it.parentId !in ids }
}

/** Month folders newest first; everything else A to Z. */
private fun List<Folder>.ordered(): List<Folder> =
    sortedWith(compareByDescending<Folder> { it.key ?: "" }.thenBy { it.name.lowercase() })

/** Notes in this folder and every folder inside it. */
private fun AppData.countIn(id: Long, seen: Set<Long> = emptySet()): Int {
    if (id in seen) return 0
    return notes.count { it.folderId == id } + folders.filter { it.parentId == id }.sumOf { countIn(it.id, seen + id) }
}

/** "Daily review › December 2026". */
private fun AppData.folderPath(id: Long?): String? {
    val byId = folders.associateBy { it.id }
    val names = mutableListOf<String>()
    var cur = id?.let { byId[it] }
    while (cur != null && names.size < 6) {
        names.add(0, cur.name)
        cur = cur.parentId?.let { byId[it] }
    }
    return names.takeIf { it.isNotEmpty() }?.joinToString(" › ")
}

/** Review notes by date (newest first), other notes by last edit. */
private fun List<Note>.newestFirst(): List<Note> =
    sortedWith(compareByDescending<Note> { it.reviewDate ?: "" }.thenByDescending { it.updated })

/* ---------- the page left of home: Workout (default), Dates and Notes ---------- */

@Composable
fun LeftPage(vm: LauncherViewModel, data: AppData, now: Long) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Spacer(Modifier.height(36.dp))
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp), verticalAlignment = Alignment.Bottom) {
            Tab("Workout", vm.leftTab == 0) { vm.leftTab = 0 }
            Spacer(Modifier.width(18.dp))
            Tab("Dates", vm.leftTab == 1) { vm.leftTab = 1 }
            Spacer(Modifier.width(18.dp))
            Tab("Notes", vm.leftTab == 2) { vm.leftTab = 2 }
            Spacer(Modifier.weight(1f))
            when (vm.leftTab) {
                0 -> PlainIcon(Icons.Filled.Add, "New workout") { vm.open(Overlay.EditWorkout(null)) }
                1 -> PlainIcon(Icons.Filled.Add, "Add a date") { vm.open(Overlay.EditDate(null)) }
                else -> PlainIcon(Icons.Filled.Add, "New note") { vm.open(Overlay.Note(null)) }
            }
        }
        Spacer(Modifier.height(16.dp))
        when (vm.leftTab) {
            0 -> WorkoutTab(vm, data, now, Modifier.weight(1f))
            1 -> DatesTab(vm, data, now, Modifier.weight(1f))
            else -> NotesTab(vm, data, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Tab(text: String, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 4.dp)) {
        Text(
            text, color = if (selected) P.text else P.faint,
            fontSize = if (selected) 28.sp else 18.sp, fontWeight = FontWeight.Light,
        )
        Spacer(Modifier.height(6.dp))
        Box(Modifier.width(24.dp).height(2.dp).clip(RoundedCornerShape(1.dp)).background(if (selected) P.accent else P.bg))
    }
}

/* ---------- notes tab ---------- */

@Composable
private fun NotesTab(vm: LauncherViewModel, data: AppData, modifier: Modifier) {
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    val allTags = data.notes.flatMap { it.tags }.groupingBy { it }.eachCount().entries
        .sortedByDescending { it.value }.map { it.key }
    if (tag != null && tag !in allTags) tag = null
    val folderNames = data.folders.associate { it.id to it.name }
    val shownFolders = data.topFolders().ordered()
    // With a tag picked, show matching notes from every folder; otherwise the notes not in a folder.
    val notes = (if (tag != null) data.notes.filter { tag in it.tags } else data.notes.filter { it.folderId !in folderNames })
        .sortedByDescending { it.updated }

    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Panel(Modifier.padding(horizontal = 22.dp)) {
                shownFolders.forEach { f ->
                    FolderRow(f, data.countIn(f.id)) { vm.open(Overlay.NoteFolder(f.id)) }
                    Divider()
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable { vm.open(Overlay.EditFolder(null)) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Add, null, tint = P.faint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("New folder", color = P.faint, fontSize = 14.sp)
                }
            }
        }

        if (allTags.isNotEmpty()) item {
            LazyRow(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 22.dp),
            ) {
                item { Chip("All", selected = tag == null) { tag = null } }
                items(allTags, key = { it }) { t -> Chip("#$t", selected = tag == t) { tag = if (tag == t) null else t } }
            }
        }

        item {
            Label(if (tag != null) "Tagged #$tag" else "Notes", Modifier.padding(start = 22.dp, top = 12.dp, bottom = 2.dp))
        }
        if (notes.isEmpty()) item {
            Column(Modifier.padding(horizontal = 22.dp)) {
                Text(
                    if (data.notes.isEmpty()) "Ideas, lists, how the day went. Only you can see these, and they never leave your phone."
                    else "Notes outside folders show up here.",
                    color = P.dim, fontSize = 14.sp, lineHeight = 20.sp,
                )
                if (data.notes.isEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    PrimaryButton("Write the first note") { vm.open(Overlay.Note(null)) }
                }
            }
        }
        items(notes, key = { it.id }) { n ->
            NoteCard(n, if (tag != null) data.folderPath(n.folderId) else null, Modifier.padding(horizontal = 22.dp).animateItem()) {
                vm.open(Overlay.Note(n.id))
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

@Composable
private fun FolderRow(f: Folder, count: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(FolderIcon, null, tint = P.accent.copy(alpha = 0.8f), modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(12.dp))
        Text(f.name, color = P.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(count.toString(), color = P.faint, fontSize = 13.sp)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Filled.KeyboardArrowRight, null, tint = P.faint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun NoteCard(n: Note, folder: String?, modifier: Modifier, onClick: () -> Unit) {
    val is24 = DateFormat.is24HourFormat(LocalContext.current)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(P.surface)
            .border(1.dp, P.line, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
    ) {
        Text(n.heading(), color = P.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val preview = n.preview()
        if (preview.isNotEmpty()) {
            Text(
                preview, color = P.dim, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Fmt.stamp(n.updated, is24), color = P.faint, fontSize = 12.sp)
            if (folder != null) Text("  ·  $folder", color = P.faint, fontSize = 12.sp, maxLines = 1)
            if (n.tags.isNotEmpty()) {
                Text(
                    "  " + n.tags.joinToString("  ") { "#$it" }, color = P.accent.copy(alpha = 0.75f), fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/* ---------- a folder ---------- */

@Composable
fun FolderScreen(vm: LauncherViewModel, data: AppData, id: Long) {
    val folder = data.folders.firstOrNull { it.id == id }
    if (folder == null) {
        LaunchedEffect(Unit) { vm.close() }
        return
    }
    val notes = data.notes.filter { it.folderId == id }.newestFirst()
    val subfolders = data.folders.filter { it.parentId == id && it.id != id }.ordered()
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp)) {
        TopBar(folder.name, onBack = vm::close) {
            PlainIcon(Icons.Filled.Add, "New note in this folder") { vm.open(Overlay.Note(null, folderId = id)) }
            PlainIcon(Icons.Filled.MoreVert, "Rename or delete folder") { vm.open(Overlay.EditFolder(id)) }
        }
        val total = data.countIn(id)
        Text(
            listOfNotNull(
                folder.parentId?.let { data.folderPath(it) },
                if (total == 1) "1 note" else "$total notes",
            ).joinToString("  ·  "),
            color = P.faint, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 14.dp),
        )
        if (notes.isEmpty() && subfolders.isEmpty()) {
            Column(Modifier.padding(horizontal = 8.dp)) {
                Text("Nothing in this folder yet.", color = P.dim, fontSize = 15.sp)
                Spacer(Modifier.height(18.dp))
                PrimaryButton("Write a note here") { vm.open(Overlay.Note(null, folderId = id)) }
            }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (subfolders.isNotEmpty()) item(key = "folders") {
                Panel {
                    subfolders.forEachIndexed { i, f ->
                        if (i > 0) Divider()
                        FolderRow(f, data.countIn(f.id)) { vm.open(Overlay.NoteFolder(f.id)) }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            items(notes, key = { it.id }) { n ->
                NoteCard(n, null, Modifier.animateItem()) { vm.open(Overlay.Note(n.id)) }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
fun EditFolderSheet(vm: LauncherViewModel, data: AppData, id: Long?) {
    val folder = id?.let { fid -> data.folders.firstOrNull { it.id == fid } }
    var name by remember { mutableStateOf(folder?.name ?: "") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { focus.requestFocus() } }

    fun save() {
        if (name.isBlank()) return
        if (folder == null) vm.addFolder(name) else vm.renameFolder(folder.id, name)
        vm.close()
    }

    Sheet(onDismiss = vm::close) {
        Label(if (folder == null) "New folder" else "Folder")
        Spacer(Modifier.height(12.dp))
        Field(name, { name = it }, "Name, e.g. Work, Recipes, Ideas", focusRequester = focus, onSubmit = ::save)
        Spacer(Modifier.height(16.dp))
        PrimaryButton(if (folder == null) "Create" else "Save", Modifier.fillMaxWidth(), enabled = name.isNotBlank(), onClick = ::save)
        if (folder != null) {
            Spacer(Modifier.height(14.dp))
            Divider()
            DeleteAction("Delete folder", "Delete this folder?", "Nothing inside is deleted. Its notes and folders move up one level.") {
                vm.deleteFolder(folder.id)
                vm.close()
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/* ---------- editor ---------- */

/** Full-page editor. Saves as you type; a note left empty is discarded. */
@Composable
fun NoteScreen(vm: LauncherViewModel, data: AppData, id: Long?, startFolder: Long?) {
    val noteId = remember { id ?: Ids.next() }
    val note = data.notes.firstOrNull { it.id == noteId }
    val is24 = DateFormat.is24HourFormat(LocalContext.current)
    var title by remember { mutableStateOf(note?.title ?: "") }
    var body by remember { mutableStateOf(note?.body ?: "") }
    var folderId by remember { mutableStateOf(note?.folderId ?: startFolder) }
    var tags by remember { mutableStateOf(note?.tags ?: emptyList()) }
    val bodyFocus = remember { FocusRequester() }

    // Save on every change (the store batches disk writes).
    LaunchedEffect(title, body, folderId, tags) { vm.saveNote(noteId, title, body, folderId, tags) }
    LaunchedEffect(Unit) {
        if (id == null) { delay(120); runCatching { bodyFocus.requestFocus() } }
    }
    // Leaving a note you emptied out removes it.
    val latest by rememberUpdatedState(title.isBlank() && body.isBlank())
    DisposableEffect(Unit) { onDispose { if (latest) vm.deleteNote(noteId) } }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Box(Modifier.padding(horizontal = 18.dp)) { TopBar("", onBack = vm::close) }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 26.dp),
        ) {
            BasicTextField(
                value = title, onValueChange = { title = it.replace("\n", "") },
                textStyle = TextStyle(color = P.text, fontSize = 26.sp, fontWeight = FontWeight.Light),
                cursorBrush = SolidColor(P.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    Box { if (title.isEmpty()) Text("Title", color = P.faint, fontSize = 26.sp, fontWeight = FontWeight.Light); inner() }
                },
            )
            Text(
                when {
                    note == null -> "New note"
                    note.updated - note.created < 60_000 -> "Created ${Fmt.stamp(note.created, is24)}"
                    else -> "Edited ${Fmt.stamp(note.updated, is24)}"
                },
                color = P.faint, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(12.dp))
            MetaRow(
                data = data,
                folderId = folderId, onFolder = { folderId = it },
                tags = tags, onTags = { tags = it },
                createFolder = vm::addFolder,
            )
            Spacer(Modifier.height(18.dp))
            BasicTextField(
                value = body, onValueChange = { body = it },
                textStyle = TextStyle(color = P.soft, fontSize = 16.sp, lineHeight = 25.sp),
                cursorBrush = SolidColor(P.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp).focusRequester(bodyFocus),
                decorationBox = { inner ->
                    Box { if (body.isEmpty()) Text("Write anything…", color = P.faint, fontSize = 16.sp); inner() }
                },
            )
            Spacer(Modifier.height(24.dp))
        }
        if (note != null) {
            Column(Modifier.padding(horizontal = 22.dp)) {
                Divider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DeleteAction("Delete note", "Delete this note?") { vm.deleteNote(noteId); vm.close() }
                    Spacer(Modifier.weight(1f))
                    Text("Created ${Fmt.stamp(note.created, is24)}", color = P.faint, fontSize = 11.sp)
                }
            }
        }
    }
}

/** Folder and tags, as a quiet row of small pills under the title. */
@Composable
private fun MetaRow(
    data: AppData,
    folderId: Long?, onFolder: (Long?) -> Unit,
    tags: List<String>, onTags: (List<String>) -> Unit,
    createFolder: (String) -> Long,
) {
    var folderMenu by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var tagText by remember { mutableStateOf("") }
    val folderName = data.folderPath(folderId)

    fun addTag() {
        val t = cleanTag(tagText)
        if (t.isNotEmpty() && t !in tags) onTags(tags + t)
        tagText = ""
        adding = false
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box {
            Pill(folderName ?: "No folder", leading = { Icon(FolderIcon, null, tint = P.dim, modifier = Modifier.size(14.dp)) }) {
                folderMenu = true
            }
            DropdownMenu(
                expanded = folderMenu, onDismissRequest = { folderMenu = false },
                containerColor = P.surface2,
            ) {
                DropdownMenuItem(
                    text = { Text("No folder", color = if (folderId == null) P.accent else P.soft) },
                    onClick = { onFolder(null); folderMenu = false },
                )
                data.folders.sortedBy { (data.folderPath(it.id) ?: it.name).lowercase() }.forEach { f ->
                    DropdownMenuItem(
                        text = { Text(data.folderPath(f.id) ?: f.name, color = if (f.id == folderId) P.accent else P.soft) },
                        onClick = { onFolder(f.id); folderMenu = false },
                    )
                }
                DropdownMenuItem(
                    text = { Text("New folder…", color = P.dim) },
                    onClick = { folderMenu = false; newFolder = true },
                )
            }
        }
        tags.forEach { t ->
            Pill("#$t", color = P.accent, trailing = { Icon(Icons.Filled.Close, "Remove tag", tint = P.faint, modifier = Modifier.size(12.dp)) }) {
                onTags(tags - t)
            }
        }
        if (adding) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            BasicTextField(
                value = tagText, onValueChange = { tagText = it.replace("\n", "") },
                singleLine = true,
                textStyle = TextStyle(color = P.text, fontSize = 13.sp),
                cursorBrush = SolidColor(P.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { addTag() }),
                modifier = Modifier.widthIn(min = 90.dp, max = 180.dp).focusRequester(focus),
                decorationBox = { inner ->
                    Box(
                        Modifier.clip(CircleShape).background(P.surface2).padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        if (tagText.isEmpty()) Text("tag name", color = P.faint, fontSize = 13.sp)
                        inner()
                    }
                },
            )
        } else {
            Pill("+ Tag", color = P.faint) { adding = true }
        }
    }
    // Existing tags you haven't used on this note, one tap to add.
    if (adding) {
        val typed = cleanTag(tagText)
        val suggestions = data.notes.flatMap { it.tags }.distinct().filter { it !in tags && (typed.isEmpty() || it.startsWith(typed)) }.take(8)
        if (suggestions.isNotEmpty()) {
            FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                suggestions.forEach { s ->
                    Text(
                        "#$s", color = P.dim, fontSize = 12.sp,
                        modifier = Modifier.clip(CircleShape).clickable { onTags(tags + s); tagText = ""; adding = false }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
    if (newFolder) NewFolderDialog(onCreate = { name -> onFolder(createFolder(name)); newFolder = false }, onCancel = { newFolder = false })
}

@Composable
private fun Pill(
    text: String,
    color: Color = P.dim,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.clip(CircleShape).border(1.dp, P.line, CircleShape).clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(6.dp)) }
        Text(text, color = color, fontSize = 13.sp, maxLines = 1)
        if (trailing != null) { Spacer(Modifier.width(6.dp)); trailing() }
    }
}

@Composable
private fun NewFolderDialog(onCreate: (String) -> Unit, onCancel: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = P.surface2,
        title = { Text("New folder", color = P.text) },
        text = { Field(name, { name = it }, "Name", focusRequester = focus, onSubmit = { if (name.isNotBlank()) onCreate(name) }) },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onCreate(name) }, enabled = name.isNotBlank()) {
                Text("Create", color = if (name.isNotBlank()) P.accent else P.faint)
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel", color = P.dim) } },
    )
}
