package com.flerty.wikiflerty.ui

import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.positionInRoot
import com.flerty.wikiflerty.tr
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.graphics.Color

import androidx.compose.foundation.layout.Spacer

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.runtime.setValue

import androidx.compose.animation.togetherWith

import com.flerty.wikiflerty.data.Achievements

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.DayEntry
import com.flerty.wikiflerty.data.ReadStatus
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class BookStats(val ms: Long, val pages: Int, val days: Int, val firstDay: LocalDate?, val lastDay: LocalDate?) {
    val pagesPerHour: Double? get() = if (ms >= 5 * 60_000L && pages > 0) pages / (ms / 3_600_000.0) else null
}

object StatsCalc {
    private const val STREAK_MS = 60_000L

    fun perDay(days: Map<String, Map<String, DayEntry>>): Map<LocalDate, DayEntry> =
        days.mapNotNull { (day, books) ->
            runCatching { LocalDate.parse(day) }.getOrNull()?.let { it to books.values.fold(DayEntry()) { a, b -> a + b } }
        }.toMap()

    fun book(days: Map<String, Map<String, DayEntry>>, key: String, since: String? = null): BookStats {
        var ms = 0L
        var pages = 0
        val dates = mutableListOf<LocalDate>()
        days.forEach { (day, books) ->
            if (since != null && day < since) return@forEach
            val e = books[key] ?: return@forEach
            ms += e.ms
            pages += e.pages
            if (e.ms >= STREAK_MS) runCatching { LocalDate.parse(day) }.getOrNull()?.let { dates += it }
        }
        return BookStats(ms, pages, dates.size, dates.minOrNull(), dates.maxOrNull())
    }

    fun series(perDay: Map<LocalDate, DayEntry>, count: Int, today: LocalDate = LocalDate.now()): List<Long> =
        (count - 1 downTo 0).map { perDay[today.minusDays(it.toLong())]?.ms ?: 0L }

    fun sumSince(perDay: Map<LocalDate, DayEntry>, from: LocalDate): DayEntry =
        perDay.filterKeys { !it.isBefore(from) }.values.fold(DayEntry()) { a, b -> a + b }

    fun streaks(
        perDay: Map<LocalDate, DayEntry>,
        today: LocalDate = LocalDate.now(),
        minMs: Long = STREAK_MS,
        frozen: Set<LocalDate> = com.flerty.wikiflerty.data.StreakFreezeStore.frozen,
        minPages: Int = 0,
    ): Pair<Int, Int> {
        val read = perDay.filterValues { it.ms >= minMs && it.pages >= minPages }.keys.toSet()
        val ice = frozen.filter { !it.isAfter(today) }.toSet()
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        (read + ice).sorted().forEach { d ->
            val counts = if (d in read) 1 else 0
            run = if (prev != null && prev!!.plusDays(1) == d) run + counts else counts
            best = maxOf(best, run)
            prev = d
        }
        val start = if (today in read || today in ice) today else today.minusDays(1)
        return streakEnding(read, ice, start) to best
    }

    fun streakEnding(read: Set<LocalDate>, ice: Set<LocalDate>, end: LocalDate): Int {
        var day = end
        var current = 0
        while (day in read || day in ice) {
            if (day in read) current++
            day = day.minusDays(1)
        }
        return current
    }

    fun rescuable(perDay: Map<LocalDate, DayEntry>, today: LocalDate = LocalDate.now()): Int {
        val read = perDay.filterValues { it.ms >= STREAK_MS }.keys.toSet()
        val ice = com.flerty.wikiflerty.data.StreakFreezeStore.frozen
        val yesterday = today.minusDays(1)
        if (yesterday in read || yesterday in ice) return 0
        return streakEnding(read, ice, yesterday.minusDays(1))
    }

    fun duration(ms: Long): String {
        val minutes = ms / 60_000
        return when {
            ms <= 0 -> tr("0 мин")
            minutes < 1 -> tr("< 1 мин")
            minutes < 60 -> tr("{0} мин", minutes)
            minutes % 60 == 0L -> tr("{0} ч", minutes / 60)
            else -> tr("{0} ч {1} мин", minutes / 60, minutes % 60)
        }
    }

    fun days(n: Int): String = "$n " + plural(n, tr("день"), tr("дня"), tr("дней"))

    fun plural(n: Int, one: String, few: String, many: String): String = com.flerty.wikiflerty.Lang.plural(n, one, few, many)

    private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", com.flerty.wikiflerty.Lang.locale)
    fun date(d: LocalDate): String = dateFormat.format(d)
}

