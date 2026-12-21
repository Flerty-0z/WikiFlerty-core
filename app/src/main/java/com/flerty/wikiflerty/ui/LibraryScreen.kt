package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import androidx.compose.ui.layout.positionInParent
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.drawOutline

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth

import androidx.compose.ui.draw.drawBehind

import androidx.compose.ui.draw.shadow

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.togetherWith
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.BookFacts
import com.flerty.wikiflerty.data.LibraryPrefs
import com.flerty.wikiflerty.data.LibrarySort
import com.flerty.wikiflerty.data.LibraryView
import com.flerty.wikiflerty.data.ReadStatus
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SHELF = "shelf:"
private const val SERIES_PLANK = "series:"

private fun orderPlanks(keys: List<String>, order: List<String>): List<String> {
    val at = order.withIndex().associate { it.value.lowercase() to it.index }
    return keys.withIndex().sortedWith(compareBy<IndexedValue<String>>({ at[it.value.lowercase()] ?: Int.MAX_VALUE }, { it.index })).map { it.value }
}

data class LibraryFilter(val id: String, val title: String, val icon: ImageVector, val pinned: Boolean = false, val matches: (Book) -> Boolean) {
    val isShelf: Boolean get() = id.startsWith(SHELF)
    val isPlank: Boolean get() = isShelf || pinned
    val sectionTitle: String get() = if (id == "all") tr("Мои книги") else title
}

private fun baseFilters(): List<LibraryFilter> = listOf(
    LibraryFilter("all", tr("Все книги"), AppIcons.Grid) { true },
    LibraryFilter(ReadStatus.Reading.id, tr("Читаю"), AppIcons.Book) { it.status == ReadStatus.Reading },
    LibraryFilter(ReadStatus.Planned.id, tr("В планах"), AppIcons.Clock) { it.status == ReadStatus.Planned },
    LibraryFilter(ReadStatus.Finished.id, tr("Прочитано"), AppIcons.Check) { it.status == ReadStatus.Finished },
    LibraryFilter(ReadStatus.Abandoned.id, tr("Брошено"), AppIcons.Pause) { it.status == ReadStatus.Abandoned },
    LibraryFilter("favorite", tr("Избранное"), AppIcons.StarFilled) { it.favorite },
    LibraryFilter(ReadStatus.New.id, tr("Не начаты"), AppIcons.Plus) { it.status == ReadStatus.New },
    LibraryFilter("paper", tr("Бумажные"), AppIcons.Barcode) { it.paper },
    LibraryFilter("ebook", tr("Электронные"), AppIcons.Ereader) { !it.paper },
)

fun progressLabel(book: Book, inPages: Boolean): String =
    if (book.paper && book.positions > 0) {
        "${Math.round(book.progress * book.positions).toInt().coerceIn(0, book.positions)}/${book.positions}"
    } else if (inPages && book.pagesShown > 0) {
        "${(book.progress * book.pagesShown).toInt().coerceIn(1, book.pagesShown)}/${book.pagesShown}"
    } else {
        "${(book.progress * 100).toInt()}%"
    }

fun statusColor(status: ReadStatus): Color = when (status) {
    ReadStatus.Reading -> AppColors.Accent
    ReadStatus.Finished -> AppColors.Good
    ReadStatus.Planned -> AppColors.Warn
    ReadStatus.New -> AppColors.Muted
    ReadStatus.Abandoned -> AppColors.Faint
}

fun statusIcon(status: ReadStatus): ImageVector = when (status) {
    ReadStatus.Reading -> AppIcons.Book
    ReadStatus.Planned -> AppIcons.Clock
    ReadStatus.Finished -> AppIcons.Check
    ReadStatus.New -> AppIcons.Plus
    ReadStatus.Abandoned -> AppIcons.Pause
}

fun allShelves(prefs: LibraryPrefs, books: List<Book>): List<String> =
    (prefs.shelves + books.flatMap { it.shelves }).distinct()

private fun manualOrder(books: List<Book>, order: List<String>): List<Book> {
    val pos = HashMap<String, Int>(order.size * 2)
    order.forEachIndexed { i, id -> pos.putIfAbsent(id, i) }
    return books.sortedWith(compareBy<Book> { pos[it.id] ?: -1 }.thenByDescending { it.addedAt })
}

private const val REST_SHELF = 6

private fun restLayout(count: Int, stored: List<Int>): List<Int> {
    val out = mutableListOf<Int>()
    var left = count
    for (s in stored) {
        if (left <= 0) break
        val n = minOf(s.coerceAtLeast(1), left)
        out += n
        left -= n
    }
    while (left > 0) {
        val n = minOf(REST_SHELF, left)
        out += n
        left -= n
    }
    return out
}

private fun moveBetweenRest(ids: List<String>, sizes: List<Int>, id: String, from: Int, to: Int): Pair<List<String>, List<Int>>? {
    if (from !in sizes.indices || to !in sizes.indices) return null
    val order = ids.toMutableList()
    if (!order.remove(id)) return null
    val next = sizes.toMutableList()
    next[from] -= 1
    val end = (0..to).sumOf { next[it] }
    order.add(end.coerceIn(0, order.size), id)
    next[to] += 1
    return order to next.filter { it > 0 }
}

private fun movedOrder(all: List<String>, plank: List<String>, id: String): List<String>? {
    if (id !in plank || plank.size < 2) return null
    val members = plank.toSet()
    val base = all.toMutableList()
    plank.filter { it !in base }.forEach { base.add(0, it) }
    val slots = base.indices.filter { base[it] in members }
    if (slots.size != plank.size) return null
    slots.forEachIndexed { k, at -> base[at] = plank[k] }
    return base
}

