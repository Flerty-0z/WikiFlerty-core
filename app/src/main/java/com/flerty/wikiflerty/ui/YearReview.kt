package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.ReadStatus
import com.flerty.wikiflerty.reader.RoundIconButton
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class YearData(
    val year: Int,
    val ms: Long,
    val pages: Int,
    val readingDays: Int,
    val daysInYear: Int,
    val finished: List<Book>,
    val months: List<Long>,
    val bestStreak: Int,
    val weekday: Int,
    val topBook: Book?,
    val topBookMs: Long,
    val author: String?,
    val authorCount: Int,
    val quote: String?,
    val quoteBook: String?,
    val words: Int,
    val notes: Int,
    val peer: String? = null,
    val readDates: Set<LocalDate> = emptySet(),
    val month: Int? = null,
    val genre: String? = null,
) {
    val monthly: Boolean get() = month != null
    val monthName: String get() = month?.let { MonthNames[it - 1] }.orEmpty()

    val hours: Int get() = (ms / 3_600_000).toInt()
    val minutes: Int get() = ((ms / 60_000) % 60).toInt()
    val bestMonth: Int get() = months.indices.maxByOrNull { months[it] } ?: 0
    val empty: Boolean get() = ms < 10 * 60_000L && finished.isEmpty()

    companion object {
        fun compute(app: App, year: Int, view: StatsView? = null, month: Int? = null): YearData {
            val zone = ZoneId.systemDefault()
            val days = view?.days ?: app.stats.days.value
            val books = view?.books ?: app.library.books.value
            val perDay = StatsCalc.perDay(days).filterKeys { it.year == year && (month == null || it.monthValue == month) }
            val ms = perDay.values.sumOf { it.ms }
            val pages = perDay.values.sumOf { it.pages }
            val months = MutableList(12) { 0L }
            val weekdays = MutableList(7) { 0L }
            perDay.forEach { (d, e) ->
                months[d.monthValue - 1] += e.ms
                weekdays[d.dayOfWeek.value - 1] += e.ms
            }
            val read = perDay.filterValues { it.ms >= 60_000 }.keys.sorted()
            var best = 0
            var run = 0
            var prev: LocalDate? = null
            read.forEach { d ->
                run = if (prev != null && prev!!.plusDays(1) == d) run + 1 else 1
                best = maxOf(best, run)
                prev = d
            }
            val first = if (month == null) LocalDate.of(year, 1, 1) else LocalDate.of(year, month, 1)
            val after = if (month == null) first.plusYears(1) else first.plusMonths(1)
            val start = first.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = after.atStartOfDay(zone).toInstant().toEpochMilli()
            val finished = books.filter { b -> b.finishes.any { it in start until end } }.sortedBy { b -> b.finishes.filter { it in start until end }.minOrNull() ?: 0L }
            val perBook = HashMap<String, Long>()
            days.forEach { (day, entries) ->
                val d = runCatching { LocalDate.parse(day) }.getOrNull() ?: return@forEach
                if (d.year != year || (month != null && d.monthValue != month)) return@forEach
                entries.forEach { (key, e) -> perBook[key] = (perBook[key] ?: 0L) + e.ms }
            }
            val top = perBook.maxByOrNull { it.value }
            val topBook = top?.let { t -> books.firstOrNull { it.statsKey == t.key } }
            val authorPick = finished.filter { it.author.isNotBlank() }.groupBy { it.author.trim() }.maxByOrNull { it.value.size }
                ?: books.filter { it.author.isNotBlank() && (perBook[it.statsKey] ?: 0L) > 0 }.groupBy { it.author.trim() }
                    .maxByOrNull { g -> g.value.sumOf { perBook[it.statsKey] ?: 0L } }
            val notes = if (view != null) emptyList() else app.notes.notes.value.filter { it.createdAt in start until end }
            val quoteNote = notes.filter { it.text.trim().length in 40..260 }.let { list ->
                if (list.isEmpty()) null else list[(year * 31 + (month ?: 0) + list.size) % list.size]
            }
            val words = if (view != null) 0 else app.dictionary.entries.value.count { it.createdAt in start until end }
            return YearData(
                year = year,
                ms = ms,
                pages = pages,
                readingDays = read.size,
                daysInYear = LocalDate.now().let { now ->
                    if (month == null) { if (now.year == year) now.dayOfYear else LocalDate.of(year, 12, 31).dayOfYear }
                    else if (now.year == year && now.monthValue == month) now.dayOfMonth else first.lengthOfMonth()
                },
                finished = finished,
                months = months,
                bestStreak = best,
                weekday = weekdays.indices.maxByOrNull { weekdays[it] } ?: 5,
                topBook = topBook,
                topBookMs = top?.value ?: 0L,
                author = authorPick?.key,
                authorCount = authorPick?.value?.size ?: 0,
                quote = quoteNote?.text?.trim()?.replace(Regex("\\s+"), " "),
                quoteBook = quoteNote?.let { n -> books.firstOrNull { it.id == n.bookId }?.title },
                words = words,
                notes = notes.size,
                peer = view?.owner?.let { com.flerty.wikiflerty.sync.Names.of(it) },
                readDates = read.toSet(),
                month = month,
                genre = finished.flatMap { com.flerty.wikiflerty.data.BookFacts.genres(it.facts) }.groupingBy { it }.eachCount()
                    .filter { it.value >= 2 || finished.size <= 2 }.maxByOrNull { it.value }?.key,
            )
        }
    }
}

