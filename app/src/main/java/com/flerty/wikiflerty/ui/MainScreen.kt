package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import androidx.compose.foundation.layout.statusBarsPadding

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged

import androidx.compose.ui.graphics.RectangleShape

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.animation.togetherWith
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.collectLatest
import com.flerty.wikiflerty.reader.ReaderActivity
import kotlin.math.roundToInt

private fun navSlot(s: Section): Int = when (s) {
    Section.Library -> 0
    Section.Notes -> 1
    Section.Catalogs -> 2
    Section.Dictionary -> 3
    Section.Stats -> 4
    Section.Settings, Section.Community -> 5
    Section.About -> 6
}

enum class Section(val title: String, val icon: ImageVector) {
    Library(tr("Библиотека"), AppIcons.Book),
    Notes(tr("Заметки"), AppIcons.Note),
    Dictionary(tr("Словарь"), AppIcons.TextSize),
    Stats(tr("Статистика"), AppIcons.Chart),
    Settings(tr("Настройки"), AppIcons.Options),
    About(tr("О приложении"), AppIcons.Info),
    Community(tr("Сообщество"), AppIcons.Chat),
    Catalogs(tr("Каталоги"), AppIcons.Globe),
}

@Composable
fun MainScreen(libraryViewModel: LibraryViewModel) {
    var navPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var section by rememberSaveable { mutableStateOf(Section.Library) }
    androidx.compose.runtime.LaunchedEffect(SettingsNav.account) {
        if (SettingsNav.account) {
            SettingsNav.open = "Sync"
            section = Section.Settings
            SettingsNav.account = false
        }
    }
    androidx.compose.runtime.LaunchedEffect(section) {
        if (section != Section.Community) CommunityNav.roomsY = 0
        if (section != Section.Settings && section != Section.Community && section != Section.About) SettingsNav.scrolls.clear()
    }
    androidx.compose.runtime.LaunchedEffect(SettingsNav.library) {
        if (SettingsNav.library) {
            section = Section.Library
            SettingsNav.library = false
        }
    }
    val linkServer = serverUp()
    androidx.compose.runtime.LaunchedEffect(linkServer) {
        if (!linkServer && section == Section.Community) section = Section.Settings
    }
    androidx.compose.runtime.LaunchedEffect(SettingsNav.community) {
        if (SettingsNav.community) {
            CommunityNav.room = null
            CommunityNav.mod = false
            section = Section.Community
            SettingsNav.community = false
        }
    }
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    val busy by libraryViewModel.busy.collectAsStateWithLifecycle()
    val libraryBooks by libraryViewModel.books.collectAsStateWithLifecycle()
    val libraryControls = remember { LibraryControls() }
    val app = context.applicationContext as com.flerty.wikiflerty.App
    androidx.compose.runtime.LaunchedEffect(Unit) {
        app.library.books.collectLatest { list ->
            kotlinx.coroutines.delay(1500)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Duplicates.count(app, list) }
        }
    }
    val notesCount by remember { app.notes.notes.map { it.size } }.collectAsStateWithLifecycle(0)
    val wordsCount by remember { app.dictionary.entries.map { it.size } }.collectAsStateWithLifecycle(0)
    val feedback = LocalFeedback.current
    val view = LocalView.current

    val pickBook = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) libraryViewModel.import(uri)
    }

    LaunchedEffect(Unit) {
        libraryViewModel.openReader.collect {
            BookOpening.deliver {
                context.startActivity(Intent(context, ReaderActivity::class.java))
                (context as? android.app.Activity)?.let { com.flerty.wikiflerty.reader.ReaderTransitions.opened(it) }
            }
        }
    }
    LaunchedEffect(Unit) {
        libraryViewModel.openPdf.collect { (id, page) ->
            BookOpening.deliver {
            context.startActivity(
                Intent(context, com.flerty.wikiflerty.reader.PdfReaderActivity::class.java)
                    .putExtra(com.flerty.wikiflerty.reader.PdfReaderActivity.EXTRA_BOOK, id)
                    .putExtra(com.flerty.wikiflerty.reader.PdfReaderActivity.EXTRA_PAGE, page),
            )
            (context as? android.app.Activity)?.let { com.flerty.wikiflerty.reader.ReaderTransitions.opened(it) }
            }
        }
    }
    LaunchedEffect(Unit) {
        libraryViewModel.messages.collect { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show() }
    }
    LaunchedEffect(ClubNav.openNote) {
        val (club, note) = ClubNav.openNote ?: return@LaunchedEffect
        ClubNav.openNote = null
        val book = app.clubs.bookFor(club.id, club.book, club.title, club.author) ?: return@LaunchedEffect
        val at = runCatching { org.readium.r2.shared.publication.Locator.fromJSON(org.json.JSONObject(note.loc)) }.getOrNull()
        ClubNav.pendingNote = note.id
        libraryViewModel.open(book, at)
    }
    LaunchedEffect(AudioNav.openText) {
        val id = AudioNav.openText ?: return@LaunchedEffect
        AudioNav.openText = null
        val audio = app.audiobooks.find(id) ?: return@LaunchedEffect
        val book = app.library.books.value.firstOrNull { it.id == audio.bookId } ?: return@LaunchedEffect
        val s = app.audio.state.value
        val global = if (s.bookId == id) audio.offsetOf(s.track) + app.audio.positionNow() else audio.elapsedMs
        val at = app.audioSync.pointAt(id, global)?.locator
        AudioNav.player = false
        libraryViewModel.open(book, at)
    }

    BackHandler(enabled = drawerOpen || section != Section.Library) {
        if (drawerOpen) {
            drawerOpen = false
        } else if (section == Section.Catalogs) {
            if (!OpdsNav.back()) section = Section.Library
        } else {
            section = if (section == Section.Community) Section.Settings else Section.Library
        }
    }

    val bottomNav = AppStyle.bottomNav
    val statsDays by app.stats.days.collectAsStateWithLifecycle()
    val libraryPrefsState by app.libraryPrefs.prefs.collectAsStateWithLifecycle()
    val todayMinutes = (statsDays[java.time.LocalDate.now().toString()]?.values?.sumOf { it.ms } ?: 0L) / 60_000
    val todayPagesRead = statsDays[java.time.LocalDate.now().toString()]?.values?.sumOf { it.pages } ?: 0
    val greeting = if (libraryPrefsState.dailyGoalMinutes > 0) {
        if (libraryPrefsState.dailyGoalPages) tr("Привет! Сегодня {0}/{1} стр.", todayPagesRead, libraryPrefsState.dailyGoalMinutes)
        else tr("Привет! Сегодня {0}/{1} мин", todayMinutes, libraryPrefsState.dailyGoalMinutes)
    } else {
        tr("Привет! Сегодня ") + StatsCalc.duration(todayMinutes * 60_000L)
    }
    var addMenu by remember { mutableStateOf(false) }
    var paperSheet by remember { mutableStateOf(false) }
    SideDrawer(
        open = drawerOpen && !bottomNav,
        enabled = !bottomNav,
        onOpenChange = { drawerOpen = it },
        drawer = {
            DrawerLogo()
            Spacer(Modifier.height(10.dp))
            Section.entries.filter { it != Section.Community }.forEach { item ->
                if (item == Section.Settings) {
                    Box(Modifier.padding(horizontal = 22.dp, vertical = 8.dp).fillMaxWidth().height(1.dp).background(AppColors.Line))
                }
                val count = when (item) {
                    Section.Library -> libraryBooks.size
                    Section.Notes -> notesCount
                    Section.Dictionary -> wordsCount
                    else -> 0
                }
                DrawerItem(item, selected = item == section, count = count) {
                    section = item
                    drawerOpen = false
                }
            }
            Spacer(Modifier.weight(1f))
            DrawerTodayCard()
        },
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val p = BookOpening.recede
                if (p > 0f) {
                    scaleX = 1f - 0.06f * p
                    scaleY = 1f - 0.06f * p
                }
            },
        ) {
            AppBackground()
            val hasBackground = hasAppBackground
            ShelfEditor.Drive()
            val navInset = with(androidx.compose.ui.platform.LocalDensity.current) { navPx.toDp() }
            Scaffold(
                containerColor = if (hasBackground) Color.Transparent else AppColors.Background,
                topBar = {
                    Fold({ if (section == Section.Library) 1f - ShelfEditor.p else 1f }, fromBottom = true, keepAlive = true) {
                    Box {
                        androidx.compose.animation.AnimatedContent(
                            targetState = section,
                            transitionSpec = { androidx.compose.animation.fadeIn(Motion.fade(220)) togetherWith androidx.compose.animation.fadeOut(Motion.fade(110)) using androidx.compose.animation.SizeTransform(clip = false) { _, _ -> androidx.compose.animation.core.snap() } },
                            label = "header",
                        ) { s ->
                        MainHeader(
                            section = s,
                            greeting = if (s == Section.Library) greeting else null,
                            onBack = when (s) {
                                Section.Settings -> { { section = Section.Library } }
                                Section.About -> { { section = Section.Settings } }
                                Section.Community -> { { if (!CommunityNav.back()) section = Section.Settings } }
                                Section.Catalogs -> { { if (!OpdsNav.back()) section = Section.Library } }
                                else -> null
                            },
                        ) {
                            if (s == Section.Library) {
                                HeaderButton(AppIcons.Sort, tr("Вид и сортировка")) { libraryControls.showViewSheet = true }
                                HeaderButton(if (libraryControls.searchOpen) AppIcons.Close else AppIcons.Search, tr("Поиск")) {
                                    libraryControls.searchOpen = !libraryControls.searchOpen
                                }
                                HeaderButton(AppIcons.Options, tr("Настройки")) { section = Section.Settings }
                            }
                            if (s == Section.Settings) GateRow(serverUp()) { ReadingNow() }
                            if (s == Section.Community) {
                                CommunitySearchButton()
                                CommunityOnline()
                            }
                        }
                        }
                        if (busy != null) {
                            KitLinearProgress(Modifier.fillMaxWidth().align(Alignment.BottomCenter))
                        }
                    }
                    }
                },
                bottomBar = {},
                floatingActionButton = {
                    if (section == Section.Library && !bottomNav && !ShelfEditor.active) {
                        AddBookFab(
                            onFile = { pickBook.launch(arrayOf("*/*")) },
                            onScan = { libraryControls.scanFolder = true },
                            onAudio = { AudioNav.importing = true },
                        )
                    }
                },
                snackbarHost = { SnackbarHost(snackbar) },
            ) { scaffoldPadding ->
                val padding = androidx.compose.foundation.layout.PaddingValues(
                    top = scaffoldPadding.calculateTopPadding(),
                    bottom = if (bottomNav) navInset else scaffoldPadding.calculateBottomPadding(),
                )
                val axisDensity = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.animation.AnimatedContent(
                    targetState = section,
                    transitionSpec = {
                        val from = navSlot(initialState)
                        val to = navSlot(targetState)
                        if (from == to) Rise.full(axisDensity) else Rise.axis(if (to > from) 1 else -1, axisDensity)
                    },
                    label = "section",
                ) { current ->
                remember(current) { RevealClock.calm() }
                Box(Modifier.fillMaxSize()) {
                if (current == Section.Library) {
                    LibraryScreen(
                        viewModel = libraryViewModel,
                        onAddBook = { pickBook.launch(arrayOf("*/*")) },
                        controls = libraryControls,
                        modifier = Modifier.fillMaxSize().padding(padding),
                    )
                } else {
                    Box(Modifier.fillMaxSize().padding(if (current == Section.Community) androidx.compose.foundation.layout.PaddingValues(top = padding.calculateTopPadding(), bottom = scaffoldPadding.calculateBottomPadding()) else padding), contentAlignment = Alignment.TopCenter) {
                        val modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()
                        when (current) {
                            Section.Notes -> NotesScreen(libraryViewModel, modifier)
                            Section.Dictionary -> DictionaryScreen(libraryViewModel, modifier)
                            Section.Stats -> StatsScreen(modifier)
                            Section.Settings -> SettingsScreen(modifier, onAbout = if (bottomNav) { { section = Section.About } } else null)
                            Section.About -> AboutScreen(modifier) { section = Section.Settings }
                            Section.Community -> CommunityScreen(modifier, bottomInset = if (bottomNav) navInset else 0.dp) { section = Section.Settings }
                            Section.Catalogs -> CatalogsScreen(modifier) { book -> libraryViewModel.open(book) }
                            Section.Library -> Unit
                        }
                    }
                }
                }
                }
            }
            if (bottomNav) {
                val hidden = section == Section.Community && CommunityNav.room != null
                val shift by androidx.compose.animation.core.animateFloatAsState(
                    if (hidden) 1f else 0f,
                    Motion.tween(360, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    label = "communityNav",
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { navPx = it.height }
                        .graphicsLayer { translationY = shift * (size.height + 56.dp.toPx()) },
                ) {
                    BottomNav(section, false, onSelect = { section = it }, onAdd = { addMenu = true })
                }
            }
            if (addMenu) AddBookSheet(
                onDismiss = { addMenu = false },
                onCatalog = { section = Section.Catalogs },
                onFile = { pickBook.launch(arrayOf("*/*")) },
                onScan = {
                    section = Section.Library
                    libraryControls.scanFolder = true
                },
                onPaper = {
                    section = Section.Library
                    paperSheet = true
                },
                onAudio = {
                    section = Section.Library
                    AudioNav.importing = true
                },
            )
            if (paperSheet) PaperBookSheet(null) { paperSheet = false }
            AudioImportHost()
            AudioPlayerHost()
            BookOpeningLayer()
            OnboardingHost(
                libraryEmpty = libraryBooks.isEmpty(),
                onAddBook = { addMenu = true },
            ) { item ->
                when (item.target) {
                    NewsTarget.Stats -> section = Section.Stats
                    NewsTarget.Custom -> {
                        SettingsNav.open = "Custom"
                        section = Section.Settings
                    }
                    NewsTarget.Library -> section = Section.Library
                    NewsTarget.LibraryView -> {
                        section = Section.Library
                        libraryControls.showViewSheet = true
                    }
                    NewsTarget.Guide -> {
                        SettingsNav.guideQuery = item.query
                        SettingsNav.open = "Guide"
                        section = Section.Settings
                    }
                    NewsTarget.Ai -> {
                        SettingsNav.open = "Ai"
                        section = Section.Settings
                    }
                    NewsTarget.Community -> SettingsNav.community = true
                    NewsTarget.None -> Unit
                }
            }
            StartupPrompts()
            StreakRescue()
            AchievementToast()
        }
    }
}

