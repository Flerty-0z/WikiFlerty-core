package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.ui.Pop
import com.flerty.wikiflerty.ui.riseIn
import com.flerty.wikiflerty.ui.riseEnter
import com.flerty.wikiflerty.tr
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.drawscope.translate
import com.flerty.wikiflerty.ui.revealScroll
import com.flerty.wikiflerty.ui.Reveal
import androidx.compose.ui.draw.shadow

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.slideInHorizontally
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.flerty.wikiflerty.ui.AppStyle
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.composed
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flerty.wikiflerty.ui.AppColors
import com.flerty.wikiflerty.ui.KitSwitch
import com.flerty.wikiflerty.ui.KitSlider
import com.flerty.wikiflerty.ui.KitSpinner
import com.flerty.wikiflerty.ai.AiAction
import com.flerty.wikiflerty.ui.Motion
import com.flerty.wikiflerty.ui.PickerOption
import com.flerty.wikiflerty.ui.PickerRow
import com.flerty.wikiflerty.ui.SettingIcon
import com.flerty.wikiflerty.ui.appCorner
import com.flerty.wikiflerty.ui.sheetResize
import com.flerty.wikiflerty.ui.accentContent
import com.flerty.wikiflerty.ui.accentHighlight
import com.flerty.wikiflerty.ui.AppIcons
import com.flerty.wikiflerty.ui.FeedbackSound
import com.flerty.wikiflerty.ui.LocalFeedback
import com.flerty.wikiflerty.ui.fieldSurface
import com.flerty.wikiflerty.ui.sheetReveal
import com.flerty.wikiflerty.ui.revealViewport
import com.flerty.wikiflerty.ui.liveClick
import com.flerty.wikiflerty.ui.panelSurface
import java.util.Locale
import kotlin.math.roundToInt
import org.readium.r2.shared.publication.Link

private val PanelGap = 52.dp
private const val FlagHeight = 24
internal val PanelMaxWidth = 620.dp

private val FlagBottom = ((52 - FlagHeight) / 2).dp
private val MiniBottom = FlagBottom + FlagHeight.dp + 8.dp

enum class ReaderSheet(val title: String, val depth: Int) {
    Options(tr("Опции"), 0),
    Toc(tr("Главы"), 0),
    Text(tr("Текст"), 1),
    Scroll(tr("Листание"), 1),
    Theme(tr("Тема"), 1),
    Panel(tr("Панель"), 1),
    Gestures(tr("Жесты"), 1),
    Screen(tr("Экран"), 1),
    Sound(tr("Звук"), 1),
    Atmosphere(tr("Атмосфера"), 1),
    Selection(tr("Выделение"), 1),
    Dual(tr("Двуязычное"), 1),
    Listen(tr("Чтение вслух"), 1),
    Profiles(tr("Профили чтения"), 1),
    ClubNote(tr("Заметка клуба"), 0),
    Fonts(tr("Шрифт"), 2),
    Notes(tr("Заметки"), 0),
    Bookmarks(tr("Закладки"), 0),
    People(tr("Персонажи"), 0),
    Gallery(tr("Иллюстрации"), 0),
    Quote(tr("Цитата"), 0),
    NoteEditor(tr("Заметка"), 3),
    AiMenu(tr("ИИ"), 0),
    AiChat(tr("ИИ"), 0),
    AiSetup(tr("Нейросети"), 1),
    Search(tr("Поиск"), 0),
    Jump(tr("Переход"), 0),
    AiChapter(tr("ИИ по главе"), 1),
    Heroes(tr("Герои книги"), 1),
    HeroChat(tr("Герой"), 1),
    AiHistory(tr("История"), 1),
    Flag(tr("Флажок"), 2),
}

data class FlagInfo(
    val chapter: String? = null,
    val chapterPage: Int = 0,
    val chapterPages: Int = 0,
    val bookPage: Int = 0,
    val bookPages: Int = 0,
    val progression: Double = 0.0,
    val minutesLeft: Int? = null,
)

object PdfViewNav {
    var toPages by mutableStateOf<(() -> Unit)?>(null)
}

class ReaderUiState {
    var speed by mutableStateOf<SpeedSession?>(null)
    var panelsVisible by mutableStateOf(false)
    private var sheetNow by mutableStateOf<ReaderSheet?>(null)
    private val sheetTrail = ArrayList<ReaderSheet>()
    var sheet: ReaderSheet?
        get() = sheetNow
        set(value) {
            val current = sheetNow
            when {
                value == null -> sheetTrail.clear()
                current == null || current == value -> {}
                current in NavSheets && value in NavSheets -> {}
                else -> {
                    val at = sheetTrail.lastIndexOf(value)
                    if (at >= 0) while (sheetTrail.size > at) sheetTrail.removeAt(sheetTrail.size - 1) else sheetTrail.add(current)
                }
            }
            sheetNow = value
        }

    fun sheetBack() {
        sheet = sheetTrail.lastOrNull()
    }
    var progression by mutableStateOf(0.0)
    var position by mutableStateOf<Int?>(null)
    var totalPositions by mutableIntStateOf(0)
    var chapterMarks by mutableStateOf<List<ChapterMark>>(emptyList())
    var chapter by mutableStateOf<String?>(null)
    var brightnessHint by mutableStateOf<Int?>(null)
    var selection by mutableStateOf<SelectionInfo?>(null)
    var handles by mutableStateOf<SelectionHandles?>(null)
    var flagTop by mutableStateOf(0f)
    var flagHeight by mutableStateOf(0)
    var handleColor by mutableIntStateOf(0xFF8FB3FF.toInt())
    var onHandleDrag: ((phase: Int, start: Boolean, x: Float, y: Float) -> Unit)? = null
    var onSelectionNext: (() -> Unit)? = null
    var footnote by mutableStateOf<FootnoteInfo?>(null)
    var autoActive by mutableStateOf(false)
    var autoPaused by mutableStateOf(false)
    var autoProgress by mutableFloatStateOf(0f)
    var autoCollapsed by mutableStateOf(false)
    var ttsCollapsed by mutableStateOf(false)
    var editor by mutableStateOf<NoteDraft?>(null)
    var aiSetupFromMenu by mutableStateOf(false)
    var ttsActive by mutableStateOf(false)
    var ttsPlaying by mutableStateOf(false)
    var audioLinked by mutableStateOf(false)
    var audioPlaying by mutableStateOf(false)
    var onAudioHere: () -> Unit = {}
    var ttsProblem by mutableStateOf<com.flerty.wikiflerty.tts.ReadAloud.Problem?>(null)
    var ttsSleep by mutableStateOf<com.flerty.wikiflerty.tts.SleepTimer?>(null)
    var askFinished by mutableStateOf(false)
    var nextVolume by mutableStateOf<NextVolume?>(null)
    var comic by mutableStateOf(false)
    var flagStyle by mutableStateOf(false)
    var comicMode by mutableStateOf("")
    var onComicMode: (String) -> Unit = {}
    var onOpenNext: (String) -> Unit = {}
    var previously by mutableStateOf<Int?>(null)
    var onPreviously: () -> Unit = {}
    var inkFlash by mutableStateOf(0)
    var chatFromHistory by mutableStateOf(false)
    var bookmarked by mutableStateOf(false)
    var dualStatus by mutableStateOf<String?>(null)
    var pageTurning by mutableStateOf(false)
    var quote by mutableStateOf<QuoteDraft?>(null)
    var person by mutableStateOf<com.flerty.wikiflerty.data.BookCharacter?>(null)
    var word by mutableStateOf<com.flerty.wikiflerty.data.DictionaryEntry?>(null)
    var personDraft by mutableStateOf<PersonDraft?>(null)
    var flagFor by mutableStateOf<String?>(null)
    var peopleFocus by mutableStateOf<String?>(null)
    var personAi by mutableStateOf<String?>(null)
    var personAiError by mutableStateOf<String?>(null)
    var translate by mutableStateOf<TranslateInfo?>(null)
    var returnTo by mutableStateOf<org.readium.r2.shared.publication.Locator?>(null)
    var feedPull by mutableStateOf<FeedPull?>(null)
    var coach by mutableStateOf(false)
    var chapterPage by mutableIntStateOf(0)
    var chapterPages by mutableIntStateOf(0)
    var bookPage by mutableIntStateOf(0)
    var bookPages by mutableIntStateOf(0)
    var minutesLeft by mutableStateOf<Int?>(null)
    var currentHref by mutableStateOf<String?>(null)
    var nameMark by mutableStateOf<com.flerty.wikiflerty.data.Bookmark?>(null)
    var illustration by mutableStateOf<IllustrationOpen?>(null)
    val optionsScroll = androidx.compose.foundation.ScrollState(0)

    fun flagInfo() = FlagInfo(chapter, chapterPage, chapterPages, bookPage, bookPages, progression, minutesLeft)
    var topPanelBottom = 0f
    var bottomPanelTop = Float.MAX_VALUE

    fun hideAll() {
        sheet = null
        panelsVisible = false
    }

    fun openEditor(draft: NoteDraft) {
        editor = draft
        panelsVisible = false
        sheet = ReaderSheet.NoteEditor
    }
}

data class TocItem(val title: String, val depth: Int, val link: Link, val locator: org.readium.r2.shared.publication.Locator? = null, val id: String? = null)

class TocActions(
    val custom: Boolean = false,
    val busy: Boolean = false,
    val onFind: () -> Unit = {},
    val onAdd: (String) -> Unit = {},
    val onRename: (TocItem, String) -> Unit = { _, _ -> },
    val onReset: () -> Unit = {},
    val onListen: ((TocItem) -> Unit)? = null,
    val onBookmark: ((TocItem) -> Unit)? = null,
    val onTranslate: ((TocItem) -> Unit)? = null,
)

data class ChapterMark(val at: Float, val item: TocItem)

data class SelectionHandles(val start: androidx.compose.ui.geometry.Offset?, val end: androidx.compose.ui.geometry.Offset?, val more: Boolean = false)

@Composable
private fun SelectionHandleLayer(state: ReaderUiState, handleStyle: String) {
    val kept = remember { arrayOf<SelectionHandles?>(null) }
    state.handles?.let { kept[0] = it }
    val showDots = state.handles != null && state.sheet == null
    val color = Color(state.handleColor)
    val style = HandleStyle.of(handleStyle)
    AnimatedVisibility(showDots, enter = fadeIn(Motion.fade(120)), exit = fadeOut(Motion.fade(220))) {
        val k = kept[0]
        if (k != null) {
            Box(Modifier.fillMaxSize()) {
                k.start?.let { HandleDot(it, true, color, state, style) }
                k.end?.let { HandleDot(it, false, color, state, style) }
            }
        }
    }
    val h = state.handles
    val end = h?.end
    val showNext = h != null && h.more && end != null && state.sheet == null
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenW = with(density) { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val screenH = with(density) { androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp.toPx() }
    var pillW by remember { mutableFloatStateOf(with(density) { 104.dp.toPx() }) }
    val pillH = with(density) { 34.dp.toPx() }
    val target = remember { arrayOf<androidx.compose.ui.geometry.Offset?>(null) }
    if (showNext && end != null) {
        val floor = (if (state.flagTop > 0f) state.flagTop else screenH - with(density) { 64.dp.toPx() }) - with(density) { 6.dp.toPx() }
        val y = minOf(end.y + with(density) { 6.dp.toPx() }, floor - pillH)
        val edge = with(density) { 12.dp.toPx() }
        val gap = with(density) { 30.dp.toPx() }
        val left = end.x - gap - pillW
        val x = (if (left >= edge) left else end.x + gap + with(density) { 20.dp.toPx() }).coerceIn(edge, maxOf(edge, screenW - pillW - edge))
        target[0] = androidx.compose.ui.geometry.Offset(x, y)
    }
    val spot = target[0]
    val pos = remember { androidx.compose.animation.core.Animatable(androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset.Companion.VectorConverter) }
    val placed = remember { booleanArrayOf(false) }
    LaunchedEffect(spot, showNext) {
        if (spot == null) return@LaunchedEffect
        if (!placed[0] || !showNext) {
            pos.snapTo(spot)
            placed[0] = showNext
        } else {
            pos.animateTo(spot, androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 520f))
        }
    }
    LaunchedEffect(showNext) { if (!showNext) placed[0] = false }
    androidx.compose.animation.AnimatedVisibility(
        visible = showNext,
        enter = fadeIn(Motion.fade(220)) + scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 420f), initialScale = 0.6f),
        exit = fadeOut(Motion.fade(220)) + scaleOut(Motion.tween(240), targetScale = 0.7f),
        modifier = Modifier.offset {
            val p = if (placed[0]) pos.value else (spot ?: androidx.compose.ui.geometry.Offset.Zero)
            androidx.compose.ui.unit.IntOffset(p.x.roundToInt(), p.y.roundToInt())
        },
    ) {
        val nextFeedback = com.flerty.wikiflerty.ui.LocalFeedback.current
        SelectionNextBar(color, Modifier.onSizeChanged { pillW = it.width.toFloat() }) {
            nextFeedback?.play(FeedbackSound.Page)
            state.onSelectionNext?.invoke()
        }
    }
}

@Composable
private fun HandleDot(point: androidx.compose.ui.geometry.Offset, start: Boolean, color: Color, state: ReaderUiState, style: HandleStyle) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val box = with(density) { 44.dp.toPx() }
    val dot = with(density) { 20.dp.toPx() }
    val pad = (box - dot) / 2f
    val screen = with(density) { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val edge = with(density) { 10.dp.toPx() }
    val flip = style == HandleStyle.Drop && (if (start) point.x - dot < edge else point.x + dot > screen - edge)
    val side = start != flip
    val left = if (side) point.x - dot - pad else point.x - pad
    val top = point.y - with(density) { 2.dp.toPx() }
    val coords = remember { arrayOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    Box(
        Modifier
            .offset { androidx.compose.ui.unit.IntOffset(left.roundToInt(), top.roundToInt()) }
            .size(44.dp)
            .onGloballyPositioned { coords[0] = it }
            .pointerInput(start) {
                fun abs(p: androidx.compose.ui.geometry.Offset) = coords[0]?.localToRoot(p) ?: p
                detectDragGestures(
                    onDragStart = { o -> abs(o).let { state.onHandleDrag?.invoke(0, start, it.x, it.y) } },
                    onDragEnd = { state.onHandleDrag?.invoke(2, start, 0f, 0f) },
                    onDragCancel = { state.onHandleDrag?.invoke(2, start, 0f, 0f) },
                    onDrag = { change, _ ->
                        change.consume()
                        abs(change.position).let { state.onHandleDrag?.invoke(1, start, it.x, it.y) }
                    },
                )
            },
    ) {
        androidx.compose.foundation.Canvas(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 2.dp)
                .size(20.dp),
        ) {
            drawSelectionHandle(style, side, color, androidx.compose.ui.geometry.Offset(if (side) size.width else 0f, 0f), 1.dp.toPx())
        }
    }
}

private val SelectedSegment get() = AppColors.AccentTintStrong
private val FlagBackground get() = AppColors.Panel.copy(alpha = 0.94f)

object ReaderReveal {
    var run: ((Float, Float, () -> Unit) -> Unit)? = null
}

object TouchShields {
    private val rects = java.util.concurrent.ConcurrentHashMap<Any, androidx.compose.ui.geometry.Rect>()
    fun put(key: Any, rect: androidx.compose.ui.geometry.Rect) { rects[key] = rect }
    fun remove(key: Any) { rects.remove(key) }
    fun hit(x: Float, y: Float): Boolean = rects.values.any { it.contains(androidx.compose.ui.geometry.Offset(x, y)) }
}

private fun Modifier.blockTaps(): Modifier = composed {
    val key = remember { Any() }
    androidx.compose.runtime.DisposableEffect(key) { onDispose { TouchShields.remove(key) } }
    this
        .onGloballyPositioned { c -> if (c.isAttached) TouchShields.put(key, c.boundsInWindow()) }
        .pointerInput(Unit) { detectTapGestures { } }
}