private val MonthNames = listOf(tr("Январь"), tr("Февраль"), tr("Март"), tr("Апрель"), tr("Май"), tr("Июнь"), tr("Июль"), tr("Август"), tr("Сентябрь"), tr("Октябрь"), tr("Ноябрь"), tr("Декабрь"))
private val MonthLetters get() = java.text.DateFormatSymbols(com.flerty.wikiflerty.Lang.locale).months.take(12).map { it.take(1).uppercase(com.flerty.wikiflerty.Lang.locale) }
private val Weekdays = listOf(tr("понедельник"), tr("вторник"), tr("среда"), tr("четверг"), tr("пятница"), tr("суббота"), tr("воскресенье"))

@Composable
fun YearBanner(view: StatsView? = null, onOpen: () -> Unit) {
    val year = LocalDate.now().year
    val shape = appCorner(20)
    val accent = AppColors.Accent
    Box(
        Modifier
            .fillMaxWidth()
            .height(96.dp)
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onOpen)
            .clip(shape)
            .kitFrame(),
    ) {
        KitBackdrop(AppStyle.decor, AppStyle.base, accent, Modifier.matchParentSize(), animated = false)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(AppColors.Panel.copy(alpha = 0.92f), AppColors.Panel.copy(alpha = 0.35f)))))
        Row(Modifier.matchParentSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Итоги {0}", year), color = AppColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(if (view != null) tr("Год в книгах · {0}", com.flerty.wikiflerty.sync.Names.of(view.owner)) else tr("Твой год в книгах"), color = AppColors.Muted, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            Box(Modifier.size(46.dp).clip(androidx.compose.foundation.shape.CircleShape).accentHighlight(androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Play, tr("Смотреть"), tint = accentContent, modifier = Modifier.size(20.dp))
            }
        }
    }
}


private val MonthsIn = listOf(tr("Итоги января"), tr("Итоги февраля"), tr("Итоги марта"), tr("Итоги апреля"), tr("Итоги мая"), tr("Итоги июня"), tr("Итоги июля"), tr("Итоги августа"), tr("Итоги сентября"), tr("Итоги октября"), tr("Итоги ноября"), tr("Итоги декабря"))

@Composable
fun MonthBanner(month: java.time.YearMonth, onOpen: () -> Unit) {
    val shape = appCorner(20)
    val accent = AppColors.Accent
    Box(
        Modifier
            .fillMaxWidth()
            .height(80.dp)
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onOpen)
            .clip(shape)
            .kitFrame(),
    ) {
        KitBackdrop(AppStyle.decor, AppStyle.base, accent, Modifier.matchParentSize(), animated = false)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(AppColors.Panel.copy(alpha = 0.94f), AppColors.Panel.copy(alpha = 0.45f)))))
        Row(Modifier.matchParentSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(MonthsIn[month.monthValue - 1], color = AppColors.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(tr("Книги, время и лучший день"), color = AppColors.Muted, fontSize = 12.5.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).accentHighlight(androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Play, tr("Смотреть"), tint = accentContent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun YearReviewDialog(view: StatsView? = null, month: java.time.YearMonth? = null, onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val year = month?.year ?: LocalDate.now().year
    val data by produceState<YearData?>(null) { value = withContext(Dispatchers.Default) { YearData.compute(app, year, view, month?.monthValue) } }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        KeepHostBars()
        val d = data
        Box(Modifier.fillMaxSize().background(AppColors.Background)) {
            KitBackdrop(AppStyle.decor, AppStyle.base, AppColors.Accent, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(AppColors.Background.copy(alpha = 0.25f), AppColors.Background.copy(alpha = 0.7f), AppColors.Background.copy(alpha = 0.9f)))))
            if (d != null) YearStories(d, onDismiss)
        }
    }
}

