package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.data.Note
import com.flerty.wikiflerty.reader.NoteCard

@Composable
fun NotesScreen(viewModel: LibraryViewModel, modifier: Modifier = Modifier) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val books by viewModel.books.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var colorFilter by remember { mutableStateOf<Long?>(null) }
    var toDelete by remember { mutableStateOf<Note?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var bookFilter by remember { mutableStateOf<String?>(null) }
    var bookSheet by remember { mutableStateOf(false) }
    var kind by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(1) }

    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.flerty.wikiflerty.App
    val synced by app.sync.store.state.collectAsStateWithLifecycle()
    val titles = synced.foreignBooks.associate { "fp:${it.fingerprint}" to it.title } + books.associate { it.id to it.title } + (COMMUNITY_NOTES to tr("Из сообщества"))
    val libraryPrefs by app.libraryPrefs.prefs.collectAsStateWithLifecycle()
    val inPages = libraryPrefs.progressInPages
    val positions = books.associate { it.id to it.positions }
    val bookOrderAll = books.map { it.id }
    val kindNotes = notes.filter { kind == 1 || (kind == 0) == it.note.isNotBlank() }
    val noteBooks = kindNotes.map { it.bookId }.distinct()
        .sortedBy { id -> bookOrderAll.indexOf(id).let { if (it < 0) Int.MAX_VALUE else it } }
    if (bookFilter != null && bookFilter !in noteBooks) bookFilter = null
    val scoped = kindNotes.filter { bookFilter == null || it.bookId == bookFilter }
    val usedColors = scoped.map { it.color }.distinct()
    if (colorFilter != null && colorFilter !in usedColors) colorFilter = null
    val choices = noteBooks.map { id -> BookChoice(id, titles[id], kindNotes.count { it.bookId == id }) }
    val filtered = kindNotes
        .filter { bookFilter == null || it.bookId == bookFilter }
        .filter { colorFilter == null || it.color == colorFilter }
        .filter {
            query.isBlank() ||
                it.text.contains(query, ignoreCase = true) ||
                it.note.contains(query, ignoreCase = true) ||
                (titles[it.bookId]?.contains(query, ignoreCase = true) ?: false)
        }
    val bookOrder = books.map { it.id }
    val groups = filtered
        .groupBy { it.bookId }
        .toList()
        .sortedBy { (bookId, _) -> bookOrder.indexOf(bookId).let { if (it < 0) Int.MAX_VALUE else it } }

    val firstId = notes.singleOrNull()?.id
    val penTrigger = rememberCelebration(firstId, enabled = firstId != null) { Celebrations.claim(it, "first-note") }
    val pen = celebrationRun(penTrigger, 2400, 300, FeedbackSound.FxNote)
    if (notes.isEmpty()) {
        Column(
            modifier.padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(tr("Заметок пока нет"), color = AppColors.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(
                tr("Выдели текст в книге → «Заметка» или «Маркер»."),
                color = AppColors.Muted,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        return
    }

    Box(modifier) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "search") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = AppColors.Text, fontSize = 15.sp),
                    cursorBrush = SolidColor(AppColors.Accent),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .fieldSurface(appCorner(24))
                        .padding(horizontal = 16.dp),
                    decorationBox = { inner ->
                        Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(AppIcons.Search, null, tint = AppColors.Muted, modifier = Modifier.size(20.dp))
                            Box(Modifier.padding(start = 10.dp).weight(1f)) {
                                if (query.isEmpty()) Text(tr("Поиск по заметкам"), color = AppColors.Faint, fontSize = 15.sp)
                                inner()
                            }
                        }
                    },
                )
                Box(
                    Modifier
                        .size(48.dp)
                        .liveClick(CircleShape, sound = FeedbackSound.Open) { exporting = true }
                        .fieldSurface(CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Send, tr("Экспорт"), tint = AppColors.Accent, modifier = Modifier.size(20.dp)) }
            }
        }
        if (noteBooks.size > 1) {
            item(key = "books") {
                Box(motionItem()) {
                    BookChoiceButton(
                        selectedId = bookFilter,
                        allIds = noteBooks,
                        fallbackTitle = bookFilter?.let { titles[it] },
                        count = if (bookFilter == null) kindNotes.size else kindNotes.count { it.bookId == bookFilter },
                    ) { bookSheet = true }
                }
            }
        }
        if (usedColors.isNotEmpty()) {
            item(key = "colors") {
                Box(motionItem().fillMaxWidth().fieldSurface(appCorner(20)).clip(appCorner(20))) {
                Row(
                    Modifier.animateContentSize(Motion.tween(300)).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val shape = appCorner(18)
                    Box(
                        Modifier
                            .height(36.dp)
                            .liveClick(shape, sound = FeedbackSound.Toggle) { colorFilter = null }
                            .background(if (colorFilter == null) AppColors.Accent else AppColors.Field, shape)
                            .border(1.dp, AppColors.PanelBorder, shape)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            tr("Все · {0}", scoped.size),
                            color = if (colorFilter == null) AppColors.OnAccent else AppColors.Text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    usedColors.forEach { color ->
                      androidx.compose.runtime.key(color) {
                        val selected = colorFilter == color
                        Box(
                            Modifier
                                .size(36.dp)
                                .liveClick(CircleShape, sound = FeedbackSound.Color) {
                                    colorFilter = if (selected) null else color
                                }
                                .border(2.dp, if (selected) AppColors.Text else Color.Transparent, CircleShape)
                                .semantics { contentDescription = tr("Фильтр по цвету") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(24.dp).clip(CircleShape).background(Color(color)))
                        }
                      }
                    }
                }
                }
            }
        }
        if (filtered.isEmpty()) {
            item(key = "empty") {
                Text(tr("Ничего не найдено"), color = AppColors.Muted, fontSize = 15.sp, modifier = motionItem().padding(vertical = 16.dp))
            }
        }
        groups.forEach { (bookId, bookNotes) ->
            items(bookNotes.sortedBy { it.progression }, key = { it.id }) { note ->
                Box(motionItem().then(if (note.id == firstId && penTrigger > 0) Modifier.penWrite({ pen.value }, AppColors.Accent) else Modifier)) {
                    NoteCard(
                        note,
                        onOpen = { viewModel.openNote(note) },
                        onEdit = { toDelete = note },
                        editIcon = AppIcons.Trash,
                        editLabel = tr("Удалить заметку"),
                        pages = if (inPages) positions[note.bookId] ?: 0 else 0,
                        pill = true,
                        footer = { BookTag(bookId, titles[bookId], coverWidth = 30.dp) },
                    )
                }
            }
        }
    }

    NotesKindCapsule(kind, Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp)) { kind = it }
    }

    if (bookSheet) {
        BookPickerSheet(
            title = tr("Книги"),
            choices = choices,
            total = kindNotes.size,
            selectedId = bookFilter,
            onSelect = { bookFilter = it },
            onDismiss = { bookSheet = false },
        )
    }

    if (exporting) {
        var scope by remember { mutableStateOf(bookFilter ?: "all") }
        var scopeSheet by remember { mutableStateOf(false) }
        val withNotes = books.filter { b -> notes.any { it.bookId == b.id } }
        val chosen = { if (scope == "all") notes else notes.filter { it.bookId == scope } }
        val base = if (scope == "all") tr("Заметки") else (titles[scope] ?: tr("Заметки")).take(40)
        ExportSheet(
            title = tr("Экспорт заметок"),
            onDismiss = { exporting = false },
            formats = listOf(
                ExportFormat("md", "Markdown", tr("Цитаты с заметками по книгам. Открывается в Obsidian, Notion и любом редакторе"), "$base ${exportStamp()}.md", "text/markdown") {
                    com.flerty.wikiflerty.data.Exporter.notesMarkdown(chosen(), books)
                },
                ExportFormat("txt", tr("Простой текст"), tr("Удобно переслать в мессенджер или вставить в документ"), "$base ${exportStamp()}.txt", "text/plain") {
                    com.flerty.wikiflerty.data.Exporter.notesText(chosen(), books)
                },
            ),
            extra = {
                val selected = scope.takeIf { it != "all" }
                BookChoiceButton(
                    selectedId = selected,
                    allIds = withNotes.map { it.id },
                    fallbackTitle = selected?.let { titles[it] },
                    count = if (selected == null) notes.size else notes.count { it.bookId == selected },
                ) { scopeSheet = true }
                if (scopeSheet) {
                    BookPickerSheet(
                        title = tr("Книги"),
                        choices = withNotes.map { b -> BookChoice(b.id, b.title, notes.count { it.bookId == b.id }) },
                        total = notes.size,
                        selectedId = selected,
                        onSelect = { scope = it ?: "all" },
                        onDismiss = { scopeSheet = false },
                    )
                }
            },
        )
    }

    toDelete?.let { note ->
        ConfirmSheet(
            title = tr("Удалить заметку?"),
            text = "«${note.text.take(120)}»",
            confirm = tr("Удалить"),
            onConfirm = { viewModel.deleteNote(note) },
            onDismiss = { toDelete = null },
        )
    }
}


