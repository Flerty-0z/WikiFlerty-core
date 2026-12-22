package com.flerty.wikiflerty.ui

import androidx.compose.animation.core.VisibilityThreshold
import com.flerty.wikiflerty.tr
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.LibraryPrefs
import com.flerty.wikiflerty.data.LibrarySort
import com.flerty.wikiflerty.data.LibraryView
import com.flerty.wikiflerty.data.ReadStatus
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch
import androidx.compose.ui.composed
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.animation.togetherWith

private val Danger get() = AppColors.Bad

val LocalSheetClose = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }
val LocalSheetCloseAll = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
fun sheetClose(fallback: () -> Unit): () -> Unit = LocalSheetClose.current ?: fallback

@Composable
fun KeepHostBars() {
    val view = androidx.compose.ui.platform.LocalView.current
    val context = LocalContext.current
    DisposableEffect(view) {
        var host: android.content.Context? = context
        while (host is android.content.ContextWrapper && host !is android.app.Activity) host = host.baseContext
        val hostWindow = (host as? android.app.Activity)?.window
        var parent: android.view.ViewParent? = view.parent
        var window: android.view.Window? = null
        while (parent != null) {
            if (parent is androidx.compose.ui.window.DialogWindowProvider) {
                window = parent.window
                break
            }
            parent = parent.parent
        }
        if (window != null) {
            HighRefresh.apply(window)
            @Suppress("DEPRECATION")
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            @Suppress("DEPRECATION")
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
                window.isStatusBarContrastEnforced = false
            }
        }
        if (window != null && hostWindow != null) {
            val insets = androidx.core.view.ViewCompat.getRootWindowInsets(hostWindow.decorView)
            if (insets != null && !insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.statusBars())) {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                    systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        onDispose { }
    }
}

@Composable
fun sheetHeight(): androidx.compose.ui.unit.Dp = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.57f).dp

@Composable
fun sheetMaxHeight(): androidx.compose.ui.unit.Dp = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.75f).dp


object LiveResize {
    var active = 0

    fun hold(scope: kotlinx.coroutines.CoroutineScope, ms: Int = 480) {
        active++
        scope.launch {
            try {
                kotlinx.coroutines.delay(Motion.ms(ms).toLong())
            } finally {
                active--
            }
        }
    }
}

internal fun Modifier.sheetResize(): Modifier = composed {
    val height = remember { androidx.compose.animation.core.Animatable(-1f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val spec = remember {
        androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
            stiffness = (Motion.ms(1000) / 1000f).let { f -> 420f / (f * f).coerceAtLeast(0.05f) },
            visibilityThreshold = 0.5f,
        )
    }
    val target = remember { floatArrayOf(-1f) }
    this.clipToBounds().layout { m, c ->
        val p = m.measure(c)
        val want = p.height.toFloat()
        val follow = height.value < 0f || !Motion.enabled || LiveResize.active > 0
        if (want != target[0]) {
            target[0] = want
            scope.launch { if (follow) height.snapTo(want) else height.animateTo(want, spec) }
        }
        val shown = if (follow || height.value < 0f) want else height.value
        layout(p.width, kotlin.math.round(shown).toInt().coerceIn(c.minHeight, c.maxHeight)) { p.place(0, 0) }
    }
}

@Composable
private fun SheetStack(pages: SheetPages, max: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content) { measurables, constraints ->
        val limit = minOf(max.roundToPx(), constraints.maxHeight)
        val inner = constraints.copy(minHeight = 0, maxHeight = limit)
        val placeables = measurables.map { it.measure(inner) }
        val layers = pages.stack.toList()
        var h = placeables.firstOrNull()?.height?.toFloat() ?: 0f
        placeables.drop(1).forEachIndexed { i, p ->
            val v = layers.getOrNull(i)?.enter?.value ?: 1f
            h += (p.height - h) * v
        }
        val height = kotlin.math.round(h).toInt().coerceIn(0, limit)
        layout(constraints.maxWidth, height) { placeables.forEach { it.placeRelative(0, 0) } }
    }
}

@Composable
fun AppSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    aboveHeight: androidx.compose.ui.unit.Dp = 0.dp,
    above: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
    aura: List<Color>? = null,
    smoothResize: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalSheetPages.current
    if (host != null) {
        SheetPageEntry(host, onDismiss, title, content)
        return
    }
    val auraShown = remember { arrayOf<List<Color>?>(null) }
    if (aura != null) auraShown[0] = aura
    val auraGlow by androidx.compose.animation.core.animateFloatAsState(if (aura != null) 1f else 0f, Motion.tween(620), label = "sheet-aura")
    val corner = (26 * AppStyle.corners).dp
    val sheetShape = RoundedCornerShape(topStart = corner, topEnd = corner)
    val pages = remember { SheetPages() }
    val dismissAll: () -> Unit = {
        pages.stack.toList().asReversed().forEach { if (!it.leaving) it.onDismiss() }
        onDismiss()
    }
    SheetWindow(dismissAll, onBack = { pages.back() }) { control ->
        val close = control.close
        val viewport = remember { RevealViewport() }
        androidx.compose.runtime.CompositionLocalProvider(LocalSheetClose provides close, LocalSheetCloseAll provides close, LocalRevealViewport provides viewport, LocalSheetPages provides pages) {
            Box(Modifier.fillMaxWidth()) {
                if (above != null) Box(Modifier.fillMaxWidth().height(aboveHeight + corner).pointerInput(Unit) { detectTapGestures { close() } }.padding(horizontal = 16.dp), content = above)
                Box(
                    Modifier
                        .padding(top = aboveHeight)
                        .fillMaxWidth()
                        .clip(sheetShape)
                        .background(AppColors.Panel)
                        .drawBehind {
                            val glow = auraGlow
                            val colors = auraShown[0]
                            if (colors != null && glow > 0.01f) {
                                val a = glow * (if (AppStyle.light) 0.24f else 0.42f)
                                drawRect(
                                    Brush.radialGradient(listOf(colors[0].copy(alpha = a), Color.Transparent), center = androidx.compose.ui.geometry.Offset(size.width * 0.16f, 72.dp.toPx()), radius = size.width * 0.9f),
                                )
                                drawRect(
                                    Brush.radialGradient(listOf(colors[1].copy(alpha = a * 0.62f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(size.width, 0f), radius = size.width * 0.72f),
                                )
                            }
                        }
                        .kitTexture(),
                ) {
                    SheetStack(pages, sheetMaxHeight()) {
                        Column(Modifier.fillMaxWidth().pageDepth(pages, null).then(if (smoothResize) Modifier.sheetResize() else Modifier)) {
                            if (title != null) Box(Modifier.padding(horizontal = 16.dp)) { SheetHeader(title, close) }
                            Column(
                                Modifier.weight(1f, fill = false).riseEnter().revealViewport(viewport).padding(horizontal = 16.dp).navigationBarsPadding().revealScroll(viewport).padding(top = if (title == null) 16.dp else 14.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                content()
                            }
                        }
                        pages.stack.forEach { page ->
                            androidx.compose.runtime.key(page) { SheetPageLayer(pages, page, close) }
                        }
                    }
                }
            }
        }
    }
}

class SheetPage {
    var title by androidx.compose.runtime.mutableStateOf<String?>(null)
    var content by androidx.compose.runtime.mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null)
    var onDismiss: () -> Unit = {}
    var leaving by androidx.compose.runtime.mutableStateOf(false)
    val enter = androidx.compose.animation.core.Animatable(0f)
}

class SheetPages {
    val stack = androidx.compose.runtime.mutableStateListOf<SheetPage>()

    fun back(): Boolean {
        val top = stack.lastOrNull { !it.leaving } ?: return false
        top.onDismiss()
        return true
    }

    fun above(page: SheetPage?): SheetPage? {
        val index = if (page == null) -1 else stack.indexOf(page)
        return stack.getOrNull(index + 1)
    }
}

val LocalSheetPages = androidx.compose.runtime.staticCompositionLocalOf<SheetPages?> { null }

private val PageEase = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f)