@Composable
fun ReaderOverlay(
    state: ReaderUiState,
    settings: ReaderSettings,
    fonts: List<FontEntry>,
    title: String,
    cover: ImageBitmap?,
    toc: List<TocItem>,
    onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onTocSelect: (TocItem) -> Unit,
    onBack: () -> Unit,
    tocActions: TocActions = TocActions(),
    onDualClear: () -> Unit = {},
    notes: List<com.flerty.wikiflerty.data.Note>,
    noteActions: NoteActions,
    ai: AiBridge,
    onEdgeTap: (left: Boolean, at: Offset) -> Unit,
    onBrightnessPreview: (Double) -> Unit,
    onMarkFinished: () -> Unit = {},
    tts: TtsActions,
    bookLanguage: String?,
    onInstallVoices: () -> Unit,
    onSeek: (Double) -> Unit = {},
    search: SearchActions,
    onFootnoteGo: (String) -> Unit = {},
    auto: AutoActions,
    bookmarks: List<com.flerty.wikiflerty.data.Bookmark> = emptyList(),
    bookmarkActions: BookmarkActions,
    quoteActions: QuoteActions,
    people: List<com.flerty.wikiflerty.data.BookCharacter> = emptyList(),
    peopleActions: PeopleActions? = null,
    translateActions: TranslateActions? = null,
    onReturn: () -> Unit = {},
    onCoachDone: () -> Unit = {},
    illustrations: List<com.flerty.wikiflerty.data.Illustration> = emptyList(),
    illustrationActions: IllustrationActions? = null,
    bookId: String = "",
) {
    val progressText = progressText(state, settings)
    val flagSpace = if (settings.showFlag && state.flagHeight > 0) {
        with(androidx.compose.ui.platform.LocalDensity.current) { state.flagHeight.toDp() } + 22.dp
    } else {
        0.dp
    }
    val panelGap = maxOf(PanelGap, flagSpace)
    val miniGap = maxOf(MiniBottom, flagSpace + 4.dp)
    val feedback = LocalFeedback.current
    val view = LocalView.current
    var about by remember { mutableStateOf(false) }
    if (about) {
        val app = LocalContext.current.applicationContext as com.flerty.wikiflerty.App
        val books by app.library.books.collectAsStateWithLifecycle()
        val book = books.firstOrNull { it.id == bookId }
        val coverFile = remember(book?.id) { book?.let { app.library.coverFile(it) } }
        if (book != null) {
            com.flerty.wikiflerty.ui.BookSheet(book, coverFile, onRead = {}, onDelete = {}, onDismiss = { about = false }, inReader = true)
        }
    }

    BackHandler(enabled = state.illustration != null || state.sheet != null || state.panelsVisible || state.selection != null || state.footnote != null || state.person != null || state.word != null || state.translate != null) {
        val sheet = state.sheet
        when {
            state.illustration != null -> state.illustration = null
            state.footnote != null -> state.footnote = null
            state.translate != null && sheet == null -> translateActions?.onClose?.invoke() ?: run { state.translate = null }
            state.person != null && sheet == null -> state.person = null
            state.word != null && sheet == null -> state.word = null
            state.selection != null && sheet == null -> noteActions.onSelectionClose()
            sheet == null -> state.panelsVisible = false
            else -> state.sheetBack()
        }
        feedback?.play(FeedbackSound.Close, view)
    }

    Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {

        if (state.sheet != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        feedback?.play(FeedbackSound.Close, view)
                        state.sheet = null
                    },
            )
        }


        if (settings.showFlag) {
            val flagAlpha by animateFloatAsState(if (state.feedPull?.dir == 1) 0f else 1f, Motion.tween(160), label = "flag-hide")
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                    .onGloballyPositioned { c ->
                        state.flagTop = c.positionInRoot().y
                        state.flagHeight = c.size.height
                    }
                    .graphicsLayer { alpha = flagAlpha },
            ) {
                ProgressFlag(
                    info = state.flagInfo(),
                    settings = settings,
                    onClick = { state.sheet = ReaderSheet.Flag },
                    modifier = Modifier.align(
                        when (settings.flagAlign) {
                            "left" -> Alignment.CenterStart
                            "right" -> Alignment.CenterEnd
                            else -> Alignment.Center
                        },
                    ),
                )
            }
        }

        val lastPull = remember { arrayOf(FeedPull(1, 0f, true)) }
        state.feedPull?.let { lastPull[0] = it }
        AnimatedVisibility(
            visible = state.feedPull != null && state.sheet == null,
            enter = fadeIn(Motion.fade(140)) + scaleIn(Motion.tween(220), initialScale = 0.6f),
            exit = fadeOut(Motion.fade(160)) + scaleOut(Motion.tween(200), targetScale = 0.7f),
            modifier = Modifier
                .align(if (lastPull[0].dir > 0) Alignment.BottomCenter else Alignment.TopCenter)
                .padding(top = 6.dp, bottom = 4.dp),
        ) {
            FeedBadge(lastPull[0], settings)
        }

        LaunchedEffect(state.ttsActive) {
            if (!state.ttsActive) state.ttsCollapsed = false
        }
        AnimatedVisibility(
            visible = state.ttsActive && !state.ttsCollapsed && state.sheet == null && !state.panelsVisible,
            enter = fadeIn(Motion.fade(220)) + slideInVertically(Motion.tween(260)) { it / 2 },
            exit = fadeOut(Motion.fade(180)) + slideOutVertically(Motion.tween(220)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = panelGap),
        ) {
            TtsBar(state.ttsPlaying, settings.ttsSpeed, tts, onHide = { state.ttsCollapsed = true })
        }
        AnimatedVisibility(
            visible = state.ttsActive && state.ttsCollapsed && state.sheet == null && !state.panelsVisible,
            enter = fadeIn(Motion.fade(200)) + slideInHorizontally(Motion.tween(260)) { -it },
            exit = fadeOut(Motion.fade(160)) + slideOutHorizontally(Motion.tween(220)) { -it },
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = miniGap),
        ) {
            TtsMini(state.ttsPlaying) { state.ttsCollapsed = false }
        }

        val askShown = state.askFinished && state.sheet == null && !state.panelsVisible && state.returnTo == null && state.footnote == null
        val audioLift by androidx.compose.animation.core.animateDpAsState(if (askShown) maxOf(FlagBottom + 44.dp, flagSpace + 8.dp) + 60.dp else miniGap, Motion.tween(260), label = "audioLift")
        AnimatedVisibility(
            visible = state.audioLinked && !state.ttsActive && state.sheet == null && !state.panelsVisible,
            enter = fadeIn(Motion.fade(200)) + slideInHorizontally(Motion.tween(260)) { -it },
            exit = fadeOut(Motion.fade(160)) + slideOutHorizontally(Motion.tween(220)) { -it },
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = audioLift),
        ) {
            AudioFollowPill(state.audioPlaying) { state.onAudioHere() }
        }

        val problem = state.ttsProblem
        AnimatedVisibility(
            visible = problem != null && state.sheet == null,
            enter = fadeIn(Motion.fade(220)),
            exit = fadeOut(Motion.fade(160)),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = panelGap + 80.dp),
        ) {
            val last = remember { arrayOf<com.flerty.wikiflerty.tts.ReadAloud.Problem?>(null) }
            problem?.let { last[0] = it }
            last[0]?.let { TtsProblemPrompt(it, onInstall = { state.ttsProblem = null; onInstallVoices() }, onDismiss = { state.ttsProblem = null }, onVoices = { state.ttsProblem = null; state.sheet = ReaderSheet.Listen }) }
        }

        AnimatedVisibility(
            visible = state.askFinished && state.sheet == null && !state.panelsVisible && state.returnTo == null && state.footnote == null,
            enter = fadeIn(Motion.fade(260)) + slideInVertically(Motion.tween(300)) { it / 2 },
            exit = fadeOut(Motion.fade(180)),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = maxOf(FlagBottom + 44.dp, flagSpace + 8.dp), start = 16.dp, end = 16.dp),
        ) {
            FinishedPrompt(onMark = onMarkFinished, onDismiss = { state.askFinished = false })
        }

        AnimatedVisibility(
            visible = state.nextVolume != null && !state.askFinished && state.sheet == null && !state.panelsVisible && state.returnTo == null && state.footnote == null,
            enter = fadeIn(Motion.fade(260)) + slideInVertically(Motion.tween(300)) { it / 2 },
            exit = fadeOut(Motion.fade(180)),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = maxOf(FlagBottom + 44.dp, flagSpace + 8.dp), start = 16.dp, end = 16.dp),
        ) {
            val last = remember { arrayOf<NextVolume?>(null) }
            state.nextVolume?.let { last[0] = it }
            last[0]?.let { next -> NextVolumePrompt(next, onOpen = { state.nextVolume = null; state.onOpenNext(next.id) }, onDismiss = { state.nextVolume = null }) }
        }

        AnimatedVisibility(
            visible = state.previously != null && state.nextVolume == null && !state.askFinished && state.sheet == null && !state.panelsVisible && state.returnTo == null && state.footnote == null,
            enter = fadeIn(Motion.fade(260)) + slideInVertically(Motion.tween(300)) { it / 2 },
            exit = fadeOut(Motion.fade(180)),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = maxOf(FlagBottom + 44.dp, flagSpace + 8.dp), start = 16.dp, end = 16.dp),
        ) {
            val last = remember { intArrayOf(0) }
            state.previously?.let { last[0] = it }
            PreviouslyPrompt(last[0], onOpen = { state.previously = null; state.onPreviously() }, onDismiss = { state.previously = null })
        }

        InkFlash(state.inkFlash)


        AnimatedVisibility(
            visible = state.brightnessHint != null,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            BrightnessHint(state.brightnessHint ?: 0)
        }

        if (bookId.isNotEmpty()) {
            ReaderTimerChip(bookId, hidden = state.panelsVisible, modifier = Modifier.align(Alignment.TopCenter))
        }

        val quick: (QuickButton) -> Unit = { button ->
            when (button) {
                QuickButton.Toc -> state.sheet = ReaderSheet.Toc
                QuickButton.Font -> state.sheet = ReaderSheet.Text
                QuickButton.Theme -> state.sheet = ReaderSheet.Theme
                QuickButton.Scroll -> state.sheet = ReaderSheet.Scroll
                QuickButton.Screen -> state.sheet = ReaderSheet.Screen
                QuickButton.Notes -> state.sheet = ReaderSheet.Notes
                QuickButton.Bookmarks -> state.sheet = ReaderSheet.Bookmarks
                QuickButton.People -> {
                    state.peopleFocus = null
                    state.sheet = ReaderSheet.People
                }
                QuickButton.Listen -> state.sheet = ReaderSheet.Listen
                QuickButton.Search -> state.sheet = ReaderSheet.Search
                QuickButton.Auto -> auto.onStart()
                QuickButton.AiPreviously, QuickButton.AiRecap, QuickButton.AiQuiz, QuickButton.AiTeacher -> if (ai.manager.current() == null) {
                    state.sheet = ReaderSheet.AiChapter
                } else {
                    ai.onChapter(
                        when (button) {
                            QuickButton.AiPreviously -> AiAction.Previously
                            QuickButton.AiRecap -> AiAction.Recap
                            QuickButton.AiQuiz -> AiAction.Quiz
                            else -> AiAction.Teacher
                        },
                    )
                    state.sheet = ReaderSheet.AiChat
                }
                QuickButton.AiHeroes -> state.sheet = if (ai.manager.current() == null) ReaderSheet.AiChapter else ReaderSheet.Heroes
                QuickButton.AiHistory -> state.sheet = ReaderSheet.AiHistory
                QuickButton.Discuss -> com.flerty.wikiflerty.ui.CommunityNav.readerDiscuss?.invoke()
                QuickButton.Ambience -> state.sheet = ReaderSheet.Atmosphere
                QuickButton.Profile -> {
                    ProfilesNav.editing = null
                    state.sheet = ReaderSheet.Profiles
                }
            }
        }
        val extra = remember(settings.quickButtons) { QuickButton.entries.filter { it.id !in settings.quickButtons && it != QuickButton.Discuss } }

        AnimatedVisibility(
            visible = state.panelsVisible,
            enter = fadeIn(Motion.fade(200)) + slideInVertically(Motion.tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { -it },
            exit = fadeOut(Motion.fade(200)) + slideOutVertically(Motion.tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { -it },
            modifier = Modifier.align(Alignment.TopCenter).onGloballyPositioned { state.topPanelBottom = it.boundsInWindow().bottom },
        ) {
            val shelfApp = LocalContext.current.applicationContext as com.flerty.wikiflerty.App
            val shelfBook = remember(bookId) { shelfApp.library.find(bookId) }
            TopPanel(
                title = title,
                cover = cover,
                coverTitle = shelfBook?.title ?: title,
                coverAuthor = shelfBook?.author.orEmpty(),
                chapter = state.chapter,
                progression = state.progression,
                progressText = progressText,
                totalPositions = state.totalPositions,
                marks = state.chapterMarks,
                inPages = settings.progressInPages,
                onBack = onBack,
                onListen = { state.sheet = ReaderSheet.Listen },
                onSearch = { state.sheet = ReaderSheet.Search },
                onToc = { state.sheet = ReaderSheet.Toc },
                onAbout = { about = true },
                onSeek = onSeek,
                onChapter = { dir ->
                    val p = state.progression.toFloat()
                    val marks = state.chapterMarks
                    val target = if (dir > 0) {
                        marks.firstOrNull { it.at > p + 0.0005f }
                    } else {
                        val current = marks.lastOrNull { it.at <= p + 0.0005f }
                        if (current != null && p - current.at > 0.004f) current else marks.lastOrNull { it.at < (current?.at ?: p) - 0.0001f }
                    }
                    target?.let { onTocSelect(it.item) }
                },
                bookmarked = state.bookmarked,
                onBookmark = bookmarkActions.onToggle,
                onJump = { state.sheet = ReaderSheet.Jump },
                extra = extra,
                onQuick = quick,
            )
        }

        AnimatedVisibility(
            visible = state.panelsVisible && state.sheet == null,
            enter = fadeIn(Motion.fade(220)) + slideInVertically(Motion.tween(260)) { it / 2 },
            exit = fadeOut(Motion.fade(180)) + slideOutVertically(Motion.tween(220)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter).onGloballyPositioned { state.bottomPanelTop = it.boundsInWindow().top },
        ) {
            BottomPanel(
                buttons = settings.quickButtons.mapNotNull { QuickButton.of(it) },
                onButton = quick,
                onOptions = {
                    state.optionsScroll.dispatchRawDelta(-state.optionsScroll.value.toFloat())
                    state.sheet = ReaderSheet.Options
                },
                bottom = panelGap,
            )
        }

        AnimatedVisibility(
            visible = state.sheet != null,
            enter = slideInVertically(com.flerty.wikiflerty.ui.SheetMotion.enter()) { it + it / 12 },
            exit = slideOutVertically(com.flerty.wikiflerty.ui.SheetMotion.exit()) { it + it / 12 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val last = remember { arrayOf(ReaderSheet.Options) }
            state.sheet?.let { last[0] = it }
            SheetFrame {
                AnimatedContent(
                    targetState = last[0],
                    contentKey = { if (it in NavSheets) ReaderSheet.Toc else it },
                    transitionSpec = { com.flerty.wikiflerty.ui.Rise.swap(snapSize = true) },
                    label = "sheet",
                ) { sheet ->
                    Box(Modifier.riseEnter()) {
                    SheetContent(
                        tts = tts,
                        ttsActive = state.ttsActive,
                        ttsPlaying = state.ttsPlaying,
                        ttsSleep = state.ttsSleep,
                        bookLanguage = bookLanguage,
                        search = search,
                        auto = auto,
                        jump = JumpInfo(state.progression, state.position, state.totalPositions, onSeek),
                        flag = state.flagInfo(),
                        currentHref = state.currentHref,
                        chapter = state.chapter,
                        comicMode = state.comicMode.takeIf { state.comic },
                        onComicMode = state.onComicMode,
                        sheet = sheet,
                        settings = settings,
                        fonts = fonts,
                        toc = toc,
                        tocActions = tocActions,
                        onDualClear = onDualClear,
                        dualStatus = state.dualStatus,
                        notes = notes,
                        bookmarks = bookmarks,
                        bookmarkActions = bookmarkActions,
                        people = people,
                        peopleFocus = state.peopleFocus,
                        illustrations = illustrations,
                        illustrationActions = illustrationActions,
                        optionsScroll = state.optionsScroll,
                        onPerson = { state.personDraft = it },
                        onFlag = { state.flagStyle = true },
                        quote = state.quote,
                        quoteActions = quoteActions,
                        editor = state.editor,
                        noteActions = noteActions,
                        ai = ai,
                        aiSetupFromMenu = state.aiSetupFromMenu,
                        chatFromHistory = state.chatFromHistory,
                        onSettingsChange = onSettingsChange,
                        onOpen = {
                            if (it == ReaderSheet.AiSetup) state.aiSetupFromMenu = state.sheet == ReaderSheet.AiMenu
                            state.sheet = it
                        },
                        onClose = { state.sheet = null },
                        onEditNote = { note ->
                            state.editor = NoteDraft(note.id, note.locator, note.text, note.note, note.color, fromList = true)
                            state.sheet = ReaderSheet.NoteEditor
                        },
                        onTocSelect = {
                            state.hideAll()
                            onTocSelect(it)
                        },
                    )
                    }
                }
            }
        }
    }

    val searchState = search.state
    val dockBottom = maxOf(
        56.dp,
        if (settings.showFlag && state.flagHeight > 0) {
            maxOf(MiniBottom, with(androidx.compose.ui.platform.LocalDensity.current) { state.flagHeight.toDp() } + 26.dp)
        } else {
            MiniBottom
        },
    )
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.systemBars).padding(bottom = dockBottom),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom),
    ) {
        AnimatedVisibility(
            visible = state.returnTo != null && state.sheet == null && state.selection == null && state.footnote == null &&
                state.translate == null && state.person == null && state.word == null && !state.panelsVisible,
            enter = fadeIn(Motion.fade(200)) + scaleIn(Motion.tween(260), initialScale = 0.85f) + androidx.compose.animation.expandVertically(Motion.tween(240), expandFrom = Alignment.Bottom),
            exit = fadeOut(Motion.fade(160)) + scaleOut(Motion.tween(200), targetScale = 0.9f) + androidx.compose.animation.shrinkVertically(Motion.tween(220), shrinkTowards = Alignment.Bottom),
            modifier = Modifier.align(Alignment.End).padding(end = 16.dp),
        ) {
            ReturnPill(onReturn = onReturn, onDismiss = { state.returnTo = null })
        }
        AnimatedVisibility(
            visible = searchState.current >= 0 && searchState.results.isNotEmpty() && state.sheet == null &&
                state.selection == null && state.footnote == null && state.word == null && state.person == null && state.translate == null && !state.panelsVisible && !state.autoActive,
            enter = fadeIn(Motion.fade(200)) + slideInVertically(Motion.tween(240)) { it / 2 } + androidx.compose.animation.expandVertically(Motion.tween(240), expandFrom = Alignment.Bottom),
            exit = fadeOut(Motion.fade(160)) + androidx.compose.animation.shrinkVertically(Motion.tween(220), shrinkTowards = Alignment.Bottom),
        ) {
            SearchNavBar(search, onReopen = { state.sheet = ReaderSheet.Search }, modifier = Modifier)
        }
        AnimatedVisibility(
            visible = state.autoActive && !state.autoCollapsed && state.sheet == null && state.footnote == null && state.selection == null && !state.panelsVisible,
            enter = fadeIn(Motion.fade(200)) + slideInVertically(Motion.tween(240)) { it / 2 } + androidx.compose.animation.expandVertically(Motion.tween(240), expandFrom = Alignment.Bottom),
            exit = fadeOut(Motion.fade(160)) + slideOutVertically(Motion.tween(220)) { it } + androidx.compose.animation.shrinkVertically(Motion.tween(220), shrinkTowards = Alignment.Bottom),
        ) {
            AutoBar(
                paused = state.autoPaused,
                progress = if (settings.scroll) null else state.autoProgress,
                label = AutoScroll.label(settings.autoSpeed, settings.scroll),
                onToggle = auto.onToggle,
                onSlower = { onSettingsChange { it.copy(autoSpeed = (it.autoSpeed - 1).coerceAtLeast(1)) } },
                onFaster = { onSettingsChange { it.copy(autoSpeed = (it.autoSpeed + 1).coerceAtMost(10)) } },
                onStop = auto.onStop,
                onCollapse = { state.autoCollapsed = true },
            )
        }
    }

    AnimatedVisibility(
        visible = state.autoActive && state.autoCollapsed && state.sheet == null && state.footnote == null && state.selection == null && !state.panelsVisible,
        enter = fadeIn(Motion.fade(200)) + slideInHorizontally(Motion.tween(260)) { -it },
        exit = fadeOut(Motion.fade(160)) + slideOutHorizontally(Motion.tween(220)) { -it },
        modifier = Modifier.align(Alignment.BottomStart).windowInsetsPadding(WindowInsets.systemBars).padding(start = 16.dp, bottom = miniGap),
    ) {
        AutoMini(
            paused = state.autoPaused,
            progress = if (settings.scroll) null else state.autoProgress,
            onExpand = { state.autoCollapsed = false },
        )
    }

    val popupLift = if (settings.showFlag && state.flagHeight > 0) {
        with(androidx.compose.ui.platform.LocalDensity.current) { state.flagHeight.toDp() } + 22.dp
    } else {
        16.dp
    }
    AnimatedVisibility(
        visible = state.footnote != null && state.sheet == null,
        enter = fadeIn(Motion.fade(200)) + slideInVertically(Motion.tween(260)) { it / 3 },
        exit = fadeOut(Motion.fade(160)) + slideOutVertically(Motion.tween(200)) { it / 3 },
        modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.systemBars).padding(bottom = popupLift),
    ) {
        val last = remember { arrayOf<FootnoteInfo?>(null) }
        state.footnote?.let { last[0] = it }
        val note = last[0]
        if (note != null) {
            FootnotePopup(
                note = note,
                onGo = {
                    state.footnote = null
                    onFootnoteGo(note.url)
                },
                onClose = { state.footnote = null },
                modifier = Modifier.blockTaps(),
            )
        }
    }

    AnimatedVisibility(
        visible = state.person != null && state.sheet == null,
        enter = fadeIn(Motion.fade(200)) + slideInVertically(Motion.tween(260)) { it / 3 },
        exit = fadeOut(Motion.fade(160)) + slideOutVertically(Motion.tween(200)) { it / 3 },
        modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.systemBars).padding(bottom = popupLift),
    ) {
        val last = remember { arrayOf<com.flerty.wikiflerty.data.BookCharacter?>(null) }
        state.person?.let { last[0] = it }
        val person = last[0]
        if (person != null) {
            PersonPopup(
                person = person,
                onEdit = { state.personDraft = PersonDraft(person.id, person.name, person.note) },
                onClose = { state.person = null },
                modifier = Modifier.blockTaps(),
            )
        }
    }

    AnimatedVisibility(
        visible = state.word != null && state.sheet == null,
        enter = fadeIn(Motion.fade(200)) + slideInVertically(Motion.tween(260)) { it / 3 },
        exit = fadeOut(Motion.fade(160)) + slideOutVertically(Motion.tween(200)) { it / 3 },
        modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.systemBars).padding(bottom = popupLift),
    ) {
        val last = remember { arrayOf<com.flerty.wikiflerty.data.DictionaryEntry?>(null) }
        state.word?.let { last[0] = it }
        val entry = last[0]
        if (entry != null) {
            androidx.compose.runtime.key(entry.id) {
                WordPopup(entry, onClose = { state.word = null }, modifier = Modifier.blockTaps())
            }
        }
    }

    AnimatedVisibility(
        visible = state.translate != null && state.sheet == null && translateActions != null,
        enter = fadeIn(Motion.fade(200)) + slideInVertically(Motion.tween(260)) { it / 3 },
        exit = fadeOut(Motion.fade(160)) + slideOutVertically(Motion.tween(200)) { it / 3 },
        modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.systemBars).padding(bottom = popupLift),
    ) {
        val last = remember { arrayOf<TranslateInfo?>(null) }
        state.translate?.let { last[0] = it }
        val info = last[0]
        if (info != null && translateActions != null) {
            TranslatePopup(info, translateActions, Modifier.blockTaps())
        }
    }

    state.nameMark?.let { mark ->
        androidx.compose.runtime.key(mark.id) {
            com.flerty.wikiflerty.ui.TextInputSheet(
                tr("Закладка"),
                mark.label,
                tr("Название закладки"),
                onDismiss = { state.nameMark = null },
                icon = AppIcons.Bookmark,
                maxLength = 80,
            ) { text -> bookmarkActions.onName(mark.id, text.trim()) }
        }
    }

    if (state.flagStyle) FlagSheet(settings, onSettingsChange, onDismiss = { state.flagStyle = false })

    state.flagFor?.let { id ->
        val p = people.firstOrNull { it.id == id }
        if (p != null) {
            androidx.compose.runtime.key(id) {
                FlagColorSheet(
                    settings,
                    tr("Флажок · {0}", p.name),
                    p.color,
                    onPick = { v -> peopleActions?.onUpdate?.invoke(p.copy(color = v)) },
                    onDismiss = {
                        state.flagFor = null
                        state.personDraft = PersonDraft(p.id, p.name, p.note)
                    },
                )
            }
        }
    }
    val draft = state.personDraft
    if (draft != null && peopleActions != null) {
        val known = draft.id?.let { id -> people.firstOrNull { it.id == id } }
        androidx.compose.runtime.key(draft.id ?: draft) {
            if (known != null) {
                PersonProfileSheet(
                    person = known,
                    homeBookId = known.bookId,
                    aiBusy = state.personAi == known.id,
                    aiError = state.personAiError,
                    actions = peopleActions,
                    onDismiss = {
                        state.personDraft = null
                        state.personAiError = null
                    },
                    onOpen = { id ->
                        state.personAiError = null
                        state.personDraft = people.firstOrNull { it.id == id }?.let { PersonDraft(it.id, it.name, it.note) }
                    },
                )
            } else if (draft.id == null) {
                PersonSheet(draft, onDismiss = { state.personDraft = null }, actions = peopleActions)
            }
        }
    }

    SelectionHandleLayer(state, settings.handleStyle)

    val selection = state.selection
    AnimatedVisibility(
        visible = selection != null && state.sheet == null,
        enter = fadeIn(Motion.fade(220)),
        exit = fadeOut(Motion.fade(260)) + scaleOut(Motion.tween(280), targetScale = 0.92f),
    ) {
        val last = remember { arrayOf<SelectionInfo?>(null) }
        selection?.let { last[0] = it }
        val info = last[0] ?: return@AnimatedVisibility
        val kept = remember { arrayOf<SelectionHandles?>(null) }
        if (selection != null) state.handles?.let { kept[0] = it }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val menuHeight = with(density) { 58.dp.toPx() }
            val gap = with(density) { 12.dp.toPx() }
            val notch = maxOf(
                androidx.compose.foundation.layout.WindowInsets.displayCutout.getTop(density),
                androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(density),
            ).toFloat()
            val minY = notch + with(density) { (if (notch > 0f) 8.dp else 24.dp).toPx() }
            val maxY = with(density) { maxHeight.toPx() } - menuHeight - with(density) { 72.dp.toPx() }
            val handles = kept[0]
            val line = with(density) { 30.dp.toPx() }
            val drop = with(density) { 26.dp.toPx() }
            val hs = handles?.start
            val he = handles?.end
            val top = when {
                hs != null -> hs.y - line
                he != null -> he.y - line
                else -> info.top
            }
            val bottom = when {
                he != null -> he.y + drop
                hs != null -> hs.y + drop
                else -> info.bottom
            }
            val above = top - menuHeight - gap
            val below = bottom + gap
            val y = when {
                hs == null && he != null && below <= maxY -> below
                above >= minY -> above
                below <= maxY -> below
                else -> maxY
            }.coerceIn(minY, maxOf(minY, maxY))
            val layout = remember(settings.selectionButtons, settings.selectionMore) { settings.selectionLayout().let { (m, o) -> m to o.take(SelectionButton.MAX) } }
            val menuY = remember { androidx.compose.animation.core.Animatable(y) }
            val menuFeedback = com.flerty.wikiflerty.ui.LocalFeedback.current
            var placed by remember { mutableStateOf(false) }
            val known = handles != null
            LaunchedEffect(y, known) {
                if (!placed) {
                    if (!known) kotlinx.coroutines.delay(180)
                    menuY.snapTo(y)
                    placed = true
                    menuFeedback?.play(FeedbackSound.Pop)
                } else if (selection != null) {
                    menuY.animateTo(y, androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 420f))
                }
            }
            val shown by androidx.compose.animation.core.animateFloatAsState(if (placed) 1f else 0f, Motion.fade(160), label = "menu-in")
            SelectionMenu(
                markerColor = settings.markerColor,
                palette = settings.noteColors,
                actions = noteActions,
                main = layout.first,
                more = layout.second,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { androidx.compose.ui.unit.IntOffset(0, menuY.value.roundToInt()) }
                    .graphicsLayer {
                        alpha = shown
                        val s = 0.96f + 0.04f * shown
                        scaleX = s
                        scaleY = s
                    },
            )
        }
    }
    }

    androidx.compose.animation.AnimatedVisibility(
        visible = state.speed != null,
        enter = fadeIn(Motion.fade(220)),
        exit = fadeOut(Motion.fade(200)),
    ) {
        val kept = remember { arrayOf<SpeedSession?>(null) }
        state.speed?.let { kept[0] = it }
        kept[0]?.let { session -> SpeedReader(session) { i -> state.speed = null; auto.onSpeedClose(i) } }
    }

    AnimatedVisibility(
        visible = state.coach,
        enter = fadeIn(Motion.fade(300)),
        exit = fadeOut(Motion.fade(220)),
    ) {
        ReaderCoach(settings.scroll, settings.leftTapForward) { onCoachDone() }
    }
    if (illustrationActions != null) {
        AnimatedVisibility(
            visible = state.illustration != null,
            enter = fadeIn(Motion.fade(220)) + scaleIn(Motion.tween(300), initialScale = 0.94f),
            exit = fadeOut(Motion.fade(200)) + scaleOut(Motion.tween(240), targetScale = 0.96f),
        ) {
            val last = remember { arrayOf<IllustrationOpen?>(null) }
            state.illustration?.let { last[0] = it }
            val open = last[0]
            if (open != null) {
                androidx.compose.runtime.key(open.href) {
                    IllustrationViewer(
                        open = open,
                        entry = illustrations.firstOrNull { it.href == open.href },
                        palette = settings.noteColors,
                        actions = illustrationActions,
                        onClose = { state.illustration = null },
                    )
                }
            }
        }
    }
}

