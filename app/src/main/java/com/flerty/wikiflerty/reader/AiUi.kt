package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.tr
import com.flerty.wikiflerty.ui.revealScroll
import com.flerty.wikiflerty.ui.Reveal
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import com.flerty.wikiflerty.ui.sparkBurst
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.withStyle
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.ai.AiAction
import com.flerty.wikiflerty.ai.AiManager
import com.flerty.wikiflerty.ai.AiPrompts
import com.flerty.wikiflerty.ai.AiProvider
import com.flerty.wikiflerty.ui.AppColors
import com.flerty.wikiflerty.ui.Motion
import com.flerty.wikiflerty.ui.appCorner
import com.flerty.wikiflerty.ui.AppIcons
import com.flerty.wikiflerty.ui.FeedbackSound
import com.flerty.wikiflerty.ui.fieldSurface
import com.flerty.wikiflerty.ui.liveClick
import com.flerty.wikiflerty.ui.popIn
import com.flerty.wikiflerty.ui.markdown
import kotlinx.coroutines.Job
import org.readium.r2.shared.publication.Locator

data class AiBubble(val fromUser: Boolean, val shown: String, val sent: String)

class AiChatState {
    var action by mutableStateOf(AiAction.Explain)
    var fragment by mutableStateOf("")
    var context: String = ""
    var locator: Locator? = null
    val bubbles = mutableStateListOf<AiBubble>()
    var streaming by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var provider by mutableStateOf<AiProvider?>(null)
    var model by mutableStateOf("")
    var savedToDictionary by mutableStateOf(false)
    var savedToNotes by mutableStateOf(false)
    var modelMenuOpen by mutableStateOf(false)
    var retryNote by mutableStateOf<String?>(null)
    var job: Job? = null
    var recordId: String? = null
    var createdAt: Long = 0L
    var bookId: String? = null

    val lastAnswer: String?
        get() = bubbles.lastOrNull { !it.fromUser && it.shown.isNotBlank() }?.shown
}

class AiBridge(
    val manager: AiManager,
    val chat: AiChatState,
    val onStart: (AiAction, String?) -> Unit,
    val onFollowUp: (String) -> Unit,
    val onStop: () -> Unit,
    val onRetry: () -> Unit,
    val onModel: (AiProvider, String) -> Unit,
    val onSaveDictionary: () -> Unit,
    val onSaveNote: () -> Unit,
    val onChapter: (AiAction) -> Unit = {},
    val onQuote: (String) -> Unit = {},
    val onRemember: (String, String) -> Unit = { _, _ -> },
    val heroes: HeroBridge? = null,
    val history: HistoryBridge? = null,
)

class HistoryState {
    val records = mutableStateListOf<com.flerty.wikiflerty.data.AiRecord>()
    val choices = mutableStateListOf<com.flerty.wikiflerty.ui.BookChoice>()
    var book by mutableStateOf<String?>(null)
    var total by mutableStateOf(0)
}

class HistoryBridge(
    val state: HistoryState,
    val onLoad: () -> Unit,
    val onSelectBook: (String?) -> Unit,
    val onOpen: (com.flerty.wikiflerty.data.AiRecord) -> Unit,
    val onDelete: (com.flerty.wikiflerty.data.AiRecord) -> Unit,
    val onClear: () -> Unit,
)

private fun com.flerty.wikiflerty.data.AiRecord.matches(q: String): Boolean {
    val title = AiAction.entries.firstOrNull { it.id == action }?.title.orEmpty()
    return title.contains(q, true) || fragment.contains(q, true) || messages.any { it.shown.contains(q, true) }
}

private fun snippet(text: String, q: String): String {
    val flat = quoteMarks(text).replace(Regex("[*#_`>]+"), "").replace(Regex("\\s+"), " ").trim()
    val i = flat.indexOf(q, ignoreCase = true)
    if (i < 0) return flat.take(140)
    val start = (i - 40).coerceAtLeast(0).let { s -> if (s > 0) flat.lastIndexOf(' ', s).let { if (it < 0) s else it + 1 } else 0 }
    val end = (i + q.length + 90).coerceAtMost(flat.length)
    return (if (start > 0) "…" else "") + flat.substring(start, end) + if (end < flat.length) "…" else ""
}