@Composable
private fun YearStories(data: YearData, onClose: () -> Unit) {
    val pages = remember(data) {
        buildList {
            add(0)
            if (!data.empty) {
                add(1)
                if (data.finished.isNotEmpty()) add(2)
                if (!data.monthly) add(3)
                add(4)
                if (data.topBook != null) add(5)
                if (data.quote != null || data.words > 0) add(6)
            }
            add(7)
        }
    }
    var index by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    val feedback = LocalFeedback.current
    val shownOnce = remember { booleanArrayOf(false) }
    LaunchedEffect(index) {
        if (shownOnce[0]) feedback?.play(if (pages[index] == 7) FeedbackSound.YearFinale else FeedbackSound.YearSwipe)
        else if (pages[index] != 7) feedback?.play(FeedbackSound.YearSwipe, rate = 0.9f)
        shownOnce[0] = true
    }
    val progress = remember { Animatable(0f) }
    val last = index == pages.lastIndex
    LaunchedEffect(index, paused) {
        if (paused) return@LaunchedEffect
        if (last) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        progress.animateTo(1f, tween(((1f - progress.value) * 6500).toInt().coerceAtLeast(1), easing = LinearEasing))
        progress.snapTo(0f)
        index = (index + 1).coerceAtMost(pages.lastIndex)
    }
    val scope = rememberCoroutineScope()
    fun go(delta: Int) {
        val next = (index + delta).coerceIn(0, pages.lastIndex)
        if (next == index && delta < 0) {
            scope.launch { progress.snapTo(0f) }
            return
        }
        scope.launch { progress.snapTo(0f) }
        index = next
    }
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(pages) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = System.currentTimeMillis()
                    paused = true
                    val up = waitForUpOrCancellation()
                    paused = false
                    if (up != null && System.currentTimeMillis() - start < 300) {
                        if (down.position.x < size.width * 0.33f) go(-1) else if (!last) go(1)
                    }
                }
            },
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    pages.indices.forEach { i ->
                        val fill = when {
                            i < index -> 1f
                            i == index -> progress.value
                            else -> 0f
                        }
                        Box(Modifier.weight(1f).height(3.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp)).background(AppColors.Text.copy(alpha = 0.22f))) {
                            Box(Modifier.fillMaxWidth(fill).height(3.dp).background(AppColors.Accent))
                        }
                    }
                }
                RoundIconButton(AppIcons.Close, tr("Закрыть"), sound = FeedbackSound.Close, onClick = onClose)
            }
            AnimatedContent(
                targetState = pages[index],
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    (fadeIn(Motion.fade(320)) + scaleIn(Motion.tween(420), initialScale = 0.94f)) togetherWith (fadeOut(Motion.fade(200)) + scaleOut(Motion.tween(260), targetScale = 1.04f))
                },
                label = "year-page",
            ) { page ->
                Box(Modifier.fillMaxSize().padding(horizontal = 26.dp), contentAlignment = Alignment.Center) {
                    when (page) {
                        0 -> IntroPage(data)
                        1 -> TimePage(data)
                        2 -> BooksPage(data)
                        3 -> MonthsPage(data)
                        4 -> StreakPage(data)
                        5 -> TopBookPage(data)
                        6 -> QuotePage(data)
                        else -> SummaryPage(data)
                    }
                }
            }
        }
    }
}

private val RiseNotes = floatArrayOf(1f, 1.125f, 1.25f, 1.5f, 1.6875f, 2f)