@Composable
private fun DrawerItem(item: Section, selected: Boolean, count: Int, onClick: () -> Unit) {
    val shape = appCorner(18)
    Row(
        Modifier
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .fillMaxWidth()
            .height(54.dp)
            .liveClick(shape, sound = FeedbackSound.Nav, pressedScale = 0.97f, onClick = onClick)
            .then(
                if (selected) {
                    Modifier.background(AppColors.Accent.copy(alpha = 0.16f)).border(1.dp, AppColors.Accent.copy(alpha = 0.24f), shape)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val tile = appCorner(11)
        Box(
            Modifier
                .size(34.dp)
                .clip(tile)
                .background(if (selected) AppColors.Accent else AppColors.Shade.copy(alpha = 0.07f))
                .border(1.dp, if (selected) Color.Transparent else AppColors.Shade.copy(alpha = 0.08f), tile),
            contentAlignment = Alignment.Center,
        ) { Icon(item.icon, null, tint = if (selected) AppColors.OnAccent else AppColors.Accent, modifier = Modifier.size(19.dp)) }
        Text(
            item.title,
            color = AppColors.Text,
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (count > 0) Text(count.toString(), color = AppColors.Faint, fontSize = 12.sp)
    }
}

@Composable
private fun DrawerTodayCard() {
    val app = LocalContext.current.applicationContext as com.flerty.wikiflerty.App
    val days by app.stats.days.collectAsStateWithLifecycle()
    val prefs by app.libraryPrefs.prefs.collectAsStateWithLifecycle()
    val perDay = remember(days) { StatsCalc.perDay(days) }
    val today = java.time.LocalDate.now()
    val todayMs = perDay[today]?.ms ?: 0L
    val goal = prefs.dailyGoalMinutes
    val goalPages = prefs.dailyGoalPages
    val todayPages = perDay[today]?.pages ?: 0
    val (streak, _) = StatsCalc.streaks(perDay, today)
    val shape = appCorner(18)
    Row(
        Modifier
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 16.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.Shade.copy(alpha = 0.06f))
            .border(1.dp, AppColors.Shade.copy(alpha = 0.09f), shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (goal > 0) {
            GoalRing(todayMs, goal, 46.dp, pages = if (goalPages) todayPages else null)
        } else {
            Box(Modifier.size(46.dp).clip(CircleShape).background(AppColors.Accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Clock, null, tint = AppColors.Accent, modifier = Modifier.size(22.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                when {
                    goal > 0 && goalPages -> tr("Сегодня {0}/{1} стр.", todayPages, goal)
                    goal > 0 -> tr("Сегодня {0}/{1} мин", todayMs / 60_000, goal)
                    else -> tr("Сегодня {0}", StatsCalc.duration(todayMs))
                },
                color = AppColors.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Text(
                if (streak > 0) tr("Серия: {0}", StatsCalc.days(streak)) else tr("Серия ещё не начата"),
                color = AppColors.Muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SideDrawer(
    open: Boolean,
    enabled: Boolean = true,
    onOpenChange: (Boolean) -> Unit,
    drawer: @Composable ColumnScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val width = minOf(maxWidth * 0.84f, 320.dp)
        val widthPx = with(density) { width.toPx() }
        val scope = rememberCoroutineScope()
        val anim = remember { Animatable(if (open) 1f else 0f) }
        LaunchedEffect(open) {
            anim.animateTo(if (open) 1f else 0f, Motion.tween(durationMillis = 230, easing = FastOutSlowInEasing))
        }
        val visible = anim.value

        content()

        if (!open && enabled) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(18.dp)
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta -> if (delta > 12f) onOpenChange(true) },
                    ),
            )
        }

        if (visible > 0f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f * visible))
                    .then(
                        if (open) Modifier.pointerInput(Unit) { detectTapGestures { onOpenChange(false) } } else Modifier,
                    ),
            )
            Column(
                Modifier
                    .offset { IntOffset(((visible - 1f) * widthPx).roundToInt(), 0) }
                    .width(width)
                    .fillMaxHeight()
                    .shadow(24.dp)
                    .drawBehind {
                        drawRect(Brush.verticalGradient(listOf(AppColors.PanelTop, AppColors.Panel, AppColors.Background)))
                        val glow = AppStyle.base.ambience?.spots?.firstOrNull()?.color?.let { Color(it) } ?: AppColors.Accent
                        drawCircle(
                            Brush.radialGradient(
                                listOf(glow.copy(alpha = 0.32f), glow.copy(alpha = 0f)),
                                center = Offset(size.width * 0.15f, size.height * 0.05f),
                                radius = size.width * 1.1f,
                            ),
                            radius = size.width * 1.1f,
                            center = Offset(size.width * 0.15f, size.height * 0.05f),
                        )
                    }
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .then(
                        if (open) {
                            Modifier.draggable(
                                orientation = Orientation.Horizontal,
                                state = rememberDraggableState { delta ->
                                    scope.launch { anim.snapTo((anim.value + delta / widthPx).coerceIn(0f, 1f)) }
                                },
                                onDragStopped = {
                                    if (anim.value < 0.75f) {
                                        onOpenChange(false)
                                    } else {
                                        scope.launch { anim.animateTo(1f, Motion.tween(180)) }
                                    }
                                },
                            )
                        } else {
                            Modifier
                        },
                    ),
            ) { drawer() }
        }
    }
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
@Composable
private fun DrawerLogo() {
    val context = LocalContext.current
    val logoFont = remember {
        androidx.compose.ui.text.font.FontFamily(
            androidx.compose.ui.text.font.Font(
                path = "fonts/Nunito.ttf",
                assetManager = context.assets,
                weight = FontWeight.ExtraBold,
                variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(
                    androidx.compose.ui.text.font.FontVariation.weight(850),
                ),
            ),
        )
    }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    val shape = appCorner(20)
    Column(
        Modifier
            .padding(start = 16.dp, end = 16.dp, top = 20.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(AppColors.Accent.copy(alpha = 0.16f).compositeOver(AppColors.Field), AppColors.Field)))
            .border(1.dp, AppColors.Accent.copy(alpha = 0.25f), shape)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(appCorner(14))
                    .background(androidx.compose.ui.res.colorResource(com.flerty.wikiflerty.R.color.icon_background)),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.flerty.wikiflerty.R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.requiredSize(60.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = AppColors.Text)) { append("Wiki") }
                        withStyle(SpanStyle(color = AppColors.Accent)) { append("Flerty") }
                    },
                    fontFamily = logoFont,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
                    maxLines = 1,
                )
                if (version.isNotBlank()) {
                    Text(tr("Версия {0}", version), color = AppColors.Faint, fontSize = 12.sp, fontWeight = FontWeight.Light)
                }
            }
        }
    }
}