@Composable
private fun SheetPageEntry(host: SheetPages, onDismiss: () -> Unit, title: String?, content: @Composable ColumnScope.() -> Unit) {
    val page = remember { SheetPage() }
    androidx.compose.runtime.SideEffect {
        page.title = title
        page.content = content
        page.onDismiss = onDismiss
    }
    DisposableEffect(page) {
        page.title = title
        page.content = content
        page.onDismiss = onDismiss
        host.stack.add(page)
        onDispose { page.leaving = true }
    }
}

private fun Modifier.pageDepth(pages: SheetPages, page: SheetPage?): Modifier = this.graphicsLayer {
    val over = pages.above(page)
    val v = over?.enter?.value ?: 0f
    translationX = -size.width * 0.24f * v
    alpha = (1f - v * 1.1f).coerceIn(0f, 1f)
}

@Composable
private fun SheetPageLayer(pages: SheetPages, page: SheetPage, closeAll: () -> Unit) {
    val leaving = page.leaving
    LaunchedEffect(leaving) {
        if (!leaving) {
            page.enter.animateTo(1f, androidx.compose.animation.core.tween(Motion.ms(360), easing = PageEase))
        } else {
            page.enter.animateTo(0f, androidx.compose.animation.core.tween(Motion.ms(280), easing = PageEase))
            pages.stack.remove(page)
        }
    }
    val viewport = remember { RevealViewport() }
    val back: () -> Unit = { if (!page.leaving) page.onDismiss() }
    val title = page.title
    androidx.compose.runtime.CompositionLocalProvider(LocalSheetClose provides back, LocalRevealViewport provides viewport) {
        val panel = AppColors.Panel
        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = size.width * (1f - page.enter.value)
                }
                .pageDepth(pages, page)
                .drawBehind { drawRect(panel, size = androidx.compose.ui.geometry.Size(size.width, size.height + 4000.dp.toPx())) }
                .kitTexture(extend = 4000.dp)
                .sheetResize()
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            if (title != null) Box(Modifier.padding(horizontal = 16.dp)) { PageHeader(title, back, closeAll) }
            Column(
                Modifier.weight(1f, fill = false).riseEnter().revealViewport(viewport).padding(horizontal = 16.dp).navigationBarsPadding().revealScroll(viewport).padding(top = if (title == null) 16.dp else 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                page.content?.invoke(this)
            }
        }
    }
}

@Composable
private fun PageHeader(title: String, onBack: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.align(Alignment.CenterStart).size(38.dp).liveClick(CircleShape, sound = FeedbackSound.Back, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Back, tr("Назад"), tint = AppColors.Muted, modifier = Modifier.size(18.dp)) }
            HeaderLabel(title, Modifier.padding(horizontal = 46.dp))
            Box(
                Modifier.align(Alignment.CenterEnd).size(38.dp).liveClick(CircleShape, sound = FeedbackSound.Close, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Close, tr("Закрыть"), tint = AppColors.Muted, modifier = Modifier.size(18.dp)) }
        }
        SheetDivider()
    }
}

@Composable
fun ConfirmSheet(
    title: String,
    text: String,
    confirm: String,
    danger: Boolean = true,
    sound: FeedbackSound? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector = AppIcons.Info,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppSheet(onDismiss = onDismiss, title = title) {
        val close = sheetClose(onDismiss)
        HintNote(text, icon)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val shape = appCorner(12)
            Box(
                Modifier
                    .weight(1f)
                    .height(46.dp)
                    .liveClick(shape, sound = sound ?: if (danger) FeedbackSound.Trash else FeedbackSound.Toggle) {
                        onConfirm()
                        close()
                    }
                    .background(if (danger) Danger.copy(alpha = 0.16f) else AppColors.Accent)
                    .border(1.dp, if (danger) Danger.copy(alpha = 0.5f) else AppColors.Accent, shape),
                contentAlignment = Alignment.Center,
            ) {
                val icon = actionIcon(confirm)
                if (icon != null) {
                    ActionLabel(confirm, if (danger) Danger else AppColors.OnAccent, fontSize = 14.sp, iconSize = 21.dp, icon = icon)
                } else {
                    FitText(confirm, if (danger) Danger else AppColors.OnAccent, 15.sp, Modifier.padding(horizontal = 10.dp), weight = FontWeight.SemiBold)
                }
            }
            AppButton(tr("Отмена"), primary = false, modifier = Modifier.weight(1f), onClick = close)
        }
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, tint: Color, sound: FeedbackSound, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).liveClick(CircleShape, sound = sound, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = tint, modifier = Modifier.size(20.dp)) }
}

val StarYellow: Color get() = if (EInk.on) Color.Black else Color(0xFFFFC94D)

@Composable
private fun BookActionPanel(book: Book, onEdit: () -> Unit, onLookup: () -> Unit, onDetails: () -> Unit, onFavorite: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val context = LocalContext.current
    val shape = appCorner(18)
    val line = AppColors.PanelBorder
    Row(Modifier.fillMaxWidth().sheetReveal().height(50.dp).fieldSurface(shape).clip(shape)) {
        @Composable
        fun Cell(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, sound: FeedbackSound, first: Boolean = false, onClick: () -> Unit) {
            if (!first) Box(Modifier.width(1.dp).fillMaxHeight().background(line))
            Box(
                Modifier.weight(1f).fillMaxHeight().liveClick(androidx.compose.ui.graphics.RectangleShape, sound = sound, pressedScale = 0.9f, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, label, tint = AppColors.Text, modifier = Modifier.size(20.dp)) }
        }
        Cell(AppIcons.Pencil, tr("Изменить книгу"), FeedbackSound.Edit, first = true, onClick = onEdit)
        Cell(AppIcons.Search, tr("Найти сведения"), FeedbackSound.Search, onClick = onLookup)
        Cell(AppIcons.Series, tr("Серия"), FeedbackSound.Open, onClick = onDetails)
        Box(Modifier.width(1.dp).fillMaxHeight().background(line))
        FavoriteButton(book.favorite, Modifier.weight(1f).fillMaxHeight(), androidx.compose.ui.graphics.RectangleShape, onFavorite)
        if (!book.paper) Cell(AppIcons.Share, tr("Поделиться файлом"), FeedbackSound.Share) { shareBookFile(context, app, book) }
    }
}

@Composable
private fun FavoriteButton(on: Boolean, modifier: Modifier = Modifier.size(40.dp), shape: androidx.compose.ui.graphics.Shape = CircleShape, onClick: () -> Unit) {
    val feedback = LocalFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current
    var burst by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    var last by remember { mutableStateOf(on) }
    LaunchedEffect(on) {
        if (on == last) return@LaunchedEffect
        last = on
        if (!Motion.enabled) return@LaunchedEffect
        if (on) {
            burst++
            pop.snapTo(0.6f)
            pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 420f))
        } else {
            pop.snapTo(0.85f)
            pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 600f))
        }
    }
    val tint by androidx.compose.animation.animateColorAsState(if (on) StarYellow else AppColors.Muted, Motion.fade(220), label = "fav")
    Box(
        modifier
            .sparkBurst(burst, listOf(StarYellow, AppColors.Accent, Color.White), count = 14, reach = 0.9f)
            .liveClick(shape, sound = if (on) FeedbackSound.Uncheck else FeedbackSound.Star) {
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (on) AppIcons.StarFilled else AppIcons.Star,
            tr("Избранное"),
            tint = tint,
            modifier = Modifier.size(20.dp).graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                rotationZ = (1f - pop.value) * 70f
            },
        )
    }
}

@Composable
private fun SmallChip(title: String, selected: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val shape = appCorner(18)
    Row(
        Modifier
            .heightIn(min = 38.dp)
            .liveClick(shape, sound = FeedbackSound.Toggle, onClick = onClick)
            .then(if (selected) Modifier.accentHighlight(shape) else Modifier.fieldSurface(shape))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = if (selected) accentContent else AppColors.Muted, modifier = Modifier.size(16.dp))
        Text(title, color = if (selected) accentContent else AppColors.Text, fontSize = 14.sp)
    }
}

