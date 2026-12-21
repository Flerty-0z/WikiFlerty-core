package com.flerty.wikiflerty.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.DayEntry
import com.flerty.wikiflerty.data.ReadRound
import com.flerty.wikiflerty.data.ReadStatus
import com.flerty.wikiflerty.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

private val zone: ZoneId get() = ZoneId.systemDefault()

private fun toDay(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

private fun toMs(day: LocalDate): Long = day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

internal fun rereadRound(app: App, book: Book): ReadRound {
    val st = StatsCalc.book(app.stats.days.value, book.statsKey, book.roundSince)
    val start = book.startedAt ?: st.firstDay?.let(::toMs)
    return ReadRound(start, book.finishedAt, st.ms, st.pages, st.days, book.rating)
}

@Composable
internal fun RereadRow(round: Int, onClick: () -> Unit) {
    val row = appCorner(12)
    Column {
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).heightIn(min = 1.dp).background(AppColors.PanelBorder))
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .liveClick(row, sound = FeedbackSound.Undo, pressedScale = 0.98f, onClick = onClick)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(AppIcons.Undo, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
            Text(tr("Прочитать заново"), color = AppColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
            Text(tr("№{0}", round), color = AppColors.Faint, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
internal fun RereadConfirm(app: App, book: Book, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    ConfirmSheet(
        title = tr("Начать прочтение №{0}?", book.rounds.size + 2),
        text = tr("Это прочтение сохранится в истории книги: даты, время и скорость. Новое начнётся с первой страницы и с чистой статистикой."),
        confirm = tr("Начать"),
        danger = false,
        sound = FeedbackSound.Undo,
        icon = AppIcons.Undo,
        onConfirm = {
            val round = rereadRound(app, book)
            scope.launch { app.library.reread(book.id, round) }
        },
        onDismiss = onDismiss,
    )
}

@Composable
internal fun BookLogSection(app: App, book: Book, firstDay: LocalDate?) {
    val prefs by app.libraryPrefs.prefs.collectAsStateWithLifecycle()
    BookDates(app, book, firstDay)
    ReadHistory(app, book)
    if (book.rounds.isNotEmpty()) RoundsCard(app, book)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookDates(app: App, book: Book, firstDay: LocalDate?) {
    val scope = rememberCoroutineScope()
    var pick by remember { mutableStateOf<Int?>(null) }
    val started = book.startedAt?.let(::toDay) ?: firstDay
    val finished = book.finishedAt?.takeIf { book.status == ReadStatus.Finished }?.let(::toDay)
    SettingsGroup(tr("Даты")) {
        Column(Modifier.padding(vertical = 6.dp)) {
            DateLine(AppIcons.Plus, tr("Добавлена"), dayLabel(toDay(book.addedAt)), false, null)
            DateLine(AppIcons.Play, tr("Начата"), started?.let(::dayLabel) ?: tr("Выбрать"), book.startedAt != null) { pick = 0 }
            if (book.status == ReadStatus.Finished) DateLine(AppIcons.Check, tr("Прочитана"), finished?.let(::dayLabel) ?: tr("Выбрать"), false) { pick = 1 }
        }
    }
    val which = pick
    if (which != null) {
        val initial = (if (which == 0) started else finished) ?: LocalDate.now()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pick = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { utc ->
                        val day = Instant.ofEpochMilli(utc).atZone(ZoneId.of("UTC")).toLocalDate().coerceAtMost(LocalDate.now())
                        scope.launch {
                            if (which == 0) app.library.setDates(book.id, toMs(day), book.finishedAt)
                            else app.library.setDates(book.id, book.startedAt, toMs(day))
                        }
                    }
                    pick = null
                }) { ActionLabel(tr("Готово"), AppColors.Accent) }
            },
            dismissButton = {
                Row {
                    if (which == 0 && book.startedAt != null) {
                        TextButton(onClick = {
                            scope.launch { app.library.setDates(book.id, null, book.finishedAt) }
                            pick = null
                        }) { ActionLabel(tr("Как было"), AppColors.Muted) }
                    }
                    TextButton(onClick = { pick = null }) { ActionLabel(tr("Отмена"), AppColors.Muted) }
                }
            },
        ) { DatePicker(state) }
    }
}

@Composable
private fun DateLine(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, edited: Boolean, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingIcon(icon)
        Text(label, color = AppColors.Text, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
        if (edited) Icon(AppIcons.Pencil, null, tint = AppColors.Faint, modifier = Modifier.size(13.dp))
        if (onClick != null) QuickChip(value, onClick) else Text(value, color = AppColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(end = 12.dp))
    }
}

private class LogDay(val day: LocalDate, val entry: DayEntry, val manual: DayEntry?)

@Composable
private fun ReadHistory(app: App, book: Book) {
    val days by app.stats.days.collectAsStateWithLifecycle()
    val manual by app.stats.manual.collectAsStateWithLifecycle()
    val allNotes by app.notes.notes.collectAsStateWithLifecycle()
    val since = book.roundSince
    val list = remember(days, manual, book.statsKey, since) {
        days.mapNotNull { (d, b) ->
            if (since != null && d < since) return@mapNotNull null
            val e = b[book.statsKey] ?: return@mapNotNull null
            val day = runCatching { LocalDate.parse(d) }.getOrNull() ?: return@mapNotNull null
            LogDay(day, e, manual[d]?.get(book.statsKey)?.takeIf { it.ms > 0 || it.pages > 0 })
        }.sortedByDescending { it.day }
    }
    var edit by remember { mutableStateOf<LogDay?>(null) }
    var adding by remember { mutableStateOf<LocalDate?>(null) }
    var dropping by remember { mutableStateOf<LogDay?>(null) }
    val byDay = remember(list) { list.associateBy { it.day } }
    val today = LocalDate.now()
    val first = remember(list) { list.minOfOrNull { it.day }?.let { java.time.YearMonth.from(it) } ?: java.time.YearMonth.from(today) }
    val last = java.time.YearMonth.from(today)
    var month by remember(book.id) { mutableStateOf(list.firstOrNull()?.day?.let { java.time.YearMonth.from(it) } ?: last) }
    var picked by remember(book.id) { mutableStateOf(list.firstOrNull()?.day ?: today) }
    TabbedFrame(tr("История чтения"), icon = AppIcons.Calendar, inset = false) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AddReadCard { adding = picked }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val canBack = month > first
                val canNext = month < last
                Box(Modifier.size(40.dp).liveClick(CircleShape, sound = FeedbackSound.Segment, pressedScale = 0.88f, enabled = canBack) { month = month.minusMonths(1) }, contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Chevron, tr("Назад"), tint = if (canBack) AppColors.Accent else AppColors.Faint.copy(alpha = 0.4f), modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = 180f })
                }
                androidx.compose.animation.AnimatedContent(
                    month,
                    transitionSpec = { androidx.compose.animation.fadeIn(Motion.tween(200)) togetherWith androidx.compose.animation.fadeOut(Motion.tween(140)) },
                    modifier = Modifier.weight(1f),
                    label = "log-month",
                ) { m ->
                    Text(monthTitle(m), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.fillMaxWidth())
                }
                Box(Modifier.size(40.dp).liveClick(CircleShape, sound = FeedbackSound.Segment, pressedScale = 0.88f, enabled = canNext) { month = month.plusMonths(1) }, contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Chevron, tr("Дальше"), tint = if (canNext) AppColors.Accent else AppColors.Faint.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                }
            }
            androidx.compose.animation.AnimatedContent(
                month,
                transitionSpec = {
                    androidx.compose.animation.fadeIn(Motion.tween(240, 80)).togetherWith(androidx.compose.animation.fadeOut(Motion.fade(120))) using
                        androidx.compose.animation.SizeTransform(clip = false) { _, _ -> Motion.tween(320) }
                },
                label = "log-grid",
            ) { m -> MonthGrid(m, byDay, picked, today) { picked = it } }
            androidx.compose.animation.AnimatedContent(
                picked,
                transitionSpec = {
                    androidx.compose.animation.fadeIn(Motion.tween(240, 80)).togetherWith(androidx.compose.animation.fadeOut(Motion.fade(120))) using
                        androidx.compose.animation.SizeTransform(clip = false) { _, _ -> Motion.tween(320) }
                },
                label = "log-day",
            ) { day ->
                val sel = byDay[day]
                val dayNotes = remember(allNotes, day) { allNotes.filter { it.bookId == book.id && it.day == day }.sortedBy { it.createdAt } }
                DayCard(day, sel, dayNotes, onEdit = { sel?.let { edit = it } }, onDrop = { sel?.let { dropping = it } }, onAdd = { adding = day })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)) {
                Icon(AppIcons.Forward, tr("Меньше"), tint = AppColors.Faint, modifier = Modifier.padding(end = 2.dp).size(13.dp).graphicsLayer { rotationZ = 90f })
                listOf(0f, 0.3f, 0.52f, 0.78f, 1f).forEach { a -> Box(Modifier.size(10.dp).clip(appCorner(3)).background(if (a == 0f) AppColors.Line.copy(alpha = 0.7f) else AppColors.Accent.copy(alpha = a))) }
                Icon(AppIcons.Forward, tr("Больше"), tint = AppColors.Faint, modifier = Modifier.padding(start = 2.dp).size(13.dp).graphicsLayer { rotationZ = -90f })
            }
        }
    }
    edit?.let { d -> DayEditSheet(app, book, d) { edit = null } }
    adding?.let { start -> ManualReadSheet(app, book, start) { adding = null } }
    dropping?.let { d ->
        ConfirmSheet(
            title = tr("Удалить день?"),
            text = tr("Время и страницы за этот день уберутся из статистики книги и общих итогов."),
            confirm = tr("Удалить"),
            onConfirm = { app.stats.setDay(d.day, book.statsKey, 0, 0) },
            onDismiss = { dropping = null },
        )
    }
}

