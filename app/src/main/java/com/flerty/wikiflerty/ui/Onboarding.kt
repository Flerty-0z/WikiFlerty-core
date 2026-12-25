package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.flerty.wikiflerty.App
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object SettingsNav {
    val scrolls = HashMap<String, androidx.compose.foundation.ScrollState>()
    var customList: androidx.compose.foundation.lazy.LazyListState? = null
    var open by mutableStateOf<String?>(null)
    var guideQuery by mutableStateOf("")
    var news by mutableStateOf(false)
    var library by mutableStateOf(false)
}

object Tips {
    private fun prefs(context: Context) = context.getSharedPreferences("tips", Context.MODE_PRIVATE)

    fun tourDone(context: Context) = prefs(context).getBoolean("tour", false)
    fun markTour(context: Context) = prefs(context).edit().putBoolean("tour", true).remove("tour_resume").apply()
    fun tourResume(context: Context) = prefs(context).getInt("tour_resume", -1)
    fun markResume(context: Context, page: Int) = prefs(context).edit().putInt("tour_resume", page).commit()

    fun readerCoachDone(context: Context) = prefs(context).getBoolean("reader_coach", false)
    fun markReaderCoach(context: Context) = prefs(context).edit().putBoolean("reader_coach", true).apply()

    fun seenVersion(context: Context) = prefs(context).getInt("seen_version", -1)
    fun markVersion(context: Context, code: Int) = prefs(context).edit().putInt("seen_version", code).apply()

    fun seenRelease(context: Context) = prefs(context).getInt("seen_release", 0)
    fun markRelease(context: Context, code: Int) = prefs(context).edit().putInt("seen_release", code).apply()

    fun versionCode(context: Context): Int = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
    }.getOrDefault(0)
}

enum class NewsTarget { None, Stats, Custom, Library, LibraryView, Guide, Ai }

class NewsItem(val group: String, val icon: ImageVector, val title: String, val text: String, val target: NewsTarget = NewsTarget.None, val query: String = "")

const val NewsRelease = 1090

val WhatsNewItems = listOf(
    NewsItem(tr("Чтение"), AppIcons.Clock, tr("Статус Бар"), tr("Теперь отдельной плиткой в Опциях")),
    NewsItem(tr("Чтение"), AppIcons.Speed, tr("Режимы чтения"), tr("Не включаются одновременно, внизу видна подсказка")),
    NewsItem(tr("Чтение"), AppIcons.Headphones, tr("Аудиокнига в тексте"), tr("Панель закрывается крестиком")),
    NewsItem(tr("Книга"), AppIcons.Search, tr("Обложки и сведения"), tr("Поиск снова работает, обложек из разных изданий больше")),
    NewsItem(tr("Книга"), AppIcons.Barcode, tr("Скан ISBN"), tr("Находит больше книг на русском")),
    NewsItem(tr("Книга"), AppIcons.Star, tr("Оценка книги"), tr("Звёзды крупнее и стоят под обложкой")),
    NewsItem(tr("Библиотека"), AppIcons.Grid, tr("«Сетка» и «Список»"), tr("Избранные книги не закрепляются в начале"), NewsTarget.Library),
    NewsItem(tr("Персонажи"), AppIcons.Quote, tr("Цитаты персонажа"), tr("Перед удалением появляется вопрос")),
    NewsItem(tr("Исправления"), AppIcons.Check, tr("Фикс багов"), tr("Плавнее итоги, теги, словарь и окно «Показать»")),
)

@Composable
fun OnboardingHost(libraryEmpty: Boolean, onAddBook: () -> Unit, onTarget: (NewsItem) -> Unit) {
    val context = LocalContext.current
    var tour by remember { mutableStateOf(false) }
    var tourStart by remember { mutableStateOf(0) }
    var news by remember { mutableStateOf<List<NewsItem>>(emptyList()) }
    var inkAsk by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val code = Tips.versionCode(context)
        val seen = Tips.seenVersion(context)
        val resume = Tips.tourResume(context)
        when {
            !Tips.tourDone(context) && resume >= 0 -> {
                tourStart = resume
                tour = true
            }
            !Tips.tourDone(context) && libraryEmpty && seen < 0 -> tour = true
            Tips.seenRelease(context) < NewsRelease -> news = WhatsNewItems
        }
        if (!libraryEmpty && !tour) Tips.markTour(context)
        Tips.markVersion(context, code)
        Tips.markRelease(context, NewsRelease)
        if (!EInk.on && !EInk.asked && EInk.likelyDevice()) inkAsk = true
    }
    if (inkAsk && !tour && news.isEmpty()) {
        ConfirmSheet(
            title = tr("Это электронная книга?"),
            text = tr("Режим E-Ink убирает анимации и декор и делает всё чёрно-белым. Выключить можно в настройках."),
            confirm = tr("Включить"),
            danger = false,
            onConfirm = { EInk.turn(true) },
            onDismiss = {
                EInk.markAsked()
                inkAsk = false
            },
        )
    }
    if (tour) {
        WelcomeTour(
            start = tourStart,
            onDone = { add ->
                Tips.markTour(context)
                tour = false
                if (add) onAddBook()
            },
        )
    }
    LaunchedEffect(SettingsNav.news) {
        if (SettingsNav.news) {
            news = WhatsNewItems
            SettingsNav.news = false
        }
    }
    if (news.isNotEmpty()) {
        WhatsNewSheet(news, onDismiss = { news = emptyList() }) { item ->
            news = emptyList()
            onTarget(item)
        }
    }
}