private fun sorted(books: List<Book>, prefs: LibraryPrefs): List<Book> {
    if (prefs.sort == LibrarySort.Manual) {
        val manual = manualOrder(books, prefs.bookOrder)
        return if (prefs.view == LibraryView.Shelves) manual else manual.sortedBy(::gridRank)
    }
    val comparator: Comparator<Book> = when (prefs.sort) {
        LibrarySort.Manual -> compareBy<Book> { 0 }
        LibrarySort.Recent -> compareBy { it.lastReadAt ?: it.addedAt }
        LibrarySort.Added -> compareBy { it.addedAt }
        LibrarySort.Title -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        LibrarySort.Author -> compareBy<Book, String>(String.CASE_INSENSITIVE_ORDER) { it.author.ifBlank { "￿" } }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        LibrarySort.Series -> compareBy<Book, String>(String.CASE_INSENSITIVE_ORDER) { it.series.firstOrNull()?.name ?: "￿" }
            .thenBy { it.series.firstOrNull()?.number ?: Double.MAX_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        LibrarySort.Progress -> compareBy<Book> { if (it.status == ReadStatus.Finished) 1.0 else it.progress }
        LibrarySort.Size -> compareBy<Book> { it.pagesShown }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    }
    val ordered = books.sortedWith(if (prefs.descending) comparator.reversed() else comparator)
    if (prefs.view == LibraryView.Shelves || prefs.sort == LibrarySort.Progress || prefs.sort == LibrarySort.Size) return ordered
    return ordered.sortedBy(::gridRank)
}

private fun gridRank(book: Book): Int = when {
    book.favorite -> 0
    book.status == ReadStatus.Finished || book.status == ReadStatus.Abandoned -> 2
    else -> 1
}

class LibraryControls {
    var showViewSheet by mutableStateOf(false)
    var shelfDialog by mutableStateOf<ShelfDialog?>(null)
    var scanFolder by mutableStateOf(false)
    var duplicates by mutableStateOf(false)
    var searchOpen by mutableStateOf(false)
}

@Composable
fun LibraryTopActions(controls: LibraryControls) {
    val app = LocalContext.current.applicationContext as App
    val prefs by app.libraryPrefs.prefs.collectAsStateWithLifecycle()
    Row(Modifier.padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        ToolButton(AppIcons.ShelfAdd, tr("Новая полка")) { controls.shelfDialog = ShelfDialog.Create(null) }
        val next = LibraryView.entries[(prefs.view.ordinal + 1) % LibraryView.entries.size]
        ToolButton(when (next) { LibraryView.Shelves -> AppIcons.Shelf; LibraryView.Grid -> AppIcons.Grid; LibraryView.List -> AppIcons.ListView }, tr("Вид")) {
            app.libraryPrefs.update { it.copy(view = next) }
        }
        ToolButton(AppIcons.Sort, tr("Вид и сортировка")) { controls.showViewSheet = true }
    }
}

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onAddBook: () -> Unit,
    controls: LibraryControls,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as App
    val books by viewModel.books.collectAsStateWithLifecycle()
    val prefs by app.libraryPrefs.prefs.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var menuBookId by rememberSaveable { mutableStateOf<String?>(null) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }

    if (books.isEmpty()) {
        val audioBooks by app.audiobooks.books.collectAsStateWithLifecycle()
        if (audioBooks.isNotEmpty()) {
            Column(modifier) {
                AudioPlank(Modifier.padding(top = 10.dp, bottom = 14.dp))
                EmptyLibrary(onAddBook, { controls.scanFolder = true }, Modifier.weight(1f))
            }
            if (controls.scanFolder) FolderScanSheet(onDismiss = { controls.scanFolder = false }, onImport = viewModel::importAll)
            return
        }
        EmptyLibrary(onAddBook, { controls.scanFolder = true }, modifier)
        if (controls.scanFolder) FolderScanSheet(onDismiss = { controls.scanFolder = false }, onImport = viewModel::importAll)
        return
    }

    val shelves = remember(prefs, books) { allShelves(prefs, books) }
    val shelfFilters = remember(shelves) { baseFilters() + shelves.map { name -> LibraryFilter(SHELF + name, name, AppIcons.Shelf) { name in it.shelves } } }
    val tagFilter = remember(prefs.filter) {
        tagFilterNames(prefs.filter).takeIf { it.isNotEmpty() }?.let { names ->
            LibraryFilter(prefs.filter, names.joinToString(" ") { "#$it" }, AppIcons.Hash) { b -> names.all { n -> b.hasTag(n) } }
        }
    }
    androidx.compose.runtime.LaunchedEffect(books, prefs.seriesShelves, prefs.tagShelves) {
        val series = books.flatMap { b -> b.series.map { it.name.lowercase() } }.toSet()
        val tags = books.flatMap { b -> b.tags.map { it.removePrefix(SpoilerMark).lowercase() } }.toSet()
        val staleSeries = prefs.seriesShelves.filter { it.lowercase() !in series }
        val staleTags = prefs.tagShelves.filter { it.lowercase() !in tags }
        if (staleSeries.isEmpty() && staleTags.isEmpty()) return@LaunchedEffect
        val gone = staleSeries.map { SERIES_PLANK + it } + staleTags.map { TagFilterPrefix + it }
        app.libraryPrefs.update { p ->
            p.copy(
                seriesShelves = p.seriesShelves - staleSeries.toSet(),
                tagShelves = p.tagShelves - staleTags.toSet(),
                filter = if (gone.any { it.equals(p.filter, true) }) "all" else p.filter,
            )
        }
    }
    val pinnedFilters = remember(prefs.tagShelves, prefs.seriesShelves) {
        prefs.tagShelves.distinctBy { it.lowercase() }.map { t -> LibraryFilter(TagFilterPrefix + t, "#$t", AppIcons.Hash, pinned = true) { b -> b.hasTag(t) } } +
            prefs.seriesShelves.distinctBy { it.lowercase() }.map { n -> LibraryFilter(SERIES_PLANK + n, n, AppIcons.Series, pinned = true) { b -> b.series.any { it.name.equals(n, true) } } }
    }
    val plankFilters = remember(shelfFilters, pinnedFilters, prefs.plankOrder) {
        val all = shelfFilters.filter { it.isShelf } + pinnedFilters
        val byId = all.associateBy { it.id }
        orderPlanks(all.map { it.id }, prefs.plankOrder).mapNotNull { byId[it] }
    }
    val genreFilters = remember(books) {
        books.flatMap { b -> BookFacts.genres(b.facts) }.groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { (g, _) -> LibraryFilter(GenreFilterPrefix + g, g, AppIcons.Book) { b -> BookFacts.genres(b.facts).any { it.equals(g, true) } } }
    }
    val filters = remember(shelfFilters, pinnedFilters, tagFilter, genreFilters) {
        shelfFilters + pinnedFilters + listOfNotNull(tagFilter?.takeIf { tf -> pinnedFilters.none { it.id == tf.id } })
    }
    val active = filters.firstOrNull { it.id == prefs.filter } ?: filters.first()
    val q = query.trim()
    val shown = remember(books, active, q, prefs) {
        val tagQuery = q.trimStart('#')
        sorted(
            books.filter { b ->
                active.matches(b) && (
                    q.isEmpty() || b.title.contains(q, true) || b.author.contains(q, true) ||
                        b.series.any { it.name.contains(q, true) } ||
                        (tagQuery.isNotEmpty() && b.tags.any { it.removePrefix(SpoilerMark).contains(tagQuery, true) })
                    )
            },
            prefs,
        )
    }
    val open = { book: Book -> viewModel.open(book) }
    val addBook by androidx.compose.runtime.rememberUpdatedState(onAddBook)
    val sequel = remember(books, active.id, q) {
        if (active.id == "all" && q.isEmpty()) {
            books.filter { it.lastReadAt != null }.maxByOrNull { it.lastReadAt ?: 0L }
                ?.takeIf { it.status == ReadStatus.Finished }
                ?.let { nextInSeries(books, it) }
        } else {
            null
        }
    }
    val current = remember(books, active.id, q, sequel) {
        if (active.id == "all" && q.isEmpty() && sequel == null) {
            books.filter { it.status == ReadStatus.Reading && it.lastReadAt != null }.maxByOrNull { it.lastReadAt ?: 0L }
        } else {
            null
        }
    }
    val stats by app.stats.days.collectAsStateWithLifecycle()
    val todayMs = stats[LocalDate.now().toString()]?.values?.sumOf { it.ms } ?: 0L
    val longPress = { book: Book -> menuBookId = book.id }
    LaunchedEffect(ClubNav.pendingTitle, books) {
        val title = ClubNav.pendingTitle ?: return@LaunchedEffect
        val book = books.firstOrNull { it.title.equals(title, ignoreCase = true) } ?: return@LaunchedEffect
        ClubNav.pendingTitle = null
        ClubNav.autoOpen = true
        menuBookId = book.id
    }
    val goalText = if (prefs.dailyGoalMinutes > 0) tr("Сегодня {0}/{1} мин", todayMs / 60_000, prefs.dailyGoalMinutes) else null

    val counts = remember(filters, books) { filters.associate { f -> f.id to books.count(f.matches) } }
    val coversFor = remember(filters, books) {
        val recent = books.sortedByDescending { it.lastReadAt ?: it.addedAt }
        filters.associate { f -> f.id to recent.filter(f.matches).map { it.id } }
    }
    var showRandom by remember { mutableStateOf(false) }
    var showTags by remember { mutableStateOf(false) }
    var showSeries by remember { mutableStateOf(false) }
    var viewTags by remember { mutableStateOf(false) }
    var viewSeries by remember { mutableStateOf(false) }
    var seriesPlank by remember { mutableStateOf<String?>(null) }
    var tagEdit by remember { mutableStateOf<String?>(null) }
    var tagPlank by remember { mutableStateOf<String?>(null) }
    val tagTotal = remember(books) { books.flatMap { b -> b.tags.map { it.removePrefix(SpoilerMark).lowercase() } }.distinct().size }
    val seriesTotal = remember(books) { books.flatMap { b -> b.series.map { it.name.trim().lowercase() } }.filter { it.isNotEmpty() }.distinct().size }
    val tablet = LocalConfiguration.current.screenWidthDp >= 600
    val grid = prefs.view == LibraryView.Grid
    val columns = when (prefs.coverSize) {
        0 -> 4
        2 -> 2
        else -> 3
    } + if (tablet) 2 else 0

    Column(modifier) {
        Fold({ 1f - ShelfEditor.p }, fromBottom = true, keepAlive = true) {
        Column {
            androidx.compose.animation.AnimatedVisibility(visible = controls.searchOpen || query.isNotEmpty()) {
                SearchField(query, { query = it }, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp))
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    FilterButton(active, coversFor[active.id].orEmpty(), counts[active.id] ?: 0) { showFilterSheet = true }
                }
                Box(
                    Modifier
                        .size(44.dp)
                        .liveClick(CircleShape, sound = FeedbackSound.Dice) {
                            showRandom = true
                            app.achievements.event("random")
                        }
                        .fieldSurface(CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Dice, tr("Случайная книга"), tint = AppColors.Text, modifier = Modifier.size(21.dp)) }
            }
            val listening by app.audio.state.pick { it.bookId != null }
            androidx.compose.animation.AnimatedVisibility(
                visible = listening,
                enter = androidx.compose.animation.expandVertically(Motion.tween(280)) + androidx.compose.animation.fadeIn(Motion.fade(240)),
                exit = androidx.compose.animation.shrinkVertically(Motion.tween(240)) + androidx.compose.animation.fadeOut(Motion.fade(180)),
            ) {
                AudioContinueStrip(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
            }
            val lastBook = remember { arrayOfNulls<Book>(1) }
            if (current != null) lastBook[0] = current
            androidx.compose.animation.AnimatedVisibility(
                visible = current != null && !listening,
                enter = androidx.compose.animation.expandVertically(Motion.tween(280)) + androidx.compose.animation.fadeIn(Motion.fade(240)),
                exit = androidx.compose.animation.shrinkVertically(Motion.tween(240)) + androidx.compose.animation.fadeOut(Motion.fade(180)),
            ) {
                lastBook[0]?.let { b ->
                    ContinueStrip(b, viewModel.coverFile(b), prefs.progressInPages, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) { open(b) }
                }
            }
            if (app.account.available) ServerGate { ClubInvites { b -> menuBookId = b.id } }
            val lastSequel = remember { arrayOfNulls<Pair<Book, com.flerty.wikiflerty.data.BookSeries>>(1) }
            if (sequel != null) lastSequel[0] = sequel
            androidx.compose.animation.AnimatedVisibility(
                visible = sequel != null,
                enter = androidx.compose.animation.expandVertically(Motion.tween(280)) + androidx.compose.animation.fadeIn(Motion.fade(240)),
                exit = androidx.compose.animation.shrinkVertically(Motion.tween(240)) + androidx.compose.animation.fadeOut(Motion.fade(180)),
            ) {
                lastSequel[0]?.let { (b, s) ->
                    NextInSeriesCard(b, s, viewModel.coverFile(b), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) { open(b) }
                }
            }
        }
        }
        val audioShelf = rememberAudioShelf()
        val showAudio = active.id == "all" && q.isEmpty() && audioShelf.isNotEmpty()

        androidx.compose.animation.Crossfade(
            targetState = LibraryLayout(prefs.view, columns, prefs.coverSize < 2),
            animationSpec = Motion.tween(320),
            label = "library-view",
        ) { layout ->
            val lgrid = layout.view == LibraryView.Grid
                if (layout.view == LibraryView.Shelves) {
                val ordered = remember(books, prefs) { sorted(books, prefs) }
                val planks = remember(ordered, shelves, active, q, shown, prefs.tagShelves, prefs.seriesShelves, plankFilters) { if (active.id == "all" && q.isEmpty()) {
                    val named = plankFilters.mapNotNull { f ->
                        when {
                            f.isShelf -> {
                                val name = f.title
                                PlankSpec("shelf:$name", name, ordered.filter { name in it.shelves }, { controls.shelfDialog = ShelfDialog.Edit(name) }, { controls.shelfDialog = ShelfDialog.Edit(name) }, wrap = false)
                            }
                            f.id.startsWith(SERIES_PLANK) -> {
                                val name = f.title
                                val parts = books.mapNotNull { b -> b.series.firstOrNull { it.name.equals(name, true) }?.let { b to (it.number ?: Double.MAX_VALUE) } }
                                    .sortedWith(compareBy<Pair<Book, Double>> { it.second }.thenBy { it.first.title })
                                    .map { it.first }
                                if (parts.isEmpty()) null else PlankSpec(SERIES_PLANK + name, name, parts, null, { seriesPlank = name }, wrap = false, sortable = false)
                            }
                            else -> {
                                val tag = f.id.removePrefix(TagFilterPrefix)
                                val tagged = ordered.filter { it.hasTag(tag) }
                                if (tagged.isEmpty()) null else PlankSpec(TagFilterPrefix + tag, "#$tag", tagged, null, { tagPlank = tag }, wrap = false)
                            }
                        }
                    }
                    val rest = ordered.filter { b -> b.shelves.none { it in shelves } }
                    if (named.isEmpty()) {
                        val sizes = restLayout(rest.size, prefs.restShelves)
                        var at = 0
                        if (sizes.isEmpty()) listOf(PlankSpec("rest:0", null, emptyList(), { addBook() }, null, wrap = false))
                        else sizes.mapIndexed { k, n ->
                            val part = rest.subList(at, at + n)
                            at += n
                            PlankSpec("rest:$k", null, part, if (k == sizes.lastIndex) ({ addBook() }) else null, null, wrap = false)
                        }
                    } else {
                        named + if (rest.isNotEmpty()) listOf(PlankSpec("rest", tr("Без полки"), rest, { addBook() }, null, wrap = false)) else emptyList()
                    }
                } else {
                    val edit = if (active.isShelf) ({ controls.shelfDialog = ShelfDialog.Edit(active.title) }) else null
                    val add = edit ?: if (q.isEmpty()) ({ addBook() }) else null
                    val parts = shown.chunked(REST_SHELF).ifEmpty { listOf(emptyList()) }
                    parts.mapIndexed { k, part ->
                        PlankSpec(if (k == 0) active.id else active.id + "#" + k, if (k == 0 && active.isShelf) active.title else null, part, if (k == parts.lastIndex) add else null, edit, wrap = false, sortable = q.isEmpty())
                    }
                } }
                val orderNow by androidx.compose.runtime.rememberUpdatedState(ordered)
                BookcaseView(
                    planks = planks,
                    onBook = { longPress(it) },
                    modifier = Modifier.fillMaxSize(),
                    animationKey = active.id + "|" + q,
                    live = true,
                    behave = prefs.shelfBehavior,
                    stacks = active.id != ReadStatus.Finished.id,
                    onReorder = { book, _, ids ->
                        movedOrder(orderNow.map { it.id }, ids, book.id)?.let { next ->
                            val wasManual = app.libraryPrefs.prefs.value.sort == LibrarySort.Manual
                            app.libraryPrefs.update { it.copy(sort = LibrarySort.Manual, bookOrder = next) }
                            if (!wasManual) android.widget.Toast.makeText(app, tr("Сортировка «Без сортировки»: книги стоят так, как ты их расставишь"), android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onMove = if (active.id == "all" && q.isEmpty() && (planks.size > 1 || shelves.isNotEmpty() || prefs.tagShelves.isNotEmpty() || prefs.seriesShelves.isNotEmpty())) { book, from, to ->
                        if (from.startsWith("rest:") && to.startsWith("rest:")) {
                            val i = from.removePrefix("rest:").toIntOrNull()
                            val j = to.removePrefix("rest:").toIntOrNull()
                            val ids = orderNow.map { it.id }
                            if (i != null && j != null && i != j) {
                                moveBetweenRest(ids, restLayout(ids.size, app.libraryPrefs.prefs.value.restShelves), book.id, i, j)?.let { (order, sizes) ->
                                    app.libraryPrefs.update { it.copy(sort = LibrarySort.Manual, bookOrder = order, restShelves = sizes) }
                                }
                            }
                        } else if (to.startsWith("series:")) {
                        } else if (to.startsWith(TagFilterPrefix)) {
                            app.appScope.launch { app.library.addTag(book.id, to.removePrefix(TagFilterPrefix)) }
                        } else {
                            val src = from.removePrefix("shelf:").takeIf { from.startsWith("shelf:") }
                            val dst = to.removePrefix("shelf:").takeIf { to.startsWith("shelf:") }
                            if (!(from.startsWith(TagFilterPrefix) && dst == null)) {
                                val next = (book.shelves.filter { it != src } + listOfNotNull(dst)).distinct()
                                app.appScope.launch { app.library.setShelves(book.id, next) }
                            }
                        }
                    } else null,
                    header = if (active.id == "all" && q.isEmpty()) ({ Fold({ 1f - ShelfEditor.p }, fromBottom = true, keepAlive = true) { AudioPlank() } }) else null,
                    footer = {
                        if (shown.isEmpty() && q.isNotEmpty()) {
                            Text(tr("Ничего не нашлось"), color = AppColors.Muted, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        } else if (active.id == "all" && q.isEmpty()) {
                            Fold({ 1f - ShelfEditor.p }, keepAlive = true) { NewShelfButton { controls.shelfDialog = ShelfDialog.Create(null) } }
                        }
                    },
                )
            } else LazyVerticalGrid(
                columns = if (lgrid) GridCells.Fixed(layout.columns) else GridCells.Fixed(1),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(if (lgrid) 12.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(if (lgrid) 16.dp else 10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (showAudio) {
                    if (lgrid) {
                        item(key = "audio-label", span = { GridItemSpan(maxLineSpan) }) {
                            LibrarySectionLabel(AppIcons.Headphones, tr("Аудиокниги"), audioShelf.size, Modifier.scrollReveal()) { AudioNav.importing = true }
                        }
                        itemsIndexed(audioShelf, key = { _, a -> "audio:" + a.id }, contentType = { _, _ -> "audio" }) { _, a ->
                            AudioGridCell(a, Modifier.scrollReveal())
                        }
                    } else {
                        item(key = "audio-list", span = { GridItemSpan(maxLineSpan) }) {
                            AudioListBlock(audioShelf, Modifier.scrollReveal())
                        }
                    }
                    item(key = "books-label", span = { GridItemSpan(maxLineSpan) }) {
                        LibrarySectionLabel(AppIcons.Book, tr("Книги"), shown.size, Modifier.scrollReveal())
                    }
                }
                if (shown.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            if (q.isNotEmpty()) tr("Ничего не нашлось") else tr("Здесь пока пусто"),
                            color = AppColors.Muted,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
                        )
                    }
                }
                itemsIndexed(shown, key = { _, b -> b.id }, contentType = { _, _ -> if (lgrid) "card" else "row" }) { index, book ->
                    Box(motionItem().riseIn(active.id + "|" + q.isEmpty(), index)) {
                        if (lgrid) {
                            BookCard(book, viewModel.coverFile(book), small = layout.small, inPages = prefs.progressInPages, onClick = { longPress(book) }, onLongClick = { longPress(book) })
                        } else {
                            BookRow(book, viewModel.coverFile(book), inPages = prefs.progressInPages, onClick = { longPress(book) }, onLongClick = { longPress(book) })
                        }
                    }
                }
                if (grid && q.isEmpty()) {
                    item(key = "add-tile") {
                        AddCoverTile(Modifier.fillMaxWidth().aspectRatio(2f / 3f), onAddBook)
                    }
                }
            }
        }
    }

    books.firstOrNull { it.id == menuBookId }?.let { book ->
        androidx.compose.runtime.key(book.id) {
        BookSheet(
            book = book,
            coverFile = viewModel.coverFile(book),
            onRead = { viewModel.open(book) },
            onDelete = {
                menuBookId = null
                viewModel.delete(book)
            },
            onDismiss = { menuBookId = null },
            onOpenBook = { menuBookId = it.id },
        )
        }
    }

    if (controls.scanFolder) FolderScanSheet(onDismiss = { controls.scanFolder = false }, onImport = viewModel::importAll)
    if (controls.showViewSheet) {
        val topSeries = remember(books) { books.flatMap { b -> b.series.map { it.name.trim() } }.filter { it.isNotEmpty() }.groupingBy { it.lowercase() }.eachCount().maxByOrNull { it.value }?.key?.let { k -> books.firstNotNullOfOrNull { b -> b.series.firstOrNull { it.name.trim().lowercase() == k }?.name?.trim() } } }
        val topTag = remember(books) { books.flatMap { b -> b.tags.map { it.removePrefix(SpoilerMark) } }.groupingBy { it.lowercase() }.eachCount().maxByOrNull { it.value }?.key }
        val seriesBooks = remember(books, topSeries) { topSeries?.lowercase()?.let { k -> books.filter { b -> b.series.any { it.name.trim().lowercase() == k } }.sortedBy { b -> b.series.firstOrNull { it.name.trim().lowercase() == k }?.number ?: 0.0 }.map { it.id } }.orEmpty() }
        val tagBooks = remember(books, topTag) { topTag?.let { k -> books.filter { b -> b.tags.any { it.removePrefix(SpoilerMark).lowercase() == k } }.map { it.id } }.orEmpty() }
        LibraryViewSheet(
            prefs,
            onDuplicates = { controls.duplicates = true },
            series = seriesTotal,
            tags = tagTotal,
            seriesName = topSeries,
            tagName = topTag,
            seriesBooks = seriesBooks,
            tagBooks = tagBooks,
            onSeries = { viewSeries = true },
            onTags = { viewTags = true },
            pages = {
                if (viewTags) {
                    TagCloudSheet(
                        active = tagFilterNames(prefs.filter),
                        onApply = { names -> app.libraryPrefs.update { it.copy(filter = if (names.isEmpty()) "all" else tagFilterId(names)) } },
                        onDismiss = { viewTags = false },
                    )
                }
                if (viewSeries) SeriesListSheet(onOpenBook = { menuBookId = it.id }, onRead = { viewModel.open(it) }) { viewSeries = false }
            },
            onDismiss = { controls.showViewSheet = false },
        )
    }
    LaunchedEffect(controls.showViewSheet) {
        if (!controls.showViewSheet) {
            viewTags = false
            viewSeries = false
        }
    }
    if (controls.duplicates) DuplicatesSheet(onDismiss = { controls.duplicates = false })

    val groupPages: @Composable () -> Unit = {
        if (showTags) {
            TagCloudSheet(
                active = tagFilterNames(prefs.filter),
                onApply = { names -> app.libraryPrefs.update { it.copy(filter = if (names.isEmpty()) "all" else tagFilterId(names)) } },
                onDismiss = { showTags = false },
            )
        }
        if (showSeries) SeriesListSheet(onOpenBook = { menuBookId = it.id }, onRead = { viewModel.open(it) }) { showSeries = false }
        seriesPlank?.let { name -> SeriesSheet(name, null, { menuBookId = it.id }, onRead = { viewModel.open(it) }) { seriesPlank = null } }
    }
    LaunchedEffect(showFilterSheet) {
        if (!showFilterSheet) {
            showTags = false
            showSeries = false
        }
    }
    tagEdit?.let { name -> TagActionsSheet(name, books.count { it.hasTag(name) }) { tagEdit = null } }
    if (!showFilterSheet) {
        seriesPlank?.let { name -> SeriesSheet(name, null, { menuBookId = it.id }, onRead = { viewModel.open(it) }) { seriesPlank = null } }
        tagPlank?.let { tag ->
            TagCloudSheet(
                active = tagFilterNames(prefs.filter),
                onApply = { names -> app.libraryPrefs.update { it.copy(filter = if (names.isEmpty()) "all" else tagFilterId(names)) } },
                onDismiss = { tagPlank = null },
                focus = tag,
            )
        }
    }

    if (showFilterSheet) {
        LibraryFilterSheet(
            filters = shelfFilters.filterNot { it.isShelf } + plankFilters,
            tags = tagTotal,
            series = seriesTotal,
            tagsActive = tagFilter != null,
            onTags = { showTags = true },
            onSeries = { showSeries = true },
            pages = groupPages,
            counts = counts,
            coversFor = coversFor,
            selectedId = active.id,
            onSelect = { id -> app.libraryPrefs.update { it.copy(filter = id) } },
            onEditShelf = { id ->
                when {
                    id.startsWith(SHELF) -> controls.shelfDialog = ShelfDialog.Edit(id.removePrefix(SHELF))
                    id.startsWith(SERIES_PLANK) -> seriesPlank = id.removePrefix(SERIES_PLANK)
                    else -> tagEdit = id.removePrefix(TagFilterPrefix)
                }
            },
            onReorder = { order ->
                app.libraryPrefs.update { p ->
                    val shelfOrder = order.filter { it.startsWith(SHELF) }.map { it.removePrefix(SHELF) }
                    p.copy(plankOrder = order, shelves = shelfOrder + p.shelves.filter { it !in shelfOrder })
                }
            },
            onNewShelf = {
                showFilterSheet = false
                controls.shelfDialog = ShelfDialog.Create(null)
            },
            onDismiss = { showFilterSheet = false },
        )
    }

    controls.shelfDialog?.let { dialog ->
        ShelfDialogView(dialog, shelves, onDismiss = { controls.shelfDialog = null })
    }

    if (showRandom) {
        RandomBookSheet(
            books = books,
            all = filters.first(),
            shelves = filters.filter { it.isShelf },
            counts = counts,
            coversFor = coversFor,
            coverFile = viewModel::coverFile,
            onRead = { book -> viewModel.open(book) },
            onDismiss = { showRandom = false },
        )
    }
}

@Composable
private fun RandomBookSheet(
    books: List<Book>,
    all: LibraryFilter,
    shelves: List<LibraryFilter>,
    counts: Map<String, Int>,
    coversFor: Map<String, List<String>>,
    coverFile: (Book) -> File?,
    onRead: (Book) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val store = remember { context.getSharedPreferences("random_book", android.content.Context.MODE_PRIVATE) }
    val names = shelves.map { it.title }
    var everything by remember { mutableStateOf(store.getBoolean("all", true) || names.isEmpty()) }
    var picked by remember { mutableStateOf(store.getStringSet("shelves", emptySet()).orEmpty().filter { it in names }.toSet()) }
    fun persist() = store.edit().putBoolean("all", everything).putStringSet("shelves", picked).apply()
    val unread = remember(books) { books.filter { it.status != ReadStatus.Finished && it.status != ReadStatus.Abandoned && it.progress < 0.995 } }
    val pool = remember(unread, everything, picked) {
        if (everything) unread else unread.filter { b -> b.shelves.any { it in picked } }
    }
    val left = remember(unread, shelves, all) { (shelves + all).associate { f -> f.id to unread.count(f.matches) } }
    var reel by remember { mutableStateOf<Book?>(null) }
    var spinning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val feedback = LocalFeedback.current
    val gleam = remember { androidx.compose.animation.core.Animatable(1f) }
    val spinJob = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    fun land() {
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        feedback?.play(FeedbackSound.Reveal)
        spinning = false
        scope.launch {
            gleam.snapTo(0f)
            gleam.animateTo(1f, Motion.tween(720, 120, androidx.compose.animation.core.FastOutSlowInEasing))
        }
    }
    var strip by remember { mutableStateOf(emptyList<Book>()) }
    val pos = remember { androidx.compose.animation.core.Animatable(0f) }
    fun stop() {
        if (!spinning) return
        spinJob[0]?.cancel()
        spinJob[0] = null
        if (reel == null) reel = pool.randomOrNull()
        scope.launch { pos.snapTo(strip.lastIndex.coerceAtLeast(0).toFloat()) }
        land()
    }
    fun spin() {
        if (pool.isEmpty() || spinning) return
        spinning = true
        persist()
        val previous = reel
        val final = pool.filter { it.id != previous?.id }.ifEmpty { pool }.random()
        val head = strip.getOrNull(kotlin.math.round(pos.value).toInt())
        val run = ArrayList<Book>()
        var last: Book? = head
        repeat(if (pool.size > 1) 16 else 0) {
            val next = pool.filter { it.id != last?.id }.ifEmpty { pool }.random()
            run += next
            last = next
        }
        strip = listOfNotNull(head) + run + final
        reel = final
        spinJob[0] = scope.launch {
            pos.snapTo(0f)
            var tick = 0
            pos.animateTo(
                strip.lastIndex.toFloat(),
                androidx.compose.animation.core.tween(Motion.ms(if (strip.size > 2) 2100 else 300), easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.55f, 0.3f, 1f)),
            ) {
                val k = kotlin.math.round(value).toInt()
                if (k != tick) {
                    tick = k
                    feedback?.play(FeedbackSound.Tick, rate = 1.2f - 0.3f * (k.toFloat() / strip.lastIndex.coerceAtLeast(1)))
                }
            }
            spinJob[0] = null
            land()
        }
    }
    val cardH = 194.dp
    val raise by androidx.compose.animation.core.animateFloatAsState(
        if (reel != null) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 260f),
        label = "reel-raise",
    )
    val shown = remember { arrayOf<Book?>(null) }
    reel?.let { shown[0] = it }
    AppSheet(
        onDismiss,
        title = tr("Случайная книга"),
        aboveHeight = cardH + 14.dp,
        above = {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(cardH)
                    .graphicsLayer {
                        translationY = (1f - raise) * (cardH + 40.dp).toPx()
                        val s = 0.94f + 0.06f * raise
                        scaleX = s
                        scaleY = s
                        alpha = if (raise < 0.02f) 0f else raise.coerceAtMost(1f)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    }
                    .then(if (reel != null) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier),
            ) {
                val items = strip.ifEmpty { listOfNotNull(shown[0]) }
                val accent = AppColors.Accent
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(148.dp).clipToBounds()) {
                    val spacing = 100.dp
                    val mid = maxWidth / 2
                    val p = if (strip.isEmpty()) 0f else pos.value
                    val c = kotlin.math.floor(p).toInt()
                    for (i in (c - 3)..(c + 4)) {
                        val book = items.getOrNull(i) ?: continue
                        val d = i - p
                        val near = (1f - kotlin.math.abs(d)).coerceIn(0f, 1f)
                        androidx.compose.runtime.key(i, book.id) {
                            Box(
                                Modifier
                                    .align(Alignment.CenterStart)
                                    .offset(x = mid - 42.dp + spacing * d)
                                    .size(width = 84.dp, height = 126.dp)
                                    .graphicsLayer {
                                        val sc = 0.74f + 0.26f * near
                                        scaleX = sc
                                        scaleY = sc
                                        alpha = 0.45f + 0.55f * near
                                    },
                            ) {
                                CoverBox(book, coverFile(book), Modifier.fillMaxSize().clip(appCorner(8)), small = true, showStatus = false, bare = true, plain = true)
                            }
                        }
                    }
                    val pop = gleam.value
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(width = 94.dp, height = 136.dp)
                            .graphicsLayer {
                                val b = 1f + 0.05f * kotlin.math.sin(Math.PI * pop).toFloat()
                                scaleX = b
                                scaleY = b
                            }
                            .border(2.dp, accent, appCorner(12)),
                    )
                }
                androidx.compose.foundation.Canvas(Modifier.align(Alignment.TopCenter).size(width = 18.dp, height = 10.dp)) {
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width / 2f, size.height)
                        close()
                    }
                    drawPath(path, accent)
                }
                val center = items.getOrNull(if (strip.isEmpty()) 0 else kotlin.math.round(pos.value).toInt())
                Text(
                    center?.title.orEmpty(),
                    color = if (spinning) AppColors.Muted else AppColors.Text,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(44.dp).wrapContentHeight(Alignment.CenterVertically).padding(horizontal = 24.dp),
                )
            }
        },
    ) {
        val close = sheetClose(onDismiss)
        Column(Modifier.fillMaxWidth().sheetReveal().fieldSurface(appCorner(18)).padding(4.dp)) {
            StatusRow(all, coversFor[all.id].orEmpty(), left[all.id] ?: 0, everything, sound = if (everything) FeedbackSound.Uncheck else FeedbackSound.Check) {
                everything = !everything
                picked = if (everything) names.toSet() else emptySet()
                reel = null
            }
        }
        if (shelves.isNotEmpty()) {
            TabbedFrame(tr("Полки"), icon = AppIcons.Shelf, trailing = { CountBadge(shelves.size) }) {
                Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    shelves.forEach { f ->
                        val on = everything || f.title in picked
                        StatusRow(f, coversFor[f.id].orEmpty(), left[f.id] ?: 0, on, sound = if (on) FeedbackSound.Uncheck else FeedbackSound.Check) {
                            val next = if (everything) names.toSet() - f.title else if (on) picked - f.title else picked + f.title
                            everything = next.size == names.size
                            picked = next
                            reel = null
                        }
                    }
                }
            }
        }
        val reelBook = reel
        val shape = appCorner(14)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (reelBook != null && !spinning) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(52.dp)
                        .liveClick(shape, sound = FeedbackSound.Read) {
                            close()
                            onRead(reelBook)
                        }
                        .accentHighlight(shape),
                    contentAlignment = Alignment.Center,
                ) { ActionLabel(tr("Читать"), AppColors.OnAccent, fontSize = 15.sp, icon = AppIcons.Play) }
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(52.dp)
                    .liveClick(shape, sound = FeedbackSound.Dice, enabled = pool.isNotEmpty()) { if (spinning) stop() else spin() }
                    .then(
                        if (reelBook != null && !spinning) Modifier.border(1.dp, AppColors.Accent.copy(alpha = 0.4f), shape)
                        else Modifier.accentHighlight(shape),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val tint = if (reelBook != null && !spinning) AppColors.Accent else AppColors.OnAccent
                ActionLabel(
                    when {
                        pool.isEmpty() -> if (unread.isEmpty() && books.isNotEmpty()) tr("Всё прочитано") else tr("Нет книг")
                        spinning -> tr("Остановить")
                        reelBook != null -> tr("Ещё раз")
                        else -> tr("Выбрать книгу")
                    },
                    tint,
                    fontSize = 15.sp,
                    icon = when {
                        spinning -> AppIcons.Stop
                        reelBook != null -> AppIcons.Rotate
                        else -> AppIcons.Dice
                    },
                )
            }
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier, placeholder: String = tr("Поиск по книгам")) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = AppColors.Text, fontSize = 15.sp),
        cursorBrush = SolidColor(AppColors.Accent),
        modifier = modifier.height(44.dp).fieldSurface(appCorner(22)).padding(start = 14.dp, end = 6.dp),
        decorationBox = { inner ->
            Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Search, null, tint = AppColors.Muted, modifier = Modifier.size(18.dp))
                Box(Modifier.padding(start = 10.dp).weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, color = AppColors.Faint, fontSize = 15.sp, maxLines = 1)
                    inner()
                }
                if (value.isNotEmpty()) {
                    Box(
                        Modifier.size(32.dp).liveClick(CircleShape, sound = FeedbackSound.Close) { onChange("") },
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Close, tr("Очистить"), tint = AppColors.Muted, modifier = Modifier.size(16.dp)) }
                }
            }
        },
    )
}

