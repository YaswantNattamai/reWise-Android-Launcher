@file:OptIn(ExperimentalFoundationApi::class)

package com.rewised.launcher.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Calm, muted palette. No reds anywhere: nothing in this app is an alarm. */
object P {
    val bg = Color(0xFF0B0C0E)
    val surface = Color(0xFF131518)
    val surface2 = Color(0xFF1A1D21)
    val surface3 = Color(0xFF23272C)
    val line = Color(0xFF24272C)
    val text = Color(0xFFE7E5E1)
    val soft = Color(0xFFC4C2BD)
    val dim = Color(0xFF8E939B)
    val faint = Color(0xFF5B6068)
    val accent = Color(0xFFA9BCD6)
    val accentSoft = Color(0x24A9BCD6)
    val warm = Color(0xFFD9C4A2)
    /** Muted clay for destructive actions: clearly different, never alarming red. */
    val danger = Color(0xFFD39A8C)
}

@Composable
fun LauncherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = P.accent, onPrimary = P.bg,
            background = P.bg, onBackground = P.text,
            surface = P.surface2, onSurface = P.text,
            surfaceVariant = P.surface3, onSurfaceVariant = P.dim,
            surfaceContainer = P.surface2, surfaceContainerHigh = P.surface3,
            outline = P.line, secondary = P.dim,
        ),
        content = content,
    )
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = P.faint) {
    Text(text.uppercase(), modifier, color = color, fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Medium)
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(P.surface)
            .border(1.dp, P.line, RoundedCornerShape(22.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
        content = content,
    )
}

@Composable
fun Chip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(if (selected) P.surface3 else Color.Transparent, label = "chip")
    Box(
        modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (selected) P.surface3 else P.line, CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text, fontSize = 13.sp, color = if (selected) P.text else P.dim, maxLines = 1)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) P.accent else P.surface2)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) P.bg else P.faint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, color: Color = P.dim, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) color else P.faint, fontSize = 15.sp)
    }
}

@Composable
fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = TextStyle(fontSize = 17.sp),
    singleLine: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    focusRequester: FocusRequester? = null,
    boxed: Boolean = true,
    onSubmit: () -> Unit = {},
) {
    // Keep the field visible above the keyboard: once it's focused and the keyboard is up,
    // ask the nearest scrolling container to bring it into view.
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val imeUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    LaunchedEffect(focused, imeUp) {
        if (focused && imeUp) {
            delay(120)
            requester.bringIntoView()
        }
    }
    val base = modifier.fillMaxWidth().bringIntoViewRequester(requester).onFocusChanged { focused = it.isFocused }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = if (focusRequester != null) base.focusRequester(focusRequester) else base,
        textStyle = textStyle.copy(color = P.text),
        singleLine = singleLine,
        cursorBrush = SolidColor(P.accent),
        keyboardOptions = KeyboardOptions(capitalization = capitalization, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onDone = { onSubmit() }, onGo = { onSubmit() }, onSearch = { onSubmit() }, onSend = { onSubmit() },
        ),
        decorationBox = { inner ->
            Box(
                if (boxed) Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(P.surface2)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                else Modifier.fillMaxWidth(),
            ) {
                if (value.isEmpty()) Text(placeholder, style = textStyle, color = P.faint)
                inner()
            }
        },
    )
}

/** Bottom sheet with a dimmed backdrop; tap outside to dismiss. */
@Composable
fun Sheet(onDismiss: () -> Unit, tall: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val none = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(interactionSource = none, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (tall) Modifier.fillMaxHeight(0.9f) else Modifier)
                .imePadding()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(P.surface)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 14.dp),
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(36.dp, 4.dp)
                    .clip(CircleShape)
                    .background(P.line),
            )
            Spacer(Modifier.height(18.dp))
            content()
        }
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = P.dim)
        }
        Spacer(Modifier.width(4.dp))
        Text(title, fontSize = 20.sp, color = P.text, modifier = Modifier.weight(1f), maxLines = 1)
        trailing()
    }
}