@Composable
fun WhatsNewSheet(items: List<NewsItem>, onDismiss: () -> Unit, onTarget: (NewsItem) -> Unit) {
    AppSheet(onDismiss, title = tr("Что нового")) {
        val close = sheetClose(onDismiss)
        items.groupBy { it.group }.forEach { (group, list) ->
            val groupIcon = when (group) {
                tr("Библиотека") -> AppIcons.Shelf
                tr("Чтение") -> AppIcons.Book
                tr("Оформление") -> AppIcons.Palette
                tr("Аккаунт") -> AppIcons.Person
                tr("Облако") -> AppIcons.Cloud
                tr("Сообщество") -> AppIcons.Chat
                tr("Итоги") -> AppIcons.Chart
                tr("Связь") -> AppIcons.Cloud
                tr("Настройки") -> AppIcons.Options
                tr("Исправления") -> AppIcons.Check
                tr("Книга") -> AppIcons.Book
                tr("Читать вместе") -> AppIcons.People
                else -> AppIcons.Sparkle
            }
            TabbedFrame(group, icon = groupIcon, inset = false) {
                list.forEachIndexed { i, item ->
                    if (i > 0) ListDivider(Modifier.padding(horizontal = 14.dp))
                    val shape = appCorner(18)
                    val active = item.target != NewsTarget.None
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (active) Modifier.liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f) { onTarget(item) } else Modifier)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SettingIcon(item.icon, 34.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.title, color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(item.text, color = AppColors.Muted, fontSize = 13.sp, lineHeight = 17.sp)
                        }
                        if (active) Icon(AppIcons.Chevron, null, tint = AppColors.Faint, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
        AppButton(tr("Отлично"), primary = true, modifier = Modifier.fillMaxWidth()) { close() }
    }
}

@Composable
fun WelcomeTour(start: Int = 0, onDone: (Boolean) -> Unit) {
    val pages = TourTexts.size
    val last = pages - 1
    val pager = rememberPagerState(initialPage = start.coerceIn(0, last)) { pages }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var lang by remember { mutableStateOf(com.flerty.wikiflerty.Lang.code) }
    fun applyLang() {
        if (lang == com.flerty.wikiflerty.Lang.code) return
        Tips.markResume(context, 1)
        com.flerty.wikiflerty.Lang.set(context, lang)
        val restart = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (restart != null) context.startActivity(restart)
        Runtime.getRuntime().exit(0)
    }
    LaunchedEffect(pager.settledPage) { if (pager.settledPage > 0) applyLang() }
    Dialog({ onDone(false) }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnBackPress = false)) {
        KeepHostBars()
        ThemeSwapHost { Box(Modifier.fillMaxSize().background(AppColors.Background)) {
            KitBackdrop(AppStyle.decor, AppStyle.base, AppColors.Accent, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(AppColors.Background.copy(alpha = 0.2f), AppColors.Background.copy(alpha = 0.82f)))))
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(pages) { i ->
                            val active = i == pager.currentPage
                            val color by animateColorAsState(if (i <= pager.currentPage) AppColors.Accent else AppColors.Text.copy(alpha = 0.2f), Motion.tween(260), label = "dot")
                            val width by androidx.compose.animation.core.animateDpAsState(if (active) 22.dp else 8.dp, Motion.tween(260), label = "dotw")
                            Box(Modifier.width(width).height(8.dp).clip(CircleShape).background(color))
                        }
                    }
                    val skipAlpha by androidx.compose.animation.core.animateFloatAsState(if (pager.currentPage < last) 1f else 0f, Motion.fade(200), label = "skip")
                    Text(
                        tr("Пропустить"),
                        color = AppColors.Muted,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .graphicsLayer { alpha = skipAlpha }
                            .then(if (pager.currentPage < last) Modifier.liveClick(appCorner(10), sound = FeedbackSound.Close) { onDone(false) } else Modifier)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
                    val visible = pager.currentPage == page
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                            if (visible) {
                                when (page) {
                                    0 -> LanguageScene(lang) { lang = it }
                                    1 -> KitPicker()
                                    2 -> ShelfScene()
                                    3 -> TapScene()
                                    4 -> SelectScene()
                                    else -> PowerScene()
                                }
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        val (title, text) = TourTexts[page]
                        Text(title, color = AppColors.Text, fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Text(text, color = AppColors.Muted, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 380.dp))
                    }
                }
                Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp).height(98.dp), contentAlignment = Alignment.BottomCenter) {
                    AnimatedContent(
                        pager.currentPage == last,
                        transitionSpec = { (fadeIn(Motion.fade(220)) togetherWith fadeOut(Motion.fade(140))).using(androidx.compose.animation.SizeTransform(clip = false) { _, _ -> androidx.compose.animation.core.snap() }) },
                        contentAlignment = Alignment.BottomCenter,
                        label = "tour-btn",
                    ) { end ->
                        if (end) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                AppButton(tr("Добавить первую книгу"), primary = true, modifier = Modifier.fillMaxWidth()) { onDone(true) }
                                AppButton(tr("Начать"), primary = false, modifier = Modifier.fillMaxWidth()) { onDone(false) }
                            }
                        } else {
                            AppButton(tr("Далее"), primary = true, modifier = Modifier.fillMaxWidth()) {
                                if (pager.currentPage == 0) applyLang()
                                scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                            }
                        }
                    }
                }
            }
        } }
    }
}

