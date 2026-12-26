package com.flerty.wikiflerty.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.Note
import com.flerty.wikiflerty.data.NoteColors
import com.flerty.wikiflerty.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.mediatype.MediaType

internal fun paperLocator(page: Int, total: Int): Locator =
    Locator(
        Url("paper")!!,
        MediaType.TEXT,
        locations = Locator.Locations(position = page.coerceAtLeast(1), totalProgression = (page.toDouble() / total.coerceAtLeast(1)).coerceIn(0.0, 1.0)),
    )

internal fun Note.paperPage(): Int = locator?.locations?.position ?: 0

internal val Note.day: LocalDate get() = Instant.ofEpochMilli(createdAt).atZone(ZoneId.systemDefault()).toLocalDate()

private fun pageLabel(page: Int, chapter: String): String =
    listOf(chapter.trim(), if (page > 0) tr("стр. {0}", page) else "").filter { it.isNotBlank() }.joinToString(" · ")

@Composable
internal fun QuoteAddRow(text: String, onClick: () -> Unit) {
    val shape = appCorner(14)
    val line = AppColors.Accent.copy(alpha = 0.5f)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .liveClick(shape, sound = FeedbackSound.Add, pressedScale = 0.98f, onClick = onClick)
            .dashedFrame(line, 14.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(AppIcons.Quote, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
        Text(text, color = AppColors.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(AppIcons.Plus, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun PaperQuoteCard(note: Note, onClick: () -> Unit) {
    val shape = appCorner(14)
    LiveColumn(
        Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .fieldSurface(shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        spacing = 6.dp,
    ) {
        var open by remember(note.id) { mutableStateOf(false) }
        var long by remember(note.id) { mutableStateOf(false) }
        ExpandingText(
            "«" + note.text.trim().trim('«', '»', '"') + "»", open, 3, AppColors.Text, 15.5.sp, 22.sp,
            Modifier.fillMaxWidth(), onOverflow = { if (it) long = true }, fontFamily = FontFamily.Serif,
        )
        if (note.note.isNotBlank()) {
            ExpandingText(note.note, open, 3, AppColors.Muted, 13.sp, 18.sp, Modifier.fillMaxWidth(), onOverflow = { if (it) long = true })
        }
        androidx.compose.animation.AnimatedVisibility(
            long,
            enter = androidx.compose.animation.fadeIn(Motion.tween(200)) + androidx.compose.animation.expandVertically(Motion.tween(300)),
            exit = androidx.compose.animation.fadeOut(Motion.tween(140)) + androidx.compose.animation.shrinkVertically(Motion.tween(260)),
        ) { FoldToggle(open) { open = !open } }
        val where = note.chapter.orEmpty()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(6.dp).background(androidx.compose.ui.graphics.Color(note.color), androidx.compose.foundation.shape.CircleShape))
            Text(listOf(where, dayLabel(note.day)).filter { it.isNotBlank() }.joinToString(" · "), color = AppColors.Faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun PaperQuotesPage(book: Book, quotes: List<Note>, current: Int) {
    var edit by remember { mutableStateOf<Note?>(null) }
    var adding by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        QuoteAddRow(tr("Добавить цитату")) { adding = true }
        Ribbon(quotes, key = { it.id }, preview = 4, maxHeight = 460.dp, spacing = 8.dp) { _, q ->
            PaperQuoteCard(q) { edit = q }
        }
    }
    if (adding) PaperQuoteSheet(book, null, current) { adding = false }
    edit?.let { n -> PaperQuoteSheet(book, n, n.paperPage()) { edit = null } }
}

@Composable
internal fun PaperQuoteSheet(book: Book, note: Note?, page: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val total = book.positions.coerceAtLeast(1)
    var text by remember { mutableStateOf(note?.text.orEmpty()) }
    var thought by remember { mutableStateOf(note?.note.orEmpty()) }
    var at by remember { mutableIntStateOf(page.coerceIn(0, total)) }
    val oldChapter = remember(note) { note?.chapter.orEmpty().split(" · ").filterNot { it.startsWith(tr("стр. {0}", "").trim()) }.joinToString(" · ") }
    var chapter by remember { mutableStateOf(oldChapter) }
    var confirm by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    AppSheet(onDismiss, title = if (note == null) tr("Новая цитата") else tr("Цитата")) {
        val close = sheetClose(onDismiss)
        if (note == null) {
            LaunchedEffect(Unit) {
                delay(420)
                runCatching { focus.requestFocus() }
            }
        }
        val tint = Color((note?.color ?: NoteColors.default).toInt())
        val cardShape = appCorner(18)
        val body = "«" + text.trim() + "»\n— " + listOf(book.title, book.author).filter { it.isNotBlank() }.joinToString(", ")
        Column(
            Modifier.fillMaxWidth().clip(cardShape).background(tint.copy(alpha = 0.12f)).border(1.dp, tint.copy(alpha = 0.5f), cardShape).padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicTextField(
                value = text,
                onValueChange = { text = it.take(2000) },
                textStyle = TextStyle(color = AppColors.Text, fontSize = 15.sp, lineHeight = 22.sp, fontFamily = FontFamily.SansSerif),
                cursorBrush = SolidColor(AppColors.Accent),
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(end = 6.dp).focusRequester(focus),
                decorationBox = { inner ->
                    Box {
                        if (text.isEmpty()) Text(tr("Строки из книги"), color = AppColors.Faint, fontSize = 15.sp, lineHeight = 22.sp, maxLines = 1)
                        inner()
                    }
                },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("стр. {0}", at), color = AppColors.Faint, fontSize = 11.5.sp, maxLines = 1, modifier = Modifier.weight(1f))
                if (text.isNotBlank()) {
                    QuoteIcon(AppIcons.Copy, tr("Скопировать")) {
                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("quote", body))
                        if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, tr("Скопировано"), android.widget.Toast.LENGTH_SHORT).show()
                    }
                    QuoteIcon(AppIcons.Share, tr("Поделиться")) { shareText(context, body, tr("Цитата")) }
                }
            }
        }
        Stepper(tr("Страница"), null, at, 0..total) { at = it }
        QuoteField(chapter, tr("Глава (необязательно)"), 52, Modifier, single = true) { chapter = it.take(80) }
        QuoteField(thought, tr("Твоя мысль (необязательно)"), 72, Modifier) { thought = it.take(1000) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val side = appCorner(16)
            Box(
                Modifier
                    .size(width = 56.dp, height = 52.dp)
                    .liveClick(side, sound = if (note != null) FeedbackSound.Trash else FeedbackSound.Close) { if (note != null) confirm = true else close() }
                    .border(1.dp, if (note != null) AppColors.Bad.copy(alpha = 0.45f) else AppColors.Line, side),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (note != null) AppIcons.Trash else AppIcons.Close, if (note != null) tr("Удалить цитату") else tr("Отмена"), tint = if (note != null) AppColors.Bad else AppColors.Muted, modifier = Modifier.size(20.dp))
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(52.dp)
                    .liveClick(side, sound = FeedbackSound.Confirm) {
                        if (text.isBlank()) return@liveClick
                        val label = pageLabel(at, chapter)
                        scope.launch {
                            if (note != null) app.notes.rewrite(note.id, paperLocator(at, total), text, thought, label.ifBlank { null })
                            else app.notes.create(book.id, paperLocator(at, total), text, thought, NoteColors.default, label.ifBlank { null })
                        }
                        close()
                    }
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(AppColors.AccentLight, AppColors.Accent))),
                contentAlignment = Alignment.Center,
            ) { ActionLabel(tr("Сохранить"), AppColors.OnAccent, icon = AppIcons.Check) }
        }
        if (confirm && note != null) {
            ConfirmSheet(
                title = tr("Удалить цитату?"),
                text = tr("Она пропадёт и из раздела «Заметки»."),
                confirm = tr("Удалить"),
                onConfirm = {
                    scope.launch { app.notes.delete(note.id) }
                    onDismiss()
                },
                onDismiss = { confirm = false },
            )
        }
    }
}

@Composable
private fun QuoteIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).liveClick(CircleShape, sound = FeedbackSound.Share, pressedScale = 0.9f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = AppColors.Muted, modifier = Modifier.size(18.dp)) }
}