@Composable
fun BookSheet(
    book: Book,
    coverFile: File?,
    onRead: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onOpenBook: ((Book) -> Unit)? = null,
    inReader: Boolean = false,
) {
    val app = LocalContext.current.applicationContext as App
    val scope = rememberCoroutineScope()
    var showStats by remember(book.id) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var rating by remember { mutableStateOf(false) }
    var editPaper by remember { mutableStateOf(false) }
    var editInfo by remember { mutableStateOf(false) }
    var lookup by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    val inPages = book.paper || app.libraryPrefs.prefs.value.progressInPages
    val aura by rememberCoverAura(coverFile, app.libraryPrefs.prefs.value.aura && !EInk.on)

    val readAfter = remember { booleanArrayOf(false) }
    var lastRating by remember(book.id) { mutableStateOf(book.rating) }
    var rateTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(book.rating) {
        val r = book.rating
        if (r != null && r > 0f && r != lastRating && Motion.enabled) rateTrigger++
        lastRating = r
    }
    val rateRun = celebrationRun(rateTrigger, 1500, 300, FeedbackSound.FxRate)
    val pendingOpen = remember { arrayOfNulls<Book>(1) }
    AppSheet({
        onDismiss()
        if (readAfter[0]) onRead()
        pendingOpen[0]?.let { next -> onOpenBook?.invoke(next) }
    }, aura = aura) {
        val close = sheetClose(onDismiss)
        val openOther: ((Book) -> Unit)? = onOpenBook?.let {
            { next: Book ->
                if (next.id != book.id) {
                    pendingOpen[0] = next
                    close()
                }
            }
        }
        Box(Modifier.fillMaxWidth().zIndex(if (rateRun.value < 1f) 2f else 0f)) {
            val halo = aura?.firstOrNull()
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                SpinBook(coverFile, book.title, book.author, halo ?: AppColors.Accent, halo = halo, spineImage = rememberSpine(book.id), backImage = rememberBack(book.id))
                Text(book.title, color = AppColors.Text, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp))
                if (book.author.isNotBlank()) {
                    Box(
                        Modifier
                            .padding(vertical = 10.dp)
                            .fillMaxWidth(0.62f)
                            .height(1.dp)
                            .background(Brush.horizontalGradient(listOf(Color.Transparent, AppColors.Accent.copy(alpha = 0.85f), Color.Transparent))),
                    )
                    Text(book.author, color = AppColors.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
                book.rating?.takeIf { it > 0f }?.let { r ->
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val starsAt = remember { arrayOf(androidx.compose.ui.geometry.Offset.Zero) }
                        StarRating(
                            r,
                            14.dp,
                            gap = 2.dp,
                            modifier = Modifier
                                .onGloballyPositioned { starsAt[0] = it.positionInRoot() }
                                .graphicsLayer {
                                    val v = rateRun.value
                                    val pop = if (v < 1f) phase(v, 0.45f, 0.62f) - phase(v, 0.62f, 0.85f) else 0f
                                    scaleX = 1f + 0.25f * pop
                                    scaleY = 1f + 0.25f * pop
                                }
                                .glowFrame({ phase(rateRun.value, 0.45f, 0.6f) - phase(rateRun.value, 0.8f, 1f) }, CelebrateGold, 6.dp)
                                .starsToCover({ rateRun.value }, { RateSpot.at.let { if (it == androidx.compose.ui.geometry.Offset.Unspecified) it else it - starsAt[0] } }, perStar = true),
                        )
                        Text(
                            ratingText(r),
                            color = AppColors.Accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.graphicsLayer {
                                val v = rateRun.value
                                val pop = if (v < 1f) phase(v, 0.6f, 0.75f) - phase(v, 0.75f, 0.95f) else 0f
                                scaleX = 1f + 0.4f * pop
                                scaleY = 1f + 0.4f * pop
                            },
                        )
                    }
                }
            }
            Box(Modifier.align(Alignment.TopEnd)) { RoundButton(AppIcons.Close, tr("Закрыть"), AppColors.Muted, FeedbackSound.Close, close) }
        }

        BookActionPanel(
            book = book,
            onEdit = { if (book.paper) editPaper = true else editInfo = true },
            onLookup = { lookup = true },
            onDetails = { details = true },
            onFavorite = { scope.launch { app.library.setFavorite(book.id, !book.favorite) } },
        )

        var statusOpen by remember(book.id) { mutableStateOf(false) }
        var rereadAsk by remember { mutableStateOf(false) }
        Column(Modifier.sheetReveal()) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoTile(AppIcons.Pages, if (book.progress > 0 || inPages) progressLabel(book, inPages) else tr("Не начата"), Modifier.weight(1f))
                StatusTile(book.status, statusOpen, Modifier.weight(1f)) { statusOpen = !statusOpen }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = statusOpen,
                enter = androidx.compose.animation.expandVertically(Motion.tween(260), expandFrom = Alignment.Top) + androidx.compose.animation.fadeIn(Motion.fade(220)),
                exit = androidx.compose.animation.shrinkVertically(Motion.tween(220), shrinkTowards = Alignment.Top) + androidx.compose.animation.fadeOut(Motion.fade(160)),
            ) {
                StatusOptions(book.status, Modifier.padding(top = 8.dp), round = book.rounds.size + 2, onReread = { statusOpen = false; rereadAsk = true }) { status ->
                    statusOpen = false
                    if (status != book.status) scope.launch { app.library.setStatus(book.id, status) }
                }
            }
        }
        if (rereadAsk) RereadConfirm(app, book) { rereadAsk = false }

        val statsViewport = LocalRevealViewport.current
        val density = androidx.compose.ui.platform.LocalDensity.current
        val mainScroll = remember { intArrayOf(0) }
        val bodyTop = remember { floatArrayOf(0f) }
        val bodyAlpha = remember { androidx.compose.animation.core.Animatable(1f) }
        val switchScope = rememberCoroutineScope()
        val switching = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
        val switchTo: (Boolean) -> Unit = { stats ->
            if (stats != showStats) {
                switching[0]?.cancel()
                switching[0] = switchScope.launch {
                    val sc = statsViewport?.scroll
                    if (stats) mainScroll[0] = sc?.value ?: 0
                    bodyAlpha.animateTo(0f, Motion.tween(70))
                    showStats = stats
                    androidx.compose.runtime.withFrameNanos { }
                    if (sc != null) {
                        val target = if (stats) (bodyTop[0] - with(density) { 6.dp.toPx() }).toInt().coerceAtLeast(0) else mainScroll[0]
                        sc.scrollTo(target.coerceIn(0, sc.maxValue))
                    }
                    bodyAlpha.animateTo(1f, Motion.tween(200))
                }
            }
        }
        val sheetPages = LocalSheetPages.current
        androidx.activity.compose.BackHandler(enabled = showStats && sheetPages?.stack?.none { !it.leaving } != false) { switchTo(false) }
        Box(
            Modifier
                .onGloballyPositioned { c ->
                    val vp = statsViewport?.coords
                    val sc = statsViewport?.scroll
                    if (vp != null && vp.isAttached && sc != null) bodyTop[0] = c.positionInWindow().y - vp.positionInWindow().y + sc.value
                }
                .graphicsLayer {
                    alpha = bodyAlpha.value
                    translationY = (1f - bodyAlpha.value) * 14.dp.toPx()
                },
        ) {
            Column(verticalArrangement = smoothSpacedBy(12.dp)) {
                if (showStats) {
                    BookStatsContent(app, book, onBack = { switchTo(false) })
                } else {
                    BookMainContent(app, book, onRead = {
                        readAfter[0] = true
                        close()
                    }, onStats = { switchTo(true) }, onRate = { rating = true }, onDelete = { confirmDelete = true }, onEdit = { editPaper = true }, onOpenBook = openOther, inReader = inReader)
                }
            }
        }
        if (rating) RatingSheet(book.id, celebrate = false) { rating = false }
        if (editPaper) PaperBookSheet(book) { editPaper = false }
        if (editInfo) BookEditSheet(book) { editInfo = false }
        if (lookup) BookLookupSheet(book) { lookup = false }
        if (details) BookSeriesSheet(book) { details = false }
        if (confirmDelete) {
            ConfirmSheet(
                title = tr("Удалить книгу?"),
                text = if (book.paper) tr("Книга и её сеансы удалятся. Статистика останется.") else tr("Книга и заметки к ней удалятся. Словарь и статистика останутся."),
                confirm = tr("Удалить"),
                onConfirm = onDelete,
                onDismiss = { confirmDelete = false },
            )
        }
    }
}