@Composable
private fun BottomNav(section: Section, addOpen: Boolean, onSelect: (Section) -> Unit, onAdd: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .shadow(12.dp, RectangleShape, ambientColor = AppColors.Shade.copy(alpha = 0.25f), spotColor = AppColors.Shade.copy(alpha = 0.25f))
                .background(AppColors.Panel)
                .navigationBarsPadding()
                .height(66.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomItem(Section.Library, tr("Полка"), section, onSelect, Modifier.weight(1f))
            BottomItem(Section.Notes, tr("Заметки"), section, onSelect, Modifier.weight(1f))
            Spacer(Modifier.weight(1f))
            BottomItem(Section.Dictionary, tr("Словарь"), section, onSelect, Modifier.weight(1f))
            AccountItem(section == Section.Stats, Modifier.weight(1f)) { onSelect(Section.Stats) }
        }
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-22).dp)
                .size(62.dp)
                .clip(CircleShape)
                .background(AppColors.Background)
                .padding(4.dp)
                .liveClick(CircleShape, sound = FeedbackSound.Add, pressedScale = 0.88f, onClick = onAdd)
                .background(AppColors.Accent),
            contentAlignment = Alignment.Center,
        ) {
            val turn by androidx.compose.animation.core.animateFloatAsState(if (addOpen) 45f else 0f, Motion.tween(320), label = "fab-turn")
            Icon(AppIcons.Plus, if (addOpen) tr("Закрыть") else tr("Добавить книгу"), tint = AppColors.OnAccent, modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = turn })
        }
    }
}