@Composable
private fun ToolButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).liveClick(CircleShape, sound = FeedbackSound.Tap, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = AppColors.Text, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun EmptyCover(width: androidx.compose.ui.unit.Dp) {
    val shape = appCorner(6)
    Box(
        Modifier
            .size(width = width, height = width * 1.5f)
            .clip(shape)
            .background(AppColors.Line.copy(alpha = 0.35f))
            .border(1.dp, AppColors.PanelBorder, shape),
        contentAlignment = Alignment.Center,
    ) { Icon(AppIcons.Close, tr("Пусто"), tint = AppColors.Faint, modifier = Modifier.size(width * 0.5f)) }
}

@Composable
private fun FilterCovers(ids: List<String>, width: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(width = width * 2.3f + 4.dp, height = width * 1.5f + 6.dp), contentAlignment = Alignment.CenterStart) {
        if (ids.isEmpty()) EmptyCover(width) else CoverStack(ids, width)
    }
}

@Composable
private fun FilterButton(filter: LibraryFilter, ids: List<String>, count: Int, onClick: () -> Unit) {
    val shape = appCorner(16)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .fieldSurface(shape)
            .padding(start = 10.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (ids.isEmpty()) EmptyCover(18.dp) else CoverStack(ids, 18.dp)
        Icon(filter.icon, null, tint = if (filter.id == "favorite") StarYellow else AppColors.Accent, modifier = Modifier.size(16.dp))
        Text(
            filter.title,
            color = AppColors.Text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        CountBadge(count, AppColors.Muted, AppColors.Line)
        Icon(AppIcons.Chevron, null, tint = AppColors.Muted, modifier = Modifier.size(18.dp).rotate(90f))
    }
}

@Composable
private fun LibraryFilterSheet(
    filters: List<LibraryFilter>,
    counts: Map<String, Int>,
    coversFor: Map<String, List<String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onEditShelf: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    onNewShelf: () -> Unit,
    onDismiss: () -> Unit,
    tags: Int = 0,
    series: Int = 0,
    tagsActive: Boolean = false,
    onTags: () -> Unit = {},
    onSeries: () -> Unit = {},
    pages: @Composable () -> Unit = {},
) {
    AppSheet(onDismiss, title = tr("Показать")) {
        pages()
        val close = sheetClose(onDismiss)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val mixed = (counts["paper"] ?: 0) > 0 && (counts["ebook"] ?: 0) > 0
            val base = filters.filterNot { it.isPlank || it.id.startsWith(GenreFilterPrefix) }
            val kinds = base.filter { it.id == "paper" || it.id == "ebook" }.filter { mixed || it.id == selectedId }
            val statuses = base.filterNot { it.id == "paper" || it.id == "ebook" }
            statuses.chunked(4).forEach { group ->
                Column(Modifier.fillMaxWidth().sheetReveal().fieldSurface(appCorner(18)).padding(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    group.forEach { f ->
                        StatusRow(f, coversFor[f.id].orEmpty(), counts[f.id] ?: 0, f.id == selectedId) {
                            onSelect(f.id)
                            close()
                        }
                    }
                }
            }
            if (kinds.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().sheetReveal().fieldSurface(appCorner(18)).padding(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    kinds.forEach { f ->
                        StatusRow(f, coversFor[f.id].orEmpty(), counts[f.id] ?: 0, f.id == selectedId) {
                            onSelect(f.id)
                            close()
                        }
                    }
                }
            }
        }
        val genres = filters.filter { it.id.startsWith(GenreFilterPrefix) }
        if (genres.isNotEmpty()) {
            TabbedFrame(tr("Жанры"), icon = AppIcons.Book, trailing = { CountBadge(genres.size) }) {
                Ribbon(genres, key = { it.id }, preview = 4, maxHeight = 420.dp, spacing = 8.dp, modifier = Modifier.padding(vertical = 8.dp)) { _, f ->
                    FilterRow(f, coversFor[f.id].orEmpty(), counts[f.id] ?: 0, f.id == selectedId, onEdit = null) {
                        onSelect(f.id)
                        close()
                    }
                }
            }
        }
        val shelves = filters.filter { it.isPlank }
        if (shelves.isNotEmpty()) {
            TabbedFrame(tr("Полки"), icon = AppIcons.Shelf, trailing = { CountBadge(shelves.size) }) {
                ShelfOrderList(shelves, onReorder, gapDp = 2) { f, mod ->
                    StatusRow(f, coversFor[f.id].orEmpty(), counts[f.id] ?: 0, f.id == selectedId, modifier = mod, onEdit = { onEditShelf(f.id) }) {
                        onSelect(f.id)
                        close()
                    }
                }
            }
        }
        val shape = appCorner(18)
        Row(
            Modifier
                .fillMaxWidth()
                .sheetReveal()
                .height(58.dp)
                .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onNewShelf)
                .fieldSurface(shape)
                .border(1.dp, AppColors.Accent.copy(alpha = 0.35f), shape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingIcon(AppIcons.ShelfAdd)
            Text(tr("Новая полка"), color = AppColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun StatusRow(filter: LibraryFilter, ids: List<String>, count: Int, selected: Boolean, modifier: Modifier = Modifier, sound: FeedbackSound = FeedbackSound.Toggle, onEdit: (() -> Unit)? = null, onClick: () -> Unit) {
    val shape = appCorner(14)
    val bg by androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent.copy(alpha = 0.14f) else Color.Transparent, Motion.fade(240), label = "status-bg")
    val edge by androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent.copy(alpha = 0.45f) else Color.Transparent, Motion.fade(240), label = "status-edge")
    Row(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .liveClick(shape, sound = sound, pressedScale = 0.98f, onClick = onClick)
            .background(bg, shape)
            .border(1.dp, edge, shape)
            .padding(start = 14.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(filter.icon, null, tint = if (filter.id == "favorite") StarYellow else AppColors.Accent, modifier = Modifier.size(17.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                filter.title,
                color = if (selected) AppColors.Accent else AppColors.Text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onEdit != null) Text("$count", color = if (selected) AppColors.Accent else AppColors.Faint, fontSize = 11.5.sp, maxLines = 1, softWrap = false)
        }
        if (ids.isNotEmpty()) CoverStack(ids, 20.dp)
        if (onEdit != null) {
            Box(
                Modifier.size(36.dp).liveClick(CircleShape, sound = FeedbackSound.Edit, pressedScale = 0.88f, onClick = onEdit).background(AppColors.Line, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Pencil, tr("Изменить"), tint = AppColors.Muted, modifier = Modifier.size(15.dp)) }
        } else {
            val pill by androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent else AppColors.Line, Motion.fade(240), label = "status-pill")
            Box(Modifier.heightIn(min = 24.dp).widthIn(min = 30.dp).background(pill, CircleShape).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
                Text("$count", color = if (selected) AppColors.OnAccent else AppColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun KindButton(filter: LibraryFilter, count: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = appCorner(14)
    Row(
        modifier
            .height(50.dp)
            .liveClick(shape, sound = FeedbackSound.Toggle, pressedScale = 0.97f, onClick = onClick)
            .fieldSurface(shape, selected = selected)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(filter.icon, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
        Text(filter.title, color = if (selected) AppColors.Accent else AppColors.Text, fontSize = 13.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Box(Modifier.heightIn(min = 22.dp).widthIn(min = 26.dp).background(AppColors.Line, CircleShape).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
            Text("$count", color = AppColors.Muted, fontSize = 11.5.sp, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun GroupTile(title: String, icon: ImageVector, count: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = appCorner(14)
    Row(
        modifier
            .heightIn(min = 50.dp)
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.97f, onClick = onClick)
            .fieldSurface(shape, selected = selected)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
        Text(title, color = if (selected) AppColors.Accent else AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
        CountBadge(count, AppColors.Muted, AppColors.Line)
    }
}

@Composable
private fun FilterRow(filter: LibraryFilter, ids: List<String>, count: Int, selected: Boolean, onEdit: (() -> Unit)?, modifier: Modifier = Modifier, checked: Boolean? = null, onClick: () -> Unit) {
    val shape = appCorner(14)
    val selected = selected || checked == true
    Row(
        modifier
            .fillMaxWidth()
            .sheetReveal()
            .liveClick(shape, sound = when (checked) { null -> FeedbackSound.Toggle; true -> FeedbackSound.Uncheck; false -> FeedbackSound.Check }, pressedScale = 0.98f, onClick = onClick)
            .background(androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent.copy(alpha = 0.14f) else AppColors.Line.copy(alpha = 0.45f), Motion.fade(240), label = "row-bg").value, shape)
            .border(1.dp, androidx.compose.animation.animateColorAsState(if (selected) AppColors.Accent.copy(alpha = 0.45f) else AppColors.PanelBorder, Motion.fade(240), label = "row-edge").value, shape)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.padding(top = 3.dp, end = 4.dp)) {
            FilterCovers(ids, 24.dp)
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-3).dp)
                    .heightIn(min = 12.dp)
                    .widthIn(min = 12.dp)
                    .background(AppColors.Accent, CircleShape)
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("$count", color = AppColors.OnAccent, fontSize = 7.5.sp, lineHeight = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                Icon(filter.icon, null, tint = if (filter.id == "favorite") StarYellow else AppColors.Accent, modifier = Modifier.size(16.dp))
            }
            Text(
                filter.title,
                color = if (selected) AppColors.Accent else AppColors.Text,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onEdit != null) {
            Box(
                Modifier.size(34.dp).liveClick(CircleShape, sound = FeedbackSound.Edit, onClick = onEdit),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Pencil, tr("Изменить"), tint = AppColors.Muted, modifier = Modifier.size(17.dp)) }
        }
        if (checked != null) {
            val fill by androidx.compose.animation.animateColorAsState(if (checked) AppColors.Accent else Color.Transparent, Motion.fade(200), label = "check-fill")
            val edge by androidx.compose.animation.animateColorAsState(if (checked) AppColors.Accent else AppColors.Line, Motion.fade(200), label = "check-edge")
            Box(
                Modifier
                    .padding(end = 4.dp)
                    .size(24.dp)
                    .clip(appCorner(7))
                    .background(fill)
                    .border(1.5.dp, edge, appCorner(7)),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = checked,
                    enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 500f)) + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.scaleOut(Motion.tween(120)) + androidx.compose.animation.fadeOut(Motion.fade(120)),
                ) { Icon(AppIcons.Check, null, tint = AppColors.OnAccent, modifier = Modifier.size(15.dp)) }
            }
        }
    }
}

private class OrderRow {
    val shift = androidx.compose.runtime.mutableFloatStateOf(0f)
    var goal = 0f
    var job: kotlinx.coroutines.Job? = null
    var top = 0f
    var height = 0f
}

@Composable
private fun ShelfOrderList(
    shelves: List<LibraryFilter>,
    onReorder: (List<String>) -> Unit,
    gapDp: Int = 8,
    row: @Composable (LibraryFilter, Modifier) -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val gap = with(density) { gapDp.dp.toPx() }
    val feedback = LocalFeedback.current
    val scope = rememberCoroutineScope()
    val order = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var dragging by remember { mutableStateOf<String?>(null) }
    var lifted by remember { mutableStateOf<String?>(null) }
    val offset = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val rows = remember { HashMap<String, OrderRow>() }
    var target by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    val byId = shelves.associateBy { it.id }
    if (dragging == null) {
        val ids = shelves.map { it.id }
        if (order.toList() != ids) {
            order.clear()
            order.addAll(ids)
        }
    }
    val spring = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.9f, stiffness = 380f)
    fun moveTo(r: OrderRow, goal: Float) {
        if (r.goal == goal) return
        r.goal = goal
        r.job?.cancel()
        r.job = scope.launch {
            androidx.compose.animation.core.animate(r.shift.floatValue, goal, animationSpec = spring) { v, _ -> r.shift.floatValue = v }
        }
    }
    fun targetFor(id: String): Int {
        val from = order.indexOf(id)
        val me = rows[id] ?: return from
        val top = me.top + offset.floatValue
        val bottom = top + me.height
        val current = if (target >= 0) target else from
        var t = from
        for (j in from + 1..order.lastIndex) {
            val r = rows[order[j]] ?: break
            val k = if (j <= current) 0.4f else 0.6f
            if (bottom > r.top + r.height * k) t = j else break
        }
        if (t == from) {
            for (j in from - 1 downTo 0) {
                val r = rows[order[j]] ?: break
                val k = if (j >= current) 0.6f else 0.4f
                if (top < r.top + r.height * k) t = j else break
            }
        }
        return t
    }
    val lastSound = remember { longArrayOf(0L) }
    fun layoutShifts(id: String, t: Int) {
        val from = order.indexOf(id)
        val step = (rows[id]?.height ?: 0f) + gap
        order.forEachIndexed { j, other ->
            if (other == id) return@forEachIndexed
            val r = rows.getOrPut(other) { OrderRow() }
            val goal = when {
                j in (from + 1)..t -> -step
                j in t until from -> step
                else -> 0f
            }
            moveTo(r, goal)
        }
    }
    fun finish(id: String, commit: Boolean) {
        val from = order.indexOf(id)
        val t = if (commit && target >= 0) target else from
        val me = rows[id]
        val oldTop = me?.top ?: 0f
        val newTop = when {
            t > from -> rows[order[t]]?.let { it.top + it.height - (me?.height ?: 0f) } ?: oldTop
            t < from -> rows[order[t]]?.top ?: oldTop
            else -> oldTop
        }
        val rest = oldTop + offset.floatValue - newTop
        order.forEach { other ->
            val r = rows[other] ?: return@forEach
            r.job?.cancel()
            r.goal = 0f
            r.shift.floatValue = 0f
        }
        if (t != from) {
            order.removeAt(from)
            order.add(t, id)
            onReorder(order.toList())
        }
        offset.floatValue = 0f
        dragging = null
        target = -1
        val r = rows.getOrPut(id) { OrderRow() }
        r.shift.floatValue = rest
        r.job = scope.launch {
            androidx.compose.animation.core.animate(rest, 0f, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 420f)) { v, _ -> r.shift.floatValue = v }
            if (lifted == id) lifted = null
        }
    }
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(gapDp.dp)) {
        order.forEach { id ->
            val f = byId[id] ?: return@forEach
            androidx.compose.runtime.key(id) {
                val state = remember(id) { rows.getOrPut(id) { OrderRow() } }
                val active = dragging == id
                val lift by androidx.compose.animation.core.animateFloatAsState(if (active) 1f else 0f, androidx.compose.animation.core.tween(Motion.ms(260), easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "shelf-lift")
                val liftShadow = with(density) { 18.dp.toPx() }
                val liftRise = with(density) { 4.dp.toPx() }
                val mod = Modifier
                    .zIndex(if (lifted == id) 2f else 0f)
                    .onGloballyPositioned {
                        state.top = it.positionInParent().y
                        state.height = it.size.height.toFloat()
                    }
                    .graphicsLayer {
                        translationY = (if (active) offset.floatValue else state.shift.floatValue) - liftRise * lift
                        val sc = 1f + 0.035f * lift
                        scaleX = sc
                        scaleY = sc
                        shadowElevation = liftShadow * lift
                        ambientShadowColor = Color.Black.copy(alpha = 0.55f)
                        spotShadowColor = Color.Black.copy(alpha = 0.65f)
                        shape = appCorner(16)
                        clip = false
                    }
                    .then(if (lift > 0.001f) Modifier.background(AppColors.Panel.copy(alpha = (lift * 4f).coerceAtMost(1f)), appCorner(16)) else Modifier)
                    .pointerInput(id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                state.job?.cancel()
                                state.shift.floatValue = 0f
                                offset.floatValue = 0f
                                dragging = id
                                lifted = id
                                target = order.indexOf(id)
                                feedback?.play(FeedbackSound.Pick)
                            },
                            onDragEnd = { finish(id, commit = true) },
                            onDragCancel = { finish(id, commit = false) },
                        ) { change, amount ->
                            change.consume()
                            offset.floatValue += amount.y
                            val t = targetFor(id)
                            if (t != target) {
                                target = t
                                layoutShifts(id, t)
                                val now = android.os.SystemClock.uptimeMillis()
                                if (now - lastSound[0] > 140) {
                                    lastSound[0] = now
                                    feedback?.play(FeedbackSound.Tick)
                                }
                            }
                        }
                    }
                row(f, mod)
            }
        }
    }
}

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.height(3.dp).clip(CircleShape).background(AppColors.Line)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).clip(CircleShape).background(AppColors.Accent))
    }
}