@Composable
private fun StatusTile(status: ReadStatus, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = appCorner(16)
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, Motion.tween(240), label = "status-chevron")
    val edge by androidx.compose.animation.animateColorAsState(if (open) AppColors.Accent.copy(alpha = 0.5f) else Color.Transparent, Motion.fade(200), label = "status-edge")
    Row(
        modifier
            .fillMaxHeight()
            .liveClick(shape, sound = if (open) FeedbackSound.Close else FeedbackSound.Open, pressedScale = 0.97f, onClick = onClick)
            .fieldSurface(shape)
            .border(1.dp, edge, shape)
            .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val tint = AppColors.Accent
        var won by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        var before by remember { mutableStateOf(status) }
        LaunchedEffect(status) {
            if (status == ReadStatus.Finished && before != ReadStatus.Finished) won++
            before = status
        }
        val pop = rememberPop(won)
        Box(
            Modifier
                .size(32.dp)
                .graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                    rotationZ = (1f - pop.value) * 50f
                }
                .victoryBloom(won, listOf(AppColors.Good, StarYellow, tint, Color.White), reachDp = 80f, durationMs = 2000)
                .clip(appCorner(10))
                .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.26f), tint.copy(alpha = 0.08f))))
                .border(1.dp, tint.copy(alpha = 0.18f), appCorner(10)),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.Crossfade(status, animationSpec = Motion.fade(200), label = "status-icon") { s ->
                Icon(statusIcon(s), null, tint = tint, modifier = Modifier.size(17.dp))
            }
        }
        androidx.compose.animation.Crossfade(status, Modifier.weight(1f), animationSpec = Motion.fade(200), label = "status-title") { s ->
            Text(
                s.title,
                color = AppColors.Text,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp, stepSize = 0.5.sp),
            )
        }
        Icon(AppIcons.Chevron, null, tint = AppColors.Muted, modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = 90f + turn })
    }
}

@Composable
private fun StatusOptions(current: ReadStatus, modifier: Modifier, round: Int = 0, onReread: (() -> Unit)? = null, onPick: (ReadStatus) -> Unit) {
    val shape = appCorner(16)
    Column(
        modifier
            .fillMaxWidth()
            .fieldSurface(shape)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        listOf(ReadStatus.Reading, ReadStatus.Planned, ReadStatus.Finished, ReadStatus.Abandoned, ReadStatus.New).forEach { s ->
            val selected = s == current
            val row = appCorner(12)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .liveClick(row, sound = if (selected) FeedbackSound.Close else FeedbackSound.Check, pressedScale = 0.98f) { onPick(s) }
                    .then(if (selected) Modifier.clip(row).background(AppColors.AccentSoft) else Modifier)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(statusIcon(s), null, tint = if (selected) AppColors.Accent else AppColors.Muted, modifier = Modifier.size(18.dp))
                Text(s.title, color = if (selected) AppColors.Accent else AppColors.Text, fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, modifier = Modifier.weight(1f))
                Pop(selected) { Icon(AppIcons.Check, null, tint = AppColors.Accent, modifier = Modifier.size(17.dp)) }
            }
        }
        if (onReread != null && current == ReadStatus.Finished) RereadRow(round, onReread)
    }
}

@Composable
private fun InfoTile(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, modifier: Modifier, tint: Color = AppColors.Accent) {
    val shape = appCorner(16)
    Row(
        modifier.fillMaxHeight().fieldSurface(shape).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(appCorner(10))
                .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.26f), tint.copy(alpha = 0.08f))))
                .border(1.dp, tint.copy(alpha = 0.18f), appCorner(10)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp)) }
        Text(
            text,
            color = AppColors.Text,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp, stepSize = 0.5.sp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.BookMainContent(
    app: App,
    book: Book,
    onRead: () -> Unit,
    onStats: () -> Unit,
    onRate: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onOpenBook: ((Book) -> Unit)?,
    inReader: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    if (book.paper) {
        PaperMain(book, onEdit)
        RateRow(book, onRate)
        BookAboutCard(app, book, onOpenBook)
        BookStatsRow(app, book, onStats)
        DeleteRow(tr("Удалить книгу"), onDelete)
        return
    }
    if (!inReader) {
        val watching = app.readingTimer.watch.collectAsStateWithLifecycle().value?.let { it.bookId == book.id && it.running } == true
        val readShape = appCorner(18)
        Row(
            Modifier
                .fillMaxWidth()
                .sheetReveal()
                .heightIn(min = 56.dp)
                .liveClick(readShape, sound = FeedbackSound.Read, pressedScale = 0.97f) { onRead() }
                .accentHighlight(readShape),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Play, null, tint = accentContent, modifier = Modifier.size(20.dp))
            Text(
                if (book.progress > 0.0) tr("Продолжить") else tr("Читать"),
                color = accentContent,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                modifier = Modifier.padding(start = 8.dp),
            )
            if (watching) Icon(AppIcons.Clock, null, tint = accentContent, modifier = Modifier.padding(start = 8.dp).size(18.dp))
        }
    }

    ReadingWatchCard(book)

    RateRow(book, onRate)
    BookAboutCard(app, book, onOpenBook)

    BookStatsRow(app, book, onStats)

    if (!inReader) DeleteRow(tr("Удалить с телефона"), onDelete)
}

@Composable
internal fun TrashSquare(label: String, height: androidx.compose.ui.unit.Dp = 44.dp, onClick: () -> Unit) {
    val shape = appCorner(12)
    Box(
        Modifier
            .size(width = height + 8.dp, height = height)
            .liveClick(shape, sound = FeedbackSound.Trash, pressedScale = 0.9f, onClick = onClick)
            .border(1.dp, Danger.copy(alpha = 0.45f), shape),
        contentAlignment = Alignment.Center,
    ) { Icon(AppIcons.Trash, label, tint = Danger, modifier = Modifier.size(19.dp)) }
}

@Composable
internal fun DeleteRow(label: String, onDelete: () -> Unit) {
    val shape = appCorner(16)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).sheetReveal()
            .liveClick(shape, sound = FeedbackSound.Trash) { onDelete() }
            .border(1.dp, Danger.copy(alpha = 0.45f), shape),
        contentAlignment = Alignment.Center,
    ) { ActionLabel(label, Danger, fontSize = 14.sp, iconSize = 21.dp, icon = AppIcons.Trash) }
}

