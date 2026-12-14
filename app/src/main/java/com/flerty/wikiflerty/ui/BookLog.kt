package com.flerty.wikiflerty.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
    SettingsGroup(null) {
        SettingSwitch(
            tr("Время только по таймеру"),
            prefs.timerOnly,
            hint = tr("Без запущенного таймера время и страницы не считаются"),
            icon = AppIcons.Timer,
        ) { v -> app.libraryPrefs.update { it.copy(timerOnly = v) } }
    }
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
    var adding by remember { mutableStateOf(false) }
    TabbedFrame(tr("История чтения"), icon = AppIcons.Calendar, inset = false) {
        Column(Modifier.animateContentSize(Motion.tween(320)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AddReadCard { adding = true }
            if (list.isEmpty()) {
                Text(tr("Здесь появятся дни, когда ты читал эту книгу"), color = AppColors.Faint, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
            Ribbon(list, key = { it.day }, preview = 5, maxHeight = 420.dp, spacing = 8.dp) { _, d ->
                LogRow(d) { edit = d }
            }
        }
    }
    edit?.let { d -> DayEditSheet(app, book, d) { edit = null } }
    if (adding) ManualReadSheet(app, book) { adding = false }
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
        HintNote(tr("Время можно только уменьшить — например, если забыл закрыть книгу. Чтобы добавить, используй «Добавить чтение вручную»."), AppIcons.Info)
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
private fun ManualReadSheet(app: App, book: Book, onDismiss: () -> Unit) {
    var day by remember { mutableStateOf(LocalDate.now()) }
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
    TabbedFrame(tr("Прочтения"), icon = AppIcons.Undo) {
        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            book.rounds.forEachIndexed { i, r ->
                RoundLine(tr("Прочтение №{0}", i + 1), r.startedAt?.let { dayLabel(toDay(it)) }, r.finishedAt?.let { dayLabel(toDay(it)) }, r.ms, r.pages, r.rating, false)
            }
            RoundLine(tr("Прочтение №{0}", book.rounds.size + 1), (book.startedAt?.let(::toDay) ?: now.firstDay)?.let(::dayLabel), null, now.ms, now.pages, null, true)
        }
    }
}

@Composable
private fun RoundLine(title: String, from: String?, to: String?, ms: Long, pages: Int, rating: Float?, current: Boolean) {
    val shape = appCorner(14)
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (current) Modifier.background(AppColors.AccentTint, shape).border(1.dp, AppColors.Accent.copy(alpha = 0.35f), shape) else Modifier.fieldSurface(shape))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = if (current) AppColors.Accent else AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.weight(1f))
            if (current) Text(tr("сейчас"), color = AppColors.Accent, fontSize = 12.sp, maxLines = 1)
            rating?.let { Text("★ " + (if (it % 1f == 0f) it.toInt().toString() else it.toString()), color = AppColors.Warn, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
        val dates = listOfNotNull(from, to).joinToString(" — ")
        val speed = if (ms >= 60_000 && pages > 0) tr("{0} стр/ч", (pages / (ms / 3_600_000.0)).toInt()) else null
        val line = listOfNotNull(dates.ifBlank { null }, if (ms > 0) StatsCalc.duration(ms) else null, speed).joinToString(" · ")
        if (line.isNotBlank()) Text(line, color = AppColors.Muted, fontSize = 12.5.sp, maxLines = 2)
    }
}