private val TourTexts = listOf(
    "Язык · Language" to tr("Сменить можно в любой момент в Настройках."),
    tr("Добро пожаловать") to tr("Выбери, как будет выглядеть твоя библиотека. Поменять можно в любой момент в Кастомизации."),
    tr("Живые полки") to tr("Предметы на полках растут, когда ты читаешь каждый день, и радуются каждой прочитанной книге."),
    tr("Как читать") to tr("Края экрана листают страницы, центр открывает меню: главы, заметки, шрифт и всё остальное."),
    tr("Зажми слово") to tr("Появится меню: заметка, маркер, перевод, толкование, персонаж и ИИ. Порядок кнопок настраивается."),
    tr("И ещё много всего") to tr("Чтение вслух офлайн-голосами, ИИ-пересказ, резервная копия, итоги года. Все подсказки — в Настройки → Подсказки."),
)

@Composable
private fun LanguageScene(code: String, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LanguageCard("ru", "Русский", "Russian", listOf("Моя полка", "Читать дальше", "Сегодня 12 мин"), code == "ru", Modifier.weight(1f).scrollReveal()) { onPick("ru") }
        LanguageCard("en", "English", "Английский", listOf("My shelf", "Keep reading", "Today 12 min"), code == "en", Modifier.weight(1f).scrollReveal()) { onPick("en") }
    }
}

@Composable
private fun KitPicker() {
    val app = LocalContext.current.applicationContext as App
    val style = AppStyle.current
    val current = Kit.of(style.kit)
    val light = AppStyle.light
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) {
        items(Kit.shown.size) { i ->
            val kit = Kit.shown[i]
            val selected = kit == current
            val thumb by rememberKitThumb(kit, light, 110.dp, 160.dp)
            val shape = appCorner(16)
            val base = if (light) kit.light else kit.dark
            val accent = Color(if (light) kit.accentLight else kit.accent)
            val spot = remember { arrayOf<androidx.compose.ui.geometry.Offset?>(null) }
            Reveal {
                Box(
                    Modifier
                        .size(110.dp, 160.dp)
                        .onGloballyPositioned { c -> spot[0] = c.positionInWindow() + androidx.compose.ui.geometry.Offset(c.size.width / 2f, c.size.height / 2f) }
                        .liveClick(shape, sound = FeedbackSound.Toggle, pressedScale = 0.94f) {
                            if (selected) return@liveClick
                            ThemeSwap.run(spot[0]) {
                                app.style.update { st ->
                                    val mode = if (st.kit != kit.id && ThemeMode.of(st.mode) != ThemeMode.System) (if (kit.lightFirst) ThemeMode.Light else ThemeMode.Dark).id else st.mode
                                    val lightNow = when (ThemeMode.of(mode)) { ThemeMode.Light -> true; ThemeMode.Dark -> false; ThemeMode.System -> !AppStyle.systemDark }
                                    kit.applyTo(st, lightNow).copy(mode = mode)
                                }
                            }
                        }
                        .clip(shape)
                        .border(if (selected) 2.5.dp else 1.dp, if (selected) accent else AppColors.PanelBorder, shape),
                ) {
                    thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                        ?: Box(Modifier.fillMaxSize().background(Color(base.background)))
                    Text(
                        kit.title,
                        color = Color(base.text),
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                    )
                    if (selected) {
                        Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                            Icon(AppIcons.Check, null, tint = if (accent.red * 0.3f + accent.green * 0.59f + accent.blue * 0.11f > 0.5f) Color(0xFF111111) else Color.White, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        }
    }
    val modes = ThemeMode.entries
    val modeBox = remember { arrayOf<androidx.compose.ui.geometry.Rect?>(null) }
    Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp).onGloballyPositioned { c -> modeBox[0] = c.boundsInWindow() }) {
        SettingSegmented(null, listOf(tr("☀ Светлая"), tr("☾ Тёмная"), tr("◐ Система")), modes.indexOf(ThemeMode.of(style.mode))) { idx ->
            if (modes[idx].id == style.mode) return@SettingSegmented
            val b = modeBox[0]
            val at = b?.let { androidx.compose.ui.geometry.Offset(it.left + it.width * (idx + 0.5f) / modes.size, it.center.y) }
            val after = when (modes[idx]) { ThemeMode.Light -> true; ThemeMode.Dark -> false; ThemeMode.System -> !AppStyle.systemDark }
            if (after == AppStyle.light) app.style.update { it.copy(mode = modes[idx].id) }
            else ThemeSwap.run(at) { app.style.update { it.copy(mode = modes[idx].id) } }
        }
    }
    }
}