@Composable
private fun RateRow(book: Book, onClick: () -> Unit) {
    val shape = appCorner(16)
    Row(
        Modifier
            .fillMaxWidth()
            .sheetReveal()
            .heightIn(min = 56.dp)
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .fieldSurface(shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr("Оценка"), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                book.review.ifBlank { if (book.rating != null) tr("Без отзыва") else tr("Оценить и написать отзыв") },
                color = AppColors.Faint,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        StarRating(book.rating ?: 0f, 18.dp, gap = 3.dp, modifier = Modifier.onGloballyPositioned { RateSpot.at = it.positionInRoot() + androidx.compose.ui.geometry.Offset(it.size.width / 2f, it.size.height / 2f) })
    }
}

private object RateSpot {
    var at: androidx.compose.ui.geometry.Offset = androidx.compose.ui.geometry.Offset.Unspecified
}

@Composable
private fun BookStatsRow(app: App, book: Book, onStats: () -> Unit) {
    val days by app.stats.days.collectAsStateWithLifecycle()
    val stats = remember(days, book.statsKey, book.roundSince) { StatsCalc.book(days, book.statsKey, book.roundSince) }
    val speed = stats.pagesPerHour
    val percent = (book.progress * 100).toInt().coerceIn(0, 100)
    val left = when {
        book.status == ReadStatus.Finished -> tr("прочитана")
        speed != null && book.positions > 0 -> tr("осталось ≈ {0}", StatsCalc.duration(((1.0 - book.progress).coerceAtLeast(0.0) * book.positions / speed * 3_600_000).toLong()))
        else -> ""
    }
    val leftTime = when {
        book.status == ReadStatus.Finished -> tr("прочитана")
        speed != null && book.positions > 0 -> "≈ " + StatsCalc.duration(((1.0 - book.progress).coerceAtLeast(0.0) * book.positions / speed * 3_600_000).toLong())
        else -> "—"
    }
    TrackNavRow(AppIcons.Chart, tr("Статистика книги"), if (stats.ms <= 0L && left.isBlank()) tr("Время, скорость, остаток") else "", onStats) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Hourglass(book.progress.toFloat(), book.status != ReadStatus.Finished && book.progress < 1.0, Modifier.padding(start = 6.dp).size(width = 52.dp, height = 78.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("прочитано"), color = AppColors.Faint, fontSize = 11.sp, maxLines = 1)
                Text(listOfNotNull("$percent%", if (stats.ms > 0L) StatsCalc.duration(stats.ms) else null).joinToString(" · "), color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Spacer(Modifier.height(4.dp))
                Text(tr("осталось"), color = AppColors.Faint, fontSize = 11.sp, maxLines = 1)
                Text(leftTime, color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                if (speed != null) Text(tr("{0} стр/ч", speed.toInt()), color = AppColors.Muted, fontSize = 11.5.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun Hourglass(progress: Float, running: Boolean, modifier: Modifier) {
    val accent = AppColors.Accent
    val glass = AppColors.Muted
    val frame = AppColors.Text
    val fill = remember { androidx.compose.animation.core.Animatable(if (Motion.enabled) 0f else progress) }
    LaunchedEffect(progress) { fill.animateTo(progress.coerceIn(0f, 1f), Motion.tween(1200, 200)) }
    val loop = androidx.compose.animation.core.rememberInfiniteTransition(label = "sand")
    val drip by loop.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.LinearEasing)), label = "sand-drip")
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cap = 4.dp.toPx()
        val mid = h / 2f
        val neck = 3.dp.toPx()
        val top = cap * 1.6f
        val bot = h - cap * 1.6f
        val left = w * 0.14f
        val right = w * 0.86f
        val outline = androidx.compose.ui.graphics.Path().apply {
            moveTo(left, top)
            cubicTo(left, mid - h * 0.12f, w / 2f - neck, mid - h * 0.06f, w / 2f - neck, mid)
            cubicTo(w / 2f - neck, mid + h * 0.06f, left, mid + h * 0.12f, left, bot)
            lineTo(right, bot)
            cubicTo(right, mid + h * 0.12f, w / 2f + neck, mid + h * 0.06f, w / 2f + neck, mid)
            cubicTo(w / 2f + neck, mid - h * 0.06f, right, mid - h * 0.12f, right, top)
            close()
        }
        val f = fill.value.coerceIn(0f, 1f)
        clipPath(outline) {
            val topLevel = top + (mid - top) * (0.15f + 0.85f * f)
            drawRect(accent.copy(alpha = 0.55f), androidx.compose.ui.geometry.Offset(0f, topLevel), androidx.compose.ui.geometry.Size(w, mid - topLevel))
            val pile = (bot - mid) * (0.1f + 0.85f * f)
            val pileTop = bot - pile
            val heap = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, bot)
                lineTo(0f, pileTop + pile * 0.35f)
                quadraticTo(w / 2f, pileTop - pile * 0.2f, w, pileTop + pile * 0.35f)
                lineTo(w, bot)
                close()
            }
            drawPath(heap, accent)
            if (running && Motion.enabled) {
                for (k in 0 until 3) {
                    val t = (drip + k / 3f) % 1f
                    val y = mid + (pileTop - mid) * t
                    drawCircle(accent, 1.4.dp.toPx(), androidx.compose.ui.geometry.Offset(w / 2f, y))
                }
            }
        }
        drawPath(outline, glass, style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx()))
        drawLine(frame, androidx.compose.ui.geometry.Offset(0f, cap), androidx.compose.ui.geometry.Offset(w, cap), cap, androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(frame, androidx.compose.ui.geometry.Offset(0f, h - cap), androidx.compose.ui.geometry.Offset(w, h - cap), cap, androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

@Composable
private fun BookStatsContent(app: App, book: Book, onBack: () -> Unit) {
    val days by app.stats.days.collectAsStateWithLifecycle()
    val notes by app.notes.notes.collectAsStateWithLifecycle()
    val words by app.dictionary.entries.collectAsStateWithLifecycle()
    val stats = remember(days, book.statsKey, book.roundSince) { StatsCalc.book(days, book.statsKey, book.roundSince) }

    PageBar(tr("Статистика книги"), onBack, icon = AppIcons.Chart)

    val speed = stats.pagesPerHour
    val remaining = if (speed != null && book.positions > 0 && book.status != ReadStatus.Finished) {
        val pagesLeft = (1.0 - book.progress).coerceAtLeast(0.0) * book.positions
        StatsCalc.duration((pagesLeft / speed * 3_600_000).toLong())
    } else {
        null
    }
    StatPanel(
        tr("Показатели"),
        listOf(
            StatCell(tr("Время чтения"), StatsCalc.duration(stats.ms), icon = AppIcons.Clock),
            StatCell(tr("Страниц"), if (book.positions > 0) "${stats.pages}/${book.positions}" else stats.pages.toString(), icon = AppIcons.Pages),
            StatCell(tr("Скорость"), speed?.let { tr("{0} стр/ч", it.toInt()) } ?: "—", icon = AppIcons.Speed),
            StatCell(
                tr("Осталось"),
                when {
                    book.status == ReadStatus.Finished -> tr("Прочитано")
                    remaining != null -> "≈ $remaining"
                    else -> "—"
                },
                icon = AppIcons.Calendar,
                content = if (book.status == ReadStatus.Finished) {
                    { StatusPill(ReadStatus.Finished, small = false, framed = true) }
                } else {
                    null
                },
            ),
            StatCell(tr("Дней чтения"), stats.days.toString(), icon = AppIcons.Fire),
            StatCell(tr("Заметки и слова"), "${notes.count { it.bookId == book.id }} / ${words.count { it.bookId == book.id }}", icon = AppIcons.Note),
        ),
        icon = AppIcons.Chart,
    )

    val perDay = remember(days, book.statsKey) {
        days.mapNotNull { (d, b) -> b[book.statsKey]?.let { e -> runCatching { LocalDate.parse(d) }.getOrNull()?.let { it to e } } }.toMap()
    }
    MinutesCard(perDay, LocalDate.now())

    BookLogSection(app, book, stats.firstDay)
}

@Composable
fun LibraryViewSheet(
    prefs: LibraryPrefs,
    onDuplicates: () -> Unit = {},
    series: Int = 0,
    tags: Int = 0,
    seriesName: String? = null,
    tagName: String? = null,
    seriesBooks: List<String> = emptyList(),
    tagBooks: List<String> = emptyList(),
    onSeries: () -> Unit = {},
    onTags: () -> Unit = {},
    pages: @Composable () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val books by app.library.books.collectAsStateWithLifecycle()
    val dupGroups by androidx.compose.runtime.produceState<List<List<Book>>?>(null, books) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Duplicates.find(context, books) }
    }
    AppSheet(onDismiss, title = tr("Вид и сортировка")) {
        pages()
        val close = sheetClose(onDismiss)
        TabbedFrame(tr("Сортировка"), icon = AppIcons.Sort) {
            Column(Modifier.padding(vertical = 10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LibrarySort.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { sort ->
                            val icon = when (sort) {
                                LibrarySort.Manual -> AppIcons.Gesture
                                LibrarySort.Recent -> AppIcons.Clock
                                LibrarySort.Added -> AppIcons.Plus
                                LibrarySort.Title -> AppIcons.TextSize
                                LibrarySort.Author -> AppIcons.Pencil
                                LibrarySort.Series -> AppIcons.Series
                                LibrarySort.Progress -> AppIcons.Chart
                                LibrarySort.Size -> AppIcons.Pages
                            }
                            val short = when (sort) {
                                LibrarySort.Manual -> tr("Без")
                                LibrarySort.Recent -> tr("Недавно")
                                LibrarySort.Added -> tr("Добавлены")
                                else -> sort.title
                            }
                            SortChip(icon, short, sort == prefs.sort, Modifier.weight(1f)) {
                                app.libraryPrefs.update {
                                    val names = sort == LibrarySort.Title || sort == LibrarySort.Author || sort == LibrarySort.Series
                                    it.copy(sort = sort, descending = if (it.sort == sort) it.descending else !names)
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                }
                val shownSort = remember { arrayOf(prefs.sort.takeIf { it != LibrarySort.Manual } ?: LibrarySort.Recent) }
                if (prefs.sort != LibrarySort.Manual) shownSort[0] = prefs.sort
                Unfold(prefs.sort != LibrarySort.Manual) {
                    val sort = shownSort[0]
                    val names = sort == LibrarySort.Title || sort == LibrarySort.Author || sort == LibrarySort.Series
                    val kind = when {
                        names -> 0
                        sort == LibrarySort.Progress || sort == LibrarySort.Size -> 1
                        else -> 2
                    }
                    androidx.compose.animation.AnimatedContent(
                        kind,
                        modifier = Modifier.padding(top = 8.dp),
                        transitionSpec = { androidx.compose.animation.fadeIn(Motion.tween(220, 60)) togetherWith androidx.compose.animation.fadeOut(Motion.tween(140)) },
                        label = "sort-order",
                    ) { k ->
                        val options = when (k) {
                            0 -> listOf(tr("А → Я"), tr("Я → А"))
                            1 -> listOf(tr("Больше"), tr("Меньше"))
                            else -> listOf(tr("Сначала новые"), tr("Сначала старые"))
                        }
                        val alpha = k == 0
                        val first = if (alpha) !prefs.descending else prefs.descending
                        SettingSegmented(null, options, if (first) 0 else 1) { i ->
                            val wantFirst = i == 0
                            app.libraryPrefs.update { it.copy(descending = if (alpha) !wantFirst else wantFirst) }
                        }
                    }
                }
            }
        }
        if (series > 0 || tags > 0) {
            TabbedFrame(tr("Свои полки"), icon = AppIcons.Shelf) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (series > 0) OwnShelfTile(tr("Серии"), AppIcons.Series, series, seriesName, seriesBooks, Modifier.weight(1f), onSeries)
                    if (tags > 0) OwnShelfTile(tr("Теги"), AppIcons.Hash, tags, tagName?.let { "#$it" }, tagBooks, Modifier.weight(1f), onTags)
                }
            }
        }
        TabbedFrame(tr("Вид"), icon = AppIcons.Grid) {
            Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LibraryView.entries.forEachIndexed { i, v ->
                        ViewTile(v, listOf(tr("Полки"), tr("Сетка"), tr("Список"))[i], prefs.view == v, Modifier.weight(1f)) {
                            app.libraryPrefs.update { it.copy(view = v) }
                        }
                    }
                }
                androidx.compose.animation.AnimatedContent(
                    prefs.view,
                    transitionSpec = { (androidx.compose.animation.fadeIn(Motion.tween(200)) togetherWith androidx.compose.animation.fadeOut(Motion.tween(140))) using stableSize() },
                    label = "view-extra",
                ) { v ->
                    when (v) {
                        LibraryView.Shelves -> SettingSegmented(
                            tr("Полка"),
                            listOf(tr("Обычная"), tr("Живая")),
                            if (prefs.shelfBehavior) 1 else 0,
                        ) { i -> app.libraryPrefs.update { it.copy(liveShelf = true, shelfBehavior = i == 1) } }
                        LibraryView.Grid -> SettingSegmented(tr("Размер обложек"), listOf(tr("Мелкие"), tr("Крупные")), (prefs.coverSize - 1).coerceIn(0, 1)) { i ->
                            app.libraryPrefs.update { it.copy(coverSize = i + 1) }
                        }
                        else -> Spacer(Modifier.height(0.dp))
                    }
                }
                Column(Modifier.fillMaxWidth()) {
                PickerRow(
                    label = tr("Прогресс"),
                    icon = AppIcons.Percent,
                    options = listOf(
                        PickerOption("percent", tr("Проценты"), "30%", icon = AppIcons.Percent),
                        PickerOption("pages", tr("Страницы"), "110/366", icon = AppIcons.Pages),
                    ),
                    selectedId = if (prefs.progressInPages) "pages" else "percent",
                ) { id -> app.libraryPrefs.update { it.copy(progressInPages = id == "pages") } }
                Unfold(prefs.view == LibraryView.Shelves && propCount(AppStyle.kit.decor) > 0) {
                    Box(Modifier.padding(top = 10.dp)) {
                        ArrangeTile {
                            close()
                            app.appScope.launch {
                                kotlinx.coroutines.delay(220)
                                ShelfEditor.open()
                            }
                        }
                    }
                }
                }
            }
        }
        DuplicatesCard(dupGroups, books) {
            onDuplicates()
            close()
        }
    }
}