@Composable
private fun NoteActionChip(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val shape = appCorner(12)
    Row(
        Modifier
            .heightIn(min = 36.dp)
            .liveClick(shape, sound = FeedbackSound.Share, pressedScale = 0.95f, onClick = onClick)
            .fieldSurface(shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(15.dp))
        Text(text, color = AppColors.Text, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun QuoteField(value: String, hint: String, minHeight: Int, modifier: Modifier, serif: Boolean = false, single: Boolean = false, onChange: (String) -> Unit) {
    val style = typed(if (serif) 16.sp else 15.sp, line = if (serif) 23.sp else 21.sp).let { if (serif) it.copy(fontFamily = FontFamily.Serif) else it }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = single,
        textStyle = style,
        cursorBrush = SolidColor(AppColors.Accent),
        modifier = Modifier.fillMaxWidth().heightIn(min = minHeight.dp).fieldSurface(appCorner(16)).padding(14.dp).then(modifier),
        decorationBox = { inner ->
            Box(contentAlignment = if (single) Alignment.CenterStart else Alignment.TopStart) {
                if (value.isEmpty()) Text(hint, color = AppColors.Faint, fontSize = 15.sp, lineHeight = if (serif) 23.sp else 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                inner()
            }
        },
    )
}

fun Modifier.dashedFrame(color: androidx.compose.ui.graphics.Color, radius: androidx.compose.ui.unit.Dp = 6.dp): Modifier = drawBehind {
    val w = 1.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
        size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius.toPx()),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
    )
}
