package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.data.DictionaryEntry

@Composable
fun DictionaryScreen(viewModel: LibraryViewModel, modifier: Modifier = Modifier) {
    val entries by viewModel.dictionary.collectAsStateWithLifecycle()
    var studying by rememberSaveable { mutableStateOf(false) }
    val mode = when {
        studying && entries.isNotEmpty() -> 2
        entries.isEmpty() -> 0
        else -> 1
    }
    androidx.compose.animation.AnimatedContent(
        targetState = mode,
        modifier = modifier,
        transitionSpec = { Rise.swap() },
        label = "dictionary",
    ) { m ->
        Box(Modifier.fillMaxSize().then(riseIn())) {
        when (m) {
            2 -> FlashcardSession(onClose = { studying = false }, modifier = Modifier.fillMaxSize())
            0 -> DictionaryEmpty(Modifier.fillMaxSize())
            else -> DictionaryList(viewModel, entries, onStudy = { studying = true }, modifier = Modifier.fillMaxSize())
        }
        }
    }
}

@Composable
internal fun DictionaryEmpty(modifier: Modifier) {
    var adding by remember { mutableStateOf(false) }
    EmptyState(
        tr("Словарь пуст"),
        tr("Выдели слово в книге → ✦ → «В словарь» под ответом."),
        modifier,
        scene = { MagnifierScene() },
        extra = {
            androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp))
            val shape = appCorner(24)
            androidx.compose.foundation.layout.Row(
                Modifier.heightIn(min = 48.dp).liveClick(shape, sound = FeedbackSound.Add) { adding = true }
                    .accentHighlight(shape).padding(horizontal = 24.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                androidx.compose.material3.Icon(AppIcons.Plus, null, tint = accentContent, modifier = Modifier.size(18.dp))
                Text(tr("Добавить слово"), color = accentContent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        },
    )
    if (adding) OwnWordSheet(onDismiss = { adding = false })
}

@Composable
private fun DictionaryList(viewModel: LibraryViewModel, entries: List<DictionaryEntry>, onStudy: () -> Unit, modifier: Modifier) {
    var query by remember { mutableStateOf("") }
    var openId by remember { mutableStateOf<String?>(null) }
    var toDelete by remember { mutableStateOf<DictionaryEntry?>(null) }
    var cardSettings by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var wordFilter by rememberSaveable { mutableStateOf("all") }
    var filterSheet by remember { mutableStateOf(false) }

    val filtered = remember(entries, query, wordFilter) {
        entries.filter {
            (query.isBlank() || it.word.contains(query, true) || it.definition.contains(query, true)) &&
                when (wordFilter) {
                    "new" -> it.srs.isNew
                    "learn" -> it.srs.isLearning
                    "review" -> it.srs.isReview
                    "done" -> it.srs.isMastered
                    else -> true
                }
        }
    }

    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    var arrivingId by remember { mutableStateOf<String?>(null) }
    var arriveTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(filtered) {
        val w = WordArrival.word ?: return@LaunchedEffect
        if (System.currentTimeMillis() - WordArrival.at > 8000) {
            WordArrival.word = null
            return@LaunchedEffect
        }
        val i = filtered.indexOfFirst { it.word.trim().equals(w, true) }
        if (i < 0) return@LaunchedEffect
        WordArrival.word = null
        if (!Motion.enabled) return@LaunchedEffect
        val id = filtered[i].id
        if (list.layoutInfo.visibleItemsInfo.none { it.key == id }) list.animateScrollToItem(3 + i)
        arrivingId = id
        arriveTrigger++
    }
    val staged = rememberStaged(filtered.size, list.firstVisibleItemIndex + 1, enabled = WordArrival.word == null)
    LazyColumn(
        modifier = modifier,
        state = list,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "study") {
            StudyCard(entries, onStart = onStudy, onSettings = { cardSettings = true }, onAdd = { adding = true })
        }
        item(key = "filters") {
            val shape = appCorner(22)
            val current = wordFilters(entries).first { it.id == wordFilter }
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f) { filterSheet = true }
                    .fieldSurface(shape)
                    .padding(start = 14.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(current.color.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(current.icon, null, tint = current.color, modifier = Modifier.size(15.dp)) }
                Text(current.title, color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
                CountBadge(current.count, AppColors.Muted, AppColors.Line)
                Icon(AppIcons.Chevron, null, tint = AppColors.Muted, modifier = Modifier.size(18.dp).rotate(90f))
            }
        }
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
                                if (query.isEmpty()) Text(tr("Поиск · слов: {0}", entries.size), color = AppColors.Faint, fontSize = 15.sp)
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
        items(if (staged < filtered.size) filtered.subList(0, staged) else filtered, key = { it.id }, contentType = { "word" }) { entry ->
            val open = openId == entry.id
            val shape = appCorner(16)
            val arrive = celebrationRun(if (entry.id == arrivingId) arriveTrigger else 0, 1500, 280, FeedbackSound.FxWord)
            Column(
                motionItem()
                    .scrollReveal()
                    .graphicsLayer {
                        val p = arrive.value
                        if (p < 1f) {
                            val k = phase(p, 0f, 0.32f).let { 1f - (1f - it) * (1f - it) * (1f - it) }
                            translationY = (1f - k) * 140.dp.toPx()
                            scaleX = 0.88f + 0.12f * k
                            scaleY = 0.88f + 0.12f * k
                            alpha = k
                        }
                    }
                    .glowFrame({ phase(arrive.value, 0.28f, 0.42f) - phase(arrive.value, 0.72f, 1f) }, AppColors.Accent, 16.dp)
                    .waveShine({ phase(arrive.value, 0.32f, 0.85f) }, AppColors.Accent, 16.dp)
                    .fillMaxWidth()
                    .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f) { openId = if (open) null else entry.id }
                    .fieldSurface(shape)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        entry.word,
                        color = AppColors.Text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    val (badge, badgeColor) = srsBadge(entry.srs)
                    TagPill(badge, srsIcon(entry.srs), badgeColor, small = true)
                }
                val definition = remember(entry.definition) { markdown(entry.definition) }
                val ease = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
                Column(Modifier.fillMaxWidth()) {
                SelectionContainer {
                    ExpandingText(definition, open, 2, AppColors.Text.copy(alpha = 0.86f), 14.5.sp, 21.sp, Modifier.fillMaxWidth())
                }
                AnimatedVisibility(
                    visible = open,
                    enter = expandVertically(androidx.compose.animation.core.tween(Motion.ms(420), easing = ease), expandFrom = Alignment.Top) + fadeIn(androidx.compose.animation.core.tween(Motion.ms(260), Motion.ms(80))),
                    exit = shrinkVertically(androidx.compose.animation.core.tween(Motion.ms(420), easing = ease), shrinkTowards = Alignment.Top) + fadeOut(androidx.compose.animation.core.tween(Motion.ms(240))),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                        if (entry.context.isNotBlank()) {
                            Text(
                                remember(entry.context, entry.word) { "«${contextAround(entry.context, entry.word)}»" },
                                color = AppColors.Text.copy(alpha = 0.75f),
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (entry.bookId != null || entry.bookTitle != null) BookTag(entry.bookId, entry.bookTitle)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (entry.bookId != null && entry.locator != null) {
                                val buttonShape = appCorner(12)
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .liveClick(buttonShape, sound = FeedbackSound.Open) { viewModel.openDictionaryEntry(entry) }
                                        .border(1.dp, AppColors.Accent.copy(alpha = 0.33f), buttonShape),
                                    contentAlignment = Alignment.Center,
                                ) { ActionLabel(tr("Открыть в книге"), AppColors.Accent, fontSize = 14.sp, iconSize = 20.dp) }
                            }
                            val deleteShape = appCorner(12)
                            Box(
                                Modifier
                                    .height(42.dp)
                                    .liveClick(deleteShape, sound = FeedbackSound.Trash) { toDelete = entry }
                                    .border(1.dp, Color(0x55F08A8A), deleteShape)
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) { Icon(AppIcons.Trash, tr("Удалить слово"), tint = AppColors.Bad, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
                }
            }
        }
    }

    if (cardSettings) FlashcardSettingsSheet(onDismiss = { cardSettings = false })
    if (adding) OwnWordSheet(onDismiss = { adding = false })

    if (filterSheet) {
        AppSheet(onDismiss = { filterSheet = false }, title = tr("Показать")) {
            val close = sheetClose { filterSheet = false }
            SettingsGroup(null) {
                wordFilters(entries).forEachIndexed { index, f ->
                    if (index > 0) ListDivider()
                    val selected = f.id == wordFilter
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .liveClick(appCorner(12), sound = FeedbackSound.Toggle, pressedScale = 0.98f) {
                                wordFilter = f.id
                                close()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SettingIcon(f.icon)
                        Text(
                            f.title,
                            color = if (selected) AppColors.Accent else AppColors.Text,
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            modifier = Modifier.weight(1f).padding(start = 12.dp, end = 8.dp),
                        )
                        Text(f.count.toString(), color = AppColors.Faint, fontSize = 14.sp, modifier = Modifier.popIn())
                        Box(Modifier.padding(start = 6.dp).size(22.dp), contentAlignment = Alignment.Center) {
                            Pop(selected) { Icon(AppIcons.Check, null, tint = AppColors.Accent, modifier = Modifier.size(20.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (exporting) {
        ExportSheet(
            title = tr("Экспорт словаря"),
            onDismiss = { exporting = false },
            formats = listOf(
                ExportFormat("md", "Markdown", tr("Список слов со значениями и цитатами"), tr("Словарь {0}.md", exportStamp()), "text/markdown") {
                    com.flerty.wikiflerty.data.Exporter.wordsMarkdown(entries)
                },
                ExportFormat("csv", tr("Таблица CSV"), tr("Открывается в Excel и Google Таблицах"), tr("Словарь {0}.csv", exportStamp()), "text/csv") {
                    com.flerty.wikiflerty.data.Exporter.wordsCsv(entries)
                },
            ),
        )
    }

    toDelete?.let { entry ->
        ConfirmSheet(
            title = tr("Удалить слово?"),
            text = tr("«{0}» и его карточка удалятся из словаря.", entry.word),
            confirm = tr("Удалить"),
            onConfirm = {
                viewModel.deleteDictionaryEntry(entry)
                if (openId == entry.id) openId = null
            },
            onDismiss = { toDelete = null },
        )
    }
}

private data class WordFilter(val id: String, val title: String, val count: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector, val color: Color)

private fun wordFilters(entries: List<DictionaryEntry>): List<WordFilter> = listOf(
    WordFilter("all", tr("Все слова"), entries.size, AppIcons.Translate, AppColors.Accent),
    WordFilter("new", tr("Новые"), entries.count { it.srs.isNew }, AppIcons.Sparkle, AppColors.Info),
    WordFilter("learn", tr("Учу"), entries.count { it.srs.isLearning }, AppIcons.Bulb, AppColors.Warn),
    WordFilter("review", tr("Повтор"), entries.count { it.srs.isReview }, AppIcons.Rotate, AppColors.Good),
    WordFilter("done", tr("Выучено"), entries.count { it.srs.isMastered }, AppIcons.Check, AppColors.Good),
)

private fun contextAround(context: String, word: String): String {
    val text = context.replace(Regex("\\s+"), " ").trim()
    val at = text.indexOf(word.trim(), ignoreCase = true)
    if (at < 0) return text
    val ends = ".!?…"
    var start = at
    while (start > 0 && text[start - 1] !in ends) start--
    var end = at + word.length
    while (end < text.length && text[end] !in ends) end++
    if (end < text.length) end++
    val sentence = text.substring(start, end).trim()
    return if (sentence.length >= word.length) sentence else text
}

object WordArrival {
    @Volatile var word: String? = null
    @Volatile var at: Long = 0L
}