@Composable
internal fun DuplicatesCard(groups: List<List<Book>>?, books: List<Book>, onOpen: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val shape = appCorner(18)
    val sample = remember(books) { books.filter { !it.paper }.sortedByDescending { it.lastReadAt ?: it.addedAt }.take(2) }
    val found = groups?.takeIf { it.isNotEmpty() }
    val line by androidx.compose.animation.core.animateFloatAsState(if (found != null) 0.4f else 0.18f, Motion.tween(260), label = "dup-line")
    Row(
        Modifier
            .fillMaxWidth()
            .sheetReveal()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onOpen)
            .fieldSurface(shape)
            .border(1.dp, AppColors.Accent.copy(alpha = line), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        androidx.compose.animation.AnimatedContent(
            groups,
            transitionSpec = { (androidx.compose.animation.fadeIn(Motion.tween(240)) togetherWith androidx.compose.animation.fadeOut(Motion.tween(160))) using null },
            contentKey = { g -> g?.firstOrNull()?.map { it.id } ?: emptyList<String>() },
            label = "dup-covers",
        ) { g ->
            val first = g?.firstOrNull()
            Box(Modifier.size(width = 58.dp, height = 62.dp)) {
                (first?.take(2) ?: sample).reversed().forEachIndexed { i, b ->
                    SmallCover(
                        app.library.coverFile(b),
                        Modifier.offset(x = (14 * (1 - i)).dp, y = (6 * (1 - i)).dp).size(width = 38.dp, height = 56.dp),
                        maxWidth = 120,
                        title = b.title,
                        author = b.author,
                    )
                }
                Box(
                    Modifier.align(Alignment.TopEnd).size(20.dp).background(AppColors.Accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (first != null) Text(first.size.toString(), color = AppColors.OnAccent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    else Icon(AppIcons.Check, null, tint = AppColors.OnAccent, modifier = Modifier.size(12.dp))
                }
            }
        }
        androidx.compose.animation.AnimatedContent(
            groups,
            transitionSpec = { (androidx.compose.animation.fadeIn(Motion.tween(240)) togetherWith androidx.compose.animation.fadeOut(Motion.tween(160))) using null },
            modifier = Modifier.weight(1f),
            label = "dup-text",
        ) { g ->
            val first = g?.firstOrNull()
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (first != null) tr("Дубликаты · {0}", g.size) else tr("Дубликаты"), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(
                    when {
                        g == null -> tr("Ищу одинаковые книги")
                        first == null -> tr("Повторов не нашлось")
                        g.size > 1 -> tr("{0} ×{1} и ещё {2}", first.first().title, first.size, g.size - 1)
                        else -> tr("{0} ×{1}", first.first().title, first.size)
                    },
                    color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val pill = appCorner(14)
        Box(
            Modifier.height(40.dp).background(AppColors.Accent, pill).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) { Text(tr("Открыть"), color = AppColors.OnAccent, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
    }
}

@Composable
private fun OwnShelfTile(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, count: Int, name: String?, covers: List<String>, modifier: Modifier, onClick: () -> Unit) {
    val shape = appCorner(16)
    Box(
        modifier
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.97f, onClick = onClick)
            .fieldSurface(shape),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CoverFan(covers)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
                Text(title, color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
            Text(name ?: " ", color = AppColors.Faint, fontSize = 12.5.sp, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        val pop = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(260)
            pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 380f))
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) }
                .defaultMinSize(minWidth = 18.dp)
                .height(18.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(AppColors.Accent)
                .padding(horizontal = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(count.toString(), color = AppColors.OnAccent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, lineHeight = 11.sp)
        }
    }
}

@Composable
private fun CoverFan(covers: List<String>) {
    val ids = covers.take(3).ifEmpty { listOf<String?>(null) }
    val spread = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { spread.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 170f)) }
    val slots = when (ids.size) {
        1 -> listOf(0f)
        2 -> listOf(-0.6f, 0.6f)
        else -> listOf(-1f, 1f, 0f)
    }
    val order = if (ids.size == 3) listOf(ids[0], ids[2], ids[1]) else ids
    Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
        order.forEachIndexed { k, id ->
            val side = slots[k]
            androidx.compose.runtime.key(id ?: "none") {
            BookCover(
                id,
                44.dp,
                Modifier
                    .graphicsLayer {
                        val t = spread.value
                        translationX = side * 27.dp.toPx() * t
                        translationY = kotlin.math.abs(side) * 4.dp.toPx() * t
                        rotationZ = side * 12f * t
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    },
            )
            }
        }
    }
}

@Composable
private fun SortChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = appCorner(14)
    val border by androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent else AppColors.PanelBorder, Motion.tween(220), label = "sort-border")
    val bg by androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent.copy(alpha = 0.16f) else Color.Transparent, Motion.tween(220), label = "sort-bg")
    val tint by androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent else AppColors.Text, Motion.tween(220), label = "sort-tint")
    Row(
        modifier.height(46.dp).liveClick(shape, sound = FeedbackSound.Pick, pressedScale = 0.96f, onClick = onClick)
            .background(bg, shape).border(1.dp, border, shape).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, color = tint, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ViewTile(view: LibraryView, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = appCorner(16)
    val border by androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent else AppColors.PanelBorder, Motion.tween(220), label = "view-border")
    val bg by androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent.copy(alpha = 0.16f) else Color.Transparent, Motion.tween(220), label = "view-bg")
    val tint by androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent else AppColors.Faint, Motion.tween(220), label = "view-tint")
    val text by androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent else AppColors.Text, Motion.tween(220), label = "view-text")
    Column(
        modifier.height(96.dp).liveClick(shape, sound = FeedbackSound.Pick, pressedScale = 0.95f, onClick = onClick)
            .background(bg, shape).border(1.dp, border, shape).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(width = 52.dp, height = 36.dp)) {
            val w = size.width
            val h = size.height
            when (view) {
                LibraryView.Shelves -> {
                    val heights = listOf(0.78f, 0.95f, 0.66f)
                    heights.forEachIndexed { i, f ->
                        drawRect(tint.copy(alpha = 1f - i * 0.22f), topLeft = androidx.compose.ui.geometry.Offset(w * (0.06f + i * 0.2f), h * (0.88f - f)), size = androidx.compose.ui.geometry.Size(w * 0.16f, h * f))
                    }
                    drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(0f, h * 0.88f), size = androidx.compose.ui.geometry.Size(w, h * 0.1f))
                }
                LibraryView.Grid -> {
                    val cw = w * 0.27f
                    val ch = h * 0.42f
                    for (r in 0..1) for (c in 0..2) {
                        drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(w * 0.05f + c * (cw + w * 0.05f), r * (ch + h * 0.12f) + h * 0.02f), size = androidx.compose.ui.geometry.Size(cw, ch))
                    }
                }
                else -> {
                    for (r in 0..3) drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(0f, h * (0.04f + r * 0.26f)), size = androidx.compose.ui.geometry.Size(w, h * 0.14f))
                }
            }
        }
        Text(label, color = text, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

sealed class ShelfDialog {
    data class Create(val bookId: String?) : ShelfDialog()
    data class Edit(val name: String) : ShelfDialog()
}

@Composable
fun ShelfDialogView(dialog: ShelfDialog, shelves: List<String>, onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val books by app.library.books.collectAsStateWithLifecycle()
    val original = (dialog as? ShelfDialog.Edit)?.name.orEmpty()
    var name by remember(dialog) { mutableStateOf(original) }
    val initial = remember(dialog) {
        when (dialog) {
            is ShelfDialog.Edit -> books.filter { original in it.shelves }.map { it.id }.toSet()
            is ShelfDialog.Create -> setOfNotNull(dialog.bookId)
        }
    }
    var chosen by remember(dialog) { mutableStateOf(initial) }
    var confirmDelete by remember { mutableStateOf(false) }
    val clean = name.trim()
    val taken = clean != original && clean in shelves
    val ready = clean.isNotEmpty() && !taken

    fun save() {
        if (!ready) return
        app.appScope.launch {
            if (dialog is ShelfDialog.Edit && clean != original) app.library.renameShelf(original, clean)
            app.library.books.value.forEach { b ->
                val has = clean in b.shelves
                val want = b.id in chosen
                if (has != want) app.library.setShelves(b.id, if (want) b.shelves + clean else b.shelves - clean)
            }
        }
        app.libraryPrefs.update { p ->
            p.copy(
                shelves = (p.shelves.map { if (it == original && original.isNotEmpty()) clean else it } + clean).distinct(),
                filter = if (original.isNotEmpty() && p.filter == "shelf:$original") "shelf:$clean" else p.filter,
            )
        }
    }

    AppSheet(onDismiss, title = if (dialog is ShelfDialog.Create) tr("Новая полка") else tr("Полка")) {
        val close = sheetClose(onDismiss)
        BasicTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            singleLine = true,
            textStyle = TextStyle(color = AppColors.Text, fontSize = 16.sp),
            cursorBrush = SolidColor(AppColors.Accent),
            modifier = Modifier.fillMaxWidth().height(50.dp).fieldSurface(appCorner(16)).padding(horizontal = 16.dp),
            decorationBox = { inner ->
                Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Shelf, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
                    Box(Modifier.weight(1f).padding(start = 10.dp)) {
                        if (name.isEmpty()) Text(tr("Название полки"), color = AppColors.Faint, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        inner()
                    }
                }
            },
        )
        Appear(taken) { Text(tr("Такая полка уже есть"), color = Danger, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp)) }
        BookPickList(tr("Книги на полке"), books, chosen, onToggle = { b -> chosen = if (b.id in chosen) chosen - b.id else chosen + b.id })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (dialog is ShelfDialog.Edit) TrashSquare(tr("Удалить полку")) { confirmDelete = true }
            AppButton(if (dialog is ShelfDialog.Create) tr("Создать полку") else tr("Применить"), primary = true, modifier = Modifier.weight(1f), labeled = true) {
                if (ready) {
                    save()
                    close()
                }
            }
        }
        if (confirmDelete) {
            ConfirmSheet(
                title = tr("Удалить полку?"),
                text = tr("Книги останутся в библиотеке, удалится только полка «{0}».", original),
                confirm = tr("Удалить"),
                onConfirm = {
                    app.appScope.launch { app.library.renameShelf(original, null) }
                    app.libraryPrefs.update { p ->
                        p.copy(shelves = p.shelves - original, filter = if (p.filter == "shelf:$original") "all" else p.filter)
                    }
                    onDismiss()
                },
                onDismiss = { confirmDelete = false },
            )
        }
    }
}