@Composable
private fun Rise(delayMs: Int, content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    val feedback = LocalFeedback.current
    LaunchedEffect(Unit) {
        delay(Motion.ms(delayMs).toLong())
        if (delayMs > 0) feedback?.play(FeedbackSound.YearRise, rate = RiseNotes[(delayMs / 180).coerceIn(0, RiseNotes.size - 1)])
        a.animateTo(1f, tween(Motion.ms(620).coerceAtLeast(1), easing = FastOutSlowInEasing))
    }
    Box(Modifier.graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 40.dp.toPx()
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
    }) { content() }
}

@Composable
private fun Label(text: String) = Text(text.uppercase(), color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, textAlign = TextAlign.Center)

@Composable
private fun Big(value: Int, suffix: String = "") {
    val shown = animatedCount(value)
    val feedback = LocalFeedback.current
    val n = value.coerceIn(0, 14)
    val played = remember { intArrayOf(0) }
    LaunchedEffect(shown) {
        if (n == 0 || value <= 0) return@LaunchedEffect
        val step = (shown.toLong() * n / value).toInt()
        if (step > played[0]) {
            played[0] = step
            feedback?.play(FeedbackSound.Tick, rate = 0.85f + 0.6f * step / n)
        }
    }
    Text("$shown$suffix", color = AppColors.Text, fontSize = 76.sp, lineHeight = 80.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 1)
}

@Composable
private fun Caption(text: String, size: Int = 17) = Text(text, color = AppColors.Muted, fontSize = size.sp, lineHeight = (size * 1.35f).sp, textAlign = TextAlign.Center)