@Composable
private fun AddFan(open: Boolean, onClose: () -> Unit, onFile: () -> Unit, onScan: () -> Unit, onPaper: () -> Unit) {
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(open) {
        progress.animateTo(
            if (open) 1f else 0f,
            if (open) androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 420f) else tween(Motion.ms(220)),
        )
    }
    androidx.activity.compose.BackHandler(enabled = open) { onClose() }
    if (!open && progress.value <= 0.001f) return
    val p = progress.value
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val fabCenter = inset + 57.dp
    val accent = AppColors.Accent
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = p.coerceIn(0f, 1f) }
            .drawBehind {
                val c = Offset(size.width / 2f, size.height - fabCenter.toPx())
                drawRect(Color.Black.copy(alpha = 0.55f))
                drawCircle(
                    Brush.radialGradient(listOf(accent.copy(alpha = 0.28f), Color.Transparent), center = c, radius = size.width * 0.75f),
                    radius = size.width * 0.75f,
                    center = c,
                )
            }
            .pointerInput(open) { detectTapGestures { if (open) onClose() } },
    )
    data class Item(val icon: androidx.compose.ui.graphics.vector.ImageVector, val label: String, val from: Long, val to: Long, val dx: Float, val dy: Float, val action: () -> Unit)
    val items = listOf(
        Item(AppIcons.Book, tr("Файл"), 0xFF6E8EFF, 0xFF4C63D9, -82f, -48f, onFile),
        Item(AppIcons.FolderSearch, tr("Скан"), 0xFF5EEAD4, 0xFF1FA392, 0f, -94f, onScan),
        Item(AppIcons.Pages, tr("Бумажная"), 0xFFF49AC1, 0xFFD45A93, 82f, -48f, onPaper),
    )
    Box(Modifier.fillMaxSize().padding(bottom = fabCenter - 55.dp), contentAlignment = Alignment.BottomCenter) {
        items.forEachIndexed { i, item ->
            val local = ((p - i * 0.08f) / (1f - 0.16f)).coerceIn(0f, 1.2f)
            Column(
                Modifier
                    .offset(x = (item.dx * local).dp, y = (item.dy * local).dp)
                    .graphicsLayer {
                        val k = local.coerceIn(0f, 1.1f)
                        scaleX = 0.3f + 0.7f * k
                        scaleY = 0.3f + 0.7f * k
                        alpha = local.coerceIn(0f, 1f)
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .size(54.dp)
                        .shadow(12.dp, CircleShape, ambientColor = Color(item.to), spotColor = Color(item.to))
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(item.from), Color(item.to))))
                        .liveClick(CircleShape, sound = FeedbackSound.Open, pressedScale = 0.86f) {
                            onClose()
                            item.action()
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(item.icon, item.label, tint = Color.White, modifier = Modifier.size(24.dp)) }
                Box(
                    Modifier
                        .clip(appCorner(9))
                        .background(AppColors.Panel.copy(alpha = 0.92f))
                        .border(1.dp, AppColors.PanelBorder, appCorner(9))
                        .height(22.dp)
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(item.label, color = AppColors.Text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
    }
    Box(Modifier.fillMaxSize().padding(bottom = fabCenter - 31.dp), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier
                .size(62.dp)
                .graphicsLayer { alpha = p.coerceIn(0f, 1f) }
                .clip(CircleShape)
                .background(AppColors.Background)
                .padding(4.dp)
                .liveClick(CircleShape, sound = FeedbackSound.Close, pressedScale = 0.88f) { onClose() }
                .background(AppColors.Accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Plus, tr("Закрыть"), tint = AppColors.OnAccent, modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = 45f * p.coerceIn(0f, 1f) })
        }
    }
}