@Composable
private fun StatusBadge(book: Book, inPages: Boolean, compact: Boolean = false) {
    val color = statusColor(book.status)
    val text = when (book.status) {
        ReadStatus.Reading -> if (compact) progressLabel(book, false) else progressLabel(book, inPages)
        ReadStatus.Planned -> tr("Хочу")
        ReadStatus.Finished -> tr("Прочитано")
        ReadStatus.New -> tr("Новая")
        ReadStatus.Abandoned -> tr("Брошено")
    }
    Text(
        text,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(color.copy(alpha = 0.13f)).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
private fun rememberCover(file: File?): ImageBitmap? {
    val first = remember(file) { CoverCache.peekNear(file) }
    val cover by produceState(first, file) {
        value = file?.let { withContext(Dispatchers.IO) { CoverCache.load(it) } } ?: value
    }
    return cover
}

@Composable
private fun CoverBox(book: Book, file: File?, modifier: Modifier, small: Boolean = false, showStatus: Boolean = true, plaque: Boolean = false, inPages: Boolean = false, bare: Boolean = false, plain: Boolean = false) {
    val cover = rememberCover(file)
    val fade = rememberCoverFade(remember(file) { CoverCache.peekNear(file) != null } || cover != null)
    Box(modifier.openSource(book.id).background(AppColors.Field), contentAlignment = Alignment.Center) {
        if (cover != null) {
            Image(cover, book.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().then(if (fade.isRunning || fade.value < 1f) Modifier.graphicsLayer { alpha = fade.value } else Modifier))
        } else if (androidx.compose.runtime.remember(file) { file == null || !file.exists() }) {
            GeneratedCover(book.title, book.author, Modifier.fillMaxSize())
        }
        val rating = book.rating?.takeIf { it > 0f }
        val chipBg = Color(0xD9100D0B)
        if (plaque) {
            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth().padding(if (small) 5.dp else 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (rating != null) {
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(chipBg)
                            .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                            .padding(horizontal = if (small) 6.dp else 8.dp, vertical = if (small) 2.dp else 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(AppIcons.StarFilled, tr("Оценка"), tint = AppColors.Accent, modifier = Modifier.size(if (small) 10.dp else 12.dp))
                        Text(ratingText(rating), color = AppColors.Accent, fontSize = if (small) 10.sp else 11.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                    }
                }
                if (book.paper) {
                    Box(
                        Modifier.size(if (small) 20.dp else 24.dp).clip(CircleShape).background(chipBg),
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Pages, tr("Бумажная книга"), tint = Color.White, modifier = Modifier.size(if (small) 11.dp else 13.dp)) }
                }
                val part = book.series.firstOrNull()?.numberLabel
                if (part != null && (rating == null || !small)) SeriesBadge(part, small = small)
                Spacer(Modifier.weight(1f))
                androidx.compose.animation.AnimatedVisibility(
                    visible = book.favorite,
                    enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 500f), initialScale = 0.2f) + androidx.compose.animation.fadeIn(Motion.fade(160)),
                    exit = androidx.compose.animation.scaleOut(Motion.tween(160), targetScale = 0.4f) + androidx.compose.animation.fadeOut(Motion.fade(140)),
                ) {
                    Box(
                        Modifier.size(if (small) 22.dp else 26.dp).clip(CircleShape).background(chipBg).border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.StarFilled, tr("Избранное"), tint = StarYellow, modifier = Modifier.size(if (small) 12.dp else 14.dp)) }
                }
            }
            CoverEdgeProgress(book, inPages, small, Modifier.align(Alignment.BottomCenter))
        } else {
            if (book.paper && !plain) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(if (showStatus) 5.dp else 3.dp).size(if (small) 20.dp else 24.dp).clip(CircleShape)
                        .background(Color(0xB0101114)),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Pages, tr("Бумажная книга"), tint = Color.White, modifier = Modifier.size(if (small) 12.dp else 14.dp)) }
            }
            if (!bare) {
                rating?.let { RatingBadge(it, Modifier.align(Alignment.BottomStart).padding(5.dp), small) }
                if (book.favorite) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(5.dp).size(if (small) 20.dp else 24.dp).clip(CircleShape)
                            .background(Color(0xB0101114)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.StarFilled, tr("Избранное"), tint = StarYellow, modifier = Modifier.size(if (small) 12.dp else 15.dp)) }
                }
            }
        }
    }
}