@Composable
private fun IntroPage(data: YearData) {
    val covers = remember(data) { (data.finished.takeLast(3).ifEmpty { listOfNotNull(data.topBook) }) }
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(Motion.ms(250).toLong())
        open.animateTo(1f, tween(Motion.ms(900).coerceAtLeast(1), easing = FastOutSlowInEasing))
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Rise(0) { Caption(data.peer ?: tr("Твой"), 22) }
        Box(Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.Center) {
            val n = covers.size
            covers.forEachIndexed { i, b ->
                val off = i - (n - 1) / 2f
                Box(
                    Modifier.graphicsLayer {
                        val o = open.value
                        translationX = off * 62.dp.toPx() * o
                        translationY = kotlin.math.abs(off) * 14.dp.toPx() * o
                        rotationZ = off * 12f * o
                        alpha = 0.85f * o
                    },
                ) { BookCover(b.id, 104.dp, title = b.title) }
            }
            if (n > 0) {
                val veil = AppColors.Background
                Box(Modifier.matchParentSize().drawBehind {
                    drawRect(Brush.radialGradient(0f to veil.copy(alpha = 0.72f), 0.55f to veil.copy(alpha = 0.4f), 1f to Color.Transparent, center = center, radius = size.minDimension * 0.62f))
                })
            }
            Rise(200) {
                if (data.monthly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(data.monthName, color = AppColors.Accent, fontSize = 58.sp, lineHeight = 62.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                        Text("${data.year}", color = AppColors.Muted, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    val y = animatedCount(data.year)
                    Text("$y", color = AppColors.Accent, fontSize = 96.sp, lineHeight = 100.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        val emptyText = remember(data.year) {
            val now = java.time.LocalDate.now()
            when {
                data.peer != null -> tr("Пока здесь пусто.")
                now.year != data.year -> tr("В этом году книг не было.")
                now.monthValue <= 2 -> tr("Год только начинается. Почитай — и здесь появится твоя история.")
                now.monthValue >= 11 -> tr("До конца года ещё есть время. Открой книгу — и здесь появится твоя история.")
                else -> tr("Пока здесь пусто. Почитай — и здесь появится твоя история.")
            }
        }
        Rise(450) { Caption(if (data.empty) (if (data.monthly) tr("В этом месяце книг не было.") else emptyText) else if (data.monthly) tr("месяц в книгах") else tr("год в книгах"), 20) }
    }
}

@Composable
private fun TimePage(data: YearData) {
    val total = data.daysInYear.coerceIn(1, 366)
    val lit = remember(data) { data.readDates.filter { it.year == data.year }.map { if (data.monthly) it.dayOfMonth - 1 else it.dayOfYear - 1 }.toSet() }
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(Motion.ms(450).toLong())
        sweep.animateTo(1f, tween(Motion.ms(1400).coerceAtLeast(1), easing = LinearEasing))
    }
    val accent = AppColors.Accent
    val off = AppColors.Text.copy(alpha = 0.1f)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Rise(0) { Label(tr("Дни чтения")) }
        Rise(150) {
            Row(verticalAlignment = Alignment.Bottom) {
                Big(data.readingDays)
                Text(" " + tr("из {0}", total), color = AppColors.Muted, fontSize = 24.sp, modifier = Modifier.padding(bottom = 14.dp))
            }
        }
        Rise(300) {
            val cols = if (data.monthly) 7 else 21
            val rows = (total + cols - 1) / cols
            val wide = if (data.monthly) 240f else 300f
            Canvas(Modifier.width(wide.dp).height((rows * wide / cols).dp)) {
                val cell = size.width / cols
                val gap = cell * 0.22f
                val shown = sweep.value * total
                for (i in 0 until total) {
                    val x = (i % cols) * cell
                    val y = (i / cols) * cell
                    val on = i in lit && i < shown
                    drawRoundRect(if (on) accent else off, Offset(x + gap / 2f, y + gap / 2f), Size(cell - gap, cell - gap), CornerRadius(cell * 0.22f))
                }
            }
        }
        Rise(600) { Caption(tr("{0} ч {1} мин · {2} стр.", data.hours, data.minutes, data.pages), 15) }
    }
}

@Composable
private fun BooksPage(data: YearData) {
    val shown = data.finished.takeLast(5)
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(Motion.ms(300).toLong())
        open.animateTo(1f, tween(Motion.ms(800).coerceAtLeast(1), easing = FastOutSlowInEasing))
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Rise(0) { Label(tr("Прочитано")) }
        Box(Modifier.fillMaxWidth().height(250.dp), contentAlignment = Alignment.Center) {
            val n = shown.size
            shown.forEachIndexed { i, b ->
                val off = i - (n - 1) / 2f
                Box(
                    Modifier.graphicsLayer {
                        val o = open.value
                        translationX = off * 54.dp.toPx() * o
                        translationY = kotlin.math.abs(off) * 14.dp.toPx() * o
                        rotationZ = off * 13f * o
                        alpha = o.coerceAtLeast(if (i == n - 1) 1f else 0f)
                    },
                ) { BookCover(b.id, 118.dp, title = b.title) }
            }
            Rise(700) {
                Box(Modifier.offset(x = 92.dp, y = (-92).dp).size(62.dp).clip(androidx.compose.foundation.shape.CircleShape).background(AppColors.Accent), contentAlignment = Alignment.Center) {
                    Text("${animatedCount(data.finished.size)}", color = AppColors.OnAccent, fontSize = 30.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        Rise(500) { Caption(if (data.monthly) tr("{0} за месяц", StatsCalc.plural(data.finished.size, tr("книга"), tr("книги"), tr("книг"))) else tr("{0} за год", StatsCalc.plural(data.finished.size, tr("книга"), tr("книги"), tr("книг"))), 18) }
        data.genre?.let { g ->
            Rise(650) { Caption(tr("Любимый жанр — {0}", g), 15) }
        }
        if (data.monthly) {
            Rise(800) {
                Column(Modifier.widthIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    data.finished.takeLast(5).forEach { b ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(b.title, color = AppColors.Text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            b.rating?.let { r -> Text("★ " + (if (r % 1f == 0f) r.toInt().toString() else r.toString()), color = AppColors.Warn, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthsPage(data: YearData) {
    val top = remember(data) { data.months.indices.filter { data.months[it] > 0 }.sortedByDescending { data.months[it] }.take(3) }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(Motion.ms(300).toLong())
        grow.animateTo(1f, tween(Motion.ms(1000).coerceAtLeast(1), easing = FastOutSlowInEasing))
    }
    val order = listOf(1, 0, 2)
    val heights = listOf(170, 120, 80)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Rise(0) { Label(tr("Лучшие месяцы")) }
        Rise(150) { Text(MonthNames[data.bestMonth], color = AppColors.Text, fontSize = 40.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center) }
        Row(Modifier.padding(top = 18.dp).height(250.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
            order.forEach { place ->
                val m = top.getOrNull(place)
                val first = place == 0
                Column(Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Rise(500 + place * 150) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(m?.let { MonthNames[it] } ?: "—", color = if (first) AppColors.Text else AppColors.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            if (m != null) Text(StatsCalc.duration(data.months[m]), color = AppColors.Faint, fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((heights[place] * grow.value).dp.coerceAtLeast(1.dp))
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(if (first) AppColors.Accent.copy(alpha = 0.28f) else AppColors.Text.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Text("${place + 1}", color = if (first) AppColors.Accent else AppColors.Muted, fontSize = 30.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 8.dp).graphicsLayer { alpha = grow.value })
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakPage(data: YearData) {
    val target = (data.bestStreak / 30f).coerceIn(0.18f, 1f)
    val fill = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(Motion.ms(350).toLong())
        fill.animateTo(target, tween(Motion.ms(1300).coerceAtLeast(1), easing = FastOutSlowInEasing))
    }
    val accent = AppColors.Accent
    val warm = Color(0xFFF0A06A)
    val tube = AppColors.Text.copy(alpha = 0.08f)
    val tick = AppColors.Text.copy(alpha = 0.22f)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Rise(0) { Label(tr("Лучшая серия")) }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            Rise(120) {
                Canvas(Modifier.size(width = 54.dp, height = 260.dp)) {
                    val w = size.width
                    val h = size.height
                    val r = w / 2f
                    drawRoundRect(tube, Offset.Zero, size, CornerRadius(r))
                    val fh = h * fill.value
                    drawRoundRect(Brush.verticalGradient(listOf(warm, accent), startY = h - fh, endY = h), Offset(0f, h - fh), Size(w, fh), CornerRadius(r))
                    for (k in 1 until 10) {
                        val y = h * k / 10f
                        drawLine(tick, Offset(0f, y), Offset(w * 0.3f, y), 1.5.dp.toPx())
                    }
                }
            }
            Column {
                Rise(250) { Big(data.bestStreak) }
                Rise(350) { Caption(StatsCalc.plural(data.bestStreak, tr("день подряд"), tr("дня подряд"), tr("дней подряд")), 18) }
                Spacer(Modifier.height(14.dp))
                Rise(700) { Caption(tr("любимый день — {0}", Weekdays[data.weekday]), 14) }
            }
        }
    }
}

@Composable
private fun TopBookPage(data: YearData) {
    val book = data.topBook ?: return
    val accent = AppColors.Accent
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Rise(0) { Label(if (data.monthly) tr("Книга месяца") else tr("Книга года")) }
        Rise(200) {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(260.dp).background(Brush.radialGradient(listOf(accent.copy(alpha = 0.4f), Color.Transparent))))
                BookCover(book.id, 150.dp, title = book.title)
                Rise(650) {
                    Box(
                        Modifier
                            .offset(x = 70.dp, y = (-100).dp)
                            .graphicsLayer { rotationZ = 8f }
                            .clip(appCorner(8))
                            .background(accent)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) { Text("№1", color = AppColors.OnAccent, fontSize = 14.sp, fontWeight = FontWeight.Black) }
                }
            }
        }
        Rise(450) { Text(book.title, color = AppColors.Text, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        Rise(600) { Caption(tr("{0} вместе", StatsCalc.duration(data.topBookMs)), 15) }
        if (data.author != null) {
            Spacer(Modifier.height(6.dp))
            Rise(850) { Label(tr("Любимый автор")) }
            Rise(1000) { Text(data.author, color = AppColors.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2) }
        }
    }
}

@Composable
private fun QuotePage(data: YearData) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (data.quote != null) {
            Rise(0) { Label(if (data.monthly) tr("Цитата месяца") else tr("Цитата года")) }
            Rise(200) {
                Column(
                    Modifier.widthIn(max = 420.dp).panelSurface(appCorner(20), elevation = 10.dp).padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("“", color = AppColors.Accent, fontSize = 48.sp, lineHeight = 30.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                    Text(data.quote, color = AppColors.Text, fontSize = 18.sp, lineHeight = 26.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
                    if (data.quoteBook != null) Text("— ${data.quoteBook}", color = AppColors.Muted, fontSize = 13.sp, maxLines = 2)
                }
            }
        }
        if (data.words > 0 || data.notes > 0) {
            Rise(700) {
                Caption(
                    listOfNotNull(
                        data.notes.takeIf { it > 0 }?.let { "$it ${StatsCalc.plural(it, tr("заметка"), tr("заметки"), tr("заметок"))}" },
                        data.words.takeIf { it > 0 }?.let { tr("{0} {1} в словаре", it, StatsCalc.plural(it, tr("слово"), tr("слова"), tr("слов"))) },
                    ).joinToString(" · "),
                    15,
                )
            }
        }
    }
}

@Composable
private fun SummaryPage(data: YearData) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Rise(0) {
            Box(
                Modifier
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    },
            ) { SummaryCard(data) }
        }
        if (data.peer == null && !data.monthly) {
            val months = remember(data) { data.readDates.map { it.monthValue }.distinct().sorted() }
            var openMonth by remember { mutableStateOf<java.time.YearMonth?>(null) }
            if (months.isNotEmpty()) Rise(250) {
                Row(Modifier.widthIn(max = 380.dp).fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                    months.forEach { m ->
                        val shape = appCorner(12)
                        Box(
                            Modifier.height(34.dp).liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.94f) { openMonth = java.time.YearMonth.of(data.year, m) }.fieldSurface(shape).padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(MonthNames[m - 1], color = AppColors.Text, fontSize = 13.sp, maxLines = 1) }
                    }
                }
            }
            openMonth?.let { ym -> YearReviewDialog(month = ym) { openMonth = null } }
        }
        if (data.peer == null) Rise(350) {
            AppButton(tr("Поделиться"), primary = true, modifier = Modifier.width(220.dp)) {
                scope.launch {
                    runCatching {
                        val bitmap = layer.toImageBitmap().asAndroidBitmap()
                        shareYear(context, bitmap, if (data.monthly) data.year * 100 + (data.month ?: 0) else data.year)
                    }.onFailure { Toast.makeText(context, tr("Не удалось поделиться"), Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(data: YearData) {
    val shape = appCorner(24)
    Box(Modifier.fillMaxWidth().clip(shape).kitFrame()) {
        KitBackdrop(AppStyle.decor, AppStyle.base, AppColors.Accent, Modifier.matchParentSize(), animated = false)
        Box(Modifier.matchParentSize().background(AppColors.Panel.copy(alpha = 0.72f)))
        Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(if (data.monthly) data.monthName else "${data.year}", color = AppColors.Accent, fontSize = if (data.monthly) 34.sp else 44.sp, lineHeight = 46.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                Spacer(Modifier.width(10.dp))
                Text(if (data.monthly) tr("мой месяц\nв книгах · {0}", data.year) else tr("мой год\nв книгах"), color = AppColors.Muted, fontSize = 13.sp, lineHeight = 15.sp, modifier = Modifier.padding(bottom = 6.dp))
            }
            val cells = listOf(
                Triple(AppIcons.Book, "${data.finished.size}", StatsCalc.plural(data.finished.size, tr("книга"), tr("книги"), tr("книг"))),
                Triple(AppIcons.Clock, if (data.minutes > 0) tr("{0} ч {1}", data.hours, data.minutes) else tr("{0} ч", data.hours), tr("чтения")),
                Triple(AppIcons.Pages, "${data.pages}", tr("страниц")),
                Triple(AppIcons.Fire, "${data.bestStreak}", tr("дней подряд")),
            )
            cells.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (icon, value, label) ->
                        Column(Modifier.weight(1f).fieldSurface(appCorner(14)).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(15.dp))
                                Text(label, color = AppColors.Faint, fontSize = 11.sp, maxLines = 1)
                            }
                            Text(value, color = AppColors.Text, fontSize = 22.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
            val covers = data.finished.takeLast(6)
            if (covers.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { covers.forEach { BookCover(it.id, 44.dp, title = it.title) } }
            }
            if (data.topBook != null) {
                Text(if (data.monthly) tr("Книга месяца · {0}", data.topBook.title) else tr("Книга года · {0}", data.topBook.title), color = AppColors.Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text("WikiFlerty", color = AppColors.Faint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        }
    }
}

private suspend fun shareYear(context: Context, bitmap: Bitmap, year: Int) {
    val uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "year-$year.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }
    val intent = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = ClipData.newRawUri("year", uri)
    context.startActivity(Intent.createChooser(intent, tr("Поделиться итогами")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