@Composable
private fun ShelfScene() {
    val decor = AppStyle.decor
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            grow.snapTo(0f)
            delay(500)
            grow.animateTo(1f, tween(Motion.ms(1400).coerceAtLeast(1), easing = FastOutSlowInEasing))
            delay(1800)
        }
    }
    val life = ShelfLife(today = true, streak = if (grow.value > 0.5f) 30 else 3, frozen = false, books = if (grow.value > 0.5f) 25 else 1, sad = false, evening = false)
    CompositionLocalProvider(LocalShelfState provides ShelfState(life, null)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ShelfProp(decor, 0, Modifier.graphicsLayer { val s = 1f + 0.15f * kotlin.math.sin(Math.PI.toFloat() * grow.value); scaleX = s; scaleY = s; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) })
                Box(Modifier.size(64.dp, 96.dp).clip(appCorner(5))) { GeneratedCover(tr("Моя первая книга"), "WikiFlerty", Modifier.fillMaxSize()) }
                Box(Modifier.size(58.dp, 88.dp).clip(appCorner(5))) { GeneratedCover(tr("Сказки на ночь"), "", Modifier.fillMaxSize()) }
                ShelfProp(decor, 2, Modifier.graphicsLayer { val s = 1f + 0.15f * kotlin.math.sin(Math.PI.toFloat() * grow.value); scaleX = s; scaleY = s; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) })
            }
            MiniPlank(Modifier.width(300.dp), height = 14.dp)
        }
    }
}