@Composable
internal fun BookPickList(
    title: String,
    books: List<com.flerty.wikiflerty.data.Book>,
    selected: Collection<String>,
    onToggle: (com.flerty.wikiflerty.data.Book) -> Unit,
    sortKey: ((com.flerty.wikiflerty.data.Book) -> Int)? = null,
    note: (com.flerty.wikiflerty.data.Book) -> String? = { null },
    empty: String = tr("Сначала добавь книги"),
    single: Boolean = false,
) {
    var query by remember { mutableStateOf("") }
    val first = remember { selected.toSet() }
    val sorted = remember(books) {
        books.sortedWith(
            compareBy<com.flerty.wikiflerty.data.Book> { if (it.id in first) 0 else 1 }
                .thenBy { sortKey?.invoke(it) ?: 0 }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )
    }
    val shown = remember(sorted, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) sorted else sorted.filter { it.title.lowercase().contains(q) || it.author.lowercase().contains(q) }
    }
    SettingsGroup("$title · ${selected.size}/${books.size}") {
        Column(Modifier.padding(vertical = 6.dp)) {
            if (books.size > 8) SearchField(query, { query = it }, Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), placeholder = tr("Название или автор"))
            if (shown.isEmpty()) {
                Text(if (books.isEmpty()) empty else tr("Ничего не нашлось"), color = AppColors.Faint, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
            }
            Ribbon(shown, key = { it.id }, preview = 6, maxHeight = 420.dp, divider = true) { _, b ->
                BookPickRow(b, b.id in selected, note(b), single) { onToggle(b) }
            }
        }
    }
}