@Composable
private fun NotesKindCapsule(kind: Int, modifier: Modifier, onKind: (Int) -> Unit) {
    val items = listOf(Triple(AppIcons.Note, tr("Заметки"), 0), Triple(AppIcons.ListView, tr("Все"), 1), Triple(AppIcons.Ink, tr("Отметки"), 2))
    val shape = appCorner(22)
    Box(modifier) {
    Row(
        Modifier
            .panelSurface(shape, elevation = 12.dp)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { (icon, label, id) ->
            val on = id == kind
            val bg by androidx.compose.animation.animateColorAsState(if (on) AppColors.Accent.copy(alpha = 0.22f) else Color.Transparent, Motion.tween(240), label = "kind-bg")
            val tint by androidx.compose.animation.animateColorAsState(if (on) AppColors.Accent else AppColors.Muted, Motion.tween(240), label = "kind-tint")
            Box(
                Modifier
                    .size(width = 46.dp, height = 40.dp)
                    .clip(appCorner(18))
                    .background(bg)
                    .liveClick(appCorner(18), sound = FeedbackSound.Segment, pressedScale = 0.88f) { if (!on) onKind(id) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
    }
        val step = 50.dp
        val shift by androidx.compose.animation.core.animateDpAsState(step * (kind - 1), Motion.tween(300), label = "kind-shift")
        androidx.compose.animation.AnimatedContent(
            items[kind].second,
            transitionSpec = {
                (androidx.compose.animation.fadeIn(Motion.fade(200)) + androidx.compose.animation.slideInVertically(Motion.tween(260)) { it / 2 }) togetherWith
                    androidx.compose.animation.fadeOut(Motion.fade(120)) using androidx.compose.animation.SizeTransform(clip = false)
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(x = shift, y = (-34).dp),
            label = "kind-label",
        ) { label ->
            Box(
                Modifier
                    .clip(appCorner(10))
                    .background(AppColors.Accent)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) { Text(label, color = AppColors.OnAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }
}