@Composable
fun StatsScreen(modifier: Modifier = Modifier) {
    var achievements by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(0) }
    val app = LocalContext.current.applicationContext as App
    val mainList = androidx.compose.foundation.lazy.rememberLazyListState()
    val statsServer = serverUp()
    androidx.compose.runtime.LaunchedEffect(statsServer) { if (!statsServer && achievements == 2) achievements = 0 }
    androidx.compose.animation.AnimatedContent(
        targetState = achievements,
        transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            (androidx.compose.animation.fadeIn(Motion.fade(220)) +
                androidx.compose.animation.slideInHorizontally(Motion.tween(280)) { dir * it / 5 })
                .togetherWith(
                    androidx.compose.animation.fadeOut(Motion.fade(160)) +
                        androidx.compose.animation.slideOutHorizontally(Motion.tween(240)) { -dir * it / 6 },
                )
        },
        label = "statsPage",
    ) { page ->
        when (page) {
            1 -> AchievementsPage(modifier) { achievements = 0 }
            2 -> StatsAccountPage(modifier) { achievements = 0 }
            else -> androidx.compose.runtime.CompositionLocalProvider(LocalOpenAccount provides { achievements = 2 }) { StatsMain(modifier, mainList) { achievements = 1 } }
        }
    }
}

val LocalOpenAccount = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
private fun StatsAccountPage(modifier: Modifier, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    val keep = androidx.compose.foundation.rememberScrollState()
    Column(
        modifier
            .fillMaxSize()
            .revealScroll(keep = keep)
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageBar(tr("Аккаунт"), onBack)
        ServerGate { AccountContent() }
    }
}

@Composable
private fun StatsMain(modifier: Modifier, list: androidx.compose.foundation.lazy.LazyListState, onAchievements: () -> Unit) {
    val windows = statsWindows(null, onAchievements)
    Box(modifier) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            windows.forEach { (key, content) -> revealItem(key = key) { content() } }
        }
        MedalFlash()
    }
}

@Composable
private fun MedalFlash() {
    val app = LocalContext.current.applicationContext as App
    val unlocked by app.achievements.unlocked.collectAsStateWithLifecycle()
    val newest = unlocked.maxByOrNull { it.value }
    val achievement = newest?.let { n -> Achievements.all.firstOrNull { it.id == n.key } }
    val trigger = rememberCelebration(newest?.value, enabled = achievement != null) { Celebrations.grew(it, "medal-flash", newest?.value ?: 0L) > 0 }
    val run = celebrationRun(trigger, 3200, 500, FeedbackSound.FxMedal)
    val p = run.value
    if (achievement == null || p >= 1f || trigger == 0) return
    var origin by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(
        Modifier.fillMaxSize().onGloballyPositioned {
            origin = it.positionInRoot()
            box = it.size
        },
    ) {
        val dim = (phase(p, 0f, 0.12f) - phase(p, 0.6f, 0.82f)).coerceAtLeast(0f)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f * dim)))
        val center = Offset(box.width / 2f, box.height * 0.38f)
        val fly = phase(p, 0.6f, 0.9f).let { it * it }
        val pos = center + Offset(0f, -box.height * 0.06f * fly)
        val target = pos
        val rays = (phase(p, 0.04f, 0.2f) - phase(p, 0.58f, 0.7f)).coerceAtLeast(0f)
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            if (rays > 0f) {
                rotate(p * 140f, center) {
                    for (i in 0 until 12) {
                        rotate(i * 30f, center) {
                            val len = size.minDimension * 0.5f * rays
                            val path = androidx.compose.ui.graphics.Path().apply {
                                moveTo(center.x, center.y)
                                lineTo(center.x - 16.dp.toPx(), center.y - len)
                                lineTo(center.x + 16.dp.toPx(), center.y - len)
                                close()
                            }
                            drawPath(path, if (i % 2 == 0) CelebrateGold.copy(alpha = 0.32f * rays) else Color.White.copy(alpha = 0.14f * rays))
                        }
                    }
                }
            }
            val land = phase(p, 0.82f, 1f)
            if (land > 0f && land < 1f) {
                for (i in 0 until 14) {
                    val a = i / 14f * 2f * Math.PI.toFloat()
                    val d = (18f + 50f * land) * density.density
                    drawStar(Offset(target.x + kotlin.math.cos(a) * d, target.y + kotlin.math.sin(a) * d), 5.dp.toPx(), (if (i % 2 == 0) CelebrateGold else Color.White).copy(alpha = 1f - land), land * 3f)
                }
            }
        }
        val pop = phase(p, 0f, 0.16f)
        val scale = GrowEasing.transform(pop) * (1f - 0.85f * fly)
        if (fly < 1f) {
            val size = 120.dp
            val half = with(density) { (size / 2).toPx() }
            Box(
                Modifier
                    .offset { androidx.compose.ui.unit.IntOffset((pos.x - half).toInt(), (pos.y - half).toInt()) }
                    .size(size)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - phase(p, 0.7f, 0.9f)
                    },
                contentAlignment = Alignment.Center,
            ) { AchievementMedal(achievement, true, 1f, size, glow = true) }
        }
        val label = (phase(p, 0.14f, 0.24f) - phase(p, 0.52f, 0.62f)).coerceAtLeast(0f)
        if (label > 0f) {
            Column(
                Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(0, (center.y + with(density) { 84.dp.toPx() }).toInt()) }
                    .fillMaxWidth()
                    .graphicsLayer { alpha = label },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.clip(CircleShape).background(AppColors.Panel).border(1.5.dp, CelebrateGold, CircleShape).padding(horizontal = 16.dp, vertical = 7.dp)) {
                    Text(tr("Новое достижение"), color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Text(achievement.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp))
            }
        }
    }
}