@Composable
private fun highlighted(text: String, q: String): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    append(text)
    if (q.isEmpty()) return@buildAnnotatedString
    var from = 0
    while (true) {
        val i = text.indexOf(q, from, ignoreCase = true)
        if (i < 0) break
        addStyle(androidx.compose.ui.text.SpanStyle(background = AppColors.Accent.copy(alpha = 0.35f), color = AppColors.Text), i, i + q.length)
        from = i + q.length
    }
}

@Composable
private fun HistoryChip(label: String, mark: String?, selected: Boolean, onClick: () -> Unit) {
    val shape = CircleShape
    Row(
        Modifier
            .height(34.dp)
            .liveClick(shape, sound = FeedbackSound.Toggle, onClick = onClick)
            .background(if (selected) AppColors.Accent else Color.Transparent)
            .border(1.dp, if (selected) AppColors.Accent else AppColors.Line, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (mark != null) Text(mark, color = if (selected) AppColors.OnAccent else AppColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = if (selected) AppColors.OnAccent else AppColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private val historyDate = java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm", com.flerty.wikiflerty.Lang.locale)

@Composable
fun AiHistoryContent(bridge: HistoryBridge, modifier: Modifier = Modifier) {
    var toDelete by remember { mutableStateOf<com.flerty.wikiflerty.data.AiRecord?>(null) }
    var clearing by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = picking) { picking = false }
    var query by remember { mutableStateOf("") }
    var actionFilter by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { bridge.onLoad() }
    val state = bridge.state
    val all = state.records
    val actions = all.map { it.action }.distinct()
    val q = query.trim()
    val records = all.filter { r ->
        (actionFilter == null || r.action == actionFilter) && (q.isEmpty() || r.matches(q))
    }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.choices.isNotEmpty()) {
            item(key = "book") {
                com.flerty.wikiflerty.ui.BookChoiceButton(
                    selectedId = state.book,
                    allIds = state.choices.map { it.id },
                    fallbackTitle = state.choices.firstOrNull { it.id == state.book }?.title,
                    count = if (state.book == null) state.total else state.choices.firstOrNull { it.id == state.book }?.count ?: records.size,
                ) { picking = true }
            }
        }
        if (all.isNotEmpty()) {
            item(key = "search") {
                com.flerty.wikiflerty.ui.SearchField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = tr("Поиск по истории"))
            }
        }
        if (actions.size > 1) {
            item(key = "actions") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HistoryChip(tr("Все"), null, actionFilter == null) { actionFilter = null }
                    actions.forEach { id ->
                        val a = AiAction.entries.firstOrNull { it.id == id } ?: return@forEach
                        HistoryChip(a.title, a.mark, actionFilter == id) { actionFilter = if (actionFilter == id) null else id }
                    }
                }
            }
        }
        if (q.isNotEmpty() && records.isNotEmpty()) {
            item(key = "found") {
                Text(tr("Найдено: {0}", records.size), color = AppColors.Faint, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
        if (records.isEmpty() && all.isNotEmpty()) {
            item(key = "nothing") {
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(AppIcons.Search, null, tint = AppColors.Faint, modifier = Modifier.size(28.dp))
                    Text(tr("Ничего не найдено"), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (all.isEmpty()) {
            item(key = "empty") {
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(AppIcons.Clock, null, tint = AppColors.Faint, modifier = Modifier.size(28.dp))
                    Text(tr("Пока пусто"), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(tr("Здесь появятся чаты с ИИ"), color = AppColors.Muted, fontSize = 13.sp)
                }
            }
        }
        itemsIndexed(records, key = { _, r -> r.id }) { index, record ->
            Reveal {
                val action = AiAction.entries.firstOrNull { it.id == record.action } ?: AiAction.Explain
                val shape = appCorner(16)
                val count = record.messages.count { !it.fromUser && it.shown.isNotBlank() }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onLongClick = { toDelete = record }) { bridge.onOpen(record) }
                        .fieldSurface(shape)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(appCorner(11))
                            .background(Brush.linearGradient(listOf(AppColors.Accent.copy(alpha = 0.28f), AppColors.Accent.copy(alpha = 0.1f)))),
                        contentAlignment = Alignment.Center,
                    ) { Text(action.mark, color = AppColors.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(action.title, color = AppColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                            Text(
                                historyDate.format(java.time.Instant.ofEpochMilli(record.updatedAt).atZone(java.time.ZoneId.systemDefault())),
                                color = AppColors.Faint,
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                        Text(
                            highlighted(record.fragment.ifBlank { tr("Без отрывка") }, q),
                            color = AppColors.Text,
                        
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (q.isNotEmpty() && !record.fragment.contains(q, ignoreCase = true)) {
                            record.messages.firstOrNull { it.shown.contains(q, ignoreCase = true) }?.let { m ->
                                Text(
                                    highlighted(snippet(m.shown, q), q),
                                    color = AppColors.Muted,
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        com.flerty.wikiflerty.ui.BookTag(
                            record.bookId.takeIf { it.isNotBlank() },
                            state.choices.firstOrNull { it.id == record.bookId }?.title,
                            modifier = Modifier.padding(top = 6.dp),
                            coverWidth = 28.dp,
                        )
                    }
                    if (count > 1) {
                        com.flerty.wikiflerty.ui.CountBadge(count, AppColors.Muted, AppColors.Line)
                    }
                }
            }
        }
        if (all.isNotEmpty() && q.isEmpty() && actionFilter == null) item(key = "clear") {
            Text(
                if (state.book == null) tr("Очистить всю историю") else tr("Очистить историю книги"),
                color = AppColors.Bad,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp).liveClick(appCorner(8), sound = FeedbackSound.Trash) { clearing = true }.padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
    }
    toDelete?.let { r ->
        com.flerty.wikiflerty.ui.ConfirmSheet(
            title = tr("Удалить чат?"),
            text = "«${r.fragment.take(100)}»",
            confirm = tr("Удалить"),
            onConfirm = { bridge.onDelete(r) },
            onDismiss = { toDelete = null },
        )
    }
    if (picking) {
        com.flerty.wikiflerty.ui.BookPickerSheet(
            title = tr("Книги"),
            choices = state.choices.toList(),
            total = state.total,
            selectedId = state.book,
            onSelect = { bridge.onSelectBook(it) },
            onDismiss = { picking = false },
        )
    }
    if (clearing) {
        com.flerty.wikiflerty.ui.ConfirmSheet(
            title = tr("Очистить историю?"),
            text = if (state.book == null) tr("Все чаты с ИИ по всем книгам удалятся.") else tr("Все чаты с ИИ по этой книге удалятся."),
            confirm = tr("Очистить"),
            onConfirm = bridge.onClear,
            onDismiss = { clearing = false },
        )
    }
}

@Composable
fun AiMenuContent(bridge: AiBridge, onSetup: () -> Unit, onStarted: () -> Unit, modifier: Modifier = Modifier, onHistory: () -> Unit = {}) {
    val keys by bridge.manager.vault.keys.collectAsStateWithLifecycle()
    val settings by bridge.manager.settings.collectAsStateWithLifecycle()
    val provider = bridge.manager.current()
    var asking by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf("") }

    com.flerty.wikiflerty.ui.LiveColumn(modifier.revealScroll(), spacing = 10.dp) {
        QuoteBox(bridge.chat.fragment, maxLines = 4)

        if (provider == null || keys.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().fieldSurface(appCorner(16)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(tr("Нейросеть не подключена"), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    tr("Добавь ключ Claude, ChatGPT, Gemini или DeepSeek."),
                    color = AppColors.Muted,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
                AccentButton(tr("Подключить нейросеть"), onClick = onSetup)
            }
            return@LiveColumn
        }

        AiAction.entries.filter { it.forSelection }.forEach { action ->
            val shape = appCorner(14)
            Row(
                Modifier
                    .fillMaxWidth()
                    .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f) {
                        if (action == AiAction.Ask) {
                            asking = !asking
                        } else {
                            bridge.onStart(action, null)
                            onStarted()
                        }
                    }
                    .fieldSurface(shape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(appCorner(11))
                        .background(Brush.linearGradient(listOf(AppColors.Accent.copy(alpha = 0.28f), AppColors.Accent.copy(alpha = 0.1f)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(action.mark, color = AppColors.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text(action.title, color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(action.hint, color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (action == AiAction.Ask) {
                AnimatedVisibility(visible = asking, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    MessageInput(
                        value = question,
                        onChange = { question = it },
                        placeholder = tr("Твой вопрос об этом отрывке…"),
                        streaming = false,
                        onSend = {
                            if (question.isNotBlank()) {
                                bridge.onStart(AiAction.Ask, question)
                                question = ""
                                asking = false
                                onStarted()
                            }
                        },
                        onStop = {},
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${provider.title} · ${settings.modelFor(provider)}",
                color = AppColors.Faint,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            Row(
                Modifier.liveClick(CircleShape, sound = FeedbackSound.Open, onClick = onHistory).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(AppIcons.Clock, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
                Text(tr("История"), color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
fun AiChatContent(bridge: AiBridge, modifier: Modifier = Modifier) {
    val chat = bridge.chat
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    FollowBottom(listState, chat.bubbles.size)

    com.flerty.wikiflerty.ui.LiveColumn(modifier, spacing = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f, fill = false)) { ModelChip(bridge) }
            if (chat.action == AiAction.Teacher) TeacherScore(chat.bubbles.filter { !it.fromUser }.map { it.shown })
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(chat.bubbles) { index, bubble ->
                Reveal {
                    if (bubble.fromUser) {
                        UserBubble(bubble, first = index == 0, fragment = chat.fragment)
                    } else {
                        val writing = chat.streaming && index == chat.bubbles.lastIndex
                        if (chat.action == AiAction.Teacher && !(writing && bubble.shown.isEmpty())) {
                            TeacherBubble(bubble.shown, writing, bridge)
                        } else {
                            AnswerBubble(bubble.shown, writing = writing, note = if (writing) chat.retryNote else null, debate = chat.action == AiAction.Debate, onQuote = bridge.onQuote)
                        }
                    }
                }
            }
            chat.error?.let { error ->
                item {
                    Column(
                        Modifier.fillMaxWidth().clip(appCorner(14)).background(Color(0x22F08A8A))
                            .border(1.dp, Color(0x55F08A8A), appCorner(14)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(error, color = AppColors.Bad, fontSize = 13.sp, lineHeight = 18.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Text(
                                tr("Повторить"),
                                color = AppColors.Accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.liveClick(appCorner(8), onClick = bridge.onRetry).padding(vertical = 4.dp),
                            )
                            Text(
                                tr("Другая модель"),
                                color = AppColors.Accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .liveClick(appCorner(8), sound = FeedbackSound.Open) { chat.modelMenuOpen = true }
                                    .padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        val hasAnswer = chat.lastAnswer != null && !chat.streaming
        AnimatedVisibility(visible = hasAnswer, enter = fadeIn(Motion.fade(220)) + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiPrompts.followUps(bridge.manager.settings.value, chat.action).forEachIndexed { i, (label, prompt) ->
                        val shape = appCorner(18)
                        val tint = if (chat.action == AiAction.Debate) {
                            when (i) {
                                0 -> AppColors.Good
                                1 -> AppColors.Bad
                                else -> AppColors.Text
                            }
                        } else {
                            AppColors.Text
                        }
                        Box(
                            Modifier.height(34.dp)
                                .liveClick(shape, sound = FeedbackSound.Go) { bridge.onFollowUp(prompt) }
                                .border(1.dp, if (tint == AppColors.Text) AppColors.Line else tint.copy(alpha = 0.5f), shape)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { com.flerty.wikiflerty.ui.WeightText(label, tint == AppColors.Text, color = tint, fontSize = 13.sp, on = FontWeight.Normal, off = FontWeight.SemiBold) }
                    }
                }
                if (chat.action == AiAction.Debate) {
                    OutlineButton(
                        if (chat.savedToNotes) tr("✓ В заметках") else tr("Сохранить спор в заметку"),
                        enabled = !chat.savedToNotes,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = bridge.onSaveNote,
                    )
                } else if (chat.action.forSelection) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccentButton(
                        if (chat.savedToDictionary) tr("✓ В словаре") else tr("В словарь"),
                        enabled = !chat.savedToDictionary,
                        modifier = Modifier.weight(1f),
                        onClick = bridge.onSaveDictionary,
                    )
                    OutlineButton(
                        if (chat.savedToNotes) tr("✓ В заметках") else tr("В заметку"),
                        enabled = !chat.savedToNotes,
                        modifier = Modifier.weight(1f),
                        onClick = bridge.onSaveNote,
                    )
                }
            }
        }

        MessageInput(
            value = input,
            onChange = { input = it },
            placeholder = if (chat.action == AiAction.Teacher) tr("Твой ответ…") else tr("Спросить ещё…"),
            streaming = chat.streaming,
            onSend = {
                if (input.isNotBlank()) {
                    bridge.onFollowUp(input.trim())
                    input = ""
                }
            },
            onStop = bridge.onStop,
        )
    }
}

@Composable
private fun ModelChip(bridge: AiBridge) {
    val settings by bridge.manager.settings.collectAsStateWithLifecycle()
    val chat = bridge.chat
    Box {
        val shape = appCorner(16)
        Row(
            Modifier.height(32.dp)
                .liveClick(shape, sound = FeedbackSound.Open) { chat.modelMenuOpen = true }
                .background(AppColors.Field)
                .border(1.dp, AppColors.PanelBorder, shape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("✦", color = AppColors.Accent, fontSize = 12.sp)
            Text(
                "${chat.provider?.title ?: tr("ИИ")} · ${chat.model}",
                color = AppColors.Muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 240.dp),
            )
            Text("▾", color = AppColors.Muted, fontSize = 12.sp)
        }
        DropdownMenu(
            expanded = chat.modelMenuOpen,
            onDismissRequest = { chat.modelMenuOpen = false },
            modifier = Modifier.heightIn(max = 420.dp).background(AppColors.Panel),
        ) {
            bridge.manager.connected().forEachIndexed { index, provider ->
                if (index > 0) HorizontalDivider(color = AppColors.Line)
                Text(
                    provider.title,
                    color = AppColors.Accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                settings.modelsFor(provider).forEach { model ->
                    val selected = chat.provider == provider && chat.model == model.id
                    DropdownMenuItem(
                        text = {
                            Text(
                                model.name,
                                color = if (selected) AppColors.Accent else AppColors.Text,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingIcon = if (selected) {
                            { Icon(AppIcons.Check, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp)) }
                        } else {
                            null
                        },
                        onClick = {
                            chat.modelMenuOpen = false
                            bridge.onModel(provider, model.id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun UserBubble(bubble: AiBubble, first: Boolean, fragment: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp))
                .background(AppColors.Line)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (first) {
                Text(tr("Из книги"), color = AppColors.Faint, fontSize = 11.sp)
                Text(
                    fragment,
                    color = AppColors.Text,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(bubble.shown, color = AppColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Text(bubble.shown, color = AppColors.Text, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }
}

@Composable
private fun AnswerBubble(raw: String, writing: Boolean, note: String? = null, debate: Boolean = false, onQuote: (String) -> Unit = {}) {
    val text = remember(raw) { quoteMarks(raw) }
    val quotes = remember(raw) { quotesIn(raw) }
    val count = rememberRevealCount(text, writing)
    Column(
        Modifier
            .fillMaxWidth()
            .animateContentSize(androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow))
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp))
            .background(AppColors.Field)
            .border(1.dp, AppColors.PanelBorder, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (count == 0 && writing) {
            if (note != null) Text(note, color = AppColors.Faint, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
            TypingDots()
        } else if (debate) {
            DebateBody(text.take(count), count < text.length || writing)
        } else {
            SelectionContainer {
                Text(revealText(text, count, writing, AppColors.Text), color = AppColors.Text, fontSize = 15.sp, lineHeight = 22.sp)
            }
            AnimatedVisibility(
                visible = quotes.isNotEmpty() && !writing && count >= text.length,
                enter = expandVertically(Motion.tween(280)) + fadeIn(Motion.fade(220)),
                exit = shrinkVertically(Motion.tween(200)) + fadeOut(Motion.fade(140)),
            ) {
                Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    quotes.forEach { q -> QuoteLink(q, live = false) { onQuote(q) } }
                }
            }
        }
    }
}

private val quoteMark = Regex("\\[\\[(.+?)]]", RegexOption.DOT_MATCHES_ALL)

fun quotesIn(text: String): List<String> =
    quoteMark.findAll(text).map { it.groupValues[1].trim().trim('«', '»', '"', ' ') }.filter { it.length >= 3 }.distinct().take(3).toList()

fun quoteMarks(text: String): String {
    var t = quoteMark.replace(text) { "«" + it.groupValues[1].trim().trim('«', '»', '"', ' ') + "»" }
    val open = t.lastIndexOf("[[")
    if (open >= 0) t = t.substring(0, open) + "«" + t.substring(open + 2)
    return t.removeSuffix("[").replace("]]", "»")
}

@Composable
private fun QuoteLink(quote: String, live: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(appCorner(12))
            .liveClick(appCorner(12), sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .background(AppColors.Accent.copy(alpha = 0.07f))
            .padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(AppColors.Accent))
        Text(
            revealText("«$quote»", quote.length + 2, live, AppColors.Text),
            color = AppColors.Text,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp),
        )
        Icon(AppIcons.Forward, tr("К месту в книге"), tint = AppColors.Accent, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun rememberRevealCount(text: String, writing: Boolean): Int {
    val target by rememberUpdatedState(text)
    val live by rememberUpdatedState(writing)
    var shown by remember { mutableFloatStateOf(if (writing) 0f else text.length.toFloat()) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            val now = withFrameNanos { it }
            val dt = if (last == 0L) 0.016f else ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now
            val goal = target.length.toFloat()
            val gap = goal - shown
            if (gap < 0f) {
                shown = goal
            } else if (gap > 0f) {
                shown = minOf(goal, shown + (55f + gap * 3.5f) * dt)
            } else if (!live) {
                break
            }
        }
    }
    return shown.toInt().coerceAtMost(text.length)
}

@Composable
fun revealText(text: String, count: Int, writing: Boolean, color: Color): androidx.compose.ui.text.AnnotatedString =
    remember(text, count, writing, color) {
        val base = markdown(text.take(count))
        if (count >= text.length && !writing) {
            base
        } else {
            androidx.compose.ui.text.AnnotatedString.Builder(base).apply {
                val tail = minOf(18, base.length)
                for (i in 0 until tail) {
                    val pos = base.length - 1 - i
                    val a = 0.15f + 0.85f * (i.toFloat() / tail)
                    addStyle(androidx.compose.ui.text.SpanStyle(color = color.copy(alpha = a)), pos, pos + 1)
                }
            }.toAnnotatedString()
        }
    }

@Composable
fun FollowBottom(listState: androidx.compose.foundation.lazy.LazyListState, itemCount: Int) {
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        if (itemCount > 0) listState.scrollToItem(itemCount - 1, Int.MAX_VALUE / 2)
    }
    LaunchedEffect(itemCount) { follow = true }
    LaunchedEffect(dragged) {
        if (dragged) follow = false
    }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            if (dragged) continue
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull() ?: continue
            val atEnd = last.index == info.totalItemsCount - 1
            val remaining = if (atEnd) (last.offset + last.size - info.viewportEndOffset).toFloat() else 1200f
            if (!follow && atEnd && remaining < 24f) follow = true
            if (follow && remaining > 0.5f) {
                listState.scrollBy(maxOf(0.5f, remaining * 0.16f))
            }
        }
    }
}

private val numbered = Regex("^\\s*(\\d{1,2})[.)]\\s*(.*)$")

private enum class Verdict(val mark: String, val label: String) { Good("✅", tr("Верно")), Part("🟡", tr("Частично")), Bad("❌", tr("Мимо")) }

private fun verdictOf(line: String): Verdict? = Verdict.entries.firstOrNull { line.startsWith(it.mark) }

@Composable
private fun verdictColor(v: Verdict): Color = when (v) {
    Verdict.Good -> AppColors.Good
    Verdict.Part -> AppColors.Warn
    Verdict.Bad -> AppColors.Bad
}

@Composable
private fun TeacherScore(answers: List<String>) {
    val counts = Verdict.entries.associateWith { v -> answers.count { a -> a.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.let(::verdictOf) == v } }
    if (counts.values.sum() == 0) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Verdict.entries.forEach { v ->
            val color = verdictColor(v)
            Row(
                Modifier.height(32.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(v.mark, fontSize = 11.sp)
                Text("${counts[v] ?: 0}", color = color, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.popIn())
            }
        }
    }
}

@Composable
private fun VerdictPill(verdict: Verdict, live: Boolean) {
    val color = verdictColor(verdict)
    val feedback = com.flerty.wikiflerty.ui.LocalFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current
    val animate = live && com.flerty.wikiflerty.ui.Motion.enabled
    val pop = remember { androidx.compose.animation.core.Animatable(if (animate) 0.4f else 1f) }
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    var burst by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        when (verdict) {
            Verdict.Good -> {
                feedback?.play(FeedbackSound.Success, view)
                burst++
            }
            Verdict.Part -> feedback?.play(FeedbackSound.Star, view, 0.9f)
            Verdict.Bad -> feedback?.play(FeedbackSound.Close, view)
        }
        kotlinx.coroutines.coroutineScope {
            launch { pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.38f, stiffness = 420f, visibilityThreshold = com.flerty.wikiflerty.ui.FINE)) }
            if (verdict == Verdict.Bad) launch {
                listOf(10f, -8f, 6f, -4f, 2f, 0f).forEach { shake.animateTo(it, androidx.compose.animation.core.tween(55)) }
            }
        }
    }
    Row(
        Modifier
            .sparkBurst(burst, listOf(color, com.flerty.wikiflerty.ui.StarYellow, Color.White), count = 14, reach = 0.7f)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                translationX = shake.value * density
            }
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(verdict.mark, fontSize = 13.sp)
        Text(verdict.label, color = color, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun TeacherBubble(text: String, writing: Boolean, bridge: AiBridge) {
    val count = rememberRevealCount(text, writing)
    val shown = text.take(count)
    val live = count < text.length || writing
    val lines = shown.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    val shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .animateContentSize(androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow))
            .clip(shape)
            .background(AppColors.Field)
            .border(1.dp, AppColors.PanelBorder, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        lines.forEachIndexed { i, line ->
            val last = i == lines.lastIndex && live
            val verdict = verdictOf(line)
            when {
                verdict != null -> VerdictPill(verdict, live)
                line.startsWith("Цитата:", ignoreCase = true) -> {
                    val quote = line.substringAfter(':').trim().trim('«', '»', '"', ' ')
                    QuoteLink(quote, last) { bridge.onQuote(quote) }
                }
                line.startsWith("Запомни:", ignoreCase = true) -> {
                    val fact = line.substringAfter(':').trim()
                    val key = fact.substringBefore(" — ", "").trim().ifBlank { fact.split(' ').take(4).joinToString(" ") }
                    val body = fact.substringAfter(" — ", fact).trim()
                    var saved by remember(fact) { mutableStateOf(false) }
                    Column(
                        Modifier.fillMaxWidth().clip(appCorner(12)).background(AppColors.Warn.copy(alpha = 0.08f)).border(1.dp, AppColors.Warn.copy(alpha = 0.3f), appCorner(12)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(AppIcons.Sparkle, null, tint = AppColors.Warn, modifier = Modifier.size(14.dp))
                            Text(tr("Запомни"), color = AppColors.Warn, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (!live) {
                                Text(
                                    if (saved) tr("✓ В карточках") else tr("В карточки"),
                                    color = if (saved) AppColors.Good else AppColors.Accent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .liveClick(CircleShape, sound = FeedbackSound.Add, enabled = !saved) {
                                            saved = true
                                            bridge.onRemember(key, body)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(revealText(fact, fact.length, last, AppColors.Text), color = AppColors.Text, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
                Regex("^Вопрос\\s*\\d*\\s*:").containsMatchIn(line) -> {
                    val num = Regex("\\d+").find(line.substringBefore(':'))?.value
                    val q = line.substringAfter(':').trim()
                    Column(
                        Modifier.fillMaxWidth().clip(appCorner(14)).background(AppColors.AccentTint).border(1.dp, AppColors.Accent.copy(alpha = 0.35f), appCorner(14)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(if (num != null) tr("Вопрос {0}", num) else tr("Вопрос"), color = AppColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        Text(revealText(q, q.length, last, AppColors.Text), color = AppColors.Text, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                else -> Text(revealText(line, line.length, last, AppColors.Text), color = AppColors.Text, fontSize = 15.sp, lineHeight = 22.sp)
            }
        }
    }
}

@Composable
private fun DebateBody(raw: String, writing: Boolean) {
    val palette = listOf(AppColors.Bad, AppColors.Warn, AppColors.Info, AppColors.Good)
    val lines = raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        lines.forEachIndexed { i, line ->
            val last = i == lines.lastIndex && writing
            val m = numbered.find(line)
            when {
                m != null -> {
                    val n = m.groupValues[1].toIntOrNull() ?: 1
                    val color = palette[(n - 1).mod(palette.size)]
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            Modifier.padding(top = 1.dp).size(22.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) { Text(n.toString(), color = color, fontSize = 11.sp, fontWeight = FontWeight.Black) }
                        Text(revealText(m.groupValues[2], m.groupValues[2].length, last, AppColors.Text), color = AppColors.Text, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                    if (i < lines.lastIndex && numbered.find(lines[i + 1]) != null) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Line.copy(alpha = 0.6f)))
                    }
                }
                line.startsWith("Вопрос тебе", ignoreCase = true) -> {
                    val rest = line.substringAfter(':', "").trim()
                    Text(
                        androidx.compose.ui.text.buildAnnotatedString {
                            withStyle(androidx.compose.ui.text.SpanStyle(color = AppColors.Accent, fontWeight = FontWeight.Bold)) { append(tr("Вопрос тебе: ")) }
                            append(revealText(rest, rest.length, last, AppColors.Text))
                        },
                        color = AppColors.Text,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .fillMaxWidth()
                            .clip(appCorner(12))
                            .background(AppColors.Accent.copy(alpha = 0.12f))
                            .border(1.dp, AppColors.Accent.copy(alpha = 0.3f), appCorner(12))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                i == 0 && line.endsWith(":") -> Text(line, color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 2.dp))
                else -> Text(revealText(line, line.length, last, AppColors.Text), color = AppColors.Text, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun TypingDots() {
    val transition = rememberInfiniteTransition(label = "dots")
    Row(Modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(Motion.loop(520, delayMillis = i * 160), RepeatMode.Reverse),
                label = "dot$i",
            )
            Box(Modifier.size(7.dp).graphicsLayer { this.alpha = alpha }.clip(CircleShape).background(AppColors.Accent))
        }
    }
}

@Composable
private fun MessageInput(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    streaming: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(appCorner(24))
            .background(AppColors.Field)
            .border(1.dp, AppColors.Line, appCorner(24))
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = com.flerty.wikiflerty.ui.typed(15.sp),
            cursorBrush = SolidColor(AppColors.Accent),
            maxLines = 4,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(placeholder, maxLines = 1, color = AppColors.Faint, fontSize = 15.sp)
                    inner()
                }
            },
        )
        Box(
            Modifier
                .size(40.dp)
                .liveClick(CircleShape, sound = FeedbackSound.Go, pressedScale = 0.88f) { if (streaming) onStop() else onSend() }
                .background(if (streaming || value.isNotBlank()) AppColors.Accent else AppColors.Line)
                .semantics { contentDescription = if (streaming) tr("Остановить") else tr("Отправить") },
            contentAlignment = Alignment.Center,
        ) {
            if (streaming) {
                Box(Modifier.size(12.dp).clip(appCorner(2)).background(AppColors.OnAccent))
            } else {
                Icon(AppIcons.Send, null, tint = AppColors.OnAccent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun QuoteBox(text: String, maxLines: Int) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(appCorner(12)).background(AppColors.Field),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(AppColors.Accent))
        Text(
            text,
            color = AppColors.Text.copy(alpha = 0.85f),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun AccentButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = appCorner(14)
    Box(
        modifier
            .fillMaxWidth()
            .height(46.dp)
            .liveClick(shape, sound = FeedbackSound.Confirm, enabled = enabled, onClick = onClick)
            .background(if (enabled) Brush.verticalGradient(listOf(AppColors.AccentLight, AppColors.Accent)) else SolidColor(AppColors.AccentTintStrong)),
        contentAlignment = Alignment.Center,
    ) {
        com.flerty.wikiflerty.ui.ActionLabel(text, if (enabled) AppColors.OnAccent else AppColors.Accent, fontSize = 14.sp, weight = FontWeight.Bold, iconSize = 20.dp)
    }
}

@Composable
private fun OutlineButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = appCorner(14)
    Box(
        modifier
            .fillMaxWidth()
            .height(46.dp)
            .liveClick(shape, sound = FeedbackSound.Toggle, enabled = enabled, onClick = onClick)
            .border(1.dp, AppColors.Line, shape),
        contentAlignment = Alignment.Center,
    ) {
        com.flerty.wikiflerty.ui.ActionLabel(text, if (enabled) AppColors.Text else AppColors.Muted, fontSize = 14.sp, iconSize = 20.dp)
    }
}