@Composable
private fun BookPickRow(b: com.flerty.wikiflerty.data.Book, on: Boolean, note: String?, single: Boolean = false, onClick: () -> Unit) {
    val tint by androidx.compose.animation.animateColorAsState(if (on) AppColors.Accent else AppColors.Text, Motion.fade(200), label = "pick-tint")
    val fill by androidx.compose.animation.animateColorAsState(if (on) AppColors.Accent else Color.Transparent, Motion.fade(200), label = "pick-fill")
    val edge by androidx.compose.animation.animateColorAsState(if (on) AppColors.Accent else AppColors.Line, Motion.fade(200), label = "pick-edge")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .liveClick(appCorner(12), sound = FeedbackSound.Toggle, pressedScale = 0.98f, onClick = onClick)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BookCover(b.id, 32.dp)
        Column(Modifier.weight(1f)) {
            Text(b.title, color = tint, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val last = remember { arrayOf("") }
            if (note != null) last[0] = note
            androidx.compose.animation.AnimatedVisibility(
                visible = note != null,
                enter = androidx.compose.animation.expandVertically(Motion.tween(220)) + androidx.compose.animation.fadeIn(Motion.fade(200)),
                exit = androidx.compose.animation.shrinkVertically(Motion.tween(200)) + androidx.compose.animation.fadeOut(Motion.fade(140)),
            ) {
                Text(last[0], color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (single) {
            val dot by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, Motion.spring(), label = "pick-dot")
            Box(
                Modifier
                    .size(24.dp)
                    .border(1.5.dp, edge, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(12.dp).graphicsLayer { scaleX = dot; scaleY = dot; alpha = dot }.clip(androidx.compose.foundation.shape.CircleShape).background(AppColors.Accent))
            }
        } else Box(
            Modifier
                .size(24.dp)
                .clip(appCorner(7))
                .background(fill)
                .border(1.5.dp, edge, appCorner(7)),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = on,
                enter = androidx.compose.animation.scaleIn(Motion.tween(180), initialScale = 0.5f) + androidx.compose.animation.fadeIn(Motion.fade(160)),
                exit = androidx.compose.animation.scaleOut(Motion.tween(140), targetScale = 0.5f) + androidx.compose.animation.fadeOut(Motion.fade(120)),
            ) { Icon(AppIcons.Check, null, tint = AppColors.OnAccent, modifier = Modifier.size(15.dp)) }
        }
    }
}


private fun comicPages(epub: java.io.File): List<String> = runCatching {
    java.util.zip.ZipFile(epub).use { zip ->
        val re = Regex("^OEBPS/img/p(\\d+)\\.[A-Za-z0-9]+$")
        val pages = zip.entries().asSequence().mapNotNull { e -> re.find(e.name)?.let { it.groupValues[1].toInt() to e.name } }.sortedBy { it.first }.map { it.second }.toList()
        val text = zip.entries().asSequence().count { it.name.endsWith(".xhtml") || it.name.endsWith(".html") }
        if (pages.size >= 2 && text <= pages.size + 3) pages else emptyList()
    }
}.getOrDefault(emptyList())

private fun writeCbz(epub: java.io.File, pages: List<String>, target: java.io.File) {
    java.util.zip.ZipFile(epub).use { zip ->
        java.util.zip.ZipOutputStream(target.outputStream().buffered()).use { out ->
            val width = pages.size.toString().length.coerceAtLeast(3)
            pages.forEachIndexed { i, name ->
                val entry = zip.getEntry(name) ?: return@forEachIndexed
                out.putNextEntry(java.util.zip.ZipEntry((i + 1).toString().padStart(width, '0') + "." + name.substringAfterLast('.')))
                zip.getInputStream(entry).use { it.copyTo(out) }
                out.closeEntry()
            }
        }
    }
}

internal fun shareBookFile(context: android.content.Context, app: App, book: Book) {
    val source = app.library.bookFile(book)
    if (!source.exists()) {
        android.widget.Toast.makeText(context, tr("Файл книги не найден"), android.widget.Toast.LENGTH_SHORT).show()
        return
    }
    app.appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        val result = runCatching {
            val dir = java.io.File(context.cacheDir, "share").apply { mkdirs() }
            dir.listFiles()?.filter { it.isFile && System.currentTimeMillis() - it.lastModified() > 60 * 60_000L }?.forEach { it.delete() }
            val original = app.library.originalFile(book)
            val comic = if (original == null && source.extension.equals("epub", true)) comicPages(source) else emptyList()
            val ext = when {
                original != null -> original.name.substringAfter(".orig.")
                comic.isNotEmpty() -> "cbz"
                else -> source.extension.ifBlank { "epub" }
            }
            val base = listOf(book.author.takeIf { it.isNotBlank() }, book.title).filterNotNull().joinToString(" — ")
                .replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").replace(Regex("\\s+"), " ").trim().take(90).ifBlank { "book" }
            val file = java.io.File(dir, "$base.$ext")
            when {
                original != null -> original.copyTo(file, overwrite = true)
                comic.isNotEmpty() -> writeCbz(source, comic, file)
                else -> {
                    val written = ext.equals("epub", true) && com.flerty.wikiflerty.data.EpubMetaWriter.write(source, file, book, book.customDescription)
                    if (!written) source.copyTo(file, overwrite = true)
                }
            }
            val mime = when (ext.lowercase().substringAfterLast('.')) {
                "zip" -> "application/zip"
                "epub" -> "application/epub+zip"
                "pdf" -> "application/pdf"
                "fb2" -> "application/x-fictionbook+xml"
                "txt" -> "text/plain"
                "mobi", "azw", "prc" -> "application/x-mobipocket-ebook"
                "azw3" -> "application/vnd.amazon.mobi8-ebook"
                "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                "odt" -> "application/vnd.oasis.opendocument.text"
                "rtf" -> "application/rtf"
                "html", "htm" -> "text/html"
                "mht", "mhtml" -> "multipart/related"
                "md" -> "text/markdown"
                "cbz" -> "application/vnd.comicbook+zip"
                "cbr" -> "application/vnd.comicbook-rar"
                else -> "application/octet-stream"
            }
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType(mime)
                .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                .putExtra(android.content.Intent.EXTRA_SUBJECT, book.title)
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            result.onSuccess { intent ->
                runCatching { context.startActivity(android.content.Intent.createChooser(intent, book.title).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }.onFailure {
                android.widget.Toast.makeText(context, tr("Не удалось отправить файл"), android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
}