@Composable
fun PlainIcon(icon: ImageVector, description: String, tint: Color = P.dim, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, description, tint = tint, modifier = Modifier.size(20.dp)) }
}

@Composable
fun CheckBox(checked: Boolean, modifier: Modifier = Modifier) {
    val fill by animateColorAsState(if (checked) P.dim else Color.Transparent, label = "check")
    Box(
        modifier
            .size(18.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(fill)
            .border(1.5.dp, if (checked) P.dim else P.faint, RoundedCornerShape(5.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Filled.Check, null, tint = P.bg, modifier = Modifier.size(13.dp))
    }
}

/** Text that gets a line drawn through it, left to right, when crossed out. */
@Composable
fun StrikeText(text: String, struck: Boolean, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(if (struck) 1f else 0f, tween(380, easing = FastOutSlowInEasing), label = "strike")
    val shown by animateColorAsState(if (struck) P.faint else color, tween(380), label = "strikeColor")
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text,
        style = style,
        color = shown,
        onTextLayout = { layout = it },
        modifier = modifier.drawWithContent {
            drawContent()
            val l = layout ?: return@drawWithContent
            if (progress <= 0f) return@drawWithContent
            val widths = (0 until l.lineCount).map { l.getLineRight(it) - l.getLineLeft(it) }
            var remaining = widths.sum() * progress
            for (i in 0 until l.lineCount) {
                if (remaining <= 0f) break
                val w = minOf(widths[i], remaining)
                val y = (l.getLineTop(i) + l.getLineBottom(i)) / 2f
                val x = l.getLineLeft(i)
                drawLine(P.dim, Offset(x, y), Offset(x + w, y), strokeWidth = 1.5.dp.toPx())
                remaining -= w
            }
        },
    )
}

@Composable
fun SettingRow(title: String, value: String = "", sub: String = "", onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = P.text, fontSize = 16.sp)
            if (sub.isNotEmpty()) Text(sub, color = P.faint, fontSize = 12.sp, lineHeight = 16.sp)
        }
        if (value.isNotEmpty()) Text(value, color = P.dim, fontSize = 14.sp)
    }
}

@Composable
fun Stepper(title: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = P.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        RoundButton("−", onMinus)
        Text(value, color = P.soft, fontSize = 15.sp, modifier = Modifier.width(76.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        RoundButton("+", onPlus)
    }
}

@Composable
fun RoundButton(symbol: String, onClick: () -> Unit, size: Int = 38) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(P.surface2)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(symbol, color = P.text, fontSize = (size / 2).sp) }
}

/** Destructive action: set apart (icon + clay text, bottom of the sheet) and always confirmed. */
@Composable
fun DeleteAction(label: String, confirmTitle: String, confirmBody: String = "This can't be undone.", onConfirm: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable { ask = true }.padding(horizontal = 4.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Delete, null, tint = P.danger, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, color = P.danger, fontSize = 14.sp)
    }
    if (ask) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { ask = false },
            containerColor = P.surface2,
            title = { Text(confirmTitle, color = P.text) },
            text = { Text(confirmBody, color = P.dim) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { ask = false; onConfirm() }) { Text("Delete", color = P.danger) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { ask = false }) { Text("Cancel", color = P.dim) } },
        )
    }
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(P.line))
}

/** A page-level tab: the selected one is large, the others small and faint, with a short accent bar. */
@Composable
fun PageTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 4.dp)) {
        Text(
            text, color = if (selected) P.text else P.faint,
            fontSize = if (selected) 28.sp else 18.sp, fontWeight = FontWeight.Light,
        )
        Spacer(Modifier.height(6.dp))
        Box(Modifier.width(24.dp).height(2.dp).clip(RoundedCornerShape(1.dp)).background(if (selected) P.accent else P.bg))
    }
}