@Composable
private fun TapScene() {
    val loop = rememberInfiniteTransition(label = "tap")
    val t by loop.animateFloat(0f, 3f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "tap-t")
    val zone = t.toInt().coerceIn(0, 2)
    val phase = t - zone
    val accent = AppColors.Accent
    val text = AppColors.Text
    val panel = AppColors.Panel
    val border = AppColors.PanelBorder
    Box(Modifier.size(180.dp, 290.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = CornerRadius(22.dp.toPx())
            drawRoundRect(panel, cornerRadius = r)
            drawRoundRect(border, cornerRadius = r, style = Stroke(2.dp.toPx()))
            val pad = 18.dp.toPx()
            var y = 34.dp.toPx()
            var k = 0
            while (y < size.height - 30.dp.toPx()) {
                val w = (size.width - pad * 2) * (if (k % 5 == 4) 0.6f else 1f)
                drawRoundRect(text.copy(alpha = 0.16f), Offset(pad, y), Size(w, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
                y += 12.dp.toPx()
                k++
            }
            val zw = size.width / 3
            val hl = (if (phase < 0.8f) 1f else (1f - (phase - 0.8f) * 5f)).coerceIn(0f, 1f)
            drawRect(accent.copy(alpha = 0.16f * hl), Offset(zw * zone, 0f), Size(zw, size.height))
            val c = Offset(zw * zone + zw / 2, size.height * 0.55f)
            val press = if (phase < 0.25f) phase / 0.25f else 1f
            drawCircle(accent.copy(alpha = 0.35f * (1f - press) * hl), 10.dp.toPx() + 22.dp.toPx() * press, c)
            drawCircle(accent.copy(alpha = 0.9f * hl), 9.dp.toPx(), c)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            listOf(tr("Назад"), tr("Меню"), tr("Вперёд")).forEachIndexed { i, label ->
                Text(label, color = if (i == zone) AppColors.Accent else AppColors.Faint, fontSize = 11.sp, fontWeight = if (i == zone) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SelectScene() {
    val loop = rememberInfiniteTransition(label = "sel")
    val t by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), label = "sel-t")
    val icons = listOf(AppIcons.Note, AppIcons.Translate, AppIcons.TextSize, AppIcons.Person, AppIcons.Sparkle, AppIcons.More)
    val active = ((t * 1.3f - 0.2f) * icons.size).toInt().coerceIn(-1, icons.size - 1)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.panelSurface(appCorner(26), elevation = 14.dp).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            icons.forEachIndexed { i, icon ->
                val on = i == active
                val bg by animateColorAsState(if (on) AppColors.AccentTintStrong else Color.Transparent, Motion.tween(200), label = "sel-bg")
                Box(Modifier.size(44.dp).clip(appCorner(14)).background(bg), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (on) AppColors.Accent else AppColors.Text, modifier = Modifier.size(21.dp))
                }
            }
        }
        val accent = AppColors.Accent
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Он "), color = AppColors.Text, fontSize = 20.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
            Box(Modifier.clip(appCorner(4)).background(accent.copy(alpha = 0.3f)).padding(horizontal = 3.dp)) {
                Text(tr("улыбнулся"), color = AppColors.Text, fontSize = 20.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
            }
            Text(tr(" в ответ"), color = AppColors.Text, fontSize = 20.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
        }
    }
}

@Composable
private fun PowerScene() {
    val items = listOf(
        AppIcons.Headphones to tr("Слушать"),
        AppIcons.Sparkle to tr("ИИ"),
        AppIcons.Backup to tr("Резервная копия"),
        AppIcons.Chart to tr("Итоги"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.chunked(2).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEachIndexed { c, (icon, label) ->
                    val a = remember { Animatable(0f) }
                    LaunchedEffect(Unit) {
                        delay(Motion.ms(120 + (r * 2 + c) * 140).toLong())
                        a.animateTo(1f, tween(Motion.ms(520).coerceAtLeast(1), easing = FastOutSlowInEasing))
                    }
                    Column(
                        Modifier
                            .size(130.dp, 110.dp)
                            .graphicsLayer { alpha = a.value; scaleX = 0.8f + 0.2f * a.value; scaleY = 0.8f + 0.2f * a.value }
                            .fieldSurface(appCorner(20))
                            .kitFrame(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        SettingIcon(icon, 44.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            label,
                            color = AppColors.Text,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            autoSize = fitSize(minFontSize = 10.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

class GuideEntry(val icon: ImageVector, val title: String, val how: String, val keys: String = "")

class GuideGroup(val title: String, val icon: ImageVector, val entries: List<GuideEntry>)

val GuideGroups = listOf(
    GuideGroup(
        tr("Библиотека"), AppIcons.Book,
        listOf(
            GuideEntry(AppIcons.Plus, tr("Добавить книги"), tr("«+» внизу → Файл, Скан, Бумажная, Аудио или Каталоги. Читаются EPUB, FB2, MOBI, AZW3, PDF, DOCX, ODT, RTF, TXT, MD, HTML, MHT, CBZ и CBR"), tr("импорт загрузить открыть формат")),
            GuideEntry(AppIcons.Folder, tr("Автоимпорт"), tr("«+» → Скан → «Автоимпорт»: выбери папку, и новые книги добавятся сами. Подпапки могут стать полками"), tr("папка следить автоматически")),
            GuideEntry(AppIcons.Globe, tr("Каталоги OPDS"), tr("«+» → Каталоги. Есть свободные библиотеки, свой адрес — «Добавить каталог»"), tr("opds скачать интернет сервер")),
            GuideEntry(AppIcons.Barcode, tr("Бумажная книга"), tr("«+» → Бумажная: штрихкод, поиск или вручную. В карточке — сеансы чтения и цитаты"), tr("isbn сканер штрихкод сеанс")),
            GuideEntry(AppIcons.Sort, tr("Сортировка и вид"), tr("Значок стрелок вверху полки → «Вид и сортировка»: порядок, полки, сетка или список"), tr("порядок сетка список вид полки")),
            GuideEntry(AppIcons.Shelf, tr("Полки, статусы и жанры"), tr("Плашка под заголовком полки → «Показать». Там же «Новая полка»"), tr("фильтр читаю прочитано избранное жанр показать")),
            GuideEntry(AppIcons.Series, tr("Серии"), tr("«Вид и сортировка» → «Свои полки» → Серии. Томы переставляются перетаскиванием. Добавить книгу в серию — в её карточке"), tr("цикл часть следующая том")),
            GuideEntry(AppIcons.Hash, tr("Теги"), tr("Карточка книги → «Теги». Все теги — «Вид и сортировка» → «Свои полки»"), tr("тег метка хештег облако")),
            GuideEntry(AppIcons.Dice, tr("Случайная книга"), tr("Кубик рядом с плашкой полок → отметь полки или «Все книги» → «Выбрать книгу»"), tr("случайно рандом выбрать кубик")),
            GuideEntry(AppIcons.Gesture, tr("Перенести книгу"), tr("Зажми книгу и перетащи на другую полку. На «Без полки» — убрать с полки"), tr("перетащить перенести полка зажать")),
            GuideEntry(AppIcons.Fire, tr("Предметы на полках"), tr("«Вид и сортировка» → «Расстановка»: расставь предметы сам. Они растут от серии чтения"), tr("полка декор растение живые украшения расстановка")),
            GuideEntry(AppIcons.Copy, tr("Дубликаты"), tr("«Вид и сортировка» → «Дубликаты» внизу окна"), tr("повторы одинаковые копии")),
        ),
    ),
    GuideGroup(
        tr("Карточка книги"), AppIcons.Card,
        listOf(
            GuideEntry(AppIcons.Image, tr("Обложка"), tr("Карточка книги → карандаш на обложке → Из галереи, Сфотографировать или Найти в интернете"), tr("обложка картинка фото")),
            GuideEntry(AppIcons.Search, tr("Сведения о книге"), tr("Карточка книги → «Найти сведения»: серия, издательство, год, жанры. «Изменить книгу» — вписать вручную"), tr("издательство год isbn переводчик описание автор название")),
            GuideEntry(AppIcons.Timer, tr("Таймер чтения"), tr("Карточка книги → «Засечь время». Есть фокус-режим без уведомлений"), tr("засечь сеанс фокус не беспокоить")),
            GuideEntry(AppIcons.StarFilled, tr("Оценка и отзыв"), tr("Карточка книги → «Оценка». Отзывом можно поделиться картинкой"), tr("звёзды рейтинг")),
            GuideEntry(AppIcons.Calendar, tr("История чтения"), tr("Карточка книги → «Статистика книги»: дни, даты, чтение вручную и «Прочитать заново»"), tr("перечитать вручную даты прочтение день")),
            GuideEntry(AppIcons.Share, tr("Поделиться файлом"), tr("Карточка книги → «Поделиться файлом»"), tr("отправить переслать")),
        ),
    ),
    GuideGroup(
        tr("Чтение"), AppIcons.Pages,
        listOf(
            GuideEntry(AppIcons.Options, tr("Меню чтения"), tr("Тап по центру страницы. Сверху — поиск, закладка и «⋯», снизу — кнопки и Опции"), tr("панель настройки")),
            GuideEntry(AppIcons.Toc, tr("Главы, заметки, закладки"), tr("Меню чтения → Главы. Там же вкладки персонажей и иллюстраций"), tr("содержание оглавление вкладки")),
            GuideEntry(AppIcons.Percent, tr("Перейти к странице"), tr("Меню чтения → «⋯» → «Перейти к странице». Или потяни полоску прогресса"), tr("страница процент переход полоса")),
            GuideEntry(AppIcons.Search, tr("Поиск по книге"), tr("Меню чтения → лупа вверху"), tr("найти слово фраза")),
            GuideEntry(AppIcons.Note, tr("Сноски"), tr("Нажми на сноску — откроется окно. После «Открыть в книге» назад вернёт кнопка «К тексту»"), tr("примечание ссылка")),
            GuideEntry(AppIcons.HeartFilled, tr("Иллюстрации"), tr("Зажми картинку в книге: рисунок, избранное, отправка. Все сразу — вкладка «Иллюстрации» рядом с главами"), tr("картинка галерея рисовать")),
            GuideEntry(AppIcons.TextSize, tr("Текст"), tr("Опции → Текст: шрифт, размер, интервал, поля, переносы и колонки"), tr("размер интервал отступы шрифт колонки")),
            GuideEntry(AppIcons.Eye, tr("Бионическое чтение"), tr("Опции → Текст → «Бионическое чтение»"), tr("жирный быстрое")),
            GuideEntry(AppIcons.Scroll, tr("Листание"), tr("Опции → Листание: страницы или лента, анимация, кнопки громкости"), tr("прокрутка скролл свайп анимация")),
            GuideEntry(AppIcons.Speed, tr("Автопрокрутка и скорочтение"), tr("Опции → Листание → «Автопрокрутка» или «Скорочтение по слову»"), tr("авто rsvp быстро")),
            GuideEntry(AppIcons.Comic, tr("Комиксы"), tr("Опции → Листание → Комикс: обычный, манга или вебтун. Тап по кадру открывает его крупно"), tr("манга вебтун cbz cbr панель")),
            GuideEntry(AppIcons.Theme, tr("Фон страницы и ночь"), tr("Опции → Тема: фон и ночная тема по расписанию"), tr("ночь тёмная фон расписание")),
            GuideEntry(AppIcons.Clock, tr("Статус Бар"), tr("Опции → Статус Бар: страницы, проценты, время до конца главы, часы и заряд"), tr("страницы прогресс время часы батарея")),
            GuideEntry(AppIcons.Panel, tr("Кнопки панели"), tr("Опции → Панель: до пяти кнопок внизу, остальные — под «⋯» вверху"), tr("кнопки низ панель")),
            GuideEntry(AppIcons.Gesture, tr("Жесты"), tr("Опции → Жесты: тапы по краям и яркость свайпом слева"), tr("край тап свайп яркость")),
            GuideEntry(AppIcons.Screen, tr("Экран"), tr("Опции → Экран: яркость, поворот, полный экран, не гасить экран"), tr("яркость поворот ориентация")),
            GuideEntry(AppIcons.Sliders, tr("Профили чтения"), tr("Опции → полоса профилей вверху: свои наборы настроек, например «В дороге»"), tr("профиль набор настройки")),
            GuideEntry(AppIcons.Fire, tr("Атмосфера"), tr("Опции → Атмосфера: дождь, камин и свой микс"), tr("звуки фон дождь")),
            GuideEntry(AppIcons.Pages, "PDF", tr("Открывается страницами, как в файле. Текстом — Опции → Тема → Вид"), tr("pdf скан документ оригинал")),
        ),
    ),
    GuideGroup(
        tr("Выделение и слова"), AppIcons.Select,
        listOf(
            GuideEntry(AppIcons.Select, tr("Меню выделения"), tr("Зажми слово и потяни за капли. «Далее» продолжит выделение на следующей странице. Порядок кнопок — Опции → Выделение"), tr("выделить зажать капли")),
            GuideEntry(AppIcons.Quote, tr("Заметки и маркеры"), tr("Выдели текст → «Заметка» или «Маркер». Все заметки — раздел «Заметки» внизу"), tr("цитата маркер цвет")),
            GuideEntry(AppIcons.Share, tr("Цитата-карточка"), tr("Выдели текст → «⋯» → «Цитата»"), tr("поделиться картинка")),
            GuideEntry(AppIcons.Translate, tr("Перевод"), tr("Выдели текст → «Перевод». Язык меняется в окне перевода"), tr("переводчик язык")),
            GuideEntry(AppIcons.Book, tr("Двуязычное чтение"), tr("Опции → Двуязычное: перевод под абзацем, по нажатию или вместо текста"), tr("перевод абзац параллельный")),
            GuideEntry(AppIcons.Help, tr("Слова из словаря"), tr("Выдели слово → «В словарь». В тексте над ним появится «?» — нажми, и откроется значение"), tr("значение слово вопрос знак толкование")),
            GuideEntry(AppIcons.Card, tr("Карточки"), tr("Раздел «Словарь» → «Учить»: повторение по расписанию. «Добавить слово» — вписать своё"), tr("флешкарты учить повторять")),
        ),
    ),
    GuideGroup(
        tr("Персонажи и ИИ"), AppIcons.People,
        listOf(
            GuideEntry(AppIcons.Person, tr("Персонажи"), tr("Выдели имя → «⋯» → «Персонаж». Перед именем появится флажок: нажатие открывает карточку, удержание — цвет флажка"), tr("герой имя флажок цвет")),
            GuideEntry(AppIcons.Heart, tr("Анкета персонажа"), tr("Меню чтения → Главы → вкладка с человечком: роль, внешность, связи, судьба и цитаты"), tr("профиль роль спойлер связи")),
            GuideEntry(AppIcons.Sparkle, tr("Подключить ИИ"), tr("Настройки → ИИ-помощник: вставь ключ любой нейросети. Можно и свою, по адресу"), tr("нейросеть ключ chatgpt gemini ollama")),
            GuideEntry(AppIcons.Bulb, tr("Спросить ИИ"), tr("Выдели текст → «Спросить ИИ»"), tr("вопрос объяснить")),
            GuideEntry(AppIcons.Chat, tr("ИИ по главе"), tr("Опции → ИИ по главе: ранее в книге, пересказ, тест, ИИ-Учитель и разговор с героями"), tr("пересказ тест герой учитель автор ранее")),
        ),
    ),
    GuideGroup(
        tr("Слушать"), AppIcons.Headphones,
        listOf(
            GuideEntry(AppIcons.Voice, tr("Чтение вслух"), tr("Опции → Чтение вслух: голос, скорость, подсветка и таймер сна. Голоса без интернета скачиваются там же"), tr("озвучка голос tts офлайн")),
            GuideEntry(AppIcons.Headphones, tr("Аудиокниги"), tr("«+» → Аудио: файлы или папка. Плеер открывается с полки аудиокниг"), tr("mp3 m4b плеер слушать")),
            GuideEntry(AppIcons.Link, tr("Аудио вместе с текстом"), tr("Плеер → «Текст этой книги» → «Сопоставить с текстом»: слушай с подсветкой"), tr("синхронизация подсветка сопоставить")),
        ),
    ),
    GuideGroup(
        tr("Итоги"), AppIcons.Chart,
        listOf(
            GuideEntry(AppIcons.Target, tr("Цели"), tr("Итоги → цель на день и на год: в минутах, страницах или книгах"), tr("цель день год норма")),
            GuideEntry(AppIcons.Snow, tr("Заморозка серии"), tr("Итоги → карточка серии: пауза до 7 дней, раз в 30 дней"), tr("серия пропуск отпуск")),
            GuideEntry(AppIcons.Trophy, tr("Достижения"), tr("Итоги → «Достижения»"), tr("значки награды")),
            GuideEntry(AppIcons.Calendar, tr("Итоги месяца и года"), tr("Итоги → «Смотреть». Ими можно поделиться"), tr("год месяц обзор")),
        ),
    ),
    GuideGroup(
        tr("Приложение"), AppIcons.Options,
        listOf(
            GuideEntry(AppIcons.Palette, tr("Шаблоны оформления"), tr("Настройки → Кастомизация: шаблон, светлая или тёмная тема, цвета"), tr("тема цвет стиль шаблон")),
            GuideEntry(AppIcons.Sliders, tr("Настроить шаблон"), tr("Настройки → Кастомизация → «Настроить шаблон»: фактура, декор, время суток и сезоны"), tr("снег осень ночь сезон гирлянда")),
            GuideEntry(AppIcons.Image, tr("Фон и иконка"), tr("Настройки → Кастомизация → «Фон приложения» — картинка или видео. «Иконка приложения» — там же, ниже"), tr("обои видео ярлык значок")),
            GuideEntry(AppIcons.Animation, tr("Анимации и размер текста"), tr("Настройки → Кастомизация: скорость и характер движения, размер текста интерфейса"), tr("плавность скорость шрифт интерфейса")),
            GuideEntry(AppIcons.Sound, tr("Звук и отклик"), tr("Настройки → Звук и отклик: звуки кнопок, громкость, вибрация"), tr("вибрация громкость")),
            GuideEntry(AppIcons.Ereader, tr("Режим E-Ink"), tr("Настройки → Режим E-Ink: чёрное на белом, без анимаций, очистка экрана раз в несколько страниц"), tr("электронная книга читалка onyx pocketbook")),
            GuideEntry(AppIcons.Backup, tr("Резервная копия"), tr("Настройки → Резервная копия: экспорт, импорт и автокопия по расписанию"), tr("экспорт файл перенос автокопия")),
            GuideEntry(AppIcons.Download, tr("Перенос из другой читалки"), tr("Настройки → Резервная копия → «Из другой читалки»"), tr("moon reader readera импорт")),
            GuideEntry(AppIcons.Bell, tr("Напомнить о книге"), tr("Настройки → ИИ-помощник → «Напомнить о книге»: через 7 дней без чтения"), tr("уведомление возврат")),
            GuideEntry(AppIcons.Globe, tr("Язык"), tr("Настройки → Язык"), tr("русский английский language")),
            GuideEntry(AppIcons.Info, tr("Что нового и сбои"), tr("Настройки → «Что нового?» и «О приложении» → «Журнал сбоев»"), tr("обновление версия ошибка")),
        ),
    ),
)

internal fun markQuery(text: String, q: String, accent: Color): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    append(text)
    if (q.isEmpty()) return@buildAnnotatedString
    val lower = text.lowercase()
    var at = lower.indexOf(q)
    while (at >= 0) {
        addStyle(androidx.compose.ui.text.SpanStyle(color = accent, background = accent.copy(alpha = 0.18f), fontWeight = FontWeight.Bold), at, at + q.length)
        at = lower.indexOf(q, at + q.length)
    }
}

@Composable
fun GuideContent(onTour: () -> Unit) {
    var query by remember { mutableStateOf(SettingsNav.guideQuery.also { SettingsNav.guideQuery = "" }) }
    var live by remember { mutableStateOf(query.isNotBlank()) }
    var applied by remember { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (!live && query.isNotBlank()) {
            live = true
            androidx.compose.runtime.withFrameNanos { }
        }
        applied = query
    }
    val fresh = remember { (SettingsNav.scrolls["Guide"]?.value ?: 0) == 0 && query.isBlank() }
    val total = remember { GuideGroups.sumOf { it.entries.size } }
    val staged = rememberStaged(total, 10, 4, enabled = fresh)
    LiveColumn(spacing = 12.dp) {
        SearchField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = tr("Что ищешь? Например, «перевод»"))
        val q = applied.trim().lowercase()
        var before = 0
        GuideGroups.forEach { group ->
            val room = staged - before
            before += group.entries.size
            if (live) {
                val shown = if (q.isEmpty()) group.entries else group.entries.filter { (it.title + " " + it.how + " " + it.keys).lowercase().contains(q) }
                SearchBlock(shown) { list ->
                    TabbedFrame(group.title, icon = group.icon, inset = false) {
                        AnimatedItems(list, key = { it.title }, gap = 0.dp) { e -> GuideRow(e, list.firstOrNull() != e, q) }
                    }
                }
            } else if (room > 0) {
                TabbedFrame(group.title, icon = group.icon, inset = false) {
                    group.entries.take(room).forEachIndexed { i, e -> androidx.compose.runtime.key(e.title) { GuideRow(e, i > 0, "") } }
                }
            }
        }
        AppButton(tr("Пройти знакомство заново"), primary = false, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), onClick = onTour)
    }
}

@Composable
private fun GuideRow(e: GuideEntry, divider: Boolean, q: String) {
    Column {
        if (divider) ListDivider(Modifier.padding(horizontal = 14.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingIcon(e.icon, 32.dp)
            Column(Modifier.weight(1f)) {
                val mark = AppColors.Accent
                Text(markQuery(e.title, q, mark), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(markQuery(e.how, q, mark), color = AppColors.Muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp))
                val key = if (q.isEmpty() || e.title.lowercase().contains(q) || e.how.lowercase().contains(q)) null else e.keys.split(' ').firstOrNull { it.lowercase().contains(q) }
                AppearValue(key) { Text(markQuery(it, q, mark), color = AppColors.Faint, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
        }
    }
}