@Composable
fun statsWindows(view: StatsView?, onAchievements: () -> Unit): List<Pair<String, @Composable () -> Unit>> {
    val app = LocalContext.current.applicationContext as App
    val ownDays by app.stats.days.collectAsStateWithLifecycle()
    val ownBooks by app.library.books.collectAsStateWithLifecycle()
    val prefs by app.libraryPrefs.prefs.collectAsStateWithLifecycle()
    val ownFreezes by app.streakFreeze.freezes.collectAsStateWithLifecycle()
    val ownUnlocked by app.achievements.unlocked.collectAsStateWithLifecycle()
    val days = view?.days ?: ownDays
    val books = view?.books ?: ownBooks
    val freezes = view?.freezes ?: ownFreezes
    val unlocked = view?.unlocked ?: ownUnlocked
    val dailyGoal = view?.dailyGoal ?: prefs.dailyGoalMinutes
    val dailyPages = view?.dailyPages ?: prefs.dailyGoalPages
    val yearGoal = view?.yearGoal ?: prefs.yearGoalBooks
    val yearPages = view?.yearPages ?: prefs.yearGoalPages
    val shows: (String) -> Boolean = { view?.shows(it) ?: true }
    val today = LocalDate.now()
    val perDay = remember(days) { StatsCalc.perDay(days) }
    val top by produceState(emptyList<Pair<Book, BookStats>>(), days, books) {
        value = withContext(Dispatchers.Default) {
            books.map { it to StatsCalc.book(days, it.statsKey) }.filter { it.second.ms >= 60_000 }.sortedByDescending { it.second.ms }.take(5)
        }
    }
    val yearStart = today.withDayOfYear(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    val finishedThisYear = remember(books, yearStart) { books.sumOf { b -> b.finishes.count { it >= yearStart } } }
    val frozen = remember(freezes) { com.flerty.wikiflerty.data.StreakFreezeStore.days(freezes) }
    val best = remember(perDay, frozen) { StatsCalc.streaks(perDay, today, frozen = frozen).second }
    val total = remember(perDay) { perDay.values.fold(DayEntry()) { a, b -> a + b } }
    val readingDays = remember(perDay) { perDay.values.count { it.ms >= 60_000 } }
    var yearOpen by remember { mutableStateOf(false) }
    if (yearOpen) YearReviewDialog(view) { yearOpen = false }
    var monthOpen by remember { mutableStateOf(false) }
    val lastMonth = remember(today) { java.time.YearMonth.from(today).minusMonths(1) }
    if (monthOpen) YearReviewDialog(view, month = lastMonth) { monthOpen = false }
    val pagesThisYear = remember(perDay, today.year) { perDay.filterKeys { it.year == today.year }.values.sumOf { it.pages } }
    val shelfIds = remember(books, yearStart) { books.filter { it.status == ReadStatus.Finished && (it.finishedAt ?: 0) >= yearStart }.sortedBy { it.finishedAt ?: 0 }.map { it.id } }

    return buildList {
        if (view == null && AppStyle.bottomNav) add("account" to @Composable { ServerGate { AccountCard() } })
        if (perDay.values.none { it.ms > 0 } && view == null) {
            add("empty" to @Composable {
                Text(
                    tr("Почитай немного — статистика появится сама."),
                    color = AppColors.Muted,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            })
        }
        if ((view == null || shows(StatsView.YEAR)) && perDay.keys.any { java.time.YearMonth.from(it) == lastMonth }) add("month" to @Composable { MonthBanner(lastMonth) { monthOpen = true } })
        if (shows(StatsView.YEAR) && perDay.keys.any { it.year == today.year }) add("year" to @Composable { YearBanner(view) { yearOpen = true } })
        if (shows(StatsView.GOALS)) add("goals" to @Composable {
            val todayEntry = perDay[today]
            val reached = dailyGoal > 0 && (if (dailyPages) (todayEntry?.pages ?: 0) >= dailyGoal else (todayEntry?.ms ?: 0L) / 60_000L >= dailyGoal)
            val goalTrigger = rememberCelebration("goal-$today", enabled = view == null && reached) { Celebrations.claim(it, "goal-day-$today") }
            val goalRun = celebrationRun(goalTrigger, 2800, 450, FeedbackSound.FxGoal)
            val yearAdded = rememberCelebration("year-$finishedThisYear", enabled = view == null) { Celebrations.grew(it, "year-goal-${today.year}", finishedThisYear.toLong()) > 0 }
            val yearRun = celebrationRun(yearAdded, 2200, 350, FeedbackSound.FxYear, 500)
            Column(
                Modifier.fillMaxWidth()
                    .glowFrame({ val g = goalRun.value; if (g >= 1f) 0f else kotlin.math.sin(Math.PI.toFloat() * g) * 0.85f }, CelebrateGold, 18.dp * AppStyle.corners)
                    .fieldSurface(appCorner(18)),
            ) {
                GoalCard(dailyGoal, dailyPages, perDay, framed = false, wave = { goalRun.value }) { v, pages -> app.libraryPrefs.update { it.copy(dailyGoalMinutes = v, dailyGoalPages = pages) } }
                Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(AppColors.PanelBorder))
                YearGoalCard(yearGoal, yearPages, finishedThisYear, pagesThisYear, framed = false, bookIds = shelfIds, glow = { yearRun.value }) { n, pages -> app.libraryPrefs.update { it.copy(yearGoalBooks = n, yearGoalPages = pages) } }
            }
        })
        if (shows(StatsView.STREAK)) add("streak" to @Composable { StreakCard(perDay, today) })
        if (shows(StatsView.MINUTES)) add("minutes" to @Composable { MinutesCard(perDay, today) })
        if (shows(StatsView.HEATMAP)) add("heatmap" to @Composable { YearHeatmapCard(days, perDay, books) })
        if (shows(StatsView.STATUS)) add("status" to @Composable { StatusCard(books) })
        if (shows(StatsView.RATINGS) && books.any { (it.rating ?: 0f) > 0f }) add("ratings" to @Composable { RatingsCard(books, yearStart) })
        if (shows(StatsView.THEMES) && books.any { it.series.isNotEmpty() || it.tags.isNotEmpty() }) add("themes" to @Composable { ThemesCard(books, yearStart) })
        if (shows(StatsView.TILES)) add("tiles" to @Composable {
            StatPanel(
                tr("Итоги чтения"),
                listOf(
                    StatCell(tr("Сегодня"), StatsCalc.duration(perDay[today]?.ms ?: 0), icon = AppIcons.Clock),
                    StatCell(tr("Дней чтения"), "$readingDays", hint = tr("Рекорд: {0}", StatsCalc.days(best)), icon = AppIcons.Fire),
                    StatCell(tr("За неделю"), StatsCalc.duration(StatsCalc.sumSince(perDay, today.minusDays(6)).ms), icon = AppIcons.Calendar),
                    StatCell(tr("За месяц"), StatsCalc.duration(StatsCalc.sumSince(perDay, today.minusDays(29)).ms), icon = AppIcons.Calendar),
                    StatCell(tr("За год"), StatsCalc.duration(StatsCalc.sumSince(perDay, today.withDayOfYear(1)).ms), icon = AppIcons.Calendar),
                    StatCell(tr("Прочитано"), "$finishedThisYear " + StatsCalc.plural(finishedThisYear, tr("книга"), tr("книги"), tr("книг")), hint = tr("в {0} году", today.year), icon = AppIcons.Book),
                    StatCell(tr("Всего"), StatsCalc.duration(total.ms), hint = tr("{0} стр.", total.pages), icon = AppIcons.Pages),
                    StatCell(tr("В среднем"), StatsCalc.duration(if (readingDays > 0) total.ms / readingDays else 0), hint = tr("в день чтения"), icon = AppIcons.Chart),
                ),
                icon = AppIcons.Chart,
            )
        })
        if (shows(StatsView.ACHV)) add("achievements" to @Composable {
            AchievementsButton(Achievements.all.count { it.id in unlocked }, Achievements.all.size, unlocked, onAchievements)
        })
        if (shows(StatsView.TOP) && top.isNotEmpty()) add("top" to @Composable {
            SettingsGroup(tr("Итоги времени")) { TopTime(app, top) }
        })
    }
}

@Composable
private fun AccountCard() {
    val app = LocalContext.current.applicationContext as App
    val account by app.account.state.collectAsStateWithLifecycle()
    val login = account.login
    val shape = appCorner(20)
    val openAccount = LocalOpenAccount.current
    androidx.compose.runtime.LaunchedEffect(login) { if (login != null) app.account.refresh() }
    Column(
        Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f) { openAccount?.invoke() ?: run { SettingsNav.account = true } }
            .fieldSurface(shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (login != null) AccountAvatarBox(52.dp) else DevicesArt()
            Column(Modifier.weight(1f)) {
                Text(
                    login?.let { com.flerty.wikiflerty.sync.Names.of(it) } ?: tr("Войти в аккаунт"),
                    color = AppColors.Text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (login != null) "@$login · " + tr("облако") else tr("Читай на любом устройстве"),
                    color = AppColors.Muted,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(AppIcons.Chevron, null, tint = AppColors.Muted, modifier = Modifier.size(18.dp))
        }
        if (login != null) {
            val limit = account.limit.takeIf { it > 0 } ?: (500L shl 20)
            val fraction = if (account.used > 0) (account.used.toFloat() / limit).coerceIn(0.02f, 1f) else 0f
            val n = account.books.size
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(appCorner(14))
                    .background(AppColors.Panel.copy(alpha = 0.55f))
                    .border(1.dp, AppColors.PanelBorder, appCorner(14))
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CloudShelf(fraction, height = 46.dp, free = "", seed = login.length % 12, stagger = 35)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RollingText("$n") { Text(it, color = AppColors.Muted, fontSize = 11.5.sp, maxLines = 1) }
                    Text(" " + com.flerty.wikiflerty.Lang.plural(n, tr("книга"), tr("книги"), tr("книг")) + " " + tr("в облаке"), color = AppColors.Muted, fontSize = 11.5.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    Text(tr("{0} из {1}", cloudSize(account.used), cloudSize(limit)), color = if (fraction > 0.92f) AppColors.Accent else AppColors.Good, fontSize = 11.5.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun RatingsCard(books: List<Book>, yearStart: Long) {
    val rated = books.filter { (it.rating ?: 0f) > 0f }
    if (rated.isEmpty()) return
    val avg = rated.map { it.rating!! }.average().toFloat()
    val best = rated.filter { (it.finishedAt ?: it.ratedAt) >= yearStart }.maxWithOrNull(compareBy<Book> { it.rating }.thenBy { it.ratedAt })
    TabbedFrame(tr("Оценки"), inset = false) {
        StatGrid(
            listOf(
                StatCell(tr("Средняя"), ratingText(Math.round(avg * 10) / 10f), icon = AppIcons.StarFilled),
                StatCell(tr("Оценено"), "${rated.size}", icon = AppIcons.Check),
            ),
        )
        if (best != null) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.PanelBorder))
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Лучшая книга года"), color = AppColors.Faint, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
                BookTag(best.id, best.title) { RatingBadge(best.rating ?: 0f, Modifier.padding(end = 4.dp)) }
            }
        }
    }
}

@Composable
private fun TopTime(app: App, top: List<Pair<Book, BookStats>>) {
    val (lead, leadStats) = top.first()
    val accent = AppColors.Accent
    val track = AppColors.Line
    val ring = remember { androidx.compose.animation.core.Animatable(if (Motion.enabled) 0f else lead.progress.toFloat()) }
    androidx.compose.runtime.LaunchedEffect(lead.id) { ring.animateTo(lead.progress.toFloat().coerceIn(0f, 1f), Motion.tween(1100, 250)) }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth().fieldSurface(appCorner(18)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SmallCover(app.library.coverFile(lead), Modifier.size(width = 64.dp, height = 96.dp), title = lead.title, author = lead.author)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("№1 по времени").uppercase(), color = accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, maxLines = 1)
                Text(lead.title, color = AppColors.Text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(StatsCalc.duration(leadStats.ms), color = AppColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val w = 4.dp.toPx()
                    val inset = w / 2f
                    val sz = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
                    drawArc(track, 0f, 360f, false, androidx.compose.ui.geometry.Offset(inset, inset), sz, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                    drawArc(accent, -90f, 360f * ring.value.coerceAtLeast(0.01f), false, androidx.compose.ui.geometry.Offset(inset, inset), sz, style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
                Text("${(lead.progress * 100).toInt()}%", color = AppColors.Muted, fontSize = 10.5.sp, maxLines = 1)
            }
        }
        val rest = top.drop(1).take(4)
        if (rest.isNotEmpty()) Row(Modifier.fillMaxWidth()) {
            rest.forEach { (book, stats) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallCover(app.library.coverFile(book), Modifier.size(width = 44.dp, height = 66.dp), title = book.title, author = book.author)
                    Text(StatsCalc.duration(stats.ms), color = AppColors.Muted, fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
            }
            repeat(4 - rest.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun TopBookRow(app: App, book: Book, stats: BookStats) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SmallCover(app.library.coverFile(book), Modifier.size(width = 36.dp, height = 54.dp), title = book.title, author = book.author)
        Column(Modifier.weight(1f)) {
            Text(book.title, color = AppColors.Text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${StatsCalc.duration(stats.ms)} · ${(book.progress * 100).toInt()}%",
                color = AppColors.Muted,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, hint: String? = null, icon: ImageVector? = null) {
    Column(
        modifier.fillMaxHeight().heightIn(min = 76.dp).fieldSurface(appCorner(18)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(AppColors.AccentSoft), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(14.dp))
                }
            }
            FitText(label, AppColors.Muted, 12.sp, weight = FontWeight.SemiBold)
        }
        Text(
            value,
            color = AppColors.Text,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 20.sp, stepSize = 0.5.sp),
        )
        if (hint != null) Text(hint, color = AppColors.Faint, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SmallCover(file: File?, modifier: Modifier, maxWidth: Int = 160, title: String? = null, author: String = "") {
    val cover by produceState(CoverCache.peek(file, maxWidth), file) {
        value = file?.let { withContext(Dispatchers.IO) { CoverCache.load(it, maxWidth) } }
    }
    val missing = androidx.compose.runtime.remember(file) { file == null || !file.exists() }
    val shape = appCorner(6)
    Box(modifier.clip(shape).background(AppColors.Field)) {
        val image = cover
        when {
            image != null -> Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            title != null && missing -> GeneratedCover(title, author, Modifier.matchParentSize())
        }
    }
}

val GoalChoices = listOf(0, 10, 20, 30, 45, 60)

@Composable
fun GoalRing(todayMs: Long, goalMinutes: Int, size: androidx.compose.ui.unit.Dp, showText: Boolean = true, pages: Int? = null) {
    val amount = pages ?: (todayMs / 60_000).toInt()
    val target = if (goalMinutes > 0) (amount.toFloat() / goalMinutes).coerceIn(0f, 1f) else 0f
    val sweep = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(target) { sweep.animateTo(target, Motion.tween(900, 120, GrowEasing)) }
    val fraction = sweep.value
    val minutes = animatedCount(amount)
    val accent = AppColors.Accent
    val track = AppColors.Line
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = this.size.minDimension * 0.11f
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            if (fraction > 0f) {
                drawArc(accent, -90f, 360f * fraction, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        if (showText) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val big = with(density) { (size * 0.27f).toSp() }
            val small = with(density) { (size * 0.13f).toSp() }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$minutes", color = AppColors.Text, fontSize = big, lineHeight = big, fontWeight = FontWeight.SemiBold, maxLines = 1)
                if (size >= 64.dp) Text(if (pages != null) tr("стр") else tr("мин"), color = AppColors.Faint, fontSize = small, lineHeight = small, maxLines = 1)
            }
        }
    }
}

@Composable
private fun GoalCard(goalMinutes: Int, inPages: Boolean, perDay: Map<LocalDate, DayEntry>, framed: Boolean = true, wave: () -> Float = { 1f }, onGoal: (Int, Boolean) -> Unit) {
    val today = LocalDate.now()
    val unit = if (inPages) tr("стр.") else tr("мин")
    var lastGoal by remember { mutableStateOf(goalMinutes) }
    if (goalMinutes > 0) lastGoal = goalMinutes
    var custom by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().then(if (framed) Modifier.fieldSurface(appCorner(18)) else Modifier).padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        val w = wave()
        GoalHeader(AppIcons.Target, if (goalMinutes > 0) tr("День · {0} {1}", goalMinutes, unit) else tr("День · без цели"), done = w > 0.3f && w < 0.97f) { custom = true }
        GoalReveal(goalMinutes > 0) {
            Box(Modifier.padding(top = 12.dp).goldSweep(wave)) { WeekGoalBars(perDay, today, lastGoal, inPages) }
        }
    }
    if (custom) {
        val units = listOf(InputUnit(tr("мин"), 1..1440, 25), InputUnit(tr("стр"), 1..2000, 20))
        NumberInputSheet(
            tr("Цель на день"),
            tr("мин"),
            goalMinutes.takeIf { it > 0 } ?: units[if (inPages) 1 else 0].default,
            1..1440,
            onDismiss = { custom = false },
            onClear = if (goalMinutes > 0) ({ onGoal(0, inPages) }) else null,
            units = units,
            unit = if (inPages) 1 else 0,
            onDoneUnit = { v, u -> onGoal(v, u == 1) },
        ) { }
    }
}

val GrowEasing = androidx.compose.animation.core.CubicBezierEasing(0.3f, 1.25f, 0.55f, 1f)

@Composable
fun GoalReveal(visible: Boolean, content: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.expandVertically(Motion.tween(420), expandFrom = Alignment.Top) +
            androidx.compose.animation.fadeIn(Motion.fade(320)) +
            androidx.compose.animation.scaleIn(Motion.tween(460, 0, GrowEasing), initialScale = 0.9f),
        exit = androidx.compose.animation.shrinkVertically(Motion.tween(320), shrinkTowards = Alignment.Top) +
            androidx.compose.animation.fadeOut(Motion.fade(200)) +
            androidx.compose.animation.scaleOut(Motion.tween(300), targetScale = 0.94f),
    ) { content() }
}

@Composable
fun rememberStagger(index: Int): Modifier {
    val progress = remember { androidx.compose.animation.core.Animatable(if (Motion.enabled) 0f else 1f) }
    val shift = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toPx() }
    LaunchedEffect(Unit) { progress.animateTo(1f, Motion.tween(460, 90 + index * 80, GrowEasing)) }
    return Modifier.graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * shift
    }
}

@Composable
fun RollingText(text: String, modifier: Modifier = Modifier, content: @Composable (String) -> Unit) {
    androidx.compose.animation.AnimatedContent(
        targetState = text,
        transitionSpec = {
            (androidx.compose.animation.slideInVertically(Motion.tween(360, 0, GrowEasing)) { it / 2 } + androidx.compose.animation.fadeIn(Motion.fade(260)))
                .togetherWith(androidx.compose.animation.slideOutVertically(Motion.tween(260)) { -it / 2 } + androidx.compose.animation.fadeOut(Motion.fade(160)))
                .using(androidx.compose.animation.SizeTransform(clip = false))
        },
        label = "rolling",
        modifier = modifier,
    ) { content(it) }
}

@Composable
fun animatedCount(target: Int): Int {
    val value = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(target) { value.animateTo(target.toFloat(), Motion.tween(800, 120)) }
    return value.value.toInt()
}

private val DayLetters = listOf(tr("Пн"), tr("Вт"), tr("Ср"), tr("Чт"), tr("Пт"), tr("Сб"), tr("Вс"))

@Composable
fun MinutesCard(perDay: Map<LocalDate, DayEntry>, today: LocalDate) {
    TabbedFrame(tr("Минуты по дням"), icon = AppIcons.Chart) {
        Box(Modifier.padding(top = 8.dp, bottom = 10.dp)) { MinutesBars(StatsCalc.series(perDay, 7, today), today) }
    }
}


@Composable
private fun MinutesBars(values: List<Long>, today: LocalDate) {
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1L
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(184.dp)) {
        val track = maxHeight - 56.dp
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            values.forEachIndexed { i, v ->
                val last = i == values.lastIndex
                val day = today.minusDays((values.size - 1 - i).toLong())
                val target = if (v > 0) (v.toFloat() / max).coerceIn(0.08f, 1f) else 0f
                val grow = remember { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(target) {
                    grow.animateTo(target, Motion.tween(700, 55 * i + 80, GrowEasing))
                }
                val g = grow.value.coerceIn(0f, 1.1f)
                val shape = appCorner(12)
                val edge = if (last) AppColors.Accent.copy(alpha = 0.7f) else AppColors.PanelBorder
                androidx.compose.foundation.layout.Column(
                    Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(AppColors.Field)
                        .border(1.dp, edge, shape),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (v > 0) {
                        Box(
                            Modifier.fillMaxWidth().height(26.dp).graphicsLayer { alpha = (g / target.coerceAtLeast(0.01f)).coerceIn(0f, 1f) },
                            contentAlignment = Alignment.Center,
                        ) {
                            FitText("${v / 60_000}", if (last) AppColors.Accent else AppColors.Text, 12.sp, Modifier.padding(horizontal = 3.dp), weight = FontWeight.ExtraBold)
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(track * g.coerceIn(0f, 1f))
                                .background(if (last) AppColors.Accent else AppColors.Accent.copy(alpha = 0.45f)),
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .then(if (v > 0) Modifier else Modifier.background(AppColors.Line.copy(alpha = 0.35f))),
                        contentAlignment = Alignment.Center,
                    ) {
                        FitText(
                            DayLetters[day.dayOfWeek.value - 1],
                            if (last) AppColors.Accent else AppColors.Muted,
                            11.sp,
                            Modifier.padding(horizontal = 2.dp),
                            weight = if (last) FontWeight.ExtraBold else FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(books: List<Book>) {
    if (books.isEmpty()) return
    val parts = listOf(
        StatusPart(ReadStatus.Reading, tr("Читаю"), AppColors.Accent),
        StatusPart(ReadStatus.Planned, tr("В планах"), Color(0xFFF2C14E)),
        StatusPart(ReadStatus.Finished, tr("Прочитано"), AppColors.Good),
        StatusPart(ReadStatus.New, tr("Новые"), AppColors.Muted),
    )
    val own = LocalStatsView.current == null
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.flerty.wikiflerty.App
    Row(
        Modifier.fillMaxWidth().fieldSurface(appCorner(20)).padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        parts.forEachIndexed { i, part ->
            val n = remember(books, part.status) { books.count { it.status == part.status } }
            StatusStack(part, n, i, own, Modifier.weight(1f)) {
                app.libraryPrefs.update { it.copy(filter = part.status.id) }
                SettingsNav.library = true
            }
        }
    }
}

private class StatusPart(val status: ReadStatus, val title: String, val color: Color)

@Composable
private fun StatusStack(part: StatusPart, n: Int, index: Int, own: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val plates = n.coerceAtMost(12)
    val grow = remember { androidx.compose.animation.core.Animatable(if (Motion.enabled) 0f else 1f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (grow.value < 1f) {
            kotlinx.coroutines.delay(Motion.ms(150 + index * 120).toLong())
            grow.animateTo(1f, androidx.compose.animation.core.tween(Motion.ms(300 + plates * 70).coerceAtLeast(1), easing = androidx.compose.animation.core.LinearEasing))
        }
    }
    val color = part.color
    val dash = AppColors.PanelBorder
    val shape = appCorner(14)
    Column(
        modifier
            .then(if (own && n > 0) Modifier.liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.96f, onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        RollingText("$n") { Text(it, color = if (n > 0) color else AppColors.Faint, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        Canvas(Modifier.fillMaxWidth().height(112.dp)) {
            val ph = 7.dp.toPx()
            val gap = 2.dp.toPx()
            if (plates == 0) {
                val w = size.width * 0.72f
                drawRoundRect(dash, Offset((size.width - w) / 2f, size.height - ph - 2.dp.toPx()), Size(w, ph), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style = Stroke(1.2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5f, 4f))))
                return@Canvas
            }
            val shown = grow.value * plates
            for (k in 0 until plates) {
                val f = (shown - k).coerceIn(0f, 1f)
                if (f <= 0f) break
                val w = size.width * (0.86f - (k * 37 % 3) * 0.07f)
                val x = (size.width - w) / 2f + (if (k % 2 == 0) -1f else 1f) * 2.dp.toPx()
                val y = size.height - (k + 1) * (ph + gap) - (1f - f) * 40.dp.toPx()
                drawRoundRect(color.copy(alpha = f), Offset(x, y), Size(w, ph), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                drawRoundRect(Color.Black.copy(alpha = 0.18f * f), Offset(x, y + ph - 2.dp.toPx()), Size(w, 2.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
            }
        }
        MiniPlank(Modifier.fillMaxWidth(0.92f), height = 5.dp)
        Text(part.title, color = if (n > 0) AppColors.Text else AppColors.Muted, fontSize = 11.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DevicesArt() {
    val accent = AppColors.Accent
    val line = AppColors.Faint
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        DeviceShape(13.dp, 22.dp, accent)
        androidx.compose.foundation.Canvas(Modifier.width(18.dp).height(2.dp)) {
            drawLine(
                line,
                start = androidx.compose.ui.geometry.Offset(0f, size.height / 2),
                end = androidx.compose.ui.geometry.Offset(size.width, size.height / 2),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(2.5.dp.toPx(), 2.dp.toPx())),
            )
        }
        DeviceShape(20.dp, 25.dp, accent)
    }
}

@Composable
private fun DeviceShape(w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp, color: androidx.compose.ui.graphics.Color) {
    Box(
        Modifier.width(w).height(h).border(1.8.dp, color, appCorner(4)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(Modifier.padding(bottom = 3.dp).width(4.dp).height(1.8.dp).background(color, CircleShape))
    }
}