@Composable
private fun BookCard(book: Book, coverFile: File?, small: Boolean, inPages: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val shape = appCorner(16)
    Column(
        Modifier
            .fillMaxHeight()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.96f, onLongClick = onLongClick, onClick = onClick)
            .fieldSurface(shape)
            .padding(if (small) 6.dp else 8.dp),
    ) {
        CoverBox(
            book,
            coverFile,
            Modifier.fillMaxWidth().aspectRatio(2f / 3f).then(if (kitCoverShadow) Modifier.kitCover(appCorner(10)) else Modifier.coverShadow(appCorner(10)).kitCover(appCorner(10))),
            small,
            plaque = true,
            inPages = inPages,
        )
        Text(
            book.title,
            color = AppColors.Text,
            fontSize = if (small) 12.sp else 13.sp,
            lineHeight = if (small) 15.sp else 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        StatusPill(book.status, small, Modifier.fillMaxWidth().padding(top = 6.dp), framed = true, wide = true)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BookRow(book: Book, coverFile: File?, inPages: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val shape = appCorner(18)
    val (label, color) = progressBadge(book, inPages)
    val finished = book.status == ReadStatus.Finished
    val fraction by animateFloatAsState(if (finished) 1f else book.progress.toFloat().coerceIn(0f, 1f), Motion.tween(700), label = "row-progress")
    Box(
        Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onLongClick = onLongClick, onClick = onClick)
            .fieldSurface(shape),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box {
                    CoverBox(book, coverFile, Modifier.size(width = 52.dp, height = 78.dp).coverShadow(appCorner(6)).clip(appCorner(6)), small = true, showStatus = false, bare = true)
                    book.series.firstOrNull()?.numberLabel?.let { part -> SeriesBadge(part, Modifier.align(Alignment.TopEnd).padding(3.dp), small = true) }
                }
                FitText(label, color, 11.5.sp, Modifier.width(56.dp).wrapContentWidth(Alignment.CenterHorizontally), weight = FontWeight.ExtraBold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(book.title, color = AppColors.Text, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (book.author.isNotBlank()) {
                    Text(book.author, color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusPill(book.status, true, framed = true)
                    book.rating?.takeIf { it > 0f }?.let { r ->
                        RowChip {
                            Icon(AppIcons.StarFilled, tr("Оценка"), tint = AppColors.Accent, modifier = Modifier.size(12.dp))
                            Text(ratingText(r), color = AppColors.Accent, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                    }
                    if (book.favorite) {
                        RowChip { Icon(AppIcons.StarFilled, tr("Избранное"), tint = StarYellow, modifier = Modifier.size(13.dp)) }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(AppColors.Line)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(color))
        }
    }
}

@Composable
private fun SeriesBadge(part: String, modifier: Modifier = Modifier, small: Boolean = false) {
    Row(
        modifier
            .clip(CircleShape)
            .background(Color(0xD9100D0B))
            .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
            .padding(horizontal = if (small) 5.dp else 8.dp, vertical = if (small) 1.5.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (small) 2.dp else 3.dp),
    ) {
        Icon(AppIcons.Series, tr("Часть серии"), tint = Color.White, modifier = Modifier.size(if (small) 9.dp else 12.dp))
        Text(part, color = Color.White, fontSize = if (small) 9.5.sp else 11.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun RowChip(content: @Composable () -> Unit) {
    val shape = appCorner(10)
    Row(
        Modifier
            .height(30.dp)
            .clip(shape)
            .background(AppColors.Line.copy(alpha = 0.35f))
            .border(1.dp, AppColors.PanelBorder, shape)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

@Composable
private fun ProgressWithPercent(book: Book, inPages: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(AppColors.Line)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(book.progress.toFloat().coerceIn(0f, 1f)).clip(CircleShape).background(AppColors.Accent))
        }
        Text(progressLabel(book, inPages), color = AppColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
    }
}

private fun Modifier.coverShadow(shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.shadow(6.dp, shape, ambientColor = Color(0x66503010), spotColor = Color(0x66503010))

@Composable
private fun AddCoverTile(modifier: Modifier, onClick: () -> Unit) {
    val shape = appCorner(10)
    Box(
        modifier
            .liveClick(shape, sound = FeedbackSound.Add, pressedScale = 0.95f, onClick = onClick)
            .dashedBorder(AppColors.PanelBorder, shape),
        contentAlignment = Alignment.Center,
    ) { Icon(AppIcons.Plus, tr("Добавить книгу"), tint = AppColors.Faint, modifier = Modifier.size(26.dp)) }
}

private fun Modifier.dashedBorder(color: Color, shape: androidx.compose.ui.graphics.Shape): Modifier = drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    drawOutline(
        outline,
        color,
        style = androidx.compose.ui.graphics.drawscope.Stroke(
            width = 2.dp.toPx(),
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
        ),
    )
}

@Composable
private fun ContinueStrip(book: Book, coverFile: File?, inPages: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = appCorner(16)
    Row(
        modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .fieldSurface(shape)
            .border(1.dp, AppColors.Accent.copy(alpha = 0.3f), shape)
            .padding(start = 9.dp, end = 9.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        CoverBox(book, coverFile, Modifier.size(width = 34.dp, height = 51.dp).clip(appCorner(5)), small = true, bare = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(book.title, color = AppColors.Text, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgressLine(book.progress.toFloat(), Modifier.weight(1f))
                Text(progressLabel(book, inPages), color = AppColors.Muted, fontSize = 11.sp, maxLines = 1)
            }
        }
        ContinueRing(book.progress.toFloat(), onClick)
    }
}

@Composable
private fun ContinueRing(progress: Float, onClick: () -> Unit) {
    val anim = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(progress) { anim.animateTo(progress.coerceIn(0f, 1f), Motion.tween(900)) }
    val accent = AppColors.Accent
    val track = AppColors.Accent.copy(alpha = 0.2f)
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .liveClick(CircleShape, sound = FeedbackSound.Open, onClick = onClick)
            .drawBehind {
                val stroke = 3.dp.toPx()
                val inset = stroke / 2 + 1.dp.toPx()
                val arc = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
                val at = androidx.compose.ui.geometry.Offset(inset, inset)
                drawArc(track, 0f, 360f, false, at, arc, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                val sweep = (anim.value * 360f).coerceAtLeast(10f)
                drawArc(accent, -90f, sweep, false, at, arc, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(AppIcons.Play, tr("Читать"), tint = accent, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun ContinueCard(book: Book, coverFile: File?, todayMs: Long, goalMinutes: Int, inPages: Boolean, onClick: () -> Unit) {
    val shape = appCorner(20)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .background(Brush.linearGradient(listOf(AppColors.Accent.copy(alpha = 0.16f).compositeOver(AppColors.Field), AppColors.Field)))
            .border(1.dp, AppColors.Accent.copy(alpha = 0.22f), shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CoverBox(book, coverFile, Modifier.size(width = 66.dp, height = 99.dp).clip(appCorner(8)), small = true, bare = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(AppIcons.Book, null, tint = AppColors.Accent, modifier = Modifier.size(14.dp))
                Text(tr("Продолжить"), color = AppColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(book.title, color = AppColors.Text, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (book.author.isNotBlank()) {
                Text(book.author, color = AppColors.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ProgressLine(book.progress.toFloat(), Modifier.fillMaxWidth().padding(top = 6.dp))
            Text(
                listOfNotNull(progressLabel(book, inPages), book.lastReadAt?.let { relativeDay(it) }).joinToString(" · "),
                color = AppColors.Faint,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        if (goalMinutes > 0) GoalRing(todayMs, goalMinutes, 54.dp)
    }
}

@Composable
private fun EmptyLibrary(onAddBook: () -> Unit, onScan: () -> Unit, modifier: Modifier) {
    EmptyState(
        tr("Здесь будут твои книги"),
        tr("Добавь книгу из памяти телефона: EPUB, FB2, MOBI, DOCX, PDF, комиксы и другие форматы."),
        modifier,
        scene = { StackScene() },
        extra = {
        Spacer(Modifier.height(24.dp))
        val shape = appCorner(24)
        Box(
            Modifier.heightIn(min = 48.dp).liveClick(shape, sound = FeedbackSound.Add, onClick = onAddBook)
                .accentHighlight(shape).padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) { Text(tr("Добавить книгу"), color = accentContent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.heightIn(min = 44.dp).liveClick(shape, sound = FeedbackSound.Search, onClick = onScan)
                .border(1.dp, AppColors.Accent.copy(alpha = 0.35f), shape).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(AppIcons.FolderSearch, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
            Text(tr("Найти на телефоне"), color = AppColors.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        },
    )
}

@Composable
private fun SectionTitle(title: String, hint: String?) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, start = 2.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title.uppercase(),
            color = AppColors.Muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (hint != null) Text(hint, color = AppColors.Faint, fontSize = 12.sp, maxLines = 1)
    }
}

fun relativeDay(time: Long): String {
    val day = java.time.Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    val diff = today.toEpochDay() - day.toEpochDay()
    return when {
        diff <= 0L -> tr("сегодня")
        diff == 1L -> tr("вчера")
        diff < 7L -> "${diff} " + StatsCalc.plural(diff.toInt(), tr("день"), tr("дня"), tr("дней")) + tr(" назад")
        else -> StatsCalc.date(day)
    }
}

@Composable
private fun CoverEdgeProgress(book: Book, inPages: Boolean, small: Boolean, modifier: Modifier = Modifier) {
    val (label, color) = progressBadge(book, inPages)
    val finished = book.status == ReadStatus.Finished
    val fraction by animateFloatAsState(if (finished) 1f else book.progress.toFloat().coerceIn(0f, 1f), Motion.tween(700), label = "cover-edge")
    val text = if (small) 10.sp else 11.5.sp
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label,
            color = color,
            fontSize = text,
            lineHeight = text,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .padding(bottom = if (small) 6.dp else 8.dp)
                .clip(CircleShape)
                .background(Color(0xD9100D0B))
                .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                .padding(horizontal = if (small) 7.dp else 9.dp, vertical = if (small) 2.dp else 3.dp),
        )
        Box(Modifier.fillMaxWidth().height(if (small) 4.dp else 5.dp).background(Color(0x66000000))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(color))
        }
    }
}

@Composable
private fun CoverProgress(book: Book, inPages: Boolean, small: Boolean, modifier: Modifier = Modifier) {
    val (label, color) = progressBadge(book, inPages)
    val finished = book.status == ReadStatus.Finished
    val fraction by animateFloatAsState(if (finished) 1f else book.progress.toFloat().coerceIn(0f, 1f), Motion.tween(700), label = "cover-progress")
    val text = if (small) 9.5.sp else 10.5.sp
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = if (small) 4.dp else 6.dp, vertical = if (small) 4.dp else 6.dp)
            .clip(CircleShape)
            .background(Color(0xD9100D0B))
            .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
            .heightIn(min = if (small) 18.dp else 22.dp)
            .padding(horizontal = if (small) 6.dp else 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(if (small) 4.dp else 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(CircleShape).background(color))
        }
        Text(
            label,
            color = Color.White,
            fontSize = text,
            lineHeight = text,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xFF16120F))
                .border(1.dp, color.copy(alpha = 0.8f), CircleShape)
                .padding(horizontal = if (small) 5.dp else 7.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun ProgressLineWithLabel(book: Book, inPages: Boolean, small: Boolean, modifier: Modifier = Modifier) {
    val (label, color) = progressBadge(book, inPages)
    val finished = book.status == ReadStatus.Finished
    val fraction by animateFloatAsState(if (finished) 1f else book.progress.toFloat().coerceIn(0f, 1f), Motion.tween(700), label = "card-progress")
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.weight(1f).height(if (small) 5.dp else 6.dp).clip(CircleShape).background(AppColors.Line)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(CircleShape).background(color))
        }
        Text(label, color = color, fontSize = if (small) 9.5.sp else 10.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
    }
}

@Composable
fun StatusPill(status: ReadStatus, small: Boolean, modifier: Modifier = Modifier, framed: Boolean = false, wide: Boolean = false) {
    val label = when (status) {
        ReadStatus.Reading -> tr("Читаю")
        ReadStatus.Planned -> tr("В планах")
        ReadStatus.Finished -> tr("Прочитано")
        ReadStatus.New -> tr("Новая")
        ReadStatus.Abandoned -> tr("Брошено")
    }
    val tint = AppColors.Accent
    val shape = appCorner(if (small) 10 else 12)
    val box = if (small) 20.dp else 24.dp
    Row(
        modifier
            .clip(shape)
            .background(AppColors.Line.copy(alpha = 0.35f))
            .border(1.dp, AppColors.PanelBorder, shape)
            .padding(start = 4.dp, end = if (small) 6.dp else 9.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (small) 5.dp else 7.dp, if (wide) Alignment.CenterHorizontally else Alignment.Start),
    ) {
        Box(
            Modifier
                .size(box)
                .clip(appCorner(7))
                .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.26f), tint.copy(alpha = 0.08f))))
                .border(1.dp, tint.copy(alpha = 0.18f), appCorner(7)),
            contentAlignment = Alignment.Center,
        ) { Icon(statusIcon(status), null, tint = tint, modifier = Modifier.size(box * 0.55f)) }
        if (wide || framed || !small) {
            Text(
                label,
                color = AppColors.Text,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = if (small) 11.sp else 12.5.sp, stepSize = 0.5.sp),
            )
        }
    }
}

private fun progressBadge(book: Book, inPages: Boolean): Pair<String, Color> {
    val finished = book.status == ReadStatus.Finished
    val label = when {
        finished && book.pagesShown > 0 && inPages -> "${book.pagesShown}/${book.pagesShown}"
        finished -> "100%"
        else -> progressLabel(book, inPages)
    }
    return label to if (finished) AppColors.Good else AppColors.Accent
}

@Composable
fun ThickProgress(book: Book, inPages: Boolean, small: Boolean, modifier: Modifier = Modifier, showLabel: Boolean = true) {
    val finished = book.status == ReadStatus.Finished
    val fraction = if (finished) 1f else book.progress.toFloat().coerceIn(0f, 1f)
    val label = when {
        finished && book.pagesShown > 0 && inPages -> "${book.pagesShown}/${book.pagesShown}"
        finished -> "100%"
        else -> progressLabel(book, inPages)
    }
    val fill = if (finished) AppColors.Good else AppColors.Accent
    Box(modifier.fillMaxWidth().height(if (!showLabel) 10.dp else if (small) 18.dp else 20.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (small) 10.dp else 12.dp)
                .clip(CircleShape)
                .background(AppColors.Line),
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(CircleShape).background(fill))
        }
        if (showLabel) Box(
            Modifier
                .clip(CircleShape)
                .background(AppColors.Panel)
                .border(1.dp, fill.copy(alpha = 0.6f), CircleShape)
                .padding(horizontal = if (small) 6.dp else 8.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = AppColors.Text, fontSize = if (small) 9.5.sp else 10.5.sp, lineHeight = if (small) 12.sp else 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        }
    }
}

private data class LibraryLayout(val view: LibraryView, val columns: Int, val small: Boolean)

@Composable
fun TagPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    count: Int? = null,
    small: Boolean = false,
    wide: Boolean = false,
) {
    val shape = appCorner(if (small) 10 else 12)
    val box = if (small) 20.dp else 24.dp
    Row(
        modifier
            .clip(shape)
            .background(AppColors.Line.copy(alpha = 0.35f))
            .border(1.dp, AppColors.PanelBorder, shape)
            .padding(start = 4.dp, end = if (small) 7.dp else 9.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (small) 5.dp else 7.dp, if (wide) Alignment.CenterHorizontally else Alignment.Start),
    ) {
        Box(
            Modifier
                .size(box)
                .clip(appCorner(7))
                .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.26f), tint.copy(alpha = 0.08f))))
                .border(1.dp, tint.copy(alpha = 0.18f), appCorner(7)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = tint, modifier = Modifier.size(box * 0.55f)) }
        Text(
            label,
            color = AppColors.Text,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = if (small) 11.sp else 12.5.sp, stepSize = 0.5.sp),
            modifier = Modifier.weight(1f, fill = false),
        )
        if (count != null) {
            RollingText(count.toString()) { Text(it, color = tint, fontSize = if (small) 11.sp else 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false) }
        }
    }
}