private val MonthNamesLog = listOf(tr("Январь"), tr("Февраль"), tr("Март"), tr("Апрель"), tr("Май"), tr("Июнь"), tr("Июль"), tr("Август"), tr("Сентябрь"), tr("Октябрь"), tr("Ноябрь"), tr("Декабрь"))

private fun monthTitle(m: java.time.YearMonth): String = MonthNamesLog[m.monthValue - 1] + " " + m.year

private val WeekNames = listOf(tr("пн"), tr("вт"), tr("ср"), tr("чт"), tr("пт"), tr("сб"), tr("вс"))

private fun weekday(d: LocalDate): String = listOf(tr("понедельник"), tr("вторник"), tr("среда"), tr("четверг"), tr("пятница"), tr("суббота"), tr("воскресенье"))[d.dayOfWeek.value - 1]

@Composable
private fun MonthGrid(month: java.time.YearMonth, byDay: Map<LocalDate, LogDay>, picked: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val lead = month.atDay(1).dayOfWeek.value - 1
    val total = month.lengthOfMonth()
    val maxMs = remember(byDay, month) { byDay.values.filter { java.time.YearMonth.from(it.day) == month }.maxOfOrNull { it.entry.ms }?.coerceAtLeast(60_000L) ?: 60_000L }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WeekNames.forEach { w -> Text(w, color = AppColors.Faint, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        val rows = (lead + total + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in 0 until 7) {
                    val n = r * 7 + c - lead + 1
                    if (n < 1 || n > total) {
                        Box(Modifier.weight(1f).aspectRatio(1f))
                        continue
                    }
                    val d = month.atDay(n)
                    val e = byDay[d]
                    val strong = e != null && (e.entry.ms >= 60_000 || e.entry.pages > 0)
                    val level = if (strong) (0.22f + 0.7f * (e!!.entry.ms.toFloat() / maxMs)).coerceIn(0.22f, 0.92f) else 0f
                    val sel = d == picked
                    val future = d > today
                    val shape = appCorner(10)
                    val fill by androidx.compose.animation.animateColorAsState(if (sel) AppColors.Accent else if (strong) AppColors.Accent.copy(alpha = level) else Color.Transparent, Motion.fade(220), label = "log-cell")
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .liveClick(shape, sound = FeedbackSound.Segment, pressedScale = 0.9f, enabled = !future) { onPick(d) }
                            .clip(shape)
                            .fieldSurface(shape)
                            .background(fill, shape)
                            .border(if (d == today && !sel) 1.5.dp else 0.dp, if (d == today && !sel) AppColors.Text.copy(alpha = 0.8f) else Color.Transparent, shape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$n", color = if (sel) Color.White else if (future) AppColors.Faint.copy(alpha = 0.5f) else AppColors.Text, fontSize = 13.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                            if (e != null && !strong) Box(Modifier.padding(top = 2.dp).size(4.dp).clip(CircleShape).background(if (sel) Color.White else AppColors.Faint))
                            if (e?.manual != null) Box(Modifier.padding(top = 2.dp).size(4.dp).clip(CircleShape).background(if (sel) Color.White else AppColors.Accent))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCard(day: LocalDate, d: LogDay?, notes: List<com.flerty.wikiflerty.data.Note>, onEdit: () -> Unit, onDrop: () -> Unit, onAdd: () -> Unit) {
    val shape = appCorner(16)
    Column(Modifier.fillMaxWidth().fieldSurface(shape).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(dayTitle(day), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(WeekNames[day.dayOfWeek.value - 1], color = AppColors.Faint, fontSize = 12.5.sp, maxLines = 1)
                Text("·", color = AppColors.Faint, fontSize = 12.5.sp)
                if (d != null) {
                    if (d.entry.pages > 0) {
                        Icon(AppIcons.Pages, null, tint = AppColors.Accent, modifier = Modifier.size(13.dp))
                        Text(tr("+{0} стр.", d.entry.pages), color = AppColors.Text, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
                        Text("·", color = AppColors.Faint, fontSize = 12.5.sp)
                    }
                    Icon(AppIcons.Clock, null, tint = AppColors.Accent, modifier = Modifier.size(13.dp))
                    Text(if (d.entry.ms >= 60_000) StatsCalc.duration(d.entry.ms) else tr("< 1 мин"), color = AppColors.Text, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
                    if (d.manual != null) Icon(AppIcons.Pencil, tr("Добавлено вручную"), tint = AppColors.Faint, modifier = Modifier.padding(start = 2.dp).size(11.dp))
                } else {
                    Text(tr("Не читал"), color = AppColors.Faint, fontSize = 12.5.sp, maxLines = 1)
                }
            }
        }
        if (notes.isNotEmpty()) {
            var all by remember(day) { mutableStateOf(false) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                notes.take(3).forEach { n -> key(n.id) { DayNote(n) } }
                if (notes.size > 3) {
                    val shape = appCorner(12)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 40.dp).liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.97f) { all = true }.fieldSurface(shape).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(AppIcons.Note, null, tint = AppColors.Accent, modifier = Modifier.size(15.dp))
                        Text(tr("Все заметки дня"), color = AppColors.Text, fontSize = 13.5.sp, maxLines = 1, modifier = Modifier.weight(1f))
                        Box(Modifier.clip(CircleShape).background(AppColors.AccentTint).padding(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("${notes.size}", color = AppColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Icon(AppIcons.Chevron, null, tint = AppColors.Muted, modifier = Modifier.size(15.dp))
                    }
                }
            }
            if (all) AppSheet({ all = false }, title = dayTitle(day)) {
                notes.forEach { n -> key(n.id) { DayNote(n) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (d != null) {
                DayButton(tr("Изменить"), AppIcons.Pencil, AppColors.Text, AppColors.PanelBorder, Modifier.weight(1f), onEdit)
                DayButton(tr("Удалить"), AppIcons.Trash, AppColors.Bad, AppColors.Bad.copy(alpha = 0.5f), Modifier.weight(1f), onDrop)
            } else {
                DayButton(tr("Добавить чтение"), AppIcons.Plus, AppColors.Accent, AppColors.Accent.copy(alpha = 0.45f), Modifier.weight(1f), onAdd)
            }
        }
    }
}

@Composable
private fun DayNote(n: com.flerty.wikiflerty.data.Note) {
    val bar = Color(n.color.toInt()).copy(alpha = 0.85f)
    Row(Modifier.fillMaxWidth()) {
        Column(
            Modifier.weight(1f).drawBehind {
                val w = 3.dp.toPx()
                drawRoundRect(bar, size = androidx.compose.ui.geometry.Size(w, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 2, w / 2))
            }.padding(start = 13.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (n.text.isNotBlank()) FoldText("«" + n.text.trim().replace(Regex("\\s+"), " ") + "»", AppColors.Text, 13.5.sp, 19.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
            if (n.note.isNotBlank()) FoldText(n.note.trim(), AppColors.Muted, 12.5.sp, 17.sp)
        }
    }
}

@Composable
private fun DayButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, edge: Color, modifier: Modifier, onClick: () -> Unit) {
    val shape = appCorner(14)
    Row(
        modifier.heightIn(min = 44.dp).liveClick(shape, sound = FeedbackSound.Tap, pressedScale = 0.96f, onClick = onClick).border(1.dp, edge, shape).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(15.dp))
        Text(text, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AddReadCard(onClick: () -> Unit) {
    val shape = appCorner(16)
    Row(
        Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Add, pressedScale = 0.98f, onClick = onClick)
            .background(AppColors.AccentTint, shape)
            .border(1.dp, AppColors.Accent.copy(alpha = 0.4f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(AppIcons.Plus, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
        Column(Modifier.weight(1f)) {
            FitText(tr("Добавить чтение вручную"), AppColors.Accent, 14.sp, weight = FontWeight.Bold)
            FitText(tr("Если читал в другом месте"), AppColors.Muted, 12.sp)
        }
    }
}

@Composable
private fun LogRow(d: LogDay, onClick: () -> Unit) {
    val shape = appCorner(14)
    Row(
        Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .fieldSurface(shape)
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(dayTitle(d.day), color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (d.manual != null) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(AppColors.AccentSoft), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Pencil, tr("Добавлено вручную"), tint = AppColors.Accent, modifier = Modifier.size(11.dp))
            }
        }
        if (d.entry.pages > 0) SessionPill(AppIcons.Pages, tr("+{0} стр.", d.entry.pages))
        if (d.entry.ms >= 60_000) SessionPill(AppIcons.Clock, StatsCalc.duration(d.entry.ms))
    }
}

@Composable
private fun DayEditSheet(app: App, book: Book, d: LogDay, onDismiss: () -> Unit) {
    val maxMin = ((d.entry.ms + 59_999) / 60_000).toInt()
    var minutes by remember { mutableIntStateOf(maxMin) }
    var pages by remember { mutableIntStateOf(d.entry.pages) }
    var confirm by remember { mutableStateOf(false) }
    AppSheet(onDismiss, title = dayTitle(d.day)) {
        val close = sheetClose(onDismiss)
        SettingsGroup(null) {
            Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Stepper(tr("Минут"), AppIcons.Clock, minutes, 0..maxMin) { minutes = it }
                Stepper(tr("Страниц"), AppIcons.Pages, pages, 0..d.entry.pages) { pages = it }
            }
        }
        AppButton(tr("Сохранить"), primary = true, modifier = Modifier.fillMaxWidth()) {
            val ms = if (minutes == maxMin) d.entry.ms else minutes * 60_000L
            app.stats.setDay(d.day, book.statsKey, ms, pages)
            close()
        }
        Text(
            tr("Удалить день"),
            color = AppColors.Bad,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().liveClick(appCorner(8), sound = FeedbackSound.Close) { confirm = true }.padding(vertical = 8.dp),
        )
        if (confirm) {
            ConfirmSheet(
                title = tr("Удалить день?"),
                text = tr("Время и страницы за этот день уберутся из статистики книги и общих итогов."),
                confirm = tr("Удалить"),
                onConfirm = {
                    app.stats.setDay(d.day, book.statsKey, 0, 0)
                    onDismiss()
                },
                onDismiss = { confirm = false },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualReadSheet(app: App, book: Book, start: LocalDate = LocalDate.now(), onDismiss: () -> Unit) {
    var day by remember { mutableStateOf(start.coerceAtMost(LocalDate.now())) }
    var minutes by remember { mutableIntStateOf(30) }
    var pages by remember { mutableIntStateOf(0) }
    var pickDate by remember { mutableStateOf(false) }
    AppSheet(onDismiss, title = tr("Чтение вручную")) {
        val close = sheetClose(onDismiss)
        SettingsGroup(null) {
            Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Stepper(tr("Минут"), AppIcons.Clock, minutes, 0..720, step = 5) { minutes = it }
                Stepper(tr("Страниц"), AppIcons.Pages, pages, 0..3000) { pages = it }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingIcon(AppIcons.Calendar)
                    Text(tr("Когда"), color = AppColors.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    QuickChip(dayLabel(day)) { pickDate = true }
                }
            }
        }
        Text(tr("Отметится значком ✎ в истории"), color = AppColors.Faint, fontSize = 12.5.sp, modifier = Modifier.padding(horizontal = 4.dp))
        AppButton(tr("Добавить"), primary = true, modifier = Modifier.fillMaxWidth()) {
            if (minutes <= 0 && pages <= 0) return@AppButton
            app.stats.addManual(day, book.statsKey, minutes * 60_000L, pages)
            close()
        }
        if (pickDate) {
            val state = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli())
            DatePickerDialog(
                onDismissRequest = { pickDate = false },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { utc -> day = Instant.ofEpochMilli(utc).atZone(ZoneId.of("UTC")).toLocalDate().coerceAtMost(LocalDate.now()) }
                        pickDate = false
                    }) { ActionLabel(tr("Готово"), AppColors.Accent) }
                },
                dismissButton = { TextButton(onClick = { pickDate = false }) { ActionLabel(tr("Отмена"), AppColors.Muted) } },
            ) { DatePicker(state) }
        }
    }
}

@Composable
private fun RoundsCard(app: App, book: Book) {
    val days by app.stats.days.collectAsStateWithLifecycle()
    val now = remember(days, book.statsKey, book.roundSince) { StatsCalc.book(days, book.statsKey, book.roundSince) }
    val items = buildList {
        book.rounds.forEach { r -> add(RoundItem(r.startedAt?.let(::toDay), r.finishedAt?.let(::toDay), r.ms, r.pages, r.rating, false)) }
        add(RoundItem(book.startedAt?.let(::toDay) ?: now.firstDay, null, now.ms, now.pages, null, true))
    }
    TabbedFrame(tr("Прочтения"), icon = AppIcons.Undo) {
        Column(Modifier.padding(vertical = 10.dp)) {
            items.forEachIndexed { i, r -> RoundStep(i + 1, r, last = i == items.size - 1, total = items.size) }
        }
    }
}

private class RoundItem(val from: LocalDate?, val to: LocalDate?, val ms: Long, val pages: Int, val rating: Float?, val current: Boolean)

private val RoundNames = listOf(tr("Первое прочтение"), tr("Второе прочтение"), tr("Третье прочтение"), tr("Четвёртое прочтение"), tr("Пятое прочтение"))

private fun roundDate(d: LocalDate, year: Boolean): String =
    java.time.format.DateTimeFormatter.ofPattern(if (year) "d MMMM yyyy" else "d MMMM", com.flerty.wikiflerty.Lang.locale).format(d)

private fun roundRange(from: LocalDate?, to: LocalDate?, current: Boolean): String? {
    val thisYear = LocalDate.now().year
    if (current) return from?.let { tr("с {0}", roundDate(it, it.year != thisYear)) }
    if (from == null && to == null) return null
    if (from == null || to == null || from == to) return roundDate((from ?: to)!!, (from ?: to)!!.year != thisYear)
    val year = to.year != thisYear
    return if (from.year == to.year && from.month == to.month) {
        "${from.dayOfMonth} — " + roundDate(to, year)
    } else roundDate(from, from.year != to.year || year) + " — " + roundDate(to, year)
}

@Composable
private fun RoundStep(n: Int, r: RoundItem, last: Boolean, total: Int) {
    val title = when {
        r.current && total > 1 -> tr("Перечитываю")
        else -> RoundNames.getOrNull(n - 1) ?: tr("Прочтение №{0}", n)
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.width(34.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(34.dp).clip(CircleShape)
                    .then(if (r.current) Modifier.background(AppColors.Accent) else Modifier.background(AppColors.Line.copy(alpha = 0.5f)).border(1.dp, AppColors.PanelBorder, CircleShape)),
                contentAlignment = Alignment.Center,
            ) { Text("$n", color = if (r.current) AppColors.OnAccent else AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            if (!last) Box(Modifier.width(2.dp).weight(1f).background(AppColors.PanelBorder))
        }
        Column(Modifier.weight(1f).padding(top = 5.dp, bottom = if (last) 2.dp else 18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = if (r.current) AppColors.Accent else AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (r.current) Text(tr("сейчас"), color = AppColors.Accent, fontSize = 12.5.sp, maxLines = 1)
                r.rating?.let {
                    Icon(AppIcons.StarFilled, null, tint = AppColors.Warn, modifier = Modifier.size(14.dp))
                    Text(" " + (if (it % 1f == 0f) it.toInt().toString() else it.toString()), color = AppColors.Warn, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            roundRange(r.from, r.to, r.current)?.let { Text(it, color = AppColors.Faint, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            val speed = if (r.ms >= 60_000 && r.pages > 0) tr("{0} стр/ч", (r.pages / (r.ms / 3_600_000.0)).toInt()) else null
            val line = listOfNotNull(if (r.ms > 0) StatsCalc.duration(r.ms) else tr("ещё не читал"), speed).joinToString(" · ")
            Text(line, color = AppColors.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