@Composable
private fun ReturnPill(onReturn: () -> Unit, onDismiss: () -> Unit) {
    val shape = appCorner(22)
    Row(
        Modifier.height(44.dp).panelSurface(shape, elevation = 12.dp).padding(start = 4.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .height(38.dp)
                .liveClick(appCorner(19), sound = FeedbackSound.Back, onClick = onReturn)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(AppIcons.Back, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
            Text(tr("К тексту"), color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Box(
            Modifier.size(36.dp).liveClick(CircleShape, sound = FeedbackSound.Close, pressedScale = 0.85f, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Close, tr("Скрыть"), tint = AppColors.Muted, modifier = Modifier.size(15.dp)) }
    }
}

private fun progressText(state: ReaderUiState, settings: ReaderSettings): String {
    val position = state.position
    if (settings.progressInPages && state.bookPages > 0) return "${state.bookPage}/${state.bookPages}"
    return if (settings.progressInPages && position != null && state.totalPositions > 0) {
        "$position/${state.totalPositions}"
    } else {
        "${(state.progression * 100).roundToInt().coerceIn(0, 100)}%"
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ProgressFlag(info: FlagInfo, settings: ReaderSettings, onClick: (() -> Unit)?, modifier: Modifier) {
    val k = settings.flagSize.toFloat().coerceIn(0.8f, 1.0f)
    val shape = appCorner(12)
    val bg = settings.flagBackground
    val shadow = if (bg) null else androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.45f), androidx.compose.ui.geometry.Offset(0f, 1f), 3f)
    val style = androidx.compose.ui.text.TextStyle(fontSize = (12 * k).sp, shadow = shadow)
    val context = androidx.compose.ui.platform.LocalContext.current
    var clock by remember { mutableStateOf("") }
    if (settings.flagClock) {
        LaunchedEffect(Unit) {
            val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
            while (true) {
                clock = java.time.LocalTime.now().format(fmt)
                kotlinx.coroutines.delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }
    var battery by remember { mutableIntStateOf(-1) }
    if (settings.flagBattery) {
        androidx.compose.runtime.DisposableEffect(Unit) {
            val receiver = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: android.content.Context?, intent: android.content.Intent?) {
                    val level = intent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
                    val scale = intent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
                    if (level >= 0 && scale > 0) battery = level * 100 / scale
                }
            }
            val sticky = context.registerReceiver(receiver, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            receiver.onReceive(context, sticky)
            onDispose { runCatching { context.unregisterReceiver(receiver) } }
        }
    }
    val items = buildList {
        val book = settings.flagBookPages && info.bookPages > 0
        val chap = settings.flagChapterPages && info.chapterPages > 0
        when {
            book && chap -> add("pages" to "${info.bookPage}/${info.bookPages} (${info.chapterPage}/${info.chapterPages})")
            book -> add("pages" to "${info.bookPage}/${info.bookPages}")
            chap -> add("pages" to "${info.chapterPage}/${info.chapterPages}")
        }
        if (settings.flagPercent) add("percent" to "${(info.progression * 100).roundToInt().coerceIn(0, 100)}%")
        if (settings.flagTimeLeft) info.minutesLeft?.let { add("left" to if (it < 1) tr("<1 мин") else "≈" + com.flerty.wikiflerty.ui.StatsCalc.duration(it * 60_000L)) }
        if (settings.flagClock && clock.isNotEmpty()) add("clock" to clock)
    }
    val showChapter = settings.flagChapter && !info.chapter.isNullOrBlank()
    val showBattery = settings.flagBattery && battery >= 0
    if (!showChapter && items.isEmpty() && !showBattery) return
    var lastProgress by remember { mutableStateOf(info.progression) }
    var up by remember { mutableStateOf(true) }
    if (info.progression != lastProgress) {
        up = info.progression > lastProgress
        lastProgress = info.progression
    }
    val align = when (settings.flagAlign) {
        "left" -> Alignment.Start
        "right" -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    val textAlign = when (settings.flagAlign) {
        "left" -> androidx.compose.ui.text.style.TextAlign.Start
        "right" -> androidx.compose.ui.text.style.TextAlign.End
        else -> androidx.compose.ui.text.style.TextAlign.Center
    }
    val ease = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val surface = Modifier
        .widthIn(max = PanelMaxWidth)
        .fillMaxWidth()
        .clip(shape)
        .then(if (bg) Modifier.background(FlagBackground).border(1.dp, AppColors.PanelBorder, shape) else Modifier)
        .then(if (onClick != null) Modifier.liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.97f, onClick = onClick) else Modifier)
    val dot = @Composable { Box(Modifier.size((3 * k).dp).clip(CircleShape).background(AppColors.Faint)) }
    val value = @Composable { id: String, text: String ->
        AnimatedContent(
            targetState = text,
            transitionSpec = {
                val d = if (up) 1 else -1
                (fadeIn(tween(Motion.ms(240), easing = ease)) + slideInVertically(tween(Motion.ms(300), easing = ease)) { h -> h * d / 2 }) togetherWith
                    (fadeOut(tween(Motion.ms(150))) + slideOutVertically(tween(Motion.ms(260), easing = ease)) { h -> -h * d / 2 }) using
                    SizeTransform(clip = false) { _, _ -> tween(Motion.ms(300), easing = ease) }
            },
            contentAlignment = Alignment.Center,
            label = "flag-$id",
        ) { t -> Text(t, color = AppColors.Text, style = style, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
    }
    val stats: @Composable (Boolean) -> Unit = { lead ->
        items.forEachIndexed { i, (id, text) ->
            key(id) {
                if (i > 0 || lead) dot()
                value(id, text)
            }
        }
        if (showBattery) {
            key("battery") {
                if (lead || items.isNotEmpty()) dot()
                val tint = AppColors.Text
                val low = AppColors.Bad
                val level by animateFloatAsState(battery / 100f, tween(Motion.ms(500), easing = ease), label = "flag-battery")
                androidx.compose.foundation.Canvas(Modifier.size(width = (16 * k).dp, height = (9 * k).dp)) {
                    val sw = 1.2f * density
                    val bodyW = size.width - 2.5f * density
                    drawRoundRect(tint, size = androidx.compose.ui.geometry.Size(bodyW, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * density), style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
                    drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(bodyW + 0.5f * density, size.height * 0.3f), size = androidx.compose.ui.geometry.Size(1.8f * density, size.height * 0.4f))
                    val fillW = (bodyW - 2 * sw - 2f) * level
                    drawRect(if (battery <= 15) low else tint, topLeft = androidx.compose.ui.geometry.Offset(sw + 1f, sw + 1f), size = androidx.compose.ui.geometry.Size(fillW.coerceAtLeast(0f), size.height - 2 * sw - 2f))
                }
                value("battery", "$battery%")
            }
        }
    }
    val chapterText = @Composable { size: Float, mod: Modifier ->
        AnimatedContent(
            targetState = info.chapter.orEmpty(),
            transitionSpec = {
                fadeIn(tween(Motion.ms(320), delayMillis = Motion.ms(60), easing = ease)) togetherWith fadeOut(tween(Motion.ms(160))) using
                    SizeTransform(clip = false) { _, _ -> tween(Motion.ms(320), easing = ease) }
            },
            contentAlignment = Alignment.Center,
            modifier = mod,
            label = "flag-chapter",
        ) { title ->
            Text(
                title,
                color = AppColors.Muted,
                style = style.copy(fontSize = (size * k).sp),
                maxLines = 1,
                softWrap = false,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth().basicMarquee(
                    iterations = Int.MAX_VALUE,
                    repeatDelayMillis = 1800,
                    initialDelayMillis = 1800,
                    spacing = MarqueeSpacing(28.dp),
                    velocity = 22.dp,
                ),
            )
        }
    }
    val rowArrangement = Arrangement.spacedBy((7 * k).dp, align)
    if (showChapter && (items.isNotEmpty() || showBattery)) {
        Column(
            modifier = modifier
                .then(surface)
                .padding(horizontal = (12 * k).dp, vertical = (4 * k).dp),
            horizontalAlignment = align,
        ) {
            chapterText(10.5f, Modifier.fillMaxWidth())
            Box(
                Modifier
                    .padding(vertical = (3 * k).dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                            listOf(Color.Transparent, AppColors.PanelBorder, AppColors.PanelBorder, Color.Transparent),
                        ),
                    ),
            )
            Row(
                Modifier.fillMaxWidth().height((16 * k).dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = rowArrangement,
            ) { stats(false) }
        }
        return
    }
    Row(
        modifier = modifier
            .then(surface)
            .height((24 * k).dp)
            .padding(horizontal = (10 * k).dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = rowArrangement,
    ) {
        if (showChapter) chapterText(12f, Modifier.weight(1f))
        stats(showChapter)
    }
}

@Composable
private fun FlagOptions(settings: ReaderSettings, onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit, info: FlagInfo) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(appCorner(16))
            .background(AppColors.Background)
            .border(1.dp, AppColors.PanelBorder, appCorner(16))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        contentAlignment = when (settings.flagAlign) {
            "left" -> Alignment.CenterStart
            "right" -> Alignment.CenterEnd
            else -> Alignment.Center
        },
    ) {
        if (settings.showFlag) {
            ProgressFlag(info, settings, onClick = null, modifier = Modifier)
        } else {
            Text(tr("Флажок скрыт"), color = AppColors.Faint, fontSize = 13.sp)
        }
    }
    SwitchRow(tr("Флажок внизу"), settings.showFlag, icon = AppIcons.Flag) { v -> onSettingsChange { it.copy(showFlag = v) } }
    Group(tr("Что показывать"), icon = AppIcons.Sliders) {
        Column(Modifier.clip(appCorner(16)).background(AppColors.Field).padding(horizontal = 14.dp)) {
            val on = settings.showFlag
            SwitchRow(tr("Название главы"), settings.flagChapter, enabled = on, icon = AppIcons.Toc) { v -> onSettingsChange { it.copy(flagChapter = v) } }
            SwitchRow(tr("Страница в главе"), settings.flagChapterPages, enabled = on, icon = AppIcons.Pages) { v -> onSettingsChange { it.copy(flagChapterPages = v) } }
            SwitchRow(tr("Страница в книге"), settings.flagBookPages, enabled = on, icon = AppIcons.Book) { v -> onSettingsChange { it.copy(flagBookPages = v) } }
            SwitchRow(tr("Проценты"), settings.flagPercent, enabled = on, icon = AppIcons.Percent) { v -> onSettingsChange { it.copy(flagPercent = v) } }
            SwitchRow(tr("Время до конца главы"), settings.flagTimeLeft, enabled = on, icon = AppIcons.Target) { v -> onSettingsChange { it.copy(flagTimeLeft = v) } }
            SwitchRow(tr("Часы"), settings.flagClock, enabled = on, icon = AppIcons.Clock) { v -> onSettingsChange { it.copy(flagClock = v) } }
            SwitchRow(tr("Заряд"), settings.flagBattery, enabled = on, icon = AppIcons.Bulb) { v -> onSettingsChange { it.copy(flagBattery = v) } }
        }
    }
    Segmented(
        tr("Положение"),
        listOf(tr("Слева"), tr("Центр"), tr("Справа")),
        when (settings.flagAlign) {
            "left" -> 0
            "right" -> 2
            else -> 1
        },
        icon = AppIcons.Margins,
    ) { i -> onSettingsChange { it.copy(flagAlign = listOf("left", "center", "right")[i]) } }
    StepSlider(
        label = tr("Размер"),
        icon = AppIcons.TextSize,
        value = settings.flagSize.coerceIn(0.8, 1.0),
        range = 0.8..1.0,
        step = 0.05,
        enabled = settings.showFlag,
        format = { "${(it * 100).roundToInt()}%" },
        onCommit = { v -> onSettingsChange { it.copy(flagSize = v) } },
    )
    SwitchRow(tr("Подложка"), settings.flagBackground, enabled = settings.showFlag, icon = AppIcons.Panel) { v -> onSettingsChange { it.copy(flagBackground = v) } }
}

@Composable
internal fun TopPanel(
    title: String,
    cover: ImageBitmap?,
    coverTitle: String = title,
    coverAuthor: String = "",
    chapter: String?,
    progression: Double,
    progressText: String,
    totalPositions: Int,
    marks: List<ChapterMark>,
    inPages: Boolean = false,
    onBack: () -> Unit,
    onListen: () -> Unit,
    onSearch: () -> Unit,
    onToc: () -> Unit,
    onAbout: () -> Unit = onToc,
    onSeek: (Double) -> Unit,
    onChapter: (Int) -> Unit,
    bookmarked: Boolean,
    onBookmark: () -> Unit,
    onJump: () -> Unit,
    extra: List<QuickButton> = emptyList(),
    onQuick: (QuickButton) -> Unit = {},
) {
    var preview by remember { mutableStateOf<Double?>(null) }
    var menu by remember { mutableStateOf(false) }
    val r = (22 * com.flerty.wikiflerty.ui.AppStyle.corners).dp
    val shape = RoundedCornerShape(r)
    val page = { f: Double -> if (totalPositions > 0) "${(f * (totalPositions - 1)).roundToInt() + 1}/$totalPositions" else "${(f * 100).roundToInt()}%" }
    Box(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 10.dp, end = 10.dp, top = 8.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .panelSurface(shape, elevation = 12.dp)
                .blockTaps()
                .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().height(58.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIconButton(AppIcons.Back, tr("Назад в библиотеку"), sound = FeedbackSound.Back, onClick = onBack)
                Row(
                    Modifier
                        .weight(1f)
                        .height(52.dp)
                        .liveClick(appCorner(12), sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onAbout)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(width = 32.dp, height = 46.dp)
                            .clip(appCorner(5))
                            .background(AppColors.Line)
                            .border(1.dp, Color(0x33FFFFFF), appCorner(5)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (cover != null) {
                            Image(cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            com.flerty.wikiflerty.ui.GeneratedCover(coverTitle, coverAuthor, Modifier.fillMaxSize())
                        }
                    }
                    Column(Modifier.weight(1f).padding(start = 10.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MarqueeText(title, color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        val sub = listOfNotNull(chapter?.takeIf { it.isNotBlank() }, progressText.takeIf { it.isNotBlank() }).joinToString(" · ")
                        if (sub.isNotEmpty()) {
                            Text(sub, color = AppColors.Muted, fontSize = 11.5.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
                BookmarkButton(bookmarked, onBookmark)
                RoundIconButton(AppIcons.Search, tr("Поиск по книге"), sound = FeedbackSound.Search, onClick = onSearch)
                val turn by androidx.compose.animation.core.animateFloatAsState(if (menu) 90f else 0f, Motion.tween(260), label = "more-turn")
                RoundIconButton(AppIcons.More, if (menu) tr("Скрыть меню") else tr("Ещё"), sound = if (menu) FeedbackSound.Collapse else FeedbackSound.More, iconModifier = Modifier.rotate(turn)) { menu = !menu }
            }
            AnimatedVisibility(
                visible = menu,
                enter = expandVertically(Motion.tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing), expandFrom = Alignment.Top) + fadeIn(Motion.tween(220, 60)),
                exit = shrinkVertically(Motion.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing), shrinkTowards = Alignment.Top) + fadeOut(Motion.tween(150)),
            ) {
                val plain = listOf<Pair<String, Pair<ImageVector, () -> Unit>>>(tr("Перейти к странице") to (AppIcons.Percent to onJump)) +
                    extra.filter { !it.ai }.map { it.title to (quickIconVector(it) to { onQuick(it) }) }
                val smart = extra.filter { it.ai }.map { it.title to (quickIconVector(it) to { onQuick(it) }) }
                val context = androidx.compose.ui.platform.LocalContext.current
                androidx.compose.foundation.lazy.LazyRow(
                    Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                ) {
                    fun tile(scope: androidx.compose.foundation.lazy.LazyListScope, key: String, icon: ImageVector, label: String, action: () -> Unit) {
                        scope.item(key = key) {
                            Box(
                                Modifier
                                    .size(width = 52.dp, height = 46.dp)
                                    .liveClick(appCorner(13), sound = FeedbackSound.Open, pressedScale = 0.9f, onLongClick = {
                                        android.widget.Toast.makeText(context, label, android.widget.Toast.LENGTH_SHORT).show()
                                    }) {
                                        menu = false
                                        action()
                                    }
                                    .background(AppColors.Line.copy(alpha = 0.45f), appCorner(13))
                                    .border(1.dp, AppColors.PanelBorder, appCorner(13))
                                    .semantics { contentDescription = label },
                                contentAlignment = Alignment.Center,
                            ) { Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(21.dp)) }
                        }
                    }
                    plain.forEach { (label, pair) -> tile(this, "p:$label", pair.first, label, pair.second) }
                    if (smart.isNotEmpty()) {
                        item(key = "sep") { Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(30.dp).background(AppColors.PanelBorder)) }
                        smart.forEach { (label, pair) -> tile(this, "a:$label", pair.first, label, pair.second) }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().height(38.dp).padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier.size(34.dp).liveClick(CircleShape, sound = FeedbackSound.Page, pressedScale = 0.85f) { onChapter(-1) },
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.SkipPrev, tr("Прошлая глава"), tint = AppColors.Muted, modifier = Modifier.size(17.dp)) }
                Box(Modifier.weight(1f)) {
                    SeekBar(
                        progression = progression,
                        onPreview = { preview = it },
                        onSeek = onSeek,
                        marks = marks.filter { it.item.depth == 0 }.map { it.at },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ClubMarks(Modifier.fillMaxWidth().align(Alignment.Center))
                }
                Box(
                    Modifier.size(34.dp).liveClick(CircleShape, sound = FeedbackSound.Page, pressedScale = 0.85f) { onChapter(1) },
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.SkipNext, tr("Следующая глава"), tint = AppColors.Muted, modifier = Modifier.size(17.dp)) }
                Text(
                    when {
                        inPages && preview != null -> page(preview!!)
                        inPages -> progressText
                        else -> "${((preview ?: progression) * 100).roundToInt().coerceIn(0, 100)}%"
                    },
                    color = if (preview != null) AppColors.Accent else AppColors.Muted,
                    fontSize = 12.sp,
                    fontWeight = if (preview != null) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier
                        .widthIn(min = 40.dp)
                        .liveClick(appCorner(8), sound = FeedbackSound.Open, pressedScale = 0.9f, onClick = onJump)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
        }
        val shownPreview = remember { doubleArrayOf(0.0) }
        preview?.let { shownPreview[0] = it }
        AnimatedVisibility(
            visible = preview != null,
            enter = fadeIn(Motion.fade(140)) + scaleIn(Motion.tween(180), initialScale = 0.9f),
            exit = fadeOut(Motion.fade(160)),
            modifier = Modifier.align(Alignment.BottomCenter).offset(y = 48.dp),
        ) {
            val f = shownPreview[0]
            val name = marks.lastOrNull { it.at <= f.toFloat() + 0.0001f }?.item?.title
            Column(
                Modifier
                    .widthIn(max = 300.dp)
                    .panelSurface(appCorner(14), elevation = 10.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!name.isNullOrBlank()) {
                    Text(name, color = AppColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Text(tr("стр. {0}", page(f)), color = AppColors.Accent, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MarqueeText(
    text: String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
) {
    Text(
        text,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        modifier = modifier.basicMarquee(
            iterations = Int.MAX_VALUE,
            repeatDelayMillis = 1800,
            initialDelayMillis = 1800,
            spacing = MarqueeSpacing(36.dp),
            velocity = 26.dp,
        ),
    )
}

@Composable
private fun SeekBar(
    progression: Double,
    onPreview: (Double?) -> Unit,
    onSeek: (Double) -> Unit,
    modifier: Modifier,
    marks: List<Float> = emptyList(),
) {
    var drag by remember { mutableStateOf<Float?>(null) }
    var pending by remember { mutableStateOf<Float?>(null) }
    val preview by rememberUpdatedState(onPreview)
    val seekTo by rememberUpdatedState(onSeek)
    val seekFeedback = com.flerty.wikiflerty.ui.LocalFeedback.current
    val shown = remember { androidx.compose.animation.core.Animatable(progression.toFloat().coerceIn(0f, 1f)) }
    val target = progression.toFloat().coerceIn(0f, 1f)
    LaunchedEffect(target, pending, drag) {
        val wanted = pending
        when {
            drag != null -> Unit
            wanted != null -> {
                if (kotlin.math.abs(target - wanted) <= 0.025f) {
                    pending = null
                    shown.snapTo(wanted)
                    shown.animateTo(target, com.flerty.wikiflerty.ui.Motion.tween(180))
                } else {
                    kotlinx.coroutines.delay(2600)
                    pending = null
                    shown.snapTo(wanted)
                    shown.animateTo(target, com.flerty.wikiflerty.ui.Motion.tween(260))
                }
            }
            else -> shown.animateTo(target, com.flerty.wikiflerty.ui.Motion.tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
    }
    val seek: (Double) -> Unit = { f ->
        pending = f.toFloat()
        seekTo(f)
    }
    val fraction = drag ?: pending ?: shown.value
    val active = drag != null
    val thumb by androidx.compose.animation.core.animateDpAsState(if (active) 16.dp else 11.dp, label = "thumb")
    BoxWithConstraints(
        modifier
            .height(30.dp)
            .pointerInput(Unit) {
                detectTapGestures { o ->
                    val f = (o.x / size.width).coerceIn(0f, 1f)
                    seek(f.toDouble())
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        drag = (o.x / size.width).coerceIn(0f, 1f)
                        preview(drag?.toDouble())
                    },
                    onDragEnd = {
                        drag?.let { seek(it.toDouble()) }
                        drag = null
                        preview(null)
                    },
                    onDragCancel = {
                        drag = null
                        preview(null)
                    },
                ) { change, _ ->
                    change.consume()
                    val before = drag
                    val now = (change.position.x / size.width).coerceIn(0f, 1f)
                    drag = now
                    if (before != null && (before * 20f).toInt() != (now * 20f).toInt()) seekFeedback?.play(FeedbackSound.Tick, rate = 0.85f + now * 0.4f)
                    preview(drag?.toDouble())
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val width = maxWidth
        if (marks.isNotEmpty()) {
            val tick = AppColors.Faint
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                marks.forEach { m ->
                    if (m > 0.004f && m < 0.996f) {
                        val x = size.width * m
                        drawLine(tick, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), strokeWidth = 1.2f * density)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(if (active) 6.dp else 4.dp).clip(appCorner(3)).background(AppColors.Line)) {
            if (fraction > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(appCorner(3))
                        .background(Brush.horizontalGradient(listOf(AppColors.AccentDark, AppColors.Accent))),
                )
            }
        }
        Box(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset((width * fraction - thumb / 2).coerceIn(0.dp, maxOf(0.dp, width - thumb)).roundToPx(), 0) }
                .size(thumb)
                .clip(CircleShape)
                .background(AppColors.Accent)
                .border(2.dp, Color(0x55FFFFFF), CircleShape),
        )
    }
}

@Composable
internal fun BottomPanel(
    buttons: List<QuickButton>,
    onButton: (QuickButton) -> Unit,
    onOptions: () -> Unit,
    bottom: androidx.compose.ui.unit.Dp = PanelGap,
) {
    Row(
        modifier = Modifier
            .padding(start = 12.dp, end = 12.dp, bottom = bottom)
            .widthIn(max = PanelMaxWidth)
            .fillMaxWidth()
            .height(68.dp)
            .panelSurface(appCorner(22))
            .blockTaps()
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        buttons.forEach { button ->
            PanelButton(
                label = button.title,
                sound = FeedbackSound.Open,
                onClick = { onButton(button) },
                modifier = Modifier.weight(1f),
            ) { QuickIcon(button, AppColors.Text) }
        }
        Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(34.dp).background(AppColors.Line))
        PanelButton(tr("Опции"), sound = FeedbackSound.Sheet, onClick = onOptions, modifier = Modifier.weight(1f)) {
            Icon(AppIcons.Options, contentDescription = null, tint = AppColors.Text, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun PanelButton(
    label: String,
    sound: FeedbackSound,
    onClick: () -> Unit,
    modifier: Modifier,
    icon: @Composable () -> Unit,
) {
    val shape = appCorner(16)
    Box(
        modifier = modifier
            .height(52.dp)
            .liveClick(shape, sound = sound, pressedScale = 0.88f, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { icon() }
    }
}

@Composable
private fun QuickIcon(button: QuickButton, tint: Color) {
    when (button) {
        QuickButton.Font -> Icon(AppIcons.TextSize, null, tint = tint, modifier = Modifier.size(25.dp))
        else -> Icon(quickIconVector(button), null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

private fun quickIconVector(button: QuickButton): ImageVector = when (button) {
    QuickButton.Toc -> AppIcons.Toc
    QuickButton.Font -> AppIcons.TextSize
    QuickButton.Theme -> AppIcons.Theme
    QuickButton.Scroll -> AppIcons.Scroll
    QuickButton.Screen -> AppIcons.Screen
    QuickButton.Notes -> AppIcons.Note
    QuickButton.Bookmarks -> AppIcons.Bookmark
    QuickButton.People -> AppIcons.Person
    QuickButton.Listen -> AppIcons.Headphones
    QuickButton.Search -> AppIcons.Search
    QuickButton.Auto -> AppIcons.Play
    QuickButton.AiPreviously -> AppIcons.Rewind
    QuickButton.AiRecap -> AppIcons.Book
    QuickButton.AiQuiz -> AppIcons.Check
    QuickButton.AiTeacher -> AppIcons.Pencil
    QuickButton.AiHeroes -> AppIcons.Voice
    QuickButton.AiHistory -> AppIcons.Clock
    QuickButton.Discuss -> AppIcons.Chat
    QuickButton.Ambience -> AppIcons.Fire
    QuickButton.Profile -> AppIcons.Sliders
}

@Composable
internal fun RoundIconButton(
    icon: ImageVector,
    description: String,
    filled: Boolean = false,
    sound: FeedbackSound = FeedbackSound.Tap,
    iconModifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .liveClick(CircleShape, sound = sound, pressedScale = 0.88f, onClick = onClick)
            .background(if (filled && icon != AppIcons.Close) AppColors.Line else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = AppColors.Text, modifier = iconModifier.size(if (filled && icon != AppIcons.Close) 18.dp else 22.dp))
    }
}

@Composable
private fun BrightnessHint(percent: Int) {
    Row(
        Modifier
            .panelSurface(appCorner(20))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(AppIcons.Sun, null, tint = AppColors.Accent, modifier = Modifier.size(22.dp))
        Text("$percent%", color = AppColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun SheetFrame(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .padding(start = 12.dp, end = 12.dp, bottom = PanelGap)
            .widthIn(max = PanelMaxWidth)
            .fillMaxWidth()
            .imePadding()
            .shadow(20.dp, appCorner(28), ambientColor = Color(0x66503010), spotColor = Color(0x66503010))
            .clip(appCorner(28))
            .background(AppColors.Background)
            .blockTaps()
            .sheetResize()
            .heightIn(max = com.flerty.wikiflerty.ui.sheetMaxHeight()),
    ) {
        val viewport = remember { com.flerty.wikiflerty.ui.RevealViewport() }
        androidx.compose.runtime.CompositionLocalProvider(com.flerty.wikiflerty.ui.LocalRevealViewport provides viewport) { content() }
    }
}

@Composable
private fun SheetContent(
    sheet: ReaderSheet,
    settings: ReaderSettings,
    fonts: List<FontEntry>,
    toc: List<TocItem>,
    tocActions: TocActions = TocActions(),
    onDualClear: () -> Unit = {},
    dualStatus: String? = null,
    notes: List<com.flerty.wikiflerty.data.Note>,
    bookmarks: List<com.flerty.wikiflerty.data.Bookmark>,
    bookmarkActions: BookmarkActions,
    people: List<com.flerty.wikiflerty.data.BookCharacter>,
    peopleFocus: String?,
    illustrations: List<com.flerty.wikiflerty.data.Illustration> = emptyList(),
    illustrationActions: IllustrationActions? = null,
    optionsScroll: androidx.compose.foundation.ScrollState? = null,
    onPerson: (PersonDraft) -> Unit,
    quote: QuoteDraft?,
    quoteActions: QuoteActions,
    editor: NoteDraft?,
    noteActions: NoteActions,
    ai: AiBridge,
    aiSetupFromMenu: Boolean,
    chatFromHistory: Boolean = false,
    onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onOpen: (ReaderSheet) -> Unit,
    onClose: () -> Unit,
    onEditNote: (com.flerty.wikiflerty.data.Note) -> Unit,
    onTocSelect: (TocItem) -> Unit,
    tts: TtsActions,
    ttsActive: Boolean,
    ttsPlaying: Boolean,
    ttsSleep: com.flerty.wikiflerty.tts.SleepTimer?,
    bookLanguage: String?,
    search: SearchActions,
    auto: AutoActions,
    jump: JumpInfo,
    flag: FlagInfo = FlagInfo(),
    currentHref: String? = null,
    chapter: String? = null,
    comicMode: String? = null,
    onComicMode: (String) -> Unit = {},
    onFlag: () -> Unit = {},
) {
    Column(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 36.dp, height = 4.dp)
                .clip(appCorner(2))
                .background(AppColors.Line),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val parent = when {
                sheet == ReaderSheet.Fonts -> ReaderSheet.Text
                sheet == ReaderSheet.Flag -> ReaderSheet.Panel
                sheet == ReaderSheet.NoteEditor -> if (editor?.fromList == true) ReaderSheet.Notes else null
                sheet == ReaderSheet.AiSetup -> if (aiSetupFromMenu) ReaderSheet.AiMenu else ReaderSheet.Options
                sheet == ReaderSheet.Heroes -> ReaderSheet.AiChapter
                sheet == ReaderSheet.HeroChat -> ReaderSheet.Heroes
                sheet == ReaderSheet.AiHistory -> ReaderSheet.AiChapter
                sheet == ReaderSheet.AiChat && chatFromHistory -> ReaderSheet.AiHistory
                sheet.depth > 0 -> ReaderSheet.Options
                else -> null
            }
            if (parent != null) {
                RoundIconButton(AppIcons.Back, tr("Назад"), sound = FeedbackSound.Back) { onOpen(parent) }
            } else if (sheet !in NavSheets) {
                Spacer(Modifier.size(44.dp))
            }
            if (sheet in NavSheets) {
                NavTabs(sheet, onSelect = onOpen, modifier = Modifier.weight(1f).padding(end = 6.dp))
            } else Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val title = when {
                    sheet == ReaderSheet.NoteEditor && editor?.id == null -> tr("Новая заметка")
                    sheet == ReaderSheet.Notes && notes.isNotEmpty() -> tr("Заметки · {0}", notes.size)
                    sheet == ReaderSheet.AiChat -> ai.chat.action.title
                    sheet == ReaderSheet.HeroChat -> ai.heroes?.state?.current?.name ?: sheet.title
                    else -> sheet.title
                }
                com.flerty.wikiflerty.ui.HeaderLabel(
                    title,
                    icon = when (sheet) {
                        ReaderSheet.HeroChat -> AppIcons.Voice
                        ReaderSheet.AiChat -> AppIcons.Sparkle
                        else -> null
                    },
                )
            }
            RoundIconButton(AppIcons.Close, tr("Закрыть"), filled = true, sound = FeedbackSound.Close, onClick = onClose)
        }
        com.flerty.wikiflerty.ui.SheetDivider()

        when (sheet) {
            ReaderSheet.Toc, ReaderSheet.Notes, ReaderSheet.Bookmarks, ReaderSheet.People, ReaderSheet.Gallery -> AnimatedContent(
                targetState = sheet,
                transitionSpec = { com.flerty.wikiflerty.ui.Rise.swap(snapSize = true, clip = true) },
                modifier = Modifier.weight(1f, fill = false),
                label = "nav",
            ) { tab ->
                Box(Modifier.then(riseIn())) {
                when (tab) {
                    ReaderSheet.Notes -> NotesWithClub(notes = notes, onOpen = noteActions.onGoTo, onEdit = onEditNote)
                    ReaderSheet.Bookmarks -> BookmarkList(bookmarks, bookmarkActions)
                    ReaderSheet.Gallery -> if (illustrationActions != null) IllustrationGallery(illustrations, illustrationActions)
                    ReaderSheet.People -> PeopleList(
                        people = people,
                        focus = peopleFocus,
                        onAdd = { onPerson(PersonDraft(null, "", "")) },
                        onEdit = { onPerson(PersonDraft(it.id, it.name, it.note)) },
                        onFlag = onFlag,
                    )
                    else -> TocList(toc, onTocSelect, Modifier, currentHref, chapter, tocActions)
                }
                }
            }
            ReaderSheet.Quote -> if (quote != null) {
                QuoteContent(quote, quoteActions, Modifier.weight(1f, fill = false))
            }
            ReaderSheet.Search -> SearchContent(search, Modifier.weight(1f, fill = false))
            ReaderSheet.Jump -> JumpContent(jump, onClose)
            ReaderSheet.AiChapter -> AiChapterContent(
                modifier = Modifier.weight(1f, fill = false),
                hasAi = ai.manager.current() != null,
                onPreviously = { ai.onChapter(AiAction.Previously); onOpen(ReaderSheet.AiChat) },
                onRecap = { ai.onChapter(AiAction.Recap); onOpen(ReaderSheet.AiChat) },
                onQuiz = { ai.onChapter(AiAction.Quiz); onOpen(ReaderSheet.AiChat) },
                onTeacher = { ai.onChapter(AiAction.Teacher); onOpen(ReaderSheet.AiChat) },
                onHeroes = { onOpen(ReaderSheet.Heroes) },
                onHistory = { onOpen(ReaderSheet.AiHistory) },
                onSetup = { onOpen(ReaderSheet.AiSetup) },
            )
            ReaderSheet.Heroes -> ai.heroes?.let { HeroesContent(it, Modifier.weight(1f, fill = false)) }
            ReaderSheet.HeroChat -> ai.heroes?.let { HeroChatContent(it, Modifier.weight(1f)) }
            ReaderSheet.AiHistory -> ai.history?.let { AiHistoryContent(it, Modifier.weight(1f, fill = false)) }
            ReaderSheet.Fonts -> FontList(fonts, settings, onSettingsChange, Modifier.weight(1f, fill = false))
            ReaderSheet.AiMenu -> AiMenuContent(
                bridge = ai,
                onSetup = { onOpen(ReaderSheet.AiSetup) },
                onStarted = { onOpen(ReaderSheet.AiChat) },
                modifier = Modifier.weight(1f, fill = false),
                onHistory = { onOpen(ReaderSheet.AiHistory) },
            )
            ReaderSheet.AiChat -> AiChatContent(ai, Modifier.weight(1f))
            ReaderSheet.AiSetup -> Column(Modifier.weight(1f, fill = false).revealScroll()) {
                com.flerty.wikiflerty.ui.AiSettingsContent(ai.manager)
            }
            ReaderSheet.NoteEditor -> if (editor != null) {
                NoteEditor(
                    draft = editor,
                    palette = settings.noteColors,
                    onPaletteChange = { colors -> onSettingsChange { it.copy(noteColors = colors) } },
                    onSave = noteActions.onSave,
                    onDelete = noteActions.onDelete,
                    onCancel = onClose,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            else -> {
                val viewport = remember(sheet) { com.flerty.wikiflerty.ui.RevealViewport() }
                androidx.compose.runtime.CompositionLocalProvider(com.flerty.wikiflerty.ui.LocalRevealViewport provides viewport) {
            Column(
                modifier = Modifier.weight(1f, fill = false).revealViewport(viewport).revealScroll(keep = if (sheet == ReaderSheet.Options) optionsScroll else null),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                when (sheet) {
                    ReaderSheet.Options -> OptionsHome(onOpen)
                    ReaderSheet.Profiles -> ProfilesPage()
                    ReaderSheet.ClubNote -> ClubNotePage()
                    ReaderSheet.Text -> OptionFrame { TextOptions(settings, fonts, onSettingsChange, onOpen) }
                    ReaderSheet.Scroll -> OptionFrame { ScrollOptions(settings, onSettingsChange, auto.onStart, auto.onSpeed, comicMode = comicMode, onComicMode = onComicMode) }
                    ReaderSheet.Theme -> OptionFrame {
                        PdfViewNav.toPages?.let { go ->
                            PickerRow(
                                label = tr("Вид"),
                                icon = AppIcons.Book,
                                options = listOf(
                                    PickerOption("text", tr("Текст"), tr("Как обычная книга: шрифты, темы, озвучка"), icon = AppIcons.TextSize),
                                    PickerOption("pages", tr("Оригинал"), tr("Страницы как в файле"), icon = AppIcons.Pages),
                                ),
                                selectedId = "text",
                            ) { id -> if (id == "pages") go() }
                        }
                        ThemeOptions(settings, onSettingsChange)
                    }
                    ReaderSheet.Panel -> OptionFrame { PanelOptions(settings, onSettingsChange, onOpen) }
                    ReaderSheet.Flag -> OptionFrame { FlagOptions(settings, onSettingsChange, flag) }
                    ReaderSheet.Gestures -> OptionFrame { GestureOptions(settings, onSettingsChange) }
                    ReaderSheet.Screen -> OptionFrame { ScreenOptions(settings, onSettingsChange) }
                    ReaderSheet.Sound -> OptionFrame { SoundOptions(settings, onSettingsChange) }
                    ReaderSheet.Atmosphere -> AmbienceOptions(title = tr("Звуки фона"))
                    ReaderSheet.Selection -> OptionFrame { SelectionOptions(settings, onSettingsChange) }
                    ReaderSheet.Dual -> OptionFrame { DualOptions(settings, dualStatus, ai.manager.current() != null, onSettingsChange, onDualClear, onOpen) }
                    ReaderSheet.Listen -> OptionFrame { TtsOptions(settings, bookLanguage, ttsActive, ttsPlaying, ttsSleep, tts, onSettingsChange) }
                    else -> Unit
                }
            }
                }
            }
        }
    }
}

@Composable
private fun OptionsHome(onOpen: (ReaderSheet) -> Unit) {
    data class Tile(val target: ReaderSheet, val hint: String, val icon: ImageVector, val from: Long, val to: Long, val dark: Boolean = false)
    val base = listOf(
        Tile(ReaderSheet.Text, tr("Шрифт, размер"), AppIcons.TextSize, 0xFF6E8EFF, 0xFF4C63D9),
        Tile(ReaderSheet.Scroll, tr("Режим, анимация"), AppIcons.Pages, 0xFFA78BFA, 0xFF7653E0),
        Tile(ReaderSheet.Theme, tr("Фон страницы"), AppIcons.Theme, 0xFFF6C770, 0xFFD9922B, dark = true),
        Tile(ReaderSheet.Panel, tr("Кнопки, прогресс"), AppIcons.Panel, 0xFF5EEAD4, 0xFF1FA392, dark = true),
        Tile(ReaderSheet.Selection, tr("Меню, перевод"), AppIcons.Select, 0xFFFDA4AF, 0xFFE0475F),
        Tile(ReaderSheet.Dual, tr("Перевод абзацев"), AppIcons.Translate, 0xFF93C5FD, 0xFF2F6FD6),
        Tile(ReaderSheet.Gestures, tr("Тапы, свайпы"), AppIcons.Gesture, 0xFFF49AC1, 0xFFD45A93),
        Tile(ReaderSheet.Screen, tr("Яркость, поворот"), AppIcons.Screen, 0xFFF7D774, 0xFFD9A92B, dark = true),
        Tile(ReaderSheet.Listen, tr("Голос, скорость"), AppIcons.Headphones, 0xFF8BD3A5, 0xFF3E9E66, dark = true),
        Tile(ReaderSheet.Sound, tr("Кнопки, вибрация"), AppIcons.Sound, 0xFFF6A26B, 0xFFD9692B),
        Tile(ReaderSheet.Atmosphere, tr("Дождь, камин"), AppIcons.Fire, 0xFFFCA5A5, 0xFFB45309),
        Tile(ReaderSheet.AiChapter, tr("Пересказ, тест"), AppIcons.Book, 0xFF7DD3FC, 0xFF3B82C4),
        Tile(ReaderSheet.AiSetup, tr("Нейросети, модели"), AppIcons.Sparkle, 0xFF8AB4F8, 0xFF7653E0),
    )
    ProfilesStrip(onOpen)
    OptionTiles(base.map { OptionTile(it.target.title, it.hint, it.icon, it.from, it.to, it.dark) { onOpen(it.target) } })
}

internal class OptionTile(val title: String, val hint: String, val icon: ImageVector, val from: Long, val to: Long, val dark: Boolean = false, val onClick: () -> Unit)

@Composable
internal fun OptionTiles(tiles: List<OptionTile>) {
    Column(
        Modifier.fillMaxWidth().sheetReveal().fieldSurface(appCorner(22)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile ->
                    val shape = appCorner(18)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 96.dp)
                            .liveClick(shape, sound = FeedbackSound.Open, onClick = tile.onClick)
                            .fieldSurface(shape)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(appCorner(12))
                                .background(Brush.linearGradient(listOf(Color(tile.from), Color(tile.to)))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(tile.icon, null, tint = if (tile.dark) Color(0xFF1A1405) else Color.White, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text(
                                tile.title,
                                color = AppColors.Text,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp, stepSize = 0.5.sp),
                            )
                            Text(
                                tile.hint,
                                color = AppColors.Muted,
                                maxLines = 1,
                                softWrap = false,
                                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
                            )
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TextOptions(
    settings: ReaderSettings,
    fonts: List<FontEntry>,
    onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onOpen: (ReaderSheet) -> Unit,
) {
    val context = LocalContext.current
    val entry = FontCatalog.find(fonts, settings.font)
    val shape = appCorner(16)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Sheet, pressedScale = 0.97f) { onOpen(ReaderSheet.Fonts) }
            .padding(start = 2.dp, end = 0.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr("Шрифт"), color = AppColors.Muted, fontSize = 12.sp)
            Text(
                entry.title,
                color = AppColors.Text,
                fontSize = 19.sp,
                fontFamily = FontCatalog.preview(context, entry),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(tr("Выбрать"), color = AppColors.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Icon(AppIcons.Chevron, null, tint = AppColors.Accent, modifier = Modifier.size(20.dp))
    }
    StepSlider(
        label = tr("Размер"),
        icon = AppIcons.TextSize,
        value = settings.fontSize,
        range = 0.6..2.0,
        step = 0.1,
        format = { "${(it * 100).roundToInt()}%" },
        onCommit = { v -> onSettingsChange { it.copy(fontSize = v) } },
    )
    StepSlider(
        label = tr("Интервал"),
        icon = AppIcons.LineHeight,
        value = settings.lineHeight,
        range = 1.0..2.0,
        step = 0.1,
        format = { String.format(Locale.US, "%.1f", it) },
        onCommit = { v -> onSettingsChange { it.copy(lineHeight = v) } },
    )
    StepSlider(
        label = tr("Поля по бокам"),
        icon = AppIcons.Margins,
        value = settings.margins,
        range = 0.0..3.0,
        step = 0.25,
        format = { String.format(Locale.US, "%.2f", it) },
        onCommit = { v -> onSettingsChange { it.copy(margins = v) } },
    )
    StepSlider(
        label = tr("Поля сверху и снизу"),
        icon = AppIcons.Margins,
        value = settings.marginsV,
        range = 0.0..3.0,
        step = 0.25,
        format = { String.format(Locale.US, "%.2f", it) },
        onCommit = { v -> onSettingsChange { it.copy(marginsV = v) } },
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ToggleTile(tr("Жирный"), settings.bold, Modifier.weight(1f), onClick = { onSettingsChange { it.copy(bold = !it.bold) } }) {
            Text(tr("Ж"), color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
        ToggleTile(
            tr("Курсив"),
            settings.italic && entry.supportsItalic,
            Modifier.weight(1f),
            enabled = entry.supportsItalic,
            onClick = { onSettingsChange { it.copy(italic = !it.italic) } },
        ) {
            Text(tr("К"), color = AppColors.Text, fontSize = 17.sp, fontFamily = FontFamily.Serif, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
        }
        ToggleTile(tr("По ширине"), settings.justify, Modifier.weight(1f), onClick = { onSettingsChange { it.copy(justify = true) } }) {
            AlignIcon(justify = true)
        }
        ToggleTile(tr("По левому краю"), !settings.justify, Modifier.weight(1f), onClick = { onSettingsChange { it.copy(justify = false) } }) {
            AlignIcon(justify = false)
        }
    }
    com.flerty.wikiflerty.ui.Appear(!entry.supportsItalic) {
        Text(tr("У этого шрифта нет курсива"), color = AppColors.Faint, fontSize = 12.sp)
    }
    }
    SwitchRow(tr("Переносы"), settings.hyphens, icon = AppIcons.Wrap) { v -> onSettingsChange { it.copy(hyphens = v) } }
    SwitchRow(tr("Бионическое чтение"), settings.bionic, icon = AppIcons.Eye) { v -> onSettingsChange { it.copy(bionic = v) } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Column(Modifier.alpha(if (settings.scroll) 0.45f else 1f)) {
        Segmented(
            tr("Колонки"),
            listOf(tr("Авто"), tr("Одна"), tr("Две")),
            when (settings.columns) {
                "1" -> 1
                "2" -> 2
                else -> 0
            },
            icon = AppIcons.Pages,
        ) { i -> if (!settings.scroll) onSettingsChange { it.copy(columns = listOf("auto", "1", "2")[i]) } }
    }
    com.flerty.wikiflerty.ui.Appear(settings.scroll) {
        com.flerty.wikiflerty.ui.HintNote(tr("Колонки работают в режиме «Страницы». Сейчас включена лента — переключить можно в «Листании»"))
    }
    }
}

@Composable
private fun FontList(
    fonts: List<FontEntry>,
    settings: ReaderSettings,
    onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { UserFonts.add(context, uri) }
            busy = false
            result.onSuccess { e -> onSettingsChange { it.copy(font = e.id) } }
                .onFailure { e -> android.widget.Toast.makeText(context, e.message?.takeIf { m -> m.any { it in 'а'..'я' } } ?: tr("Не удалось добавить шрифт"), android.widget.Toast.LENGTH_SHORT).show() }
        }
    }
    var query by remember { mutableStateOf("") }
    val ordered = remember(fonts, query) {
        val q = query.trim().lowercase()
        (fonts.filter { it.own } + fonts.filterNot { it.own }).filter { q.isEmpty() || it.title.lowercase().contains(q) }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (fonts.size > 8) item(key = "font-search") {
                com.flerty.wikiflerty.ui.SearchField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = tr("Найти шрифт"))
            }
            item(key = "add-font") {
                val shape = appCorner(14)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f) { if (!busy) pick.launch(arrayOf("*/*")) }
                        .border(1.dp, AppColors.Accent.copy(alpha = 0.45f), shape)
                        .background(AppColors.AccentTint, shape)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(34.dp).clip(appCorner(10)).background(AppColors.Accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        if (busy) {
                            androidx.compose.material3.CircularProgressIndicator(color = AppColors.Accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(AppIcons.Plus, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tr("Свой шрифт"), color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(tr("Файл TTF или OTF — только для текста книги"), color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            items(ordered, key = { it.id }) { entry ->
                Reveal {
                    val selected = settings.font == entry.id
                    val shape = appCorner(14)
                    val border by animateColorAsState(if (selected) AppColors.Accent else AppColors.PanelBorder, label = "font")
                    val family = FontCatalog.preview(context, entry)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liveClick(shape, sound = FeedbackSound.Toggle, pressedScale = 0.98f) {
                                onSettingsChange { it.copy(font = entry.id) }
                            }
                            .background(if (selected) AppColors.AccentTint else AppColors.Field)
                            .border(if (selected) 2.dp else 1.dp, border, shape)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(entry.title, color = AppColors.Text, fontSize = 18.sp, fontFamily = family, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (entry.css == null) tr("Шрифт, который выбрал издатель книги") else tr("Съешь же ещё этих мягких французских булок"),
                                color = AppColors.Muted,
                                fontSize = 13.sp,
                                fontFamily = family,
                                maxLines = 1,
                                softWrap = false,
                                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 13.sp, stepSize = 0.25.sp),
                            )
                        }
                        if (entry.own) {
                            Box(
                                Modifier
                                    .padding(start = 8.dp)
                                    .size(32.dp)
                                    .liveClick(CircleShape, sound = FeedbackSound.Trash, pressedScale = 0.88f) {
                                        if (selected) onSettingsChange { it.copy(font = "literata") }
                                        UserFonts.remove(context, entry)
                                    }
                                    .border(1.dp, AppColors.Line, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Icon(AppIcons.Trash, tr("Удалить шрифт"), tint = AppColors.Muted, modifier = Modifier.size(15.dp)) }
                        }
                        AnimatedVisibility(visible = selected, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                            Box(
                                Modifier.padding(start = 8.dp).size(26.dp).clip(CircleShape).background(AppColors.Accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(AppIcons.Check, null, tint = AppColors.OnAccent, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScrollOptions(
    settings: ReaderSettings,
    onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onAutoStart: (() -> Unit)? = null,
    onSpeed: (() -> Unit)? = null,
    comicMode: String? = null,
    onComicMode: (String) -> Unit = {},
) {
    if (comicMode != null) {
        val modes = listOf(ComicModes.LTR, ComicModes.RTL, ComicModes.WEBTOON)
        Segmented(tr("Комикс"), listOf(tr("Обычный"), tr("Манга"), tr("Вебтун")), modes.indexOf(comicMode).coerceAtLeast(0), icon = AppIcons.Comic) { i -> onComicMode(modes[i]) }
    }
    if (comicMode != ComicModes.WEBTOON) Segmented(tr("Режим"), listOf(tr("Страницы"), tr("Лента")), if (settings.scroll) 1 else 0, icon = AppIcons.Scroll) { i ->
        onSettingsChange { it.copy(scroll = i == 1) }
    }
    PickerRow(
        label = tr("Анимация листания"),
        icon = AppIcons.Animation,
        options = PageAnimation.entries.map { a ->
            PickerOption(
                a.id,
                a.title,
                when (a) {
                    PageAnimation.Curl -> tr("Угол загибается, как в бумажной книге")
                    PageAnimation.Flip -> tr("Страница поворачивается вокруг корешка")
                    PageAnimation.Depth -> tr("Страница уходит вглубь и тает")
                    PageAnimation.Fade -> tr("Мягкое растворение")
                    PageAnimation.Cover -> tr("Новая страница накрывает старую")
                    PageAnimation.None -> tr("Мгновенно, без эффекта")
                },
                icon = when (a) {
                    PageAnimation.Curl -> AppIcons.Book
                    PageAnimation.Flip -> AppIcons.Rotate
                    PageAnimation.Depth -> AppIcons.Screen
                    PageAnimation.Fade -> AppIcons.Drop
                    PageAnimation.Cover -> AppIcons.Pages
                    PageAnimation.None -> AppIcons.Close
                },
            )
        },
        selectedId = settings.animation.id,
    ) { id -> onSettingsChange { it.copy(pageAnimation = id) } }
    SwitchRow(tr("Кнопки громкости"), settings.volumeKeys, icon = AppIcons.VolumeKeys) { v -> onSettingsChange { it.copy(volumeKeys = v) } }
    StepSlider(
        label = tr("Автопрокрутка"),
        value = settings.autoSpeed.toDouble(),
        range = 1.0..10.0,
        step = 1.0,
        format = { AutoScroll.label(it.roundToInt(), settings.scroll) },
        icon = AppIcons.Play,
    ) { v -> onSettingsChange { it.copy(autoSpeed = v.roundToInt()) } }
    if (onAutoStart != null) {
        val shape = appCorner(14)
        Box(
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .liveClick(shape, sound = FeedbackSound.Play, onClick = onAutoStart)
                .accentHighlight(shape),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.Play, null, tint = accentContent, modifier = Modifier.size(20.dp))
                Text(tr("Автопрокрутка"), color = accentContent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
    if (onSpeed != null) {
        val shape = appCorner(14)
        Box(
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .border(1.dp, AppColors.PanelBorder, shape)
                .liveClick(shape, sound = FeedbackSound.Go, onClick = onSpeed),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.Speed, null, tint = AppColors.Accent, modifier = Modifier.size(20.dp))
                Text(tr("Скорочтение по слову"), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ThemeOptions(settings: ReaderSettings, onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit) {
    val styleApp = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.flerty.wikiflerty.App
    val style by styleApp.style.style.collectAsStateWithLifecycle()
    val kit = com.flerty.wikiflerty.ui.AppStyle.kit
    if (com.flerty.wikiflerty.ui.PageBackgrounds.forKit(kit.id).isNotEmpty()) {
        val tune = style.tune(kit.id)
        val page = settings.pageTheme
        Group(tr("Фон · {0}", kit.title)) {
            com.flerty.wikiflerty.ui.PageBgRow(
                kit.id,
                tune.pageBg,
                page = page.background,
                text = page.text,
                accent = if (page.isLight) kit.accentLight else kit.accent,
                light = page.isLight,
                tile = 60.dp,
            ) { id ->
                styleApp.style.update { it.withTune(kit.id, tune.copy(pageBg = id)) }
                ReaderPageBg.changed?.invoke()
            }
        }
    }
    PhotoBgGroup(settings, onSettingsChange)
    Group(if (settings.autoNight) tr("Днём") else tr("Фон страницы")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PageTheme.shown.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { theme ->
                        val selected = settings.dayTheme == theme
                        val shape = appCorner(16)
                        val spot = remember { floatArrayOf(-1f, -1f) }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(86.dp)
                                .onGloballyPositioned { c -> c.positionInWindow().let { spot[0] = it.x + c.size.width / 2f; spot[1] = it.y + c.size.height / 2f } }
                                .liveClick(shape, sound = FeedbackSound.Toggle) {
                                    if (selected) return@liveClick
                                    val change = { onSettingsChange { it.copy(theme = theme.id) } }
                                    val reveal = ReaderReveal.run
                                    if (reveal != null && !settings.isNightNow) reveal(spot[0], spot[1], change) else change()
                                }
                                .background(Color(theme.background))
                                .border(if (selected) 2.dp else 1.dp, if (selected) AppColors.Accent else AppColors.Line, shape),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text("Aa", color = Color(theme.text), fontFamily = FontFamily.Serif, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                            Text(theme.title, color = Color(theme.text), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
    SwitchRow(tr("Ночная тема по расписанию"), settings.autoNight, icon = AppIcons.Moon) { v -> onSettingsChange { it.copy(autoNight = v) } }
    val nightFeedback = LocalFeedback.current
    val nightView = LocalView.current
    val nightAlpha by androidx.compose.animation.core.animateFloatAsState(if (settings.autoNight) 1f else 0.38f, Motion.tween(260), label = "night-rows")
    Box(Modifier.fillMaxWidth()) {
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = nightAlpha }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val times = (0 until 48).map { it * 30 }.map { m -> PickerOption(m.toString(), "%02d:%02d".format(m / 60, m % 60)) }
        PickerRow(
            label = tr("Ночная тема"),
            icon = AppIcons.Theme,
            options = PageTheme.shown.map { PickerOption(it.id, it.title, swatch = Color(it.background)) },
            selectedId = settings.nightTheme,
        ) { id -> onSettingsChange { it.copy(nightTheme = id) } }
        com.flerty.wikiflerty.ui.ListDivider()
        PickerRow(
            label = tr("Включать в"),
            icon = AppIcons.Moon,
            options = times,
            selectedId = (settings.nightFrom / 30 * 30).toString(),
            searchable = false,
        ) { id -> onSettingsChange { it.copy(nightFrom = id.toInt()) } }
        com.flerty.wikiflerty.ui.ListDivider()
        PickerRow(
            label = tr("Выключать в"),
            icon = AppIcons.Sun,
            options = times,
            selectedId = (settings.nightTo / 30 * 30).toString(),
            searchable = false,
        ) { id -> onSettingsChange { it.copy(nightTo = id.toInt()) } }
    }
    if (!settings.autoNight) Box(Modifier.matchParentSize().pointerInput(Unit) {
        detectTapGestures {
            nightFeedback?.play(FeedbackSound.On, nightView)
            onSettingsChange { it.copy(autoNight = true) }
        }
    })
    }
}

@Composable
private fun PanelOptions(settings: ReaderSettings, onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit, onOpen: (ReaderSheet) -> Unit) {
    Segmented(tr("Прогресс"), listOf(tr("Проценты"), tr("Страницы")), if (settings.progressInPages) 1 else 0, icon = AppIcons.Percent) { i ->
        onSettingsChange { it.copy(progressInPages = i == 1) }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .liveClick(appCorner(14), sound = FeedbackSound.Open, pressedScale = 0.98f) { onOpen(ReaderSheet.Flag) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.flerty.wikiflerty.ui.SettingIcon(AppIcons.Flag, 30.dp)
        Spacer(Modifier.width(12.dp))
        Text(tr("Флажок внизу"), color = AppColors.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(if (settings.showFlag) tr("Вкл") else tr("Выкл"), color = AppColors.Muted, fontSize = 13.sp)
        Icon(AppIcons.Chevron, null, tint = AppColors.Faint, modifier = Modifier.padding(start = 6.dp).size(16.dp))
    }
    Group(tr("Кнопки панели")) {
        QuickButtonList(QuickButton.entries.filter { !it.ai && it != QuickButton.Discuss }, settings, onSettingsChange)
    }
    Group(tr("ИИ в панели"), icon = AppIcons.Sparkle) {
        QuickButtonList(QuickButton.entries.filter { it.ai }, settings, onSettingsChange)
    }
}

@Composable
private fun SelectionOptions(settings: ReaderSettings, onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit) {
    val (main, more) = settings.selectionLayout()
    Group(tr("Капли выделения"), icon = AppIcons.Select) {
        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 2.dp),
        ) {
            items(HandleStyle.entries.size) { i ->
                val style = HandleStyle.entries[i]
                HandleStyleTile(style, selected = style.id == settings.handleStyle) { onSettingsChange { it.copy(handleStyle = style.id) } }
            }
        }
    }
    Group(tr("В меню · {0}/{1}", main.size, SelectionButton.MAX), icon = AppIcons.Select) {
        SelectionButtonList(main, settings.markerColor, toMain = false, canMove = true,
            onUp = { b -> onSettingsChange { s -> val (m, o) = s.selectionLayout(); s.withSelection(m.moveUp(b), o) } },
            onMove = { b -> onSettingsChange { s -> val (m, o) = s.selectionLayout(); s.withSelection(m - b, listOf(b) + o) } },
        )
    }
    Group(tr("Под «⋯» · {0}/{1}", more.size.coerceAtMost(SelectionButton.MAX), SelectionButton.MAX), icon = AppIcons.More) {
        SelectionButtonList(more.take(SelectionButton.MAX), settings.markerColor, toMain = true, canMove = main.size < SelectionButton.MAX,
            onUp = { b -> onSettingsChange { s -> val (m, o) = s.selectionLayout(); s.withSelection(m, o.moveUp(b)) } },
            onMove = { b -> onSettingsChange { s -> val (m, o) = s.selectionLayout(); if (m.size >= SelectionButton.MAX) s else s.withSelection(m + b, o - b) } },
        )
    }
    com.flerty.wikiflerty.ui.Appear(more.size > SelectionButton.MAX) {
        Group(tr("Скрыто"), icon = AppIcons.EyeOff) {
            SelectionButtonList(more.drop(SelectionButton.MAX), settings.markerColor, toMain = true, canMove = main.size < SelectionButton.MAX,
                onUp = { b -> onSettingsChange { s -> val (m, o) = s.selectionLayout(); s.withSelection(m, o.moveUp(b)) } },
                onMove = { b -> onSettingsChange { s -> val (m, o) = s.selectionLayout(); if (m.size >= SelectionButton.MAX) s else s.withSelection(m + b, o - b) } },
            )
        }
    }
    PickerRow(
        label = tr("Перевод на"),
        icon = AppIcons.Translate,
        options = Translator.languages.map { PickerOption(it.code, it.title) },
        selectedId = settings.translateTo,
    ) { code -> onSettingsChange { it.copy(translateTo = code) } }
}

@Composable
private fun DualOptions(
    settings: ReaderSettings,
    status: String?,
    hasAi: Boolean,
    onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onClear: () -> Unit,
    onOpen: (ReaderSheet) -> Unit,
) {
    var clearing by remember { mutableStateOf(false) }
    SwitchRow(tr("Двуязычное чтение"), settings.dual, icon = AppIcons.Translate) { v -> onSettingsChange { it.copy(dual = v) } }
    PickerRow(
        label = tr("Перевод на"),
        icon = AppIcons.Translate,
        options = Translator.languages.map { PickerOption(it.code, it.title) },
        selectedId = settings.translateTo,
    ) { code -> onSettingsChange { it.copy(translateTo = code) } }
    Segmented(tr("Показ"), listOf(tr("Снизу"), tr("Нажатие"), tr("Замена")), when (settings.dualMode) { "tap" -> 1; "replace" -> 2; else -> 0 }, icon = AppIcons.Pages) { i ->
        onSettingsChange { it.copy(dualMode = when (i) { 1 -> "tap"; 2 -> "replace"; else -> "under" }) }
    }

    Segmented(tr("Переводчик"), listOf(tr("ИИ"), "Google"), if (settings.dualEngine == "google") 1 else 0, icon = AppIcons.Sparkle) { i ->
        onSettingsChange { it.copy(dualEngine = if (i == 1) "google" else "auto") }
    }
    com.flerty.wikiflerty.ui.Appear(settings.dualEngine != "google" && !hasAi) {
        Row(
            Modifier.fillMaxWidth().liveClick(appCorner(12), sound = FeedbackSound.Open) { onOpen(ReaderSheet.AiSetup) }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(AppIcons.Sparkle, null, tint = AppColors.Accent, modifier = Modifier.size(15.dp))
            Text(tr("ИИ не подключён — пока переводит Google. Подключить"), color = AppColors.Muted, fontSize = 12.sp)
        }
    }
    com.flerty.wikiflerty.ui.Appear(status != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (status?.startsWith(tr("Перевожу")) == true) com.flerty.wikiflerty.ui.KitSpinner(Modifier.size(14.dp))
            Text(status.orEmpty(), color = AppColors.Muted, fontSize = 12.sp)
        }
    }
    TocTool(tr("Удалить сохранённый перевод"), AppIcons.Trash, false, Modifier.fillMaxWidth()) { clearing = true }
    if (clearing) {
        com.flerty.wikiflerty.ui.ConfirmSheet(
            title = tr("Удалить перевод книги?"),
            text = tr("Переведённые главы сотрутся и переведутся заново."),
            confirm = tr("Удалить"),
            onConfirm = { onClear() },
            onDismiss = { clearing = false },
        )
    }
}

@Composable
private fun HandleStyleTile(style: HandleStyle, selected: Boolean, onClick: () -> Unit) {
    val shape = appCorner(14)
    val edge by androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent else AppColors.PanelBorder, Motion.fade(200), label = "handle-edge")
    val fill by androidx.compose.animation.animateColorAsState(if (selected) AppColors.AccentTintStrong else AppColors.Field, Motion.fade(200), label = "handle-fill")
    val lift by animateFloatAsState(if (selected) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 500f), label = "handle-lift")
    val ink = AppColors.Faint
    val mark = Color(0xFF8FB3FF)
    Column(
        Modifier
            .width(96.dp)
            .clip(shape)
            .background(fill)
            .border(if (selected) 1.5.dp else 1.dp, edge, shape)
            .liveClick(shape, sound = FeedbackSound.Toggle, pressedScale = 0.94f, onClick = onClick)
            .padding(top = 10.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(width = 80.dp, height = 46.dp).graphicsLayer { val k = 1f + 0.06f * lift; scaleX = k; scaleY = k }) {
            val u = density * 0.8f
            val lineH = 9f * u
            val y1 = 8f * u
            val y2 = y1 + 15f * u
            drawRoundRect(ink.copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(4f * u, y1), androidx.compose.ui.geometry.Size(size.width - 8f * u, lineH), androidx.compose.ui.geometry.CornerRadius(2f * u))
            drawRoundRect(ink.copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(4f * u, y2), androidx.compose.ui.geometry.Size(size.width * 0.7f, lineH), androidx.compose.ui.geometry.CornerRadius(2f * u))
            val sx = size.width * 0.32f
            val ex = size.width * 0.55f
            drawRect(mark.copy(alpha = 0.45f), androidx.compose.ui.geometry.Offset(sx, y1 - 1.5f * u), androidx.compose.ui.geometry.Size(size.width - 4f * u - sx, lineH + 3f * u))
            drawRect(mark.copy(alpha = 0.45f), androidx.compose.ui.geometry.Offset(4f * u, y2 - 1.5f * u), androidx.compose.ui.geometry.Size(ex - 4f * u, lineH + 3f * u))
            drawSelectionHandle(style, true, mark, androidx.compose.ui.geometry.Offset(sx, y1 + lineH + 1.5f * u), u)
            drawSelectionHandle(style, false, mark, androidx.compose.ui.geometry.Offset(ex, y2 + lineH + 1.5f * u), u)
        }
        Text(style.title, color = if (selected) AppColors.Text else AppColors.Muted, fontSize = 11.5.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

private fun List<SelectionButton>.moveUp(b: SelectionButton): List<SelectionButton> {
    val i = indexOf(b)
    if (i <= 0) return this
    return toMutableList().apply { removeAt(i); add(i - 1, b) }
}

@Composable
private fun SelectionButtonList(
    buttons: List<SelectionButton>,
    markerColor: Long,
    toMain: Boolean,
    canMove: Boolean,
    onUp: (SelectionButton) -> Unit,
    onMove: (SelectionButton) -> Unit,
) {
    Column(Modifier.clip(appCorner(16)).background(AppColors.Field).animateContentSize(Motion.tween(260))) {
        if (buttons.isEmpty()) {
            Text(tr("Пусто"), color = AppColors.Faint, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 15.dp))
        }
        buttons.forEachIndexed { index, button ->
            key(button) {
                if (index > 0) com.flerty.wikiflerty.ui.ListDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().height(50.dp).padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { SelectionIcon(button, markerColor, AppColors.Text) }
                    Spacer(Modifier.width(12.dp))
                    Text(button.title, color = AppColors.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    val upAlpha by androidx.compose.animation.core.animateFloatAsState(if (index > 0) 1f else 0f, Motion.tween(200), label = "up")
                    Box(
                        Modifier
                            .size(40.dp)
                            .graphicsLayer { alpha = upAlpha }
                            .liveClick(CircleShape, sound = FeedbackSound.Toggle, enabled = index > 0, pressedScale = 0.85f) { onUp(button) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Chevron, tr("Выше"), tint = AppColors.Muted, modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = -90f }) }
                    val moveAlpha by androidx.compose.animation.core.animateFloatAsState(if (canMove) 1f else 0.3f, Motion.tween(200), label = "move")
                    Box(
                        Modifier
                            .size(40.dp)
                            .graphicsLayer { alpha = moveAlpha }
                            .liveClick(CircleShape, sound = FeedbackSound.Toggle, enabled = canMove, pressedScale = 0.85f) { onMove(button) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (toMain) AppIcons.Plus else AppIcons.More, if (toMain) tr("В меню") else tr("Под «⋯»"), tint = AppColors.Accent, modifier = Modifier.size(18.dp)) }
                }
            }
        }
    }
}

@Composable
private fun QuickButtonList(buttons: List<QuickButton>, settings: ReaderSettings, onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit) {
        Column(Modifier.clip(appCorner(16)).background(AppColors.Field)) {
            buttons.forEachIndexed { index, button ->
                if (index > 0) com.flerty.wikiflerty.ui.ListDivider()
                val checked = button.id in settings.quickButtons
                val toggle = {
                    onSettingsChange { s ->
                        val list = if (checked) s.quickButtons - button.id else s.quickButtons + button.id
                        if (list.size > QuickButton.MAX) s else s.copy(quickButtons = list)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .liveClick(appCorner(0), sound = FeedbackSound.Toggle, pressedScale = 0.98f) { toggle() }
                        .padding(start = 14.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        QuickIcon(button, if (checked) AppColors.Text else AppColors.Faint)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        button.title,
                        color = if (checked) AppColors.Text else AppColors.Faint,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    CheckMark(checked)
                }
            }
        }
}

@Composable
internal fun GestureOptions(settings: ReaderSettings, onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit) {
    SwitchRow(tr("Тап по краям листает"), settings.edgeTaps, icon = AppIcons.Gesture) { v -> onSettingsChange { it.copy(edgeTaps = v) } }
    StepSlider(
        label = tr("Ширина зон у краёв"),
        icon = AppIcons.EdgeZones,
        value = settings.edgeZone,
        range = 0.15..0.40,
        step = 0.05,
        enabled = settings.edgeTaps,
        format = { "${(it * 100).roundToInt()}%" },
        onCommit = { v -> onSettingsChange { it.copy(edgeZone = v) } },
    )
    SwitchRow(tr("Левый край тоже вперёд"), settings.leftTapForward, enabled = settings.edgeTaps, icon = AppIcons.Forward) { v ->
        onSettingsChange { it.copy(leftTapForward = v) }
    }
    SwitchRow(tr("Яркость свайпом слева"), settings.brightnessSwipe, icon = AppIcons.Sun) { v -> onSettingsChange { it.copy(brightnessSwipe = v) } }
}

@Composable
internal fun ScreenOptions(settings: ReaderSettings, onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit) {
    val system = settings.brightness < 0
    SwitchRow(tr("Яркость как в системе"), system, icon = AppIcons.Screen) { v ->
        onSettingsChange { it.copy(brightness = if (v) -1.0 else 0.6) }
    }
    StepSlider(
        label = tr("Яркость"),
        icon = AppIcons.Sun,
        value = if (system) 0.6 else settings.brightness,
        range = 0.05..1.0,
        step = 0.05,
        enabled = !system,
        format = { "${(it * 100).roundToInt()}%" },
        onCommit = { v -> onSettingsChange { it.copy(brightness = v) } },
    )
    PickerRow(
        label = tr("Поворот экрана"),
        icon = AppIcons.Rotate,
        options = ScreenOrientation.entries.map { o ->
            PickerOption(
                o.id,
                o.title,
                when (o) {
                    ScreenOrientation.Auto -> tr("Как повернёшь телефон")
                    ScreenOrientation.Portrait -> tr("Всегда вертикально")
                    ScreenOrientation.Landscape -> tr("Всегда горизонтально")
                },
                icon = when (o) {
                    ScreenOrientation.Auto -> AppIcons.Rotate
                    ScreenOrientation.Portrait -> AppIcons.VolumeKeys
                    ScreenOrientation.Landscape -> AppIcons.Pages
                },
            )
        },
        selectedId = ScreenOrientation.of(settings.orientation).id,
    ) { id -> onSettingsChange { it.copy(orientation = id) } }
    Column(Modifier.clip(appCorner(16)).background(AppColors.Field).padding(horizontal = 14.dp)) {
        SwitchRow(tr("Не гасить экран"), settings.keepScreenOn, icon = AppIcons.Bulb) { v -> onSettingsChange { it.copy(keepScreenOn = v) } }
        SwitchRow(tr("Полный экран"), settings.fullscreen, icon = AppIcons.Fullscreen) { v -> onSettingsChange { it.copy(fullscreen = v) } }
    }
}

@Composable
internal fun SoundOptions(settings: ReaderSettings, onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit) {
    val feedback = LocalFeedback.current
    val view = LocalView.current
    SwitchRow(tr("Звуки кнопок"), settings.sounds, icon = AppIcons.Sound) { v -> onSettingsChange { it.copy(sounds = v) } }
    StepSlider(
        label = tr("Громкость"),
        icon = AppIcons.Sound,
        value = settings.soundVolume,
        range = 0.1..1.0,
        step = 0.05,
        enabled = settings.sounds,
        format = { "${(it * 100).roundToInt()}%" },
        onCommit = { v ->
            onSettingsChange { it.copy(soundVolume = v) }
            feedback?.play(FeedbackSound.Tap, null)
        },
    )
    SwitchRow(tr("Лёгкая вибрация"), settings.haptics, icon = AppIcons.Vibration) { v ->
        onSettingsChange { it.copy(haptics = v) }
        if (v) view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
    }
}

@Composable
private fun TocList(toc: List<TocItem>, onSelect: (TocItem) -> Unit, modifier: Modifier, currentHref: String? = null, chapter: String? = null, actions: TocActions = TocActions()) {
    var naming by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TocItem?>(null) }
    var resetting by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<String?>(null) }
    val current = remember(toc, currentHref, chapter) {
        if (actions.custom && !chapter.isNullOrBlank()) return@remember toc.indexOfLast { it.title == chapter.trim() }
        val res = currentHref?.substringBefore('#')?.trimStart('/')
        val byHref = if (res == null) -1 else toc.indexOfLast { it.link.href.toString().substringBefore('#').trimStart('/') == res }
        val byTitle = if (chapter.isNullOrBlank()) -1 else toc.indexOfLast { it.title == chapter.trim() }
        when {
            byTitle >= 0 && (byHref < 0 || toc[byTitle].link.href.toString().substringBefore('#').trimStart('/') == res) -> byTitle
            byHref >= 0 -> byHref
            else -> byTitle
        }
    }
    var query by remember { mutableStateOf("") }
    val shown = remember(toc, query) {
        val q = query.trim().lowercase()
        toc.withIndex().filter { q.isEmpty() || it.value.title.lowercase().contains(q) }
    }
    val list = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (current - 1).coerceAtLeast(0))
    LazyColumn(modifier, state = list) {
        if (toc.size > 12) item(key = "toc-search") {
            com.flerty.wikiflerty.ui.SearchField(query, { query = it }, Modifier.fillMaxWidth().padding(bottom = 10.dp), placeholder = tr("Найти главу"))
        }
        if (toc.isNotEmpty() && shown.isEmpty()) item(key = "toc-none") {
            Text(tr("Ничего не нашлось"), color = AppColors.Faint, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp))
        }
        item(key = "toc-tools") {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TocTool(if (actions.busy) tr("Ищу главы…") else tr("Найти главы"), AppIcons.Search, actions.busy, Modifier.weight(1f)) { if (!actions.busy) actions.onFind() }
                TocTool(tr("Глава здесь"), AppIcons.Plus, false, Modifier.weight(1f)) { naming = true }
            }
        }
        if (toc.isEmpty()) {
            item(key = "toc-empty") {
                Text(tr("В этой книге нет оглавления"), color = AppColors.Muted, fontSize = 15.sp, modifier = Modifier.padding(vertical = 12.dp))
            }
        }
        itemsIndexed(shown, key = { _, e -> e.value.id ?: ("b${e.index}") }) { pos, entry ->
            val index = entry.index
            val item = entry.value
            Column(Modifier.animateItem(fadeInSpec = Motion.fade(220), placementSpec = Motion.tween(280), fadeOutSpec = Motion.fade(160))) {
            if (pos > 0) com.flerty.wikiflerty.ui.ListDivider()
            val rowKey = item.id ?: "b$index"
            val open = opened == rowKey
            Reveal {
                val shape = appCorner(12)
                val active = index == current
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(vertical = 3.dp)
                        .clip(shape)
                        .background(if (active) AppColors.AccentTint else Color.Transparent)
                        .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onLongClick = { opened = if (opened == rowKey) null else rowKey }) { onSelect(item) }
                        .padding(start = (8 + item.depth * 16).dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (active) {
                        Box(Modifier.padding(end = 10.dp).size(width = 3.dp, height = 18.dp).clip(appCorner(2)).background(AppColors.Accent))
                    }
                    Text(
                        item.title,
                        color = when {
                            active -> AppColors.Accent
                            item.depth == 0 -> AppColors.Text
                            else -> AppColors.Muted
                        },
                        fontSize = if (item.depth == 0) 15.sp else 14.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 270f else 90f, Motion.tween(260), label = "toc-chevron")
                    Box(
                        Modifier.size(34.dp).liveClick(CircleShape, sound = if (open) FeedbackSound.Collapse else FeedbackSound.Expand, pressedScale = 0.88f) { opened = if (open) null else rowKey },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AppIcons.Chevron, if (open) tr("Свернуть") else tr("Действия с главой"), tint = if (open) AppColors.Accent else AppColors.Faint, modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = turn })
                    }
                }
            }
            AnimatedVisibility(open, enter = expandVertically(Motion.tween(260)) + fadeIn(Motion.fade(220)), exit = shrinkVertically(Motion.tween(220)) + fadeOut(Motion.fade(140))) {
                ChapterMenu(
                    item = item,
                    actions = actions,
                    onRename = { editing = item },
                    onClose = { opened = null },
                    modifier = Modifier.padding(start = (8 + item.depth * 16).dp, end = 4.dp, top = 2.dp, bottom = 10.dp),
                )
            }
            }
        }
        if (actions.custom) {
            item(key = "toc-reset") {
                Box(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    TocTool(tr("Вернуть оглавление книги"), AppIcons.Undo, false, Modifier.fillMaxWidth()) { resetting = true }
                }
            }
        }
    }
    if (naming) {
        com.flerty.wikiflerty.ui.TextInputSheet(tr("Новая глава"), "", tr("Например, Глава 3"), onDismiss = { naming = false }, icon = AppIcons.Toc, maxLength = 80) { text ->
            actions.onAdd(text.trim())
        }
    }
    editing?.let { item ->
        com.flerty.wikiflerty.ui.TextInputSheet(tr("Название главы"), item.title, tr("Оставь пустым, чтобы убрать"), onDismiss = { editing = null }, icon = AppIcons.Toc, maxLength = 80) { text ->
            actions.onRename(item, text.trim())
        }
    }
    if (resetting) {
        com.flerty.wikiflerty.ui.ConfirmSheet(
            title = tr("Вернуть оглавление книги?"),
            text = tr("Твои главы удалятся, вернётся оглавление из файла."),
            confirm = tr("Вернуть"),
            onConfirm = { actions.onReset() },
            onDismiss = { resetting = false },
        )
    }
}

private class ChapterButton(val label: String, val icon: ImageVector, val sound: FeedbackSound, val onClick: () -> Unit)

@Composable
private fun ChapterMenu(item: TocItem, actions: TocActions, onRename: () -> Unit, onClose: () -> Unit, modifier: Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val buttons = mutableListOf<ChapterButton>()
    actions.onListen?.let { go -> buttons += ChapterButton(tr("Слушать"), AppIcons.Headphones, FeedbackSound.Play) { onClose(); go(item) } }
    actions.onBookmark?.let { go -> buttons += ChapterButton(tr("Закладка"), AppIcons.Bookmark, FeedbackSound.Bookmark) { onClose(); go(item) } }
    actions.onTranslate?.let { go -> buttons += ChapterButton(tr("С переводом"), AppIcons.Translate, FeedbackSound.Ai) { onClose(); go(item) } }
    buttons += ChapterButton(tr("Название"), AppIcons.Copy, FeedbackSound.Copy) {
        val clip = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clip.setPrimaryClip(android.content.ClipData.newPlainText("chapter", item.title))
        android.widget.Toast.makeText(context, tr("Название скопировано"), android.widget.Toast.LENGTH_SHORT).show()
        onClose()
    }
    if (item.id != null) {
        buttons += ChapterButton(tr("Переименовать"), AppIcons.Pencil, FeedbackSound.Edit) { onRename() }
        buttons += ChapterButton(tr("Убрать"), AppIcons.Trash, FeedbackSound.Trash) { onClose(); actions.onRename(item, "") }
    }
    androidx.compose.foundation.lazy.LazyRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 2.dp),
    ) {
        items(buttons.size) { i ->
            val b = buttons[i]
            ChapterAction(b.label, b.icon, b.sound, b.onClick)
        }
    }
}

@Composable
private fun ChapterAction(label: String, icon: ImageVector, sound: FeedbackSound, onClick: () -> Unit) {
    val shape = appCorner(14)
    val context = androidx.compose.ui.platform.LocalContext.current
    Box(
        Modifier
            .size(width = 56.dp, height = 48.dp)
            .liveClick(shape, sound = sound, pressedScale = 0.9f, onLongClick = { android.widget.Toast.makeText(context, label, android.widget.Toast.LENGTH_SHORT).show() }, onClick = onClick)
            .fieldSurface(shape)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun TocTool(label: String, icon: ImageVector, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = appCorner(14)
    Row(
        modifier
            .heightIn(min = 46.dp)
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.97f, onClick = onClick)
            .fieldSurface(shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        androidx.compose.animation.AnimatedContent(busy, transitionSpec = { fadeIn(Motion.fade(200)) togetherWith fadeOut(Motion.fade(140)) }, label = "toc-tool") { b ->
            if (b) com.flerty.wikiflerty.ui.KitSpinner(Modifier.size(16.dp)) else Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(17.dp))
        }
        Text(label, color = AppColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun Group(label: String, icon: ImageVector? = null, content: @Composable () -> Unit) {
    if (LocalInOptionFrame.current) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                SettingIcon(icon ?: com.flerty.wikiflerty.ui.titleIcon(label), 30.dp)
                Spacer(Modifier.width(12.dp))
                Text(label, color = AppColors.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            content()
        }
        return
    }
    com.flerty.wikiflerty.ui.TabbedFrame(label, icon = icon) {
        Column(Modifier.padding(vertical = 8.dp)) { content() }
    }
}

internal val LocalInOptionFrame = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
internal fun OptionFrame(content: @Composable () -> Unit) {
    val lines = remember { mutableListOf<Float>() }
    val line = AppColors.PanelBorder
    androidx.compose.runtime.CompositionLocalProvider(LocalInOptionFrame provides true) {
        androidx.compose.ui.layout.Layout(
            content = content,
            modifier = Modifier
                .fillMaxWidth()
                .sheetReveal()
                .fieldSurface(appCorner(18))
                .drawWithContent {
                    drawContent()
                    val inset = 14.dp.toPx()
                    lines.forEach { y ->
                        drawLine(line, androidx.compose.ui.geometry.Offset(inset, y), androidx.compose.ui.geometry.Offset(size.width - inset, y), 1.dp.toPx())
                    }
                },
        ) { measurables, constraints ->
            val side = 14.dp.roundToPx()
            val edge = 10.dp.roundToPx()
            val gap = 12.dp.roundToPx()
            val width = constraints.maxWidth
            val inner = constraints.copy(minWidth = 0, maxWidth = (width - side * 2).coerceAtLeast(0), minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)
            val placeables = measurables.map { it.measure(inner) }.filter { it.height > 0 }
            val ys = mutableListOf<Int>()
            val dividers = mutableListOf<Float>()
            var y = edge
            placeables.forEachIndexed { i, p ->
                if (i > 0) {
                    val g = (gap * (p.height / (gap * 4f)).coerceAtMost(1f)).roundToInt()
                    y += g
                    dividers += y.toFloat()
                    y += g
                }
                ys += y
                y += p.height
            }
            y += edge
            lines.clear()
            lines.addAll(dividers)
            layout(width, y) { placeables.forEachIndexed { i, p -> p.place(side, ys[i]) } }
        }
    }
}

@Composable
internal fun Hint(text: String) {
    Text(text, color = AppColors.Faint, fontSize = 12.sp, lineHeight = 17.sp)
}

@Composable
private fun CheckMark(checked: Boolean) {
    val bg by animateColorAsState(if (checked) AppColors.Accent else Color.Transparent, label = "check")
    val shape = appCorner(7)
    Box(
        Modifier.size(24.dp).clip(shape).background(bg).border(2.dp, if (checked) AppColors.Accent else AppColors.Faint, shape),
        contentAlignment = Alignment.Center,
    ) {
        Pop(checked) { Icon(AppIcons.Check, null, tint = AppColors.OnAccent, modifier = Modifier.size(16.dp)) }
    }
}

@Composable
internal fun StepSlider(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    step: Double,
    format: (Double) -> String,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onCommit: (Double) -> Unit,
) {
    var current by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val steps = ((range.endInclusive - range.start) / step).roundToInt() - 1
    Column(Modifier.alpha(if (enabled) 1f else 0.4f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                SettingIcon(icon, 30.dp)
                Spacer(Modifier.width(12.dp))
            }
            Text(label, color = if (icon != null) AppColors.Text else AppColors.Muted, fontSize = if (icon != null) 15.sp else 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
            Text(format(current.toDouble()), color = AppColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        KitSlider(
            value = current,
            onValueChange = { current = it },
            enabled = enabled,
            onValueChangeFinished = {
                val snapped = Math.round(current / step) * step
                onCommit(snapped.coerceIn(range.start, range.endInclusive))
            },
            valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
            steps = steps.coerceAtLeast(0),
        )
    }
}

@Composable
internal fun Segmented(label: String, options: List<String>, selected: Int, icon: ImageVector? = null, onSelect: (Int) -> Unit) {
    Group(label, icon) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(appCorner(14))
                .background(AppColors.Field)
                .border(1.dp, AppColors.PanelBorder, appCorner(14))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEachIndexed { i, option ->
                val isSelected = i == selected
                val bg by animateColorAsState(if (isSelected) SelectedSegment else Color.Transparent, label = "segment")
                val shape = appCorner(10)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .liveClick(shape, sound = FeedbackSound.Segment, pressedScale = 0.96f) { onSelect(i) }
                        .background(bg)
                        .then(if (isSelected) Modifier.border(1.dp, AppColors.PanelBorder, shape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        option,
                        color = if (isSelected) AppColors.Text else AppColors.Muted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, icon: ImageVector? = null, onChange: (Boolean) -> Unit) {
    val feedback = LocalFeedback.current
    val view = LocalView.current
    val change: (Boolean) -> Unit = { v ->
        feedback?.play(if (v) FeedbackSound.On else FeedbackSound.Off, view)
        onChange(v)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled) { change(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            SettingIcon(icon, 30.dp)
            Spacer(Modifier.width(12.dp))
        }
        Text(label, color = AppColors.Text, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 6.dp).padding(end = 8.dp))
        KitSwitch(checked, change, enabled = enabled)
    }
}

@Composable
private fun ToggleTile(
    description: String,
    selected: Boolean,
    modifier: Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = appCorner(12)
    val border by animateColorAsState(if (selected) AppColors.Accent else AppColors.Line, label = "toggle")
    Box(
        modifier = modifier
            .height(48.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .liveClick(shape, sound = FeedbackSound.Toggle, enabled = enabled, pressedScale = 0.92f, onClick = onClick)
            .background(if (selected) AppColors.AccentTint else AppColors.Field)
            .border(if (selected) 2.dp else 1.dp, border, shape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
private fun AlignIcon(justify: Boolean) {
    androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
        val stroke = 2.dp.toPx()
        listOf(0.2f, 0.4f, 0.6f, 0.8f).forEachIndexed { i, y ->
            val end = if (justify || i % 2 == 0) size.width else size.width * 0.6f
            drawLine(
                color = AppColors.Text,
                start = androidx.compose.ui.geometry.Offset(0f, size.height * y),
                end = androidx.compose.ui.geometry.Offset(end, size.height * y),
                strokeWidth = stroke,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun InkFlash(tick: Int) {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(tick) {
        if (tick <= 0) return@LaunchedEffect
        show = true
        kotlinx.coroutines.delay(120)
        show = false
    }
    if (show) Box(Modifier.fillMaxSize().background(Color.Black))
}

@Composable
private fun FinishedPrompt(onMark: () -> Unit, onDismiss: () -> Unit) {
    val shape = appCorner(22)
    Row(
        Modifier.blockTaps().panelSurface(shape).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(tr("Книга дочитана?"), color = AppColors.Text, fontSize = 14.sp)
        val button = appCorner(16)
        Box(
            Modifier
                .heightIn(min = 38.dp)
                .liveClick(button, sound = FeedbackSound.Success, onClick = onMark)
                .accentHighlight(button)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(tr("Прочитано"), color = accentContent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(
            Modifier.size(38.dp).liveClick(CircleShape, sound = FeedbackSound.Close, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Close, tr("Закрыть"), tint = AppColors.Muted, modifier = Modifier.size(18.dp)) }
    }
}

object ReaderPageBg {
    var changed: (() -> Unit)? = null
}

object ComicModes {
    const val LTR = "ltr"
    const val RTL = "rtl"
    const val WEBTOON = "webtoon"

    fun get(context: android.content.Context, bookId: String): String =
        context.getSharedPreferences("comic_modes", android.content.Context.MODE_PRIVATE).getString(bookId, LTR) ?: LTR

    fun set(context: android.content.Context, bookId: String, mode: String) {
        context.getSharedPreferences("comic_modes", android.content.Context.MODE_PRIVATE).edit().putString(bookId, mode).apply()
    }
}

class NextVolume(val id: String, val title: String, val number: String?, val cover: java.io.File?)

@Composable
private fun NextVolumePrompt(next: NextVolume, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val shape = appCorner(22)
    Row(
        Modifier.fillMaxWidth().blockTaps().panelSurface(shape).padding(start = 8.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        com.flerty.wikiflerty.ui.SmallCover(next.cover, Modifier.size(width = 30.dp, height = 44.dp).clip(appCorner(5)), title = next.title, author = "")
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                next.number?.let { tr("Следующий том · {0}", it) } ?: tr("Следующий том"),
                color = AppColors.Accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(next.title, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val button = appCorner(16)
        Box(
            Modifier
                .heightIn(min = 38.dp)
                .liveClick(button, sound = FeedbackSound.Open, onClick = onOpen)
                .accentHighlight(button)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(tr("Открыть"), color = accentContent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(
            Modifier.size(38.dp).liveClick(CircleShape, sound = FeedbackSound.Close, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Close, tr("Закрыть"), tint = AppColors.Muted, modifier = Modifier.size(18.dp)) }
    }
}

private fun daysWord(n: Int): String {
    val m10 = n % 10
    val m100 = n % 100
    return com.flerty.wikiflerty.Lang.plural(n, "день", "дня", "дней")
}

@Composable
private fun PreviouslyPrompt(days: Int, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val shape = appCorner(22)
    Row(
        Modifier.fillMaxWidth().blockTaps().panelSurface(shape).padding(start = 8.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(40.dp).clip(appCorner(12)).background(AppColors.AccentSoft), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Clock, null, tint = AppColors.Accent, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(tr("Ранее в книге"), color = AppColors.Accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                tr("Не читал {0} {1} — напомнить?", days, daysWord(days)),
                color = AppColors.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
            )
        }
        val button = appCorner(16)
        Box(
            Modifier
                .heightIn(min = 38.dp)
                .liveClick(button, sound = FeedbackSound.Open, onClick = onOpen)
                .accentHighlight(button)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(tr("Напомнить"), color = accentContent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(
            Modifier.size(38.dp).liveClick(CircleShape, sound = FeedbackSound.Close, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Close, tr("Закрыть"), tint = AppColors.Muted, modifier = Modifier.size(18.dp)) }
    }
}

class AutoActions(
    val onStart: () -> Unit,
    val onToggle: () -> Unit,
    val onStop: () -> Unit,
    val onSpeed: (() -> Unit)? = null,
    val onSpeedClose: (Int) -> Unit = {},
)

@Composable
private fun AutoBar(
    paused: Boolean,
    progress: Float?,
    label: String,
    onToggle: () -> Unit,
    onSlower: () -> Unit,
    onFaster: () -> Unit,
    onStop: () -> Unit,
    onCollapse: () -> Unit,
) {
    Column(
        Modifier
            .panelSurface(appCorner(24), elevation = 12.dp)
            .blockTaps()
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(if (paused) AppIcons.Play else AppIcons.Pause, if (paused) tr("Продолжить") else tr("Пауза"), filled = true, sound = if (paused) FeedbackSound.Play else FeedbackSound.Pause, onClick = onToggle)
        AutoStepButton("−", tr("Медленнее"), onSlower)
        Text(label, color = AppColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp))
        AutoStepButton("+", tr("Быстрее"), onFaster)
        RoundIconButton(AppIcons.EyeOff, tr("Скрыть панель"), sound = FeedbackSound.Close, onClick = onCollapse)
        RoundIconButton(AppIcons.Close, tr("Остановить"), sound = FeedbackSound.Close, onClick = onStop)
    }
    if (progress != null) {
        Box(
            Modifier
                .padding(start = 14.dp, end = 14.dp, bottom = 4.dp)
                .width(180.dp)
                .height(3.dp)
                .clip(appCorner(2))
                .background(AppColors.Line),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(AppColors.Accent),
            )
        }
    }
    }
}

@Composable
private fun AutoStepButton(symbol: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .liveClick(CircleShape, sound = FeedbackSound.Tap, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = AppColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun AutoMini(paused: Boolean, progress: Float?, onExpand: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .alpha(0.9f)
            .panelSurface(CircleShape, elevation = 8.dp)
            .liveClick(CircleShape, sound = FeedbackSound.Expand, pressedScale = 0.85f, onClick = onExpand)
            .semantics { contentDescription = tr("Показать автопрокрутку") },
        contentAlignment = Alignment.Center,
    ) {
        if (progress != null) {
            androidx.compose.material3.CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(30.dp),
                color = AppColors.Accent,
                trackColor = AppColors.Line,
                strokeWidth = 2.dp,
                gapSize = 0.dp,
            )
        }
        Icon(if (paused) AppIcons.Play else AppIcons.Pause, null, tint = AppColors.Text, modifier = Modifier.size(13.dp))
    }
}

class JumpInfo(val progression: Double, val position: Int?, val total: Int, val onSeek: (Double) -> Unit)

@Composable
private fun JumpContent(jump: JumpInfo, onClose: () -> Unit) {
    var pages by remember { mutableStateOf(jump.total > 1) }
    var input by remember { mutableStateOf("") }
    val value = input.replace(',', '.').toDoubleOrNull()
    val target: Double? = when {
        value == null -> null
        pages -> if (jump.total > 1 && value >= 1 && value <= jump.total) (value - 1) / (jump.total - 1) else null
        else -> if (value in 0.0..100.0) value / 100.0 else null
    }
    val go: () -> Unit = {
        if (target != null) {
            jump.onSeek(target)
            onClose()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (jump.total > 1) {
            Segmented(tr("Куда"), listOf(tr("Страница"), tr("Процент")), if (pages) 0 else 1, icon = AppIcons.Pages) { i ->
                pages = i == 0
                input = ""
            }
        }
        Text(
            if (pages) tr("Сейчас: {0}/{1}", jump.position ?: 1, jump.total) else tr("Сейчас: {0}%", (jump.progression * 100).roundToInt()),
            color = AppColors.Muted,
            fontSize = 13.sp,
            maxLines = 1,
            modifier = Modifier.padding(start = 4.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.foundation.text.BasicTextField(
                value = input,
                onValueChange = { v -> input = v.filter { it.isDigit() || (!pages && (it == '.' || it == ',')) }.take(6) },
                singleLine = true,
                textStyle = TextStyle(color = AppColors.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(AppColors.Accent),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = if (pages) androidx.compose.ui.text.input.KeyboardType.Number else androidx.compose.ui.text.input.KeyboardType.Decimal,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Go,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { go() }),
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .clip(appCorner(14))
                    .background(AppColors.Field)
                    .border(1.dp, if (input.isNotEmpty() && target == null) AppColors.Bad else AppColors.Line, appCorner(14))
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.Center) {
                        if (input.isEmpty()) {
                            Text(if (pages) "1–${jump.total}" else "0–100 %", color = AppColors.Faint, fontSize = 20.sp)
                        }
                        inner()
                    }
                },
            )
            Box(
                Modifier
                    .size(56.dp)
                    .liveClick(appCorner(14), sound = FeedbackSound.Go, enabled = target != null, onClick = go)
                    .background(if (target != null) AppColors.Accent else AppColors.Line, appCorner(14)),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Forward, tr("Перейти"), tint = if (target != null) AppColors.OnAccent else AppColors.Faint, modifier = Modifier.size(24.dp)) }
        }
    }
}

@Composable
private fun AiChapterContent(modifier: Modifier, hasAi: Boolean, onPreviously: () -> Unit, onRecap: () -> Unit, onQuiz: () -> Unit, onTeacher: () -> Unit, onHeroes: () -> Unit, onHistory: () -> Unit, onSetup: () -> Unit) {
    Column(modifier.revealScroll(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (hasAi) {
            AiChapterButton(AppIcons.Clock, tr("Ранее в книге"), tr("Напомнить, что было до этого места"), onPreviously)
            AiChapterButton(AppIcons.Book, tr("Пересказ главы"), tr("Что было до этого места"), onRecap)
            AiChapterButton(AppIcons.Check, tr("Тест по главе"), tr("5 вопросов, ответы проверит ИИ"), onQuiz)
            AiChapterButton(AppIcons.Pencil, tr("ИИ-Учитель"), tr("Отвечай своими словами, ИИ разберёт"), onTeacher)
            AiChapterButton(AppIcons.Voice, tr("Герои книги"), tr("Поговори с персонажем или автором"), onHeroes)
            AiChapterButton(AppIcons.Chat, tr("История"), tr("Прошлые чаты с ИИ по этой книге"), onHistory)
            Text(
                tr("ИИ видит только прочитанную часть книги"),
                color = AppColors.Faint,
                fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier.padding(start = 4.dp),
            )
        } else {
            AiChapterButton(AppIcons.Sparkle, tr("Подключить нейросеть"), tr("Нужен ключ любой нейросети"), onSetup)
        }
    }
}

@Composable
private fun AiChapterButton(icon: ImageVector, title: String, hint: String, onClick: () -> Unit) {
    val shape = appCorner(16)
    Row(
        Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.97f, onClick = onClick)
            .fieldSurface(shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(appCorner(12)).background(AppColors.AccentSoft),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(20.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                hint,
                color = AppColors.Muted,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
            )
        }
        Icon(AppIcons.Forward, null, tint = AppColors.Faint, modifier = Modifier.size(18.dp))
    }
}


@Composable
private fun ReaderCoach(scroll: Boolean, leftForward: Boolean, onDone: () -> Unit) {
    val loop = androidx.compose.animation.core.rememberInfiniteTransition(label = "coach")
    val pulse by loop.animateFloat(
        0f,
        1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1400), androidx.compose.animation.core.RepeatMode.Restart),
        label = "coach-pulse",
    )
    val accent = AppColors.Accent
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.74f))
            .pointerInput(Unit) { detectTapGestures { onDone() } },
    ) {
        if (!scroll) {
            Row(Modifier.fillMaxSize()) {
                listOf(
                    (if (leftForward) tr("Вперёд") else tr("Назад")) to AppIcons.Back,
                    tr("Меню") to AppIcons.Options,
                    tr("Вперёд") to AppIcons.Chevron,
                ).forEachIndexed { i, (label, icon) ->
                    Box(
                        Modifier
                            .weight(if (i == 1) 1.2f else 1f)
                            .fillMaxHeight()
                            .then(if (i == 1) Modifier.background(Color.White.copy(alpha = 0.04f)) else Modifier)
                            .drawBehind {
                                if (i > 0) drawLine(Color.White.copy(alpha = 0.22f), Offset(0f, size.height * 0.2f), Offset(0f, size.height * 0.8f), 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Box(Modifier.size(56.dp).graphicsLayer { scaleX = 1f + pulse * 0.5f; scaleY = 1f + pulse * 0.5f; alpha = 1f - pulse }.clip(CircleShape).background(accent.copy(alpha = 0.5f)))
                                Box(Modifier.size(48.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                                    Icon(icon, null, tint = AppColors.OnAccent, modifier = Modifier.size(22.dp))
                                }
                            }
                            Text(tr("Тап"), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                            Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.size(56.dp).graphicsLayer { scaleX = 1f + pulse * 0.5f; scaleY = 1f + pulse * 0.5f; alpha = 1f - pulse }.clip(CircleShape).background(accent.copy(alpha = 0.5f)))
                    Box(Modifier.size(48.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Options, null, tint = AppColors.OnAccent, modifier = Modifier.size(22.dp))
                    }
                }
                Text(tr("Тап — меню"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(tr("Листай пальцем вверх. В конце главы потяни дальше — откроется следующая"), color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 40.dp))
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.systemBars).padding(start = 24.dp, end = 24.dp, bottom = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier.clip(appCorner(16)).background(Color.White.copy(alpha = 0.1f)).border(1.dp, Color.White.copy(alpha = 0.18f), appCorner(16)).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(AppIcons.Select, null, tint = accent, modifier = Modifier.size(22.dp))
                Text(tr("Зажми слово — заметка, перевод, словарь, персонаж"), color = Color.White, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Text(tr("Нажми, чтобы начать"), color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
        }
    }
}

@Composable
private fun SelectionNextBar(handle: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val decor = com.flerty.wikiflerty.ui.AppStyle.kit.decor
    val accent = com.flerty.wikiflerty.ui.AppColors.Accent
    val text = com.flerty.wikiflerty.ui.AppColors.Text
    val panel = com.flerty.wikiflerty.ui.AppColors.Panel
    val onAccent = com.flerty.wikiflerty.ui.AppColors.OnAccent
    val ink = Color(0xFF141210)
    val gold = Color(0xFFE7C77E)
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "next")
    val nudge = pulse.animateFloat(
        0f,
        1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "next-nudge",
    )
    val motionOn = Motion.enabled
    fun move(): Float = if (motionOn) nudge.value else 0f
    val label = if (decor == com.flerty.wikiflerty.ui.Decor.News || decor == com.flerty.wikiflerty.ui.Decor.Comic) tr("ДАЛЕЕ") else tr("Далее")
    val labelColor = when (decor) {
        com.flerty.wikiflerty.ui.Decor.Library -> gold
        com.flerty.wikiflerty.ui.Decor.Zen, com.flerty.wikiflerty.ui.Decor.News -> text
        com.flerty.wikiflerty.ui.Decor.Comic -> ink
        com.flerty.wikiflerty.ui.Decor.Sea, com.flerty.wikiflerty.ui.Decor.Clay, com.flerty.wikiflerty.ui.Decor.Frost -> Color.White
        com.flerty.wikiflerty.ui.Decor.None -> Color.White
    }
    val shape = when (decor) {
        com.flerty.wikiflerty.ui.Decor.News -> RoundedCornerShape(2.dp)
        com.flerty.wikiflerty.ui.Decor.Library -> RoundedCornerShape(12.dp)
        com.flerty.wikiflerty.ui.Decor.Comic -> RoundedCornerShape(10.dp)
        com.flerty.wikiflerty.ui.Decor.Zen -> RoundedCornerShape(4.dp)
        else -> RoundedCornerShape(50)
    }
    Box(
        modifier
            .height(34.dp)
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.92f, onClick = onClick)
            .semantics { contentDescription = tr("Продолжить выделение на следующей странице") }
            .drawBehind {
                val d = density
                val w = size.width
                val h = size.height
                when (decor) {
                    com.flerty.wikiflerty.ui.Decor.Library -> {
                        drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(0f, 2 * d), size, androidx.compose.ui.geometry.CornerRadius(12 * d))
                        drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF4A2C1A), Color(0xFF2B190E))), cornerRadius = androidx.compose.ui.geometry.CornerRadius(12 * d))
                        drawRoundRect(gold.copy(alpha = 0.85f), Offset(2.5f * d, 2.5f * d), androidx.compose.ui.geometry.Size(w - 5 * d, h - 5 * d), androidx.compose.ui.geometry.CornerRadius(9.5f * d), style = androidx.compose.ui.graphics.drawscope.Stroke(1.1f * d))
                        drawRoundRect(gold.copy(alpha = 0.3f), Offset(5 * d, 5 * d), androidx.compose.ui.geometry.Size(w - 10 * d, h - 10 * d), androidx.compose.ui.geometry.CornerRadius(7 * d), style = androidx.compose.ui.graphics.drawscope.Stroke(0.6f * d))
                    }
                    com.flerty.wikiflerty.ui.Decor.Zen -> {
                        drawRoundRect(panel.copy(alpha = 0.96f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4 * d))
                        val stroke = androidx.compose.ui.graphics.Path().apply {
                            moveTo(10 * d, h - 7 * d)
                            cubicTo(w * 0.25f, h - 9 * d, w * 0.4f, h - 5 * d, w - 46 * d, h - 8 * d)
                        }
                        drawPath(stroke, text.copy(alpha = 0.7f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.4f * d, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                        drawRect(accent, Offset(w - 38 * d, 5 * d), androidx.compose.ui.geometry.Size(30 * d, h - 10 * d))
                    }
                    com.flerty.wikiflerty.ui.Decor.Comic -> {
                        drawRoundRect(ink, Offset(3 * d, 3 * d), size, androidx.compose.ui.geometry.CornerRadius(10 * d))
                        drawRoundRect(Color(0xFFFFD43B), cornerRadius = androidx.compose.ui.geometry.CornerRadius(10 * d))
                        drawRoundRect(ink, cornerRadius = androidx.compose.ui.geometry.CornerRadius(10 * d), style = androidx.compose.ui.graphics.drawscope.Stroke(2.6f * d))
                    }
                    com.flerty.wikiflerty.ui.Decor.News -> {
                        drawRect(panel)
                        drawRect(text, Offset(0f, 0f), androidx.compose.ui.geometry.Size(w, 2.4f * d))
                        drawRect(text, Offset(0f, 4.6f * d), androidx.compose.ui.geometry.Size(w, 0.8f * d))
                        drawRect(text, Offset(0f, h - 0.8f * d), androidx.compose.ui.geometry.Size(w, 0.8f * d))
                    }
                    com.flerty.wikiflerty.ui.Decor.Sea -> {
                        drawRoundRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(accent.copy(alpha = 0.55f), accent.copy(alpha = 0.3f))), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
                        drawRoundRect(Color.White.copy(alpha = 0.55f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(1.3f * d))
                        drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.25f), Color.Transparent), endY = h * 0.5f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
                        drawCircle(Color.White.copy(alpha = 0.5f), 2f * d, Offset(10 * d, 9 * d - move() * 2 * d))
                        drawCircle(Color.White.copy(alpha = 0.35f), 1.3f * d, Offset(15 * d, 13 * d - move() * 1.5f * d))
                    }
                    com.flerty.wikiflerty.ui.Decor.Clay -> {
                        drawRoundRect(Color.Black.copy(alpha = 0.18f), Offset(0f, 4 * d), size, androidx.compose.ui.geometry.CornerRadius(h / 2))
                        drawRoundRect(accent, cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
                        drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent, Color.Black.copy(alpha = 0.12f))), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
                    }
                    com.flerty.wikiflerty.ui.Decor.Frost -> {
                        drawRoundRect(Color.Black.copy(alpha = 0.25f), Offset(0f, 2.5f * d), size, androidx.compose.ui.geometry.CornerRadius(h / 2))
                        drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(accent, Color.White, 0.2f), accent, androidx.compose.ui.graphics.lerp(accent, Color.Black, 0.18f))), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
                        drawRoundRect(Color.White.copy(alpha = 0.75f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(1.3f * d))
                        drawCircle(Color.White.copy(alpha = 0.85f), 1.6f * d, Offset(9 * d, 9 * d + move() * 1.5f * d))
                        drawCircle(Color.White.copy(alpha = 0.6f), 1.1f * d, Offset(w - 9 * d, h - 9 * d - move() * 1.5f * d))
                    }
                    com.flerty.wikiflerty.ui.Decor.None -> {
                        drawRoundRect(Color.Black.copy(alpha = 0.2f), Offset(0f, 2 * d), size, androidx.compose.ui.geometry.CornerRadius(h / 2))
                        drawRoundRect(handle, cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                color = labelColor,
                fontSize = 13.sp,
                fontWeight = if (decor == com.flerty.wikiflerty.ui.Decor.Comic) FontWeight.ExtraBold else FontWeight.SemiBold,
                letterSpacing = if (decor == com.flerty.wikiflerty.ui.Decor.News) 1.sp else 0.sp,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(if (decor == com.flerty.wikiflerty.ui.Decor.Zen) 10.dp else 4.dp))
            val arrowColor = when (decor) {
                com.flerty.wikiflerty.ui.Decor.Zen -> Color.White
                else -> labelColor
            }
            androidx.compose.foundation.Canvas(Modifier.size(width = 28.dp, height = 14.dp).padding(horizontal = 5.dp).graphicsLayer { translationX = move() * 2.dp.toPx() }) {
                val d = density
                val y = size.height / 2f
                val head = size.height * 0.42f
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(1 * d, y); lineTo(size.width - 1 * d, y)
                    moveTo(size.width - 1 * d - head, y - head); lineTo(size.width - 1 * d, y); lineTo(size.width - 1 * d - head, y + head)
                }
                val sw = if (decor == com.flerty.wikiflerty.ui.Decor.Comic || decor == com.flerty.wikiflerty.ui.Decor.Clay) 3f * d else 2.2f * d
                drawPath(path, arrowColor, style = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
    }
}

@Composable
private fun PhotoBgGroup(settings: ReaderSettings, onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                    val dm = context.resources.displayMetrics
                    val target = maxOf(dm.widthPixels, dm.heightPixels).coerceAtMost(1600)
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2
                    val raw = context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return@runCatching false
                    val turn = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90; 3 -> 180; 8 -> 270; else -> 0 } } ?: 0
                    }.getOrDefault(0)
                    val bmp = if (turn != 0) android.graphics.Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, android.graphics.Matrix().apply { postRotate(turn.toFloat()) }, true) else raw
                    java.io.File(context.filesDir, "page_photo.jpg").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, it) }
                    true
                }.getOrDefault(false)
            }
            busy = false
            if (ok) onSettingsChange { it.copy(photoBg = System.currentTimeMillis()) }
        }
    }
    val launch = { pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val on = settings.photoBg != 0L
    Group(tr("Своё фото")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val shape = appCorner(14)
                val thumb by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, settings.photoBg) {
                    value = if (settings.photoBg == 0L) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            android.graphics.BitmapFactory.decodeFile(java.io.File(context.filesDir, "page_photo.jpg").path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap()
                        }.getOrNull()
                    }
                }
                Box(
                    Modifier
                        .size(width = 60.dp, height = 86.dp)
                        .liveClick(shape, sound = FeedbackSound.Photo, pressedScale = 0.94f) { launch() }
                        .clip(shape)
                        .background(Color(settings.pageTheme.background))
                        .border(if (on) 2.dp else 1.dp, if (on) AppColors.Accent else AppColors.Line, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    val t = thumb
                    if (t != null) {
                        androidx.compose.foundation.Image(t, null, Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        Box(Modifier.matchParentSize().background(Color(settings.pageTheme.background).copy(alpha = settings.photoDim)))
                        Text("Aa", color = Color(settings.pageTheme.text), fontFamily = FontFamily.Serif, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    } else if (busy) {
                        com.flerty.wikiflerty.ui.KitSpinner(Modifier.size(18.dp), AppColors.Accent)
                    } else {
                        Icon(AppIcons.Image, null, tint = AppColors.Muted, modifier = Modifier.size(22.dp))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("Любая картинка из галереи"), color = AppColors.Text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PhotoChip(tr("Выбрать"), AppIcons.Image) { launch() }
                        val offAlpha by animateFloatAsState(if (on) 1f else 0.35f, Motion.tween(220), label = "photo-off")
                        Box(Modifier.graphicsLayer { alpha = offAlpha }) {
                            PhotoChip(tr("Убрать"), AppIcons.Close) { if (on) onSettingsChange { it.copy(photoBg = 0L) } }
                        }
                    }
                }
            }
            val dimAlpha by animateFloatAsState(if (on) 1f else 0.35f, Motion.tween(220), label = "photo-dim")
            Box(Modifier.graphicsLayer { alpha = dimAlpha }) {
                com.flerty.wikiflerty.ui.SettingSlider(
                    tr("Затемнение"),
                    settings.photoDim,
                    0f..0.95f,
                    format = { "${(it * 100).toInt()}%" },
                    icon = AppIcons.Drop,
                ) { v -> if (on) onSettingsChange { it.copy(photoDim = v) } }
            }
        }
    }
}

@Composable
private fun PhotoChip(text: String, icon: ImageVector, onClick: () -> Unit) {
    val shape = appCorner(11)
    Row(
        Modifier.height(32.dp).liveClick(shape, sound = FeedbackSound.Tap, pressedScale = 0.95f, onClick = onClick).fieldSurface(shape).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(13.dp))
        Text(text, color = AppColors.Text, fontSize = 12.5.sp, maxLines = 1)
    }
}