@Composable
private fun AccountItem(on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (on) AppColors.Accent else AppColors.Faint
    Column(
        modifier
            .fillMaxHeight()
            .liveClick(RectangleShape, sound = FeedbackSound.Nav, pressedScale = 0.92f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(AppIcons.Chart, null, tint = color, modifier = Modifier.size(22.dp))
        Text(tr("Итоги"), color = color, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun BottomItem(item: Section, label: String, current: Section, onSelect: (Section) -> Unit, modifier: Modifier) {
    val on = item == current
    val color = if (on) AppColors.Accent else AppColors.Faint
    Column(
        modifier
            .fillMaxHeight()
            .liveClick(RectangleShape, sound = FeedbackSound.Nav, pressedScale = 0.92f) { onSelect(item) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(item.icon, null, tint = color, modifier = Modifier.size(22.dp))
        Text(label, color = color, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun AddBookSheet(onDismiss: () -> Unit, onFile: () -> Unit, onScan: () -> Unit, onPaper: () -> Unit, onAudio: () -> Unit, onCatalog: () -> Unit) {
    val pending = remember { arrayOfNulls<() -> Unit>(1) }
    AppSheet(onDismiss = {
        onDismiss()
        pending[0]?.invoke()
        pending[0] = null
    }, title = tr("Добавить книгу")) {
        val close = sheetClose(onDismiss)
        val scope = rememberCoroutineScope()
        var picked by remember { mutableStateOf(-1) }
        data class Spine(val icon: androidx.compose.ui.graphics.vector.ImageVector, val title: String, val from: Color, val to: Color, val ink: Color, val height: Int, val tilt: Float, val action: () -> Unit)
        val accent = AppColors.Accent
        val panel = AppColors.Panel
        val spines = listOf(
            Spine(AppIcons.Book, tr("Файл"), AppColors.AccentLight, accent, AppColors.OnAccent, 168, -2.5f, onFile),
            Spine(AppIcons.FolderSearch, tr("Скан"), accent.copy(alpha = 0.34f).compositeOver(panel), accent.copy(alpha = 0.2f).compositeOver(panel), AppColors.Text, 148, 0f, onScan),
            Spine(AppIcons.Pages, tr("Бумажная"), accent.copy(alpha = 0.62f).compositeOver(panel), accent.copy(alpha = 0.44f).compositeOver(panel), AppColors.Text, 160, 1.2f, onPaper),
            Spine(AppIcons.Headphones, tr("Аудио"), accent.copy(alpha = 0.48f).compositeOver(panel), accent.copy(alpha = 0.3f).compositeOver(panel), AppColors.Text, 154, 0f, onAudio),
            Spine(AppIcons.Globe, tr("Каталоги"), accent.copy(alpha = 0.4f).compositeOver(panel), accent.copy(alpha = 0.24f).compositeOver(panel), AppColors.Text, 164, 2.5f, onCatalog),
        )
        Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.fillMaxWidth().height(188.dp).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.Bottom,
            ) {
                spines.forEachIndexed { i, sp ->
                    val rise = remember { androidx.compose.animation.core.Animatable(0f) }
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(Motion.ms(60 + i * 70).toLong())
                        rise.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 380f))
                    }
                    val lift by androidx.compose.animation.core.animateFloatAsState(
                        if (picked == i) 1f else 0f,
                        androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 420f),
                        label = "spine-lift",
                    )
                    val dim by androidx.compose.animation.core.animateFloatAsState(if (picked >= 0 && picked != i) 0.45f else 1f, Motion.tween(200), label = "spine-dim")
                    val shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
                    Column(
                        Modifier
                            .weight(1f)
                            .widthIn(max = 104.dp)
                            .height(sp.height.dp)
                            .graphicsLayer {
                                val r = rise.value
                                translationY = (1f - r) * 60.dp.toPx() - lift * 26.dp.toPx()
                                alpha = r.coerceIn(0f, 1f) * dim
                                rotationZ = sp.tilt * (1f - lift)
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                            }
                            .shadow(10.dp, shape, ambientColor = AppColors.Shade.copy(alpha = 0.4f), spotColor = AppColors.Shade.copy(alpha = 0.4f))
                            .clip(shape)
                            .background(Brush.horizontalGradient(listOf(sp.to, sp.from, sp.from, sp.to)))
                            .border(1.dp, accent.copy(alpha = 0.4f), shape)
                            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.96f) {
                                if (picked >= 0) return@liveClick
                                picked = i
                                pending[0] = sp.action
                                scope.launch {
                                    kotlinx.coroutines.delay(Motion.ms(200).toLong())
                                    close()
                                }
                            }
                            .padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(Modifier.width(44.dp).height(2.dp).clip(appCorner(1)).background(sp.ink.copy(alpha = 0.4f)))
                        Icon(sp.icon, null, tint = sp.ink, modifier = Modifier.size(24.dp))
                        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                sp.title,
                                color = sp.ink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .layout { measurable, constraints ->
                                        val placeable = measurable.measure(androidx.compose.ui.unit.Constraints(maxWidth = constraints.maxHeight.coerceAtLeast(1)))
                                        layout(placeable.height, placeable.width) {
                                            placeable.placeWithLayer(-(placeable.width - placeable.height) / 2, (placeable.width - placeable.height) / 2) { rotationZ = 90f }
                                        }
                                    },
                            )
                        }
                        Box(Modifier.width(44.dp).height(2.dp).clip(appCorner(1)).background(sp.ink.copy(alpha = 0.4f)))
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(appCorner(3))
                    .background(Brush.verticalGradient(listOf(AppColors.PanelBorder, AppColors.Panel))),
            )
            AutoImportRow(Modifier.padding(top = 14.dp))
            Text(
                "EPUB·FB2·MOBI·AZW3·DOCX·ODT·RTF·TXT·HTML·MHT·MD·PDF·CBZ·CBR",
                color = AppColors.Faint,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                softWrap = false,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 11.sp, stepSize = 0.25.sp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
            )
        }
    }
}

private fun sectionTitle(section: Section): String = when (section) {
    Section.Library -> tr("Моя полка")
    Section.Stats -> tr("Итоги")
    Section.Community, Section.About -> tr("Настройки")
    Section.Catalogs -> OpdsNav.title
    else -> section.title
}

@Composable
private fun MainHeader(section: Section, greeting: String?, onBack: (() -> Unit)?, actions: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(74.dp)
            .padding(start = if (onBack != null) 12.dp else 20.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (onBack != null) HeaderButton(AppIcons.Back, tr("Назад"), onClick = onBack)
        Column(Modifier.weight(1f)) {
            if (greeting != null) {
                Text(
                    greeting,
                    color = AppColors.Muted,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 13.sp, stepSize = 0.5.sp),
                )
            }
            Text(
                sectionTitle(section),
                color = AppColors.Text,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 27.sp, stepSize = 0.5.sp),
            )
        }
        actions()
    }
}

@Composable
private fun HeaderButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, tint: androidx.compose.ui.graphics.Color = AppColors.Text, onClick: () -> Unit) {
    val sound = when (description) {
        tr("Поиск") -> FeedbackSound.Search
        tr("Вид и сортировка") -> FeedbackSound.Sheet
        tr("Настройки") -> FeedbackSound.Nav
        tr("Назад") -> FeedbackSound.Back
        else -> FeedbackSound.Open
    }
    Box(
        Modifier
            .size(44.dp)
            .liveClick(CircleShape, sound = sound, pressedScale = 0.88f, onClick = onClick)
            .then(if (icon == AppIcons.Back) Modifier else Modifier.fieldSurface(CircleShape)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = tint, modifier = Modifier.size(20.dp)) }
}
