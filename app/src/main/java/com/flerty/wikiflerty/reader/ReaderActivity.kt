package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.scan

import com.flerty.wikiflerty.tr
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.content.ClipData
import android.content.ClipboardManager
import android.view.ActionMode
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.flerty.wikiflerty.tts.ReadAloud
import com.flerty.wikiflerty.tts.ReadAloudSession
import org.readium.r2.shared.publication.Locator
import kotlin.coroutines.resume
import kotlinx.coroutines.isActive
import org.readium.r2.shared.publication.services.locateProgression
import kotlin.math.roundToInt
import org.readium.r2.shared.publication.Publication
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.drawToBitmap
import androidx.fragment.app.commitNow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.R
import com.flerty.wikiflerty.ui.FeedbackSound
import com.flerty.wikiflerty.ui.LocalFeedback
import com.flerty.wikiflerty.ui.WikiFlertyTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import com.flerty.wikiflerty.ai.AiAction
import com.flerty.wikiflerty.data.ReadStatus
import com.flerty.wikiflerty.ai.AiBusyException
import com.flerty.wikiflerty.ai.AiException
import com.flerty.wikiflerty.ai.AiPrompts
import com.flerty.wikiflerty.ai.AiProvider
import com.flerty.wikiflerty.ai.ChatMessage
import com.flerty.wikiflerty.data.Note
import com.flerty.wikiflerty.data.Bookmark
import kotlinx.coroutines.CancellationException
import org.readium.r2.navigator.epub.css.RsProperties
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.css.FontStyle
import org.readium.r2.navigator.epub.css.FontWeight
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.shared.publication.Link
import com.flerty.wikiflerty.data.CustomChapter
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.AbsoluteUrl

class ReaderActivity : AppCompatActivity(), EpubNavigatorFragment.Listener {

    override fun getSystemService(name: String): Any? =
        if (name == android.content.Context.UI_MODE_SERVICE) applicationContext.getSystemService(name) else super.getSystemService(name)

    private val app: App get() = application as App
    private val settings: ReaderSettings get() = local(app.readerSettings.settings.value)

    private fun local(s: ReaderSettings): ReaderSettings = when (ui.comicMode) {
        ComicModes.WEBTOON -> s.copy(scroll = true)
        ComicModes.RTL -> if (s.animation == PageAnimation.None || s.animation == PageAnimation.Fade) s else s.copy(pageAnimation = PageAnimation.Fade.id)
        else -> s
    }
    private var lastTurnKey: String? = null
    private var tocItems: List<TocItem> = emptyList()
    private var baseToc: List<TocItem> = emptyList()
    private var baseMarks: List<ChapterMark> = emptyList()
    private val tocState = mutableStateOf<List<TocItem>>(emptyList())
    private val tocCustom = mutableStateOf(false)
    private val tocBusy = mutableStateOf(false)

    private fun chapterFor(href: String, progression: Double?): String? {
        val key = href.substringBefore('#')
        if (key.isNotEmpty() && !tocCustom.value) tocItems.lastOrNull { it.link.href.toString().substringBefore('#') == key }?.title?.takeIf { it.isNotBlank() }?.let { return it }
        val at = progression ?: return null
        return ui.chapterMarks.lastOrNull { it.at <= at + 0.0001 }?.item?.title?.takeIf { it.isNotBlank() }
    }
    private var inkTurns = 0
    private var inkImage = false
    private var inkJob: Job? = null
    private val ui = ReaderUiState()
    private lateinit var navigator: EpubNavigatorFragment
    private val fontState = androidx.compose.runtime.mutableStateOf<List<FontEntry>>(emptyList())
    private var fonts: List<FontEntry>
        get() = fontState.value
        set(value) { fontState.value = value }
    private lateinit var bookArea: View
    private lateinit var snapshot: ImageView
    private lateinit var curl: PageCurlView

    private var systemBars: Insets = Insets.NONE
    private var turning = false
        set(value) {
            field = value
            if (!value) ui.pageTurning = false
        }
    private var selectionJob: Job? = null
    private var actionMode: ActionMode? = null
    private var bookId: String = ""
    private val pageIntervals = ArrayDeque<Long>()
    private var lastPageKey = ""
    private var lastPageAt = 0L
    private var pageCountJob: Job? = null

    private val screensByHref = HashMap<String, Int>()
    private var screensKey = ""

    private fun screensLayoutKey(): String {
        val s = settings
        val v = runCatching { navigator.publicationView }.getOrNull()
        return listOf("b1", s.font, s.fontSize, s.lineHeight, s.margins, s.bold, s.columns, s.justify, s.hyphens, s.scroll, (v?.width ?: 0) / 8, (v?.height ?: 0) / 8).joinToString("|")
    }

    private var fixedTotal = 0

    private fun loadScreens(key: String) {
        screensByHref.clear()
        screensKey = key
        fixedTotal = 0
        val raw = getSharedPreferences("reader_screens", MODE_PRIVATE).getString(bookId, null) ?: return
        val json = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return
        if (json.optString("key") != key) return
        fixedTotal = json.optInt("total", 0)
        val map = json.optJSONObject("pages") ?: return
        map.keys().forEach { k -> map.optInt(k).takeIf { it > 0 }?.let { screensByHref[k] = it } }
    }

    private fun saveScreens() {
        val map = org.json.JSONObject()
        screensByHref.forEach { (k, v) -> map.put(k, v) }
        val json = org.json.JSONObject().put("key", screensKey).put("pages", map).put("total", fixedTotal)
        getSharedPreferences("reader_screens", MODE_PRIVATE).edit().putString(bookId, json.toString()).apply()
    }

    private class Weight(val href: String, val text: Int, val images: Int)

    private var textWeights: List<Weight>? = null
    private var weightsJob: Job? = null

    private fun loadWeights() {
        if (textWeights != null || weightsJob != null) return
        val pub = publication ?: return
        val book = bookId
        weightsJob = lifecycleScope.launch {
            val found = withContext(Dispatchers.IO) {
                val order = pub.readingOrder.map { it.url().toString().substringBefore('#') }
                TextCount.load(filesDir, book)?.takeIf { list -> list.map { it.first } == order }?.let { list ->
                    return@withContext list.map { (href, size) -> Weight(href, size.text, size.images) }
                }
                val file = app.library.find(book)?.let { app.library.bookFile(it) }
                val zip = file?.let { f -> runCatching { java.util.zip.ZipFile(f) }.getOrNull() }
                val sizes = try {
                    pub.readingOrder.mapIndexed { i, link ->
                        kotlinx.coroutines.yield()
                        val bytes = ChapterSplit.raw(link.url())
                            ?: zip?.let { z -> runCatching { z.getEntry(ChapterSplit.decoded(link.url()))?.let { e -> z.getInputStream(e).use { it.readBytes() } } }.getOrNull() }
                            ?: pub.get(link)?.let { r -> runCatching { r.read().getOrNull() }.getOrNull().also { runCatching { r.close() } } }
                        order[i] to TextCount.of(bytes?.toString(Charsets.UTF_8).orEmpty())
                    }
                } finally {
                    runCatching { zip?.close() }
                }
                TextCount.save(filesDir, book, sizes)
                sizes.map { (href, size) -> Weight(href, size.text, size.images) }
            }
            textWeights = found
            navigator.currentLocator.value.let { updatePageCount(it) }
        }
    }

    private fun bookScreens(href: String, cur: Int, count: Int) {
        val weights = textWeights
        if (weights == null) {
            loadWeights()
            return
        }
        val key = screensLayoutKey()
        if (key != screensKey) loadScreens(key)
        if (screensByHref[href] != count) {
            screensByHref[href] = count
            saveScreens()
        }
        var bigScreens = 0.0
        var bigText = 0L
        var anyScreens = 0.0
        var anyText = 0L
        weights.forEach { w ->
            val measured = screensByHref[w.href] ?: return@forEach
            val textScreens = (measured - w.images).coerceAtLeast(0).toDouble()
            if (w.text >= MIN_TEXT_FOR_RATIO) {
                bigScreens += textScreens
                bigText += w.text
            }
            if (w.text > 0) {
                anyScreens += textScreens
                anyText += w.text
            }
        }
        val ratio = when {
            bigText > 0 -> bigScreens / bigText
            anyText > 0 -> anyScreens / anyText
            else -> return
        }
        var total = 0
        var before = -1
        weights.forEach { w ->
            if (w.href == href) before = total
            total += screensByHref[w.href] ?: (kotlin.math.ceil(w.text * ratio).toInt() + w.images).coerceAtLeast(1)
        }
        if (before < 0 || total <= 0) return
        if (bigText == 0L && weights.any { it.text >= MIN_TEXT_FOR_RATIO }) {
            ui.bookPages = 0
            return
        }
        if (fixedTotal <= 0) {
            fixedTotal = total
            saveScreens()
        }
        val shown = fixedTotal
        val last = weights.lastOrNull()?.href == href && cur >= count
        ui.bookPages = shown
        ui.bookPage = if (last) shown else kotlin.math.round((before + cur).toDouble() * shown / total).toInt().coerceIn(1, shown)
    }

    private var endLocator: org.readium.r2.shared.publication.Locator? = null
    private var positionBefore: Int? = null

    private fun checkEnd(locator: org.readium.r2.shared.publication.Locator, cur: Int, count: Int) {
        val pub = publication ?: return
        val last = pub.readingOrder.lastOrNull()?.url()?.toString()?.substringBefore('#') ?: return
        val href = locator.href.toString().substringBefore('#')
        if (href != last || cur < count) {
            endLocator = null
            return
        }
        val here = locator.locations.position
        val before = positionBefore
        val wasNear = endLocator != null || positions.size <= 3 || (here != null && before != null && here - before in 0..2)
        endLocator = locator
        if (heldProgress == null && swipeState != SwipeState.Dragging) ui.progression = 1.0
        if (!askedFinished && wasNear && ui.returnTo == null) {
            val book = app.library.books.value.firstOrNull { it.id == bookId } ?: return
            askedFinished = true
            if (book.status != ReadStatus.Finished) ui.askFinished = true
            offerNext(book)
        }
    }

    private fun updatePageCount(locator: org.readium.r2.shared.publication.Locator) {
        pageCountJob?.cancel()
        pageCountJob = lifecycleScope.launch {
            delay(60)
            val raw = runCatching { navigator.ask(PAGE_COUNT_JS) }.getOrNull() ?: return@launch
            val parts = raw.trim('"').split('|')
            val cur = parts.getOrNull(0)?.toIntOrNull() ?: return@launch
            val count = parts.getOrNull(1)?.toIntOrNull() ?: return@launch
            if (count <= 0) return@launch
            ui.chapterPage = cur.coerceIn(1, count)
            ui.chapterPages = count
            checkEnd(locator, cur, count)
            bookScreens(locator.href.toString().substringBefore('#'), cur.coerceIn(1, count), count)
            val key = "${locator.href}#$cur"
            val now = SystemClock.elapsedRealtime()
            if (key != lastPageKey) {
                if (lastPageAt > 0) {
                    val dt = now - lastPageAt
                    if (dt in 3_000L..180_000L) {
                        pageIntervals.addLast(dt)
                        while (pageIntervals.size > 20) pageIntervals.removeFirst()
                    }
                }
                lastPageKey = key
                lastPageAt = now
            }
            ui.minutesLeft = if (pageIntervals.size >= 3) {
                val sorted = pageIntervals.sorted()
                val median = sorted[sorted.size / 2]
                ((count - ui.chapterPage) * median / 60_000.0).let { kotlin.math.ceil(it).toInt() }
            } else {
                null
            }
        }
    }
    private var pdfMap: com.flerty.wikiflerty.data.convert.PdfPageMap? = null
    private var pendingLocator: org.readium.r2.shared.publication.Locator? = null
    private var saveTimer: Job? = null
    private var lastSave: Job? = null

    private var visible = false
    private var lastActivity = 0L
    private var lastPosition: Int? = null
    private var positions: List<Locator> = emptyList()
    private var pagesSinceTrack = 0
    private var askedFinished = false

    private var publication: Publication? = null
    private var lastTtsHighlight: Locator? = null
    private var lastTtsWord: Locator? = null
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private var pendingQuoteSave: Triple<QuoteDraft, QuoteLook, QuoteFormat>? = null
    private val storagePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val pending = pendingQuoteSave
        pendingQuoteSave = null
        if (granted && pending != null) saveQuote(pending.first, pending.second, pending.third)
        else if (!granted) Toast.makeText(this, tr("Нет доступа к галерее"), Toast.LENGTH_SHORT).show()
    }
    private var coverPath: String? = null
    private var pageSpan = 0.02
    private var bookmarkJob: Job? = null

    private val bookmarkActions by lazy {
        BookmarkActions(
            onToggle = ::toggleBookmark,
            onOpen = { mark ->
                ui.hideAll()
                rememberReturn()
                ChapterSplit.fix(PdfLocators.toText(mark.locator, pdfMap))?.let { veiled { aim(it); navigator.go(it, animated = false); resyncListening() } }
            },
            onDelete = { mark -> lifecycleScope.launch { app.bookmarks.delete(listOf(mark.id)) } },
            onRename = { mark -> ui.nameMark = mark },
            onName = { id, label -> app.appScope.launch { app.bookmarks.rename(id, label) } },
        )
    }

    private val quoteActions by lazy {
        QuoteActions(
            onShare = { draft, look, format -> shareQuote(draft, look, format) },
            onSave = { draft, look, format -> requestSaveQuote(draft, look, format) },
        )
    }

    private val ttsActions by lazy {
        TtsActions(
            onStart = { startListening() },
            onToggle = { app.readAloud.toggle() },
            onPrevious = { app.readAloud.previous() },
            onNext = { app.readAloud.next() },
            onStop = { app.readAloud.stop() },
            onSleep = { app.readAloud.setSleep(it) },
            onOpenSettings = { ui.sheet = ReaderSheet.Listen },
        )
    }

    private fun startListening(from: org.readium.r2.shared.publication.Locator? = null, fromText: String? = null) {
        val pub = publication ?: return
        if (!ReadingModes.allow(app, ReadingMode.Listen, bookId)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        lifecycleScope.launch {
            val start = from ?: visibleStart()
            val snippet = fromText ?: pageSnippet()
            ui.sheet = null
            ui.panelsVisible = false
            app.readAloud.start(pub, bookId, start, settings, snippet)
        }
    }

    private fun resourceOf(locator: org.readium.r2.shared.publication.Locator): String =
        android.net.Uri.decode(locator.href.toString().substringBefore('#').substringBefore('?')).trimStart('/')

    private suspend fun visibleElement(): org.readium.r2.shared.publication.Locator? {
        val current = navigator.currentLocator.value
        return runCatching { navigator.firstVisibleElementLocator() }.getOrNull()
            ?.takeIf { resourceOf(it) == resourceOf(current) }
    }

    private suspend fun visibleStart(fallback: org.readium.r2.shared.publication.Locator? = null): org.readium.r2.shared.publication.Locator {
        val current = navigator.currentLocator.value
        val visible = visibleElement()
        if (fallback != null && resourceOf(fallback) != resourceOf(current)) return fallback
        return visible ?: fallback ?: current
    }

    private suspend fun pageSnippet(): String? = runCatching {
        val web = currentWebView() as? android.webkit.WebView
        val raw = (if (web != null) {
            kotlinx.coroutines.withTimeoutOrNull(1500) {
                kotlinx.coroutines.suspendCancellableCoroutine<String?> { c ->
                    web.evaluateJavascript(PAGE_SNIPPET_JS) { r -> if (c.isActive) c.resume(r) }
                }
            }
        } else {
            navigator.ask(PAGE_SNIPPET_JS)
        }) ?: return@runCatching null
        if (raw == "null") return@runCatching null
        org.json.JSONArray("[$raw]").optString(0).takeIf { it.isNotBlank() && it != "null" }
    }.getOrNull()

    private var openedSession: ReaderSession? = null

    private val mySession: ReadAloudSession? get() = app.readAloud.session.value?.takeIf { it.bookId == bookId }

    private fun resyncListening(byTurn: Boolean = false) {
        val session = mySession ?: return
        if (!session.navigator.playback.value.playWhenReady) return
        if (byTurn) {
            manualTurnAt = android.os.SystemClock.uptimeMillis()
            if (!settings.ttsJump) return
        }
        lifecycleScope.launch {
            delay(350)
            val snippet = pageSnippet()
            app.readAloud.go(visibleStart(), snippet)
        }
    }
    private var bookTitle: String = ""
    private var rateBook by androidx.compose.runtime.mutableStateOf(false)
    private var bookAuthor: String = ""
    private val chat = AiChatState()

    private val aiBridge by lazy {
        AiBridge(
            manager = app.ai,
            chat = chat,
            onStart = ::startAi,
            onFollowUp = ::followUpAi,
            onStop = { chat.job?.cancel() },
            onRetry = ::retryAi,
            onModel = ::switchModel,
            onSaveDictionary = ::saveToDictionary,
            onSaveNote = ::saveAnswerAsNote,
            onChapter = ::startChapterAi,
            onQuote = ::findQuote,
            onRemember = ::rememberFact,
            heroes = heroBridge,
            history = historyBridge,
        )
    }

    private val historyStore by lazy { com.flerty.wikiflerty.data.AiHistoryStore(this) }
    private val historyState = HistoryState()

    private fun refreshHistory(select: String? = historyState.book) {
        lifecycleScope.launch {
            val (choices, records) = withContext(Dispatchers.IO) {
                val all = historyStore.books().map { it to historyStore.load(it) }.filter { it.second.isNotEmpty() }
                val titles = app.library.books.value.associate { it.id to it.title }
                val choices = all.sortedByDescending { it.second.first().updatedAt }
                    .map { com.flerty.wikiflerty.ui.BookChoice(it.first, titles[it.first], it.second.size) }
                val records = if (select == null) all.flatMap { it.second }.sortedByDescending { it.updatedAt }
                else all.firstOrNull { it.first == select }?.second.orEmpty()
                choices to records
            }
            historyState.book = select
            historyState.choices.clear()
            historyState.choices.addAll(choices)
            historyState.total = choices.sumOf { it.count }
            historyState.records.clear()
            historyState.records.addAll(records)
        }
    }

    private val historyBridge by lazy {
        HistoryBridge(
            state = historyState,
            onLoad = { refreshHistory(bookId) },
            onSelectBook = { refreshHistory(it) },
            onOpen = ::openRecord,
            onDelete = { r ->
                historyState.records.removeAll { it.id == r.id }
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) { historyStore.delete(r.bookId.ifBlank { bookId }, r.id) }
                    refreshHistory()
                }
            },
            onClear = {
                val target = historyState.book
                historyState.records.clear()
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        if (target == null) historyStore.books().forEach { historyStore.clear(it) } else historyStore.clear(target)
                    }
                    refreshHistory()
                }
            },
        )
    }

    private fun saveHistory() {
        val id = chat.recordId ?: return
        val messages = chat.bubbles.filter { it.fromUser || it.shown.isNotBlank() }.map { com.flerty.wikiflerty.data.AiMessage(it.fromUser, it.shown, it.sent) }
        if (messages.none { !it.fromUser }) return
        val record = com.flerty.wikiflerty.data.AiRecord(
            id = id,
            action = chat.action.id,
            fragment = chat.fragment,
            context = chat.context.take(16_000),
            locatorJson = chat.locator?.toJSON()?.toString(),
            createdAt = chat.createdAt,
            updatedAt = System.currentTimeMillis(),
            messages = messages,
        )
        val book = chat.bookId ?: bookId
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { historyStore.save(book, record) }
            refreshHistory()
        }
    }

    private fun openRecord(record: com.flerty.wikiflerty.data.AiRecord) {
        chat.job?.cancel()
        chat.bubbles.clear()
        chat.bubbles.addAll(record.messages.map { AiBubble(it.fromUser, it.shown, it.sent) })
        chat.action = AiAction.entries.firstOrNull { it.id == record.action } ?: AiAction.Explain
        chat.fragment = record.fragment
        chat.context = record.context
        chat.locator = record.locatorJson?.takeIf { record.bookId.isBlank() || record.bookId == bookId }?.let { runCatching { Locator.fromJSON(org.json.JSONObject(it)) }.getOrNull() }
        chat.recordId = record.id
        chat.bookId = record.bookId.ifBlank { bookId }
        chat.createdAt = record.createdAt
        chat.error = null
        chat.savedToDictionary = false
        chat.savedToNotes = false
        val provider = app.ai.current()
        chat.provider = provider
        chat.model = provider?.let { app.ai.settings.value.modelFor(it) }.orEmpty()
        if (provider == null) chat.error = tr("Подключи нейросеть, чтобы продолжить чат")
        ui.chatFromHistory = true
        ui.sheet = ReaderSheet.AiChat
    }

    private fun trimmedHistory(list: List<ChatMessage>, limit: Int = 30): List<ChatMessage> {
        if (list.size <= limit) return list
        val tail = list.drop(1).takeLast(limit - 1)
        val start = tail.indexOfFirst { !it.fromUser }
        return listOf(list.first()) + if (start > 0) tail.drop(start) else tail
    }

    private val heroStore by lazy { com.flerty.wikiflerty.data.HeroStore(this) }
    private val heroUi = HeroUiState()
    private var avatarFor: String? = null
    private var heroContext: String? = null

    private val avatarPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val id = avatarFor ?: return@registerForActivityResult
        avatarFor = null
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) { heroStore.setAvatar(bookId, id, uri) }
            if (ok) heroUi.avatarVersion++ else Toast.makeText(this@ReaderActivity, tr("Не удалось открыть картинку"), Toast.LENGTH_SHORT).show()
        }
    }

    private val voiceInput = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            ?: return@registerForActivityResult
        heroUi.input = (heroUi.input.trimEnd() + " " + text).trim()
    }

    private val heroBridge by lazy {
        HeroBridge(
            state = heroUi,
            author = { bookAuthor },
            avatarFile = { heroStore.avatar(bookId, it) },
            onFind = ::findHeroes,
            onOpen = ::openHero,
            onAdd = ::addHero,
            onRemove = ::removeHero,
            onAvatar = { hero ->
                avatarFor = hero.id
                runCatching { avatarPicker.launch("image/*") }
            },
            onSpoilers = { value ->
                app.ai.store.update { it.copy(noSpoilers = value) }
                heroUi.noSpoilers = value
            },
            onSend = ::sendHeroMessage,
            onStop = { heroUi.chat.job?.cancel() },
            onRetry = ::retryHero,
            onVoice = ::startVoice,
            onReset = { hero ->
                heroStore.clearChat(bookId, hero.id)
                if (heroUi.current?.id == hero.id) {
                    heroUi.chat.job?.cancel()
                    heroUi.chat.bubbles.clear()
                    heroUi.current = null
                }
            },
        )
    }

    private fun loadHeroes(id: String) {
        heroUi.heroes.clear()
        heroUi.heroes.addAll(heroStore.load(id))
        heroUi.searched = heroUi.heroes.any { !it.custom }
        heroUi.noSpoilers = app.ai.settings.value.noSpoilers
    }

    private fun findHeroes() {
        if (heroUi.loading) return
        val provider = app.ai.current()
        if (provider == null) {
            heroUi.error = tr("Подключи нейросеть, чтобы найти героев")
            return
        }
        heroUi.loading = true
        heroUi.error = null
        lifecycleScope.launch {
            try {
                val text = bookTextSoFar(60_000, whole = !heroUi.noSpoilers)
                if (text.isBlank()) throw AiException(tr("Не удалось прочитать текст книги"))
                val model = app.ai.settings.value.modelFor(provider)
                val answer = StringBuilder()
                app.ai.chat(
                    provider,
                    model,
                    tr("Ты помогаешь читателю разобраться в книге. Отвечай только JSON."),
                    listOf(ChatMessage(true, AiPrompts.heroesPrompt(text))),
                ).collect { answer.append(it) }
                val found = com.flerty.wikiflerty.data.HeroStore.parse(answer.toString())
                if (found.isEmpty()) throw AiException(tr("ИИ не нашёл героев. Попробуй ещё раз или добавь героя вручную."))
                val custom = heroUi.heroes.filter { it.custom }
                val known = heroUi.heroes.filter { !it.custom }.associateBy { it.name.lowercase() }
                val merged = found.map { known[it.name.lowercase()] ?: it } + custom.filter { c -> found.none { it.name.equals(c.name, true) } }
                heroUi.heroes.clear()
                heroUi.heroes.addAll(merged)
                heroStore.save(bookId, merged)
                heroUi.searched = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                heroUi.error = e.message ?: tr("Не удалось найти героев")
                heroUi.searched = true
            } finally {
                heroUi.loading = false
            }
        }
    }

    private fun addHero(name: String) {
        if (heroUi.heroes.any { it.name.equals(name, true) }) return
        heroUi.heroes.add(com.flerty.wikiflerty.data.Hero(java.util.UUID.randomUUID().toString(), name, "", custom = true))
        heroStore.save(bookId, heroUi.heroes.toList())
    }

    private fun removeHero(hero: com.flerty.wikiflerty.data.Hero) {
        heroUi.heroes.removeAll { it.id == hero.id }
        heroStore.save(bookId, heroUi.heroes.toList())
        heroStore.removeAvatar(bookId, hero.id)
        heroUi.avatarVersion++
    }

    private fun openHero(hero: com.flerty.wikiflerty.data.Hero) {
        val hc = heroUi.chat
        hc.job?.cancel()
        hc.bubbles.clear()
        hc.error = null
        heroUi.input = ""
        heroUi.current = hero
        heroContext = null
        heroUi.place = ui.chapter?.takeIf { it.isNotBlank() }?.let { tr("до «{0}»", it.take(28)) } ?: tr("до {0}%", (ui.progression * 100).roundToInt())
        ui.sheet = ReaderSheet.HeroChat
        val provider = app.ai.current()
        if (provider == null) {
            hc.error = tr("Подключи нейросеть в настройках ИИ")
            return
        }
        hc.provider = provider
        hc.model = app.ai.settings.value.modelFor(provider)
        val saved = heroStore.loadChat(bookId, hero.id)
        if (saved.any { !it.fromUser && it.shown.isNotBlank() }) {
            hc.bubbles.addAll(saved.map { AiBubble(it.fromUser, it.shown, it.sent) })
            return
        }
        hc.bubbles.add(AiBubble(fromUser = true, shown = "", sent = tr("Поздоровайся со мной в своей манере — коротко, в 1–3 предложениях — и спроси, о чём я хочу поговорить.")))
        sendHero()
    }

    private fun sendHeroMessage(text: String) {
        val hc = heroUi.chat
        if (hc.streaming || hc.provider == null || text.isBlank()) return
        hc.bubbles.add(AiBubble(fromUser = true, shown = text, sent = text))
        sendHero()
    }

    private fun retryHero() {
        val hc = heroUi.chat
        if (hc.streaming) return
        if (hc.bubbles.lastOrNull()?.fromUser == false) hc.bubbles.removeAt(hc.bubbles.lastIndex)
        if (hc.bubbles.isNotEmpty()) sendHero()
    }

    private fun sendHero() {
        val hero = heroUi.current ?: return
        val hc = heroUi.chat
        val provider = hc.provider ?: return
        hc.error = null
        val history = trimmedHistory(hc.bubbles.map { ChatMessage(it.fromUser, it.sent) })
        hc.bubbles.add(AiBubble(fromUser = false, shown = "", sent = ""))
        hc.streaming = true
        hc.job = lifecycleScope.launch {
            val answer = StringBuilder()
            try {
                val text = heroContext ?: bookTextSoFar(if (heroUi.noSpoilers) 40_000 else 16_000).also { heroContext = it }
                val system = AiPrompts.hero(
                    hero.name,
                    hero.role,
                    bookTitle,
                    bookAuthor,
                    hero.id == com.flerty.wikiflerty.data.Hero.AUTHOR_ID,
                    heroUi.noSpoilers,
                    text,
                )
                app.ai.chat(provider, hc.model, system, history).collect { piece ->
                    answer.append(piece)
                    val t = answer.toString()
                    if (hc.bubbles.isNotEmpty()) hc.bubbles[hc.bubbles.lastIndex] = AiBubble(false, t, t)
                }
                if (answer.isEmpty()) throw AiException(tr("Модель вернула пустой ответ. Попробуй другую модель."))
            } catch (e: CancellationException) {
                if (answer.isEmpty()) dropEmpty(hc)
                throw e
            } catch (e: Exception) {
                if (answer.isEmpty()) dropEmpty(hc)
                hc.error = e.message ?: tr("Не удалось получить ответ")
            } finally {
                hc.streaming = false
                if (answer.isNotEmpty()) {
                    val messages = hc.bubbles.filter { it.fromUser || it.shown.isNotBlank() }
                        .map { com.flerty.wikiflerty.data.AiMessage(it.fromUser, it.shown, it.sent) }
                    val book = bookId
                    val heroId = hero.id
                    app.appScope.launch(Dispatchers.IO) { heroStore.saveChat(book, heroId, messages) }
                }
            }
        }
    }

    private fun dropEmpty(state: AiChatState) {
        val last = state.bubbles.lastOrNull()
        if (last != null && !last.fromUser && last.shown.isEmpty()) state.bubbles.removeAt(state.bubbles.lastIndex)
    }

    private fun startVoice() {
        val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, tr("Говори"))
        try {
            voiceInput.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, tr("Голосовой ввод на телефоне недоступен"), Toast.LENGTH_SHORT).show()
        }
    }

    private suspend fun bookTextSoFar(maxChars: Int, whole: Boolean = false): String = withContext(Dispatchers.IO) {
        val pub = publication ?: return@withContext ""
        val locator = navigator.currentLocator.value
        val href = locator.href.toString().substringBefore('#')
        val order = pub.readingOrder
        val found = order.indexOfFirst { it.url().toString().substringBefore('#') == href }
        val idx = if (found < 0) order.lastIndex else found
        val end = if (whole) order.lastIndex else idx
        val parts = ArrayList<String>()
        for (i in 0..end) {
            val res = pub.get(order[i]) ?: continue
            val bytes = runCatching { res.read().getOrNull() }.getOrNull()
            runCatching { res.close() }
            val html = bytes?.toString(Charsets.UTF_8) ?: continue
            var text = htmlToText(html)
            if (!whole && i == idx) {
                val p = (locator.locations.progression ?: 1.0).coerceIn(0.0, 1.0)
                text = text.take((text.length * p).toInt() + 400)
            }
            if (text.isNotBlank()) parts += text
        }
        val all = parts.joinToString("\n\n").replace(Regex("\\n{3,}"), "\n\n")
        if (all.length <= maxChars) all else all.take(maxChars / 5) + "\n\n[…]\n\n" + all.takeLast(maxChars * 4 / 5)
    }

    private suspend fun bookTextTail(maxChars: Int): String = withContext(Dispatchers.IO) {
        val pub = publication ?: return@withContext ""
        val locator = navigator.currentLocator.value
        val href = locator.href.toString().substringBefore('#')
        val order = pub.readingOrder
        val idx = order.indexOfFirst { it.url().toString().substringBefore('#') == href }.takeIf { it >= 0 } ?: return@withContext ""
        val parts = ArrayList<String>()
        var total = 0
        var i = idx
        while (i >= 0 && total < maxChars) {
            val res = pub.get(order[i])
            val bytes = res?.let { r -> runCatching { r.read().getOrNull() }.getOrNull().also { runCatching { r.close() } } }
            var text = bytes?.toString(Charsets.UTF_8)?.let(::htmlToText).orEmpty()
            if (i == idx) {
                val p = (locator.locations.progression ?: 1.0).coerceIn(0.0, 1.0)
                text = text.take((text.length * p).toInt() + 200)
            }
            if (text.isNotBlank()) {
                parts.add(0, text)
                total += text.length
            }
            i--
        }
        parts.joinToString("\n\n").takeLast(maxChars)
    }

    private fun saveReturnText() {
        if (!::navigator.isInitialized || bookId.isEmpty()) return
        if (!com.flerty.wikiflerty.system.ReturnNotify.enabled(this) || app.ai.current() == null) return
        val id = bookId
        app.appScope.launch {
            val text = runCatching { bookTextTail(7000) }.getOrNull().orEmpty()
            if (text.isNotBlank()) com.flerty.wikiflerty.system.ReturnNotify.saveText(app, id, text)
        }
    }

    private fun htmlToText(html: String): String {
        val start = html.indexOf("<body", ignoreCase = true)
        val body = if (start >= 0) html.substring(html.indexOf('>', start) + 1) else html
        val cleaned = body.replace(Regex("(?is)<(script|style)[^>]*>.*?</(script|style)>"), " ")
        return android.text.Html.fromHtml(cleaned, android.text.Html.FROM_HTML_MODE_COMPACT).toString()
            .replace('\uFFFC', ' ')
            .replace(Regex("[ \\t]+"), " ")
            .trim()
    }

    private val selectionCallback = object : ActionMode.Callback {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            actionMode = mode
            menu.clear()
            refreshSelection()
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            menu.clear()
            refreshSelection()
            return true
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean = false

        override fun onDestroyActionMode(mode: ActionMode) {
            actionMode = null
            ui.selection = null
        }
    }

    private fun refreshSelection() {
        if (carrying > android.os.SystemClock.uptimeMillis()) return
        selectionJob?.cancel()
        selectionJob = lifecycleScope.launch {
            val selection = navigator.currentSelection() ?: return@launch
            val text = selection.locator.text.highlight?.trim().orEmpty()
            if (text.isEmpty()) return@launch
            val pageLocation = IntArray(2).also { navigator.publicationView.getLocationInWindow(it) }
            val rootLocation = IntArray(2).also { findViewById<View>(R.id.reader_root).getLocationInWindow(it) }
            val offsetY = (pageLocation[1] - rootLocation[1]).toFloat()
            val rect = selection.rect
            val seen = runCatching { navigator.ask("window.__wfSel && window.__wfSel.box ? window.__wfSel.box() : \"\"") }.getOrNull()
                ?.trim()?.removeSurrounding("\"")?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 2 }
            if (ui.panelsVisible || ui.sheet != null) ui.hideAll()
            updatePageOffset()
            val prior = carried?.takeIf { it.locator.href.toString().substringBefore('#') != selection.locator.href.toString().substringBefore('#') }
            if (prior != null) carriedLive = true
            ui.selection = SelectionInfo(
                locator = selection.locator,
                text = if (prior != null) prior.text.trimEnd() + " " + text else text,
                top = seen?.let { it[0] + pageOffset[1] } ?: ((rect?.top ?: 200f) + offsetY),
                bottom = seen?.let { it[1] + pageOffset[1] } ?: ((rect?.bottom ?: 240f) + offsetY),
                part = text,
                before = prior,
            )
        }
    }

    private val selectionScript by lazy {
        val accent = selectionAccent()
        TextSelection.script(
            "rgb(${android.graphics.Color.red(accent)}, ${android.graphics.Color.green(accent)}, ${android.graphics.Color.blue(accent)})",
        ) + "\n;window.__wfSelReady=1;"
    }

    @Volatile private var bootScript: String = ""

    private fun userFontsJs(): String {
        val css = UserFonts.css(this, "__ORIGIN__")
        return "(function(){var id='wf-user-fonts';var o=document.getElementById(id);if(o)o.remove();var c=${org.json.JSONObject.quote(css)};if(!c)return;" +
            "var s=document.createElement('style');s.id=id;s.textContent=c.split('__ORIGIN__').join(location.origin);(document.head||document.documentElement).appendChild(s);})();"
    }

    private fun injectUserFonts() {
        if (!::bookArea.isInitialized) return
        val js = userFontsJs()
        fun walk(v: View) {
            if (v is android.webkit.WebView) {
                runCatching { v.evaluateJavascript(js, null) }
                return
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(bookArea)
    }

    private fun refreshBoot() {
        bootScript = runCatching {
            userFontsJs() + "\n;" + selectionScript + "\n;" + DualTranslate.SCRIPT + "\n;window.__wfBionic && window.__wfBionic(${settings.bionic});\n" + kitCall() + ";\n" + pageBgCall() + ";\n" + peopleJs()
        }.getOrDefault("")
    }

    private var pageOffset = floatArrayOf(0f, 0f)
    private val jsQueue = kotlinx.coroutines.channels.Channel<Pair<Boolean, String>>(kotlinx.coroutines.channels.Channel.UNLIMITED)

    private fun currentWebView(): View? {
        var best: View? = null
        var bestArea = 0
        val rect = android.graphics.Rect()
        fun walk(v: View) {
            if (v is android.webkit.WebView && v.isShown && v.getGlobalVisibleRect(rect)) {
                val area = rect.width() * rect.height()
                if (area > bestArea) {
                    bestArea = area
                    best = v
                }
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(navigator.publicationView)
        return best
    }

    private fun updatePageOffset() {
        val page = IntArray(2).also { (currentWebView() ?: navigator.publicationView).getLocationInWindow(it) }
        val root = IntArray(2).also { findViewById<View>(R.id.reader_root).getLocationInWindow(it) }
        pageOffset = floatArrayOf((page[0] - root[0]).toFloat(), (page[1] - root[1]).toFloat())
    }

    private fun onHandles(data: String) {
        if (data.isEmpty() || !::navigator.isInitialized) {
            ui.handles = null
            chapterEnd = false
            if (carriedLive) {
                carried = null
                carriedLive = false
            }
            return
        }
        val json = runCatching { org.json.JSONObject(data) }.getOrNull() ?: return
        updatePageOffset()
        fun point(key: String) = json.optJSONArray(key)?.let {
            androidx.compose.ui.geometry.Offset(it.getDouble(0).toFloat() + pageOffset[0], it.getDouble(1).toFloat() + pageOffset[1])
        }
        val n = json.optInt("n", 0)
        if (studio) {
            StudioProbe.end = point("e")?.let { floatArrayOf(it.x, it.y) }
            android.util.Log.i("WFStudio", "handles $data off=${pageOffset[0]},${pageOffset[1]}")
        }
        chapterEnd = n == 2 && nextHref() != null
        ui.handles = SelectionHandles(point("s"), point("e"), n == 1 || chapterEnd)
    }

    private var chapterEnd = false
    private var carried: SelectionInfo? = null
    private var carriedLive = false
    private var carryHref: String? = null
    private var carryUntil = 0L

    private fun nextHref(): String? {
        val pub = publication ?: return null
        val href = navigator.currentLocator.value.href.toString().substringBefore('#')
        val order = pub.readingOrder
        val i = order.indexOfFirst { it.url().toString().substringBefore('#') == href }
        if (i < 0 || i >= order.lastIndex) return null
        return order[i + 1].url().toString().substringBefore('#')
    }

    private var movesJob: Job? = null

    private fun selectionMoves(limit: Long) {
        ui.selectionMoves = true
        movesJob?.cancel()
        movesJob = lifecycleScope.launch {
            kotlinx.coroutines.withTimeoutOrNull(limit) { androidx.compose.runtime.snapshotFlow { ui.handles != null || ui.selection != null }.first { it } }
            ui.selectionMoves = false
        }
    }

    private fun carryAcross() {
        val selection = ui.selection ?: return
        val next = nextHref() ?: return
        carried = selection.copy(before = null)
        carriedLive = false
        carryHref = next
        carryUntil = android.os.SystemClock.uptimeMillis() + 5000
        selectionJob?.cancel()
        ui.selection = null
        ui.handles = null
        selectionMoves(5_500)
        lifecycleScope.launch {
            delay(com.flerty.wikiflerty.ui.Motion.ms(CARRY_FADE).toLong() + 40)
            if (!settings.scroll && settings.animation != PageAnimation.None) turnPre = { endSelection() } else endSelection()
            manualTurn(forward = true)
        }
    }

    private fun landCarry(href: String) {
        val want = carryHref ?: return
        if (href.substringBefore('#') != want || android.os.SystemClock.uptimeMillis() > carryUntil) {
            if (android.os.SystemClock.uptimeMillis() > carryUntil) { carryHref = null; carried = null }
            return
        }
        carryHref = null
        lifecycleScope.launch {
            for (wait in longArrayOf(260L, 260L, 400L, 600L, 900L)) {
                delay(wait)
                val ok = runCatching { navigator.ask("window.__wfSel && window.__wfSel.head ? window.__wfSel.head() : false") }.getOrNull()
                if (ok?.contains("true") == true) return@launch
            }
            carried = null
        }
    }

    private var carrying = 0L

    private fun selectionNextPage() {
        if (chapterEnd) {
            carryAcross()
            return
        }
        selectionJob?.cancel()
        ui.selection = null
        ui.handles = null
        selectionMoves(3_500)
        lifecycleScope.launch {
            val smooth = !settings.scroll && settings.animation != PageAnimation.None && !StudioFlags.carryOld
            if (smooth) carrying = android.os.SystemClock.uptimeMillis() + 2500
            delay(com.flerty.wikiflerty.ui.Motion.ms(CARRY_FADE).toLong() + 40)
            val lift: suspend () -> Boolean = {
                runCatching { navigator.ask("window.__wfSel && window.__wfSel.carry ? window.__wfSel.carry($smooth) : false") }.getOrNull()?.contains("true") == true
            }
            if (!smooth && !lift()) return@launch
            if (studio) android.util.Log.i("WFStudio", "carry start sx=" + runCatching { navigator.ask("document.scrollingElement.scrollLeft") }.getOrNull())
            if (studio) runCatching { navigator.ask(TRACE_JS) }
            if (smooth) {
                turnPre = { lift() }
                turnDone = {
                    val wentAt = lastGoAt
                    lifecycleScope.launch {
                        val wait = 280L - (android.os.SystemClock.uptimeMillis() - wentAt)
                        if (wait > 0) delay(wait)
                        for (i in 0 until 6) {
                            val landed = runCatching { navigator.ask("window.__wfSel && window.__wfSel.land ? window.__wfSel.land(true) : false") }.getOrNull()
                            if (studio) android.util.Log.i("WFStudio", "carry land=$landed sx=" + runCatching { navigator.ask("document.scrollingElement.scrollLeft") }.getOrNull())
                            if (landed?.contains("true") == true) break
                            delay(60)
                        }
                        runCatching { navigator.ask("window.__wfSel && window.__wfSel.settle ? window.__wfSel.settle() : false") }
                        if (studio) android.util.Log.i("WFStudio", "carry done sx=" + runCatching { navigator.ask("document.scrollingElement.scrollLeft") }.getOrNull())
                        if (studio) android.util.Log.i("WFStudio", "carry trace " + runCatching { navigator.ask("JSON.stringify(window.__wfTrace||[])") }.getOrNull())
                        carrying = 0L
                        refreshSelection()
                    }
                }
                cleanCapture = true
                manualTurn(forward = true)
                return@launch
            }
            kotlinx.coroutines.delay(60)
            manualTurn(forward = true)
            if (studio) {
                delay(900)
                android.util.Log.i("WFStudio", "carry old sx=" + runCatching { navigator.ask("document.scrollingElement.scrollLeft") }.getOrNull())
                android.util.Log.i("WFStudio", "carry trace " + runCatching { navigator.ask("JSON.stringify(window.__wfTrace||[])") }.getOrNull())
            }
        }
    }

    private var turnPre: (suspend () -> Unit)? = null
    private var turnHold: ((() -> Unit) -> Unit)? = null
    private var turnDone: (() -> Unit)? = null

    private fun holdTurn(start: () -> Unit) {
        val hold = turnHold
        turnHold = null
        if (hold == null) start() else hold(start)
    }

    private fun turnFinished() {
        val done = turnDone
        turnDone = null
        done?.invoke()
    }

    private fun onHandleDrag(phase: Int, start: Boolean, x: Float, y: Float) {
        val k = resources.displayMetrics.density
        val cx = (x - pageOffset[0]) / k
        val cy = (y - pageOffset[1]) / k
        when (phase) {
            0 -> jsQueue.trySend(false to "window.__wfSel && window.__wfSel.grab('${if (start) "start" else "end"}', $cx, $cy)")
            1 -> jsQueue.trySend(true to "window.__wfSel && window.__wfSel.drag($cx, $cy)")
            else -> jsQueue.trySend(false to "window.__wfSel && window.__wfSel.release()")
        }
    }

    private suspend fun org.readium.r2.navigator.epub.EpubNavigatorFragment.ask(script: String, limit: Long = 20_000): String? {
        val page = this
        val answer = lifecycleScope.async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { runCatching { page.evaluateJavascript(script) }.getOrNull() }
        return kotlinx.coroutines.withTimeoutOrNull(limit) { answer.await() }
    }

    private fun startJsQueue() {
        lifecycleScope.launch {
            for (first in jsQueue) {
                var item = first
                while (item.first) {
                    val next = jsQueue.tryReceive().getOrNull() ?: break
                    if (next.first) {
                        item = next
                    } else {
                        runCatching { navigator.ask(item.second, 4_000) }
                        item = next
                    }
                }
                runCatching { navigator.ask(item.second, 4_000) }
            }
        }
    }

    private fun onSelectionEvent(type: String) {
        if (carrying > android.os.SystemClock.uptimeMillis() && (type == "start" || type == "drag" || type == "done" || type == "clear")) {
            ui.selection = null
            return
        }
        when (type) {
            "start" -> {
                navigator.publicationView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                selectionJob?.cancel()
                ui.selection = null
            }
            "drag" -> {
                selectionJob?.cancel()
                ui.selection = null
            }
            "done" -> refreshSelection()
            "clear" -> {
                selectionJob?.cancel()
                ui.selection = null
                ui.handles = null
            }
            "sel-turn:1", "sel-turn:-1" -> {
                val forward = type.endsWith(":1")
                navigator.publicationView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                go(forward, animated = false)
                navigator.publicationView.postDelayed({
                    jsQueue.trySend(false to "window.__wfSel && window.__wfSel.turned && window.__wfSel.turned()")
                }, 90)
            }
            "auto-end" -> onAutoEnd()
            "feed-next" -> {
                ui.feedPull = null
                feedJump(true)
            }
            "feed-prev" -> {
                ui.feedPull = null
                feedJump(false)
            }
            else -> when {
                type.startsWith("flagstyle:w:") -> Unit
                type.startsWith("flagstyle:") -> {
                    app.feedback.play(FeedbackSound.Open)
                    ui.flagStyle = true
                }
                type.startsWith("person:w:") -> {
                    app.feedback.play(FeedbackSound.Open)
                    showWord(type.removePrefix("person:w:"))
                }
                type.startsWith("person:") -> {
                    app.feedback.play(FeedbackSound.Open)
                    showPerson(type.removePrefix("person:"))
                }
                type.startsWith("feed:") -> onFeedPull(type.removePrefix("feed:"))
                type.startsWith("image:") -> openImage(type.removePrefix("image:"))
                type.startsWith("dual:") -> type.removePrefix("dual:").toIntOrNull()?.let(::dualOne)
            }
        }
    }

    private var peopleNow: List<com.flerty.wikiflerty.data.BookCharacter> = emptyList()
    private var wordsNow: List<com.flerty.wikiflerty.data.DictionaryEntry> = emptyList()
    private var lastMarkWords: Boolean? = null

    private var peopleSeen: Triple<Any, Any, String?>? = null
    private var peopleText = ""

    @Synchronized
    private fun peopleJs(): String {
        val words = wordsShown()
        val key = Triple<Any, Any, String?>(peopleNow, words, TextSelection.flagColor)
        val seen = peopleSeen
        if (seen == null || seen.first !== key.first || seen.second !== key.second || seen.third != key.third) {
            peopleText = TextSelection.peopleCall(peopleNow, words)
            peopleSeen = key
        }
        return peopleText
    }

    private fun wordsShown(): List<com.flerty.wikiflerty.data.DictionaryEntry> = if (settings.markWords) wordsNow else emptyList()

    private fun showWord(id: String) {
        val entry = wordsNow.firstOrNull { it.id == id } ?: return
        ui.panelsVisible = false
        ui.footnote = null
        ui.translate = null
        ui.person = null
        ui.word = entry
    }

    private var translateJob: Job? = null
    private var translateLocator: org.readium.r2.shared.publication.Locator? = null

    private fun cleanWord(text: String): String =
        text.replace(Regex("\\s+"), " ").trim().trim('.', ',', '!', '?', ':', ';', '«', '»', '"', '“', '”', '(', ')', '—', '-', '…')

    private fun startTranslate(text: String, locator: org.readium.r2.shared.publication.Locator?, word: Boolean, target: String = settings.translateTo) {
        val clean = if (word) cleanWord(text).take(120) else text.trim()
        if (clean.isBlank()) return
        translateJob?.cancel()
        translateLocator = locator
        ui.footnote = null
        ui.person = null
        ui.panelsVisible = false
        val known = word && app.dictionary.entries.value.any { it.word.equals(clean, ignoreCase = true) }
        ui.translate = TranslateInfo(clean, target, word, saved = known)
        translateJob = lifecycleScope.launch {
            val result = runCatching { if (word) Translator.define(clean, target) else Translator.translate(clean, target) }
            val current = ui.translate?.takeIf { it.text == clean && it.target == target } ?: return@launch
            result.onSuccess { r ->
                ui.translate = current.copy(loading = false, result = r, error = null)
            }.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException) throw e
                ui.translate = current.copy(loading = false, error = tr("Нет связи с переводчиком"))
            }
        }
    }

    private fun saveTranslation() {
        val info = ui.translate ?: return
        val result = info.result ?: return
        if (info.saved || (info.word && result.empty)) return
        ui.translate = info.copy(saved = true)
        val locator = translateLocator
        val word = if (info.word) info.text else info.text.take(300)
        app.appScope.launch {
            app.dictionary.add(word, result.card(), locator?.let { contextAround(it) }.orEmpty().take(400), bookId, bookTitle, locator)
        }
        app.feedback.play(FeedbackSound.Add)
    }

    private val translateActions by lazy {
        TranslateActions(
            onTarget = { code ->
                val info = ui.translate
                app.readerSettings.update { it.copy(translateTo = code) }
                if (info != null) startTranslate(info.text, translateLocator, info.word, code)
            },
            onSave = { saveTranslation() },
            onRetry = { ui.translate?.let { startTranslate(it.text, translateLocator, it.word, it.target) } },
            onCopy = {
                ui.translate?.result?.let { r ->
                    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("WikiFlerty", r.text))
                    Toast.makeText(this, tr("Скопировано"), Toast.LENGTH_SHORT).show()
                }
            },
            onClose = {
                translateJob?.cancel()
                ui.translate = null
            },
        )
    }

    private fun showPerson(id: String) {
        val person = peopleNow.firstOrNull { it.id == id } ?: return
        ui.panelsVisible = false
        ui.footnote = null
        ui.translate = null
        ui.word = null
        ui.person = person
        app.feedback.play(FeedbackSound.Open)
    }

    private fun applyPeople() {
        if (!::navigator.isInitialized) return
        refreshBoot()
        val call = peopleJs()
        lifecycleScope.launch { runCatching { navigator.ask(call) } }
    }

    private val peopleActions by lazy {
        PeopleActions(
            onSave = { draft ->
                lifecycleScope.launch {
                    val saved = app.characters.save(bookId, draft.id, draft.name, draft.note)
                    if (ui.person?.id == saved.id) ui.person = saved
                    if (ui.sheet == ReaderSheet.People) ui.peopleFocus = saved.id

                }
            },
            onDelete = { id ->
                lifecycleScope.launch {
                    app.characters.delete(listOf(id))
                    if (ui.person?.id == id) ui.person = null
                }
            },
            onUpdate = { changed ->
                lifecycleScope.launch {
                    app.characters.edit(changed.id) { changed }
                }
            },
            onAvatar = { id, uri ->
                lifecycleScope.launch {
                    if (uri == null) app.characters.removeAvatar(id) else app.characters.setAvatar(id, uri)
                }
            },
            onAi = { id -> fillPerson(id) },
        )
    }

    private fun fillPerson(id: String) {
        if (ui.personAi != null) return
        val person = peopleNow.firstOrNull { it.id == id } ?: return
        val provider = app.ai.current()
        if (provider == null) {
            ui.personAiError = tr("Подключи нейросеть в настройках ИИ")
            return
        }
        ui.personAi = id
        ui.personAiError = null
        lifecycleScope.launch {
            try {
                val text = bookTextSoFar(3_000_000)
                val passages = withContext(Dispatchers.Default) { PersonPassages.pick(text, person.name) }
                if (passages.isBlank()) throw AiException(tr("В прочитанном «{0}» пока не встречается", person.name))
                val model = app.ai.settings.value.modelFor(provider)
                val answer = StringBuilder()
                app.ai.chat(
                    provider,
                    model,
                    tr("Ты помогаешь читателю вести досье на персонажей книги. Отвечай только JSON."),
                    listOf(ChatMessage(true, AiPrompts.characterProfile(person.name, bookTitle, bookAuthor, passages))),
                ).collect { answer.append(it) }
                val found = PersonPassages.parse(answer.toString()) ?: throw AiException(tr("ИИ ответил не по форме. Попробуй ещё раз"))
                val refresh = person.filled >= 4
                app.characters.edit(id) { c ->
                    fun merge(mine: String, theirs: String) = if (theirs.isNotBlank() && (refresh || mine.isBlank())) theirs else mine
                    c.copy(
                        role = c.role.ifBlank { found.role },
                        note = merge(c.note, found.who),
                        looks = merge(c.looks, found.looks),
                        ties = merge(c.ties, found.ties),
                        fate = merge(c.fate, found.fate),
                        quotes = (c.quotes + found.quotes).distinctBy { it.lowercase() }.take(12),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ui.personAiError = e.message ?: tr("Не удалось заполнить профиль")
            } finally {
                ui.personAi = null
            }
        }
    }

    private fun seekTo(fraction: Double) {
        val f = fraction.coerceIn(0.0, 1.0)
        lifecycleScope.launch {
            val target = if (positions.isNotEmpty()) {
                positions[(f * (positions.size - 1)).roundToInt().coerceIn(0, positions.size - 1)]
            } else {
                app.readerSession?.publication?.locateProgression(f)
            } ?: return@launch
            endSelection()
            rememberReturn()
            veiled {
                aim(target)
                navigator.go(target, animated = false)
                resyncListening()
            }
        }
    }

    private fun endSelection() {
        selectionJob?.cancel()
        ui.selection = null
        ui.handles = null
        actionMode?.finish()
        navigator.clearSelection()
    }

    private val noteActions by lazy {
        NoteActions(
            onSave = { draft ->
                lifecycleScope.launch {
                    val id = draft.id
                    if (id == null) {
                        val locator = draft.locator ?: return@launch
                        app.notes.create(bookId, locator, draft.text, draft.note, draft.color, ui.chapter)
                    } else {
                        app.notes.edit(id, draft.note, draft.color)
                    }
                    app.readerSettings.update { it.copy(markerColor = draft.color) }
                    ui.sheet = if (draft.fromList) ReaderSheet.Notes else null
                    ui.editor = null
                }
            },
            onDelete = { id ->
                lifecycleScope.launch {
                    app.notes.delete(id)
                    ui.sheet = if (ui.editor?.fromList == true) ReaderSheet.Notes else null
                    ui.editor = null
                    Toast.makeText(this@ReaderActivity, tr("Заметка удалена"), Toast.LENGTH_SHORT).show()
                }
            },
            onGoTo = { note ->
                ui.hideAll()
                rememberReturn()
                ChapterSplit.fix(PdfLocators.toText(note.locator, pdfMap))?.let { veiled { aim(it); navigator.go(it, animated = false) } }
            },
            onSelectionNote = {
                val selection = ui.selection
                if (selection != null) {
                    endSelection()
                    selection.before?.let { b -> lifecycleScope.launch { app.notes.create(bookId, b.locator, b.part, "", settings.markerColor, chapterFor(b.locator.href.toString(), b.locator.locations.totalProgression) ?: ui.chapter) } }
                    ui.openEditor(
                        NoteDraft(null, selection.locator, selection.text, "", settings.markerColor, fromList = false),
                    )
                }
            },
            onSelectionMarker = { color ->
                val selection = ui.selection
                if (selection != null) {
                    endSelection()
                    lifecycleScope.launch {
                        selection.before?.let { b -> app.notes.create(bookId, b.locator, b.part, "", color, chapterFor(b.locator.href.toString(), b.locator.locations.totalProgression) ?: ui.chapter) }
                        app.notes.create(bookId, selection.locator, selection.part, "", color, ui.chapter)
                        if (color != settings.markerColor) app.readerSettings.update { it.copy(markerColor = color) }
                    }
                }
            },
            onSelectionCopy = {
                val selection = ui.selection
                if (selection != null) {
                    val clipboard = getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("WikiFlerty", selection.text))
                    endSelection()
                    Toast.makeText(this, tr("Скопировано"), Toast.LENGTH_SHORT).show()
                }
            },
            onSelectionAi = {
                val selection = ui.selection
                if (selection != null) {
                    chat.job?.cancel()
                    chat.fragment = selection.text
                    chat.locator = selection.locator
                    chat.context = contextAround(selection.locator)
                    endSelection()
                    ui.panelsVisible = false
                    ui.sheet = ReaderSheet.AiMenu
                }
            },
            onSelectionClose = { endSelection() },
            onSelectionTranslate = {
                val selection = ui.selection
                if (selection != null) {
                    endSelection()
                    startTranslate(selection.text, selection.locator, word = false)
                }
            },
            onSelectionDictionary = {
                val selection = ui.selection
                if (selection != null) {
                    endSelection()
                    startTranslate(selection.text, selection.locator, word = true)
                }
            },
            onSelectionPerson = {
                val selection = ui.selection
                if (selection != null) {
                    val name = selection.text.replace(Regex("\\s+"), " ").trim().trim('.', ',', '!', '?', ':', ';', '«', '»', '"', '—', '-').take(80)
                    endSelection()
                    val known = peopleNow.firstOrNull { it.knownAs(name) }
                    ui.panelsVisible = false
                    ui.person = null
                    if (known != null) {
                        ui.personDraft = PersonDraft(known.id, known.name, known.note)
                    } else if (name.isNotBlank()) {
                        lifecycleScope.launch {
                            val saved = app.characters.save(bookId, null, name, "")
                            val used = peopleNow.map { it.color }.toSet() + settings.heroFlag
                            val suggest = settings.noteColors.firstOrNull { it !in used } ?: 0L
                            if (suggest != 0L) app.characters.edit(saved.id) { it.copy(color = suggest) }
                            ui.flagFor = saved.id
                        }
                    }
                }
            },
            onSelectionListen = {
                val selection = ui.selection
                val audioBook = app.audiobooks.forBook(bookId)?.takeIf { app.audioSync.has(it.id) }
                lifecycleScope.launch {
                val audioMs = if (selection != null && audioBook != null) withContext(Dispatchers.Default) { app.audioSync.msFor(audioBook.id, selection.locator) } else null
                if (selection != null && audioBook != null && audioMs != null && mySession == null) {
                    endSelection()
                    if (ReadingModes.allow(app, ReadingMode.Audio, bookId)) {
                        app.audio.open(audioBook.id, play = false)
                        app.audio.seekGlobal(audioMs)
                        app.audio.play()
                        manualTurnAt = 0L
                    }
                } else if (selection != null) {
                    val tail = selection.locator.text.after.orEmpty()
                    val snippet = (selection.text + tail).replace(Regex("\\s+"), " ").trim().take(160)
                    endSelection()
                    val at = visibleStart(selection.locator)
                    if (mySession != null) {
                        app.readAloud.go(at, snippet)
                        app.readAloud.session.value?.navigator?.play()
                    } else {
                        startListening(at, snippet)
                    }
                }
                }
            },
            onSelectionChapter = {
                val selection = ui.selection
                if (selection != null) {
                    val title = selection.text.replace(Regex("\\s+"), " ").trim().take(80)
                    endSelection()
                    addChapter(title, selection.locator)
                }
            },
            onSelectionQuote = {
                val selection = ui.selection
                if (selection != null) {
                    endSelection()
                    ui.quote = QuoteDraft(selection.text, bookTitle, bookAuthor, coverPath, quoteTypeface())
                    ui.panelsVisible = false
                    ui.sheet = ReaderSheet.Quote
                }
            },
        )
    }

    private fun applyToc() {
        val custom = app.customToc.of(bookId)?.chapters.orEmpty()
        val pub = publication
        if (custom.isEmpty()) {
            tocCustom.value = false
            tocItems = baseToc
            tocState.value = baseToc
            ui.chapterMarks = baseMarks
        } else {
            val marks = custom.mapNotNull { c ->
                val loc = ChapterSplit.fix(runCatching { Locator.fromJSON(org.json.JSONObject(c.locator)) }.getOrNull()) ?: return@mapNotNull null
                val link = pub?.linkWithHref(loc.href) ?: Link(org.readium.r2.shared.publication.Href(loc.href))
                ChapterMark(c.at.toFloat(), TocItem(c.title, 0, link, loc, c.id))
            }
            tocCustom.value = true
            tocItems = marks.map { it.item }
            tocState.value = tocItems
            ui.chapterMarks = marks
        }
        ui.chapter = chapterFor(ui.currentHref.orEmpty(), ui.progression) ?: ui.chapter?.takeUnless { tocCustom.value }
    }

    private fun chapterAt(locator: Locator): Double {
        locator.locations.totalProgression?.let { return it }
        val key = locator.href.toString().substringBefore('#')
        val inRes = positions.filter { it.href.toString().substringBefore('#') == key }
        val p = locator.locations.progression ?: 0.0
        return (inRes.lastOrNull { (it.locations.progression ?: 0.0) <= p + 0.0001 } ?: inRes.firstOrNull())?.locations?.totalProgression ?: ui.progression
    }

    private fun seedChapters(): List<CustomChapter> {
        app.customToc.of(bookId)?.chapters?.takeIf { it.isNotEmpty() }?.let { return it }
        val pub = publication ?: return emptyList()
        return baseMarks.filter { it.item.title.isNotBlank() }.mapNotNull { m ->
            val loc = pub.locatorFromLink(m.item.link) ?: return@mapNotNull null
            val at = m.at.toDouble()
            CustomChapter(java.util.UUID.randomUUID().toString(), m.item.title, loc.copy(locations = loc.locations.copy(totalProgression = at)).toJSON().toString(), at)
        }
    }

    private fun addChapter(title: String, locator: Locator) {
        val at = chapterAt(locator)
        lifecycleScope.launch {
            val list = seedChapters()
            val name = title.ifBlank { tr("Глава {0}", list.count { it.at < at } + 1) }
            val item = CustomChapter(java.util.UUID.randomUUID().toString(), name, locator.copy(title = name).toJSON().toString(), at)
            app.customToc.set(bookId, list.filterNot { kotlin.math.abs(it.at - at) < 0.00001 } + item)
            Toast.makeText(this@ReaderActivity, tr("Глава добавлена в оглавление"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun renameChapter(item: TocItem, title: String) {
        val id = item.id ?: return
        val list = app.customToc.of(bookId)?.chapters.orEmpty()
        lifecycleScope.launch {
            app.customToc.set(bookId, if (title.isBlank()) list.filterNot { it.id == id } else list.map { if (it.id == id) it.copy(title = title) else it })
        }
    }

    private fun chapterStart(item: TocItem): Locator? = item.locator ?: publication?.locatorFromLink(item.link)

    private fun listenChapter(item: TocItem) {
        val dest = chapterStart(item) ?: return
        aim(dest)
        navigator.go(dest, animated = false)
        ui.sheet = null
        if (mySession != null) {
            app.readAloud.go(dest, null, play = true)
        } else {
            startListening(dest, "")
        }
    }

    private fun bookmarkChapter(item: TocItem) {
        val dest = chapterStart(item) ?: return
        lifecycleScope.launch {
            app.bookmarks.create(bookId, dest, item.title, "")
            Toast.makeText(this@ReaderActivity, tr("Закладка на начало главы"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun resetToc() {
        lifecycleScope.launch { app.customToc.set(bookId, emptyList()) }
    }

    private fun findChapters() {
        val pub = publication ?: return
        if (tocBusy.value) return
        tocBusy.value = true
        lifecycleScope.launch {
            val pos = positions.ifEmpty { withContext(Dispatchers.Default) { runCatching { pub.positions() }.getOrDefault(emptyList()) } }
            val found = runCatching { ChapterFinder.find(pub, pos) }.getOrDefault(emptyList())
            tocBusy.value = false
            if (found.size < 2) {
                Toast.makeText(this@ReaderActivity, tr("Главы не нашлись. Выдели заголовок → «Глава»"), Toast.LENGTH_LONG).show()
                return@launch
            }
            app.customToc.set(bookId, found.map { CustomChapter(java.util.UUID.randomUUID().toString(), it.title, it.locator.toJSON().toString(), it.at) })
            Toast.makeText(this@ReaderActivity, tr("Нашёл глав: {0}", found.size), Toast.LENGTH_SHORT).show()
        }
    }

    private var lastColumns: String? = null
    private var lastColumnsScroll = false
    private var lastColumnsLayout = ""
    private var lastBionic: Boolean? = null
    private var lastKitLook = ""

    private var lastScrollLook: Boolean? = null

    private var lastLook: String? = null

    private var revealOnLoad = false

    private var veilToken = 0

    private var jumpJob: Job? = null

    private fun veiled(block: suspend () -> Unit) {
        if (!::navigator.isInitialized) return
        jumpJob?.cancel()
        val job = lifecycleScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            val before = navigator.currentLocator.value
            if (!com.flerty.wikiflerty.ui.Motion.enabled) {
                block()
                return@launch
            }
            try {
                veilOut()
                runCatching { block() }
                kotlinx.coroutines.withTimeoutOrNull(900) { navigator.currentLocator.first { it != before } }
                veilIn(140)
            } finally {
                if (bookArea.alpha < 1f) bookArea.postDelayed({ if (jumpJob?.isActive != true && bookArea.alpha < 1f) bookArea.animate().alpha(1f).setDuration(220).start() }, 1800)
            }
        }
        jumpJob = job
        job.start()
    }

    private suspend fun veilOut() {
        veilToken++
        bookArea.animate().cancel()
        bookArea.animate().alpha(if (PageGate.soon) VEIL else 0f).setDuration(130).start()
        kotlinx.coroutines.delay(140)
    }

    private fun veilIn(wait: Long) {
        val t = ++veilToken
        val show = Runnable {
            if (t == veilToken) {
                bookArea.animate().cancel()
                bookArea.animate().alpha(1f).setDuration(280).start()
            }
        }
        bookArea.postDelayed({ bookArea.postOnAnimation { bookArea.postOnAnimation(show) } }, wait)
        bookArea.postDelayed(show, wait + 1400)
    }

    private fun kitCall(): String {
        fun hex(c: Int) = String.format("#%06X", c and 0xFFFFFF)
        val s = settings
        val page = s.pageTheme
        val accent = pageAccent()
        val deep = android.graphics.Color.rgb(
            (android.graphics.Color.red(accent) * 0.68).toInt(),
            (android.graphics.Color.green(accent) * 0.68).toInt(),
            (android.graphics.Color.blue(accent) * 0.68).toInt(),
        )
        val style = org.json.JSONObject()
            .put("on", bookKit && com.flerty.wikiflerty.ui.AppStyle.decor != com.flerty.wikiflerty.ui.Decor.None)
            .put("kit", com.flerty.wikiflerty.ui.AppStyle.kit.id)
            .put("acc", hex(accent))
            .put("bg", hex(page.background.toInt()))
            .put("fg", hex(page.text.toInt()))
            .put("deep", hex(deep))
        return "window.__wfKit && window.__wfKit($style)"
    }

    private val bookKit: Boolean get() = com.flerty.wikiflerty.ui.AppStyle.tune.bookStyle

    private fun pageDecorOn(): Boolean = settings.pageTheme != PageTheme.Ink && (photoOn() || com.flerty.wikiflerty.ui.PageBackgrounds.active() != null)

    private fun photoOn(): Boolean = settings.photoBg != 0L && settings.pageTheme != PageTheme.Ink && java.io.File(filesDir, "page_photo.jpg").exists()

    private fun pageBgCall(): String {
        val page = settings.pageTheme
        val bg = if (page == PageTheme.Ink) null else com.flerty.wikiflerty.ui.PageBackgrounds.active()
        val density = resources.displayMetrics.density
        val margins = if (::bookArea.isInitialized) bookArea.layoutParams as? ViewGroup.MarginLayoutParams else null
        var top = (margins?.topMargin ?: 0) / density
        var extra = top + (margins?.bottomMargin ?: 0) / density
        val web = pageWebView()
        val root = findViewById<View>(R.id.reader_root)
        if (web != null && root != null && web.height > 0 && root.height > 0) {
            val w = IntArray(2).also { web.getLocationInWindow(it) }
            val r = IntArray(2).also { root.getLocationInWindow(it) }
            top = (w[1] - r[1]) / density
            extra = (root.height - web.height) / density
        }
        val layers = bg?.let { com.flerty.wikiflerty.ui.PageBackgrounds.css(it, page.text, pageAccent().toLong() and 0xFFFFFFFFL, page.isLight, top, extra) }.orEmpty()
        val clearOnly = "body :not(img):not(svg):not(svg *):not(video):not(canvas):not(picture):not([class*=\"wf-\"]):not([id^=\"wf-\"]):not([class*=\"r2-\"]):not([id^=\"r2-\"]):not([class*=\"readium\"]):not([id^=\"readium\"]){background-color:transparent!important}"
        val clear = clearOnly
        val css = when {
            photoOn() || layers.isNotEmpty() -> "html,html:root:not(#wf-z){background:transparent!important}body{background:transparent!important}$clear"
            else -> clear
        }
        return "(function(){var id='wf-page-bg';var st=document.getElementById(id);var css=${org.json.JSONObject.quote(css)};if(!css){if(st)st.remove();return;}if(!st){st=document.createElement('style');st.id=id;(document.head||document.documentElement).appendChild(st);}if(st.textContent!==css)st.textContent=css;})()"
    }

    private val pageBgHook: () -> Unit = { applyPageBg() }

    private fun pageWebView(): android.webkit.WebView? {
        if (!::bookArea.isInitialized) return null
        var found: android.webkit.WebView? = null
        fun walk(v: View) {
            if (found != null) return
            if (v is android.webkit.WebView) {
                if (v.isShown && v.height > 0) found = v
                return
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(bookArea)
        return found
    }

    private val clearedBacks = java.util.WeakHashMap<View, android.graphics.drawable.Drawable>()

    private fun clearPageBacks(root: View?) {
        val container = findViewById<View>(R.id.navigator_container) ?: return
        val photo = photoOn()
        val on = settings.pageTheme != PageTheme.Ink && (photo || com.flerty.wikiflerty.ui.PageBackgrounds.active() != null)
        if (!on) {
            clearedBacks.entries.toList().forEach { (v, d) -> v.background = d }
            clearedBacks.clear()
            val color = settings.pageTheme.background.toInt()
            fun tint(v: View) {
                if (v is android.webkit.WebView) return
                (v.background as? android.graphics.drawable.ColorDrawable)?.let { d ->
                    if (d.color != color && android.graphics.Color.alpha(d.color) == 255) v.setBackgroundColor(color)
                }
                if (v is ViewGroup) for (i in 0 until v.childCount) tint(v.getChildAt(i))
            }
            tint(root ?: container)
            return
        }
        fun walk(v: View) {
            if (v is android.webkit.WebView) {
                v.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                return
            }
            v.background?.let { d ->
                clearedBacks[v] = d
                v.background = null
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root ?: container)
    }

    private val pageBgTick = androidx.compose.runtime.mutableIntStateOf(0)

    private object PagePhotoCache {
        private var key = 0L
        private var pic: androidx.compose.ui.graphics.ImageBitmap? = null
        fun get(k: Long) = if (k != 0L && k == key) pic else null
        fun put(k: Long, p: androidx.compose.ui.graphics.ImageBitmap) {
            key = k
            pic = p
        }
    }

    private fun setupFullPageBg() {
        findViewById<ComposeView>(R.id.page_bg_full)?.setContent {
            pageBgTick.intValue
            val page = settings.pageTheme
            val photo = if (photoOn()) settings.photoBg else 0L
            val shot by androidx.compose.runtime.produceState(PagePhotoCache.get(photo), photo) {
                if (value == null && photo != 0L) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { android.graphics.BitmapFactory.decodeFile(java.io.File(filesDir, "page_photo.jpg").path)?.asImageBitmap() }.getOrNull()
                }?.also { PagePhotoCache.put(photo, it) }
            }
            val bg = if (page == PageTheme.Ink || photo != 0L) null else com.flerty.wikiflerty.ui.PageBackgrounds.active()
            val pic = shot
            val appear = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (com.flerty.wikiflerty.ui.Motion.enabled) 0f else 1f) }
            val ready = (photo != 0L && pic != null) || bg != null
            androidx.compose.runtime.LaunchedEffect(ready) {
                if (ready) appear.animateTo(1f, androidx.compose.animation.core.tween(com.flerty.wikiflerty.ui.Motion.ms(420), easing = androidx.compose.animation.core.LinearOutSlowInEasing))
            }
            if (photo != 0L && pic != null) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().graphicsLayer { alpha = appear.value }) {
                    androidx.compose.foundation.Image(pic, null, androidx.compose.ui.Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(page.background).copy(alpha = settings.photoDim)))
                }
            } else if (photo != 0L) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(page.background)))
            }
            if (bg != null) {
                val accent = pageAccent().toLong() and 0xFFFFFFFFL
                androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.fillMaxSize().graphicsLayer { alpha = appear.value }) {
                    com.flerty.wikiflerty.ui.PageBackgrounds.draw(this, bg, page.text, accent, page.isLight, density)
                }
            }
        }
    }

    private fun applyPageBg() {
        pageBgTick.intValue++
        refreshBoot()
        clearPageBacks(null)
        if (::bookArea.isInitialized) bookArea.postDelayed({ clearPageBacks(null) }, 450)
        if (!::navigator.isInitialized) return
        val decor = pageDecorOn()
        if (decor != lastDecor) {
            lastDecor = decor
            runCatching { navigator.submitPreferences(local(settings).toEpubPreferences(fonts, decor)) }
        }
        lifecycleScope.launch { runCatching { navigator.ask(pageBgCall()) } }
    }

    private var lastDecor: Boolean? = null

    private fun applyKitTexture() {
        val s = settings
        val page = s.pageTheme
        findViewById<PageTextureView>(R.id.page_texture)?.configure(com.flerty.wikiflerty.ui.Decor.None, page.text.toInt(), pageAccent(), page.isLight)
    }

    private var injectJob: Job? = null

    private var injectedHref: String? = null

    private fun coverCss(): Int {
        if (!settings.scroll || !settings.showFlag || ui.flagTop <= 0f) return 0
        val wv = pageWebView() ?: return 0
        val loc = IntArray(2)
        wv.getLocationInWindow(loc)
        val cover = (loc[1] + wv.height) - ui.flagTop
        return (cover / resources.displayMetrics.density).roundToInt().coerceIn(0, 400)
    }

    private fun injectScripts() {
        refreshBoot()
        injectJob?.cancel()
        injectJob = lifecycleScope.launch {
            for (wait in longArrayOf(0L, 250L, 700L, 1500L)) {
                delay(wait)
                if (!::navigator.isInitialized) continue
                val sig = injectSig()
                if (wait > 0L) {
                    val seen = runCatching { navigator.ask("window.__wfSig||''") }.getOrNull()?.trim('"')
                    if (seen == sig) {
                        if (wait == 700L) clearPageBacks(null)
                        if (wait == 250L && revealOnLoad) {
                            revealOnLoad = false
                            veilIn(120)
                        }
                        continue
                    }
                }
                val ready = runCatching { navigator.ask("window.__wfSelReady?1:0") }.getOrNull() == "1"
                if (!ready) runCatching { navigator.ask(selectionScript) }
                runCatching { navigator.ask("window.__wfBionic && window.__wfBionic(${settings.bionic})") }
                runCatching { navigator.ask(kitCall()) }
                runCatching { navigator.ask(pageBgCall()) }
                if (wait == 0L || wait == 700L) clearPageBacks(null)
                if (wait == 250L && revealOnLoad) {
                    revealOnLoad = false
                    veilIn(120)
                }
                runCatching { navigator.ask("window.__wfCover=${coverCss()};window.__wfScroll=${settings.scroll}") }
                if (wait == 0L || wait == 700L) applyComicMirror()
                runCatching { navigator.ask(peopleJs()) }
                applyColumns(settings)
                runCatching { navigator.ask("window.__wfSig='" + sig + "'") }
                if (wait == 0L) scheduleDual(650)
            }
        }
    }

    private fun injectSig(): String = listOf(
        settings.bionic, kitCall(), pageBgCall(), coverCss(), settings.scroll, settings.columns, settings.hyphens,
        peopleJs().hashCode(), selectionScript.length,
    ).joinToString("|").hashCode().toUInt().toString(16)

    private var dualJob: Job? = null
    private var dualScan: DualScan? = null
    private var dualHref: String? = null
    private var dualMap: MutableMap<String, String> = mutableMapOf()
    private var lastDual: String? = null
    private val dualCache by lazy { DualCache(this, bookId) }

    private fun dualAccent() = com.flerty.wikiflerty.ui.AppStyle.accent.toInt()

    private fun dualUsesAi(s: ReaderSettings) = when (s.dualEngine) {
        "google" -> false
        else -> app.ai.current() != null
    }

    private suspend fun dualTranslate(batch: List<DualPara>, target: String, ai: Boolean): Map<Int, String> {
        if (!ai) return DualTranslate.google(batch, target)
        val got = runCatching { DualTranslate.ai(app.ai, batch, target, bookTitle) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull().orEmpty()
        val missing = batch.filter { it.key !in got }
        if (missing.isEmpty()) return got
        return got + DualTranslate.google(missing, target)
    }

    private fun scheduleDual(wait: Long = 500) {
        dualJob?.cancel()
        val s = settings
        if (!s.dual) {
            ui.dualStatus = null
            return
        }
        dualJob = lifecycleScope.launch {
            delay(wait)
            if (!::navigator.isInitialized) return@launch
            val target = s.translateTo
            val bookLang = publication?.metadata?.language?.code
            if (bookLang != null && bookLang.substringBefore('-').equals(target.substringBefore('-'), ignoreCase = true)) {
                ui.dualStatus = tr("Книга уже на этом языке. Выбери другой язык перевода")
                return@launch
            }
            runCatching { navigator.ask(DualTranslate.SCRIPT) }
            val scan = DualTranslate.parseScan(runCatching { navigator.ask("window.__wfDual ? window.__wfDual.scan() : \"\"") }.getOrNull())
            if (scan == null || scan.items.isEmpty()) {
                ui.dualStatus = null
                return@launch
            }
            val href = navigator.currentLocator.value.href.toString().substringBefore('#')
            val cache = dualCache.load(href, target)
            dualScan = scan
            dualHref = href
            dualMap = cache
            val accent = dualAccent()
            val known = scan.items.mapNotNull { p -> cache[DualCache.key(p.text)]?.let { p.key to it } }.toMap()
            if (s.dualMode == "tap") {
                runCatching { navigator.ask("window.__wfDual.marks(${org.json.JSONObject.quote(String.format("#%06X", accent and 0xFFFFFF))})") }
                if (known.isNotEmpty()) runCatching { navigator.ask(DualTranslate.putCall(known, "tap", accent)) }
                ui.dualStatus = null
                return@launch
            }
            val shown = if (s.dualMode == "replace") "replace" else "under"
            if (known.isNotEmpty()) runCatching { navigator.ask(DualTranslate.putCall(known, shown, accent)) }
            val missing = scan.items.filter { cache[DualCache.key(it.text)] == null }
            if (missing.isEmpty()) {
                ui.dualStatus = null
                return@launch
            }
            val ordered = missing.filter { it.key >= scan.first } + missing.filter { it.key < scan.first }
            val ai = dualUsesAi(s)
            var done = scan.items.size - missing.size
            for (batch in DualTranslate.batches(ordered, ai)) {
                ui.dualStatus = tr("Перевожу главу · {0}%", done * 100 / scan.items.size)
                val got = try {
                    dualTranslate(batch, target, ai)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ui.dualStatus = tr("Нет связи с переводчиком. Перевод продолжится при следующем открытии главы")
                    return@launch
                }
                batch.forEach { p -> got[p.key]?.let { cache[DualCache.key(p.text)] = it } }
                dualCache.save(href, target, cache)
                runCatching { navigator.ask(DualTranslate.putCall(got, shown, accent)) }
                done += batch.size
            }
            ui.dualStatus = null
        }
    }

    private fun dualOne(key: Int) {
        val scan = dualScan ?: return
        val para = scan.items.firstOrNull { it.key == key } ?: return
        val href = dualHref ?: return
        val target = settings.translateTo
        val ai = dualUsesAi(settings)
        lifecycleScope.launch {
            val got = runCatching { dualTranslate(listOf(para), target, ai) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull().orEmpty()
            val text = got[key]
            if (text.isNullOrBlank()) {
                runCatching { navigator.ask("window.__wfDual && window.__wfDual.fail($key)") }
                Toast.makeText(this@ReaderActivity, tr("Нет связи с переводчиком"), Toast.LENGTH_SHORT).show()
                return@launch
            }
            if (dualHref == href) {
                dualMap[DualCache.key(para.text)] = text
                dualCache.save(href, target, dualMap)
            }
            runCatching { navigator.ask(DualTranslate.putCall(mapOf(key to text), "tap", dualAccent())) }
        }
    }

    private fun applyDual(s: ReaderSettings) {
        val sig = "${s.dual}|${s.dualMode}|${s.dualEngine}|${s.translateTo}"
        val was = lastDual
        lastDual = sig
        if (was == null || was == sig) return
        dualJob?.cancel()
        lifecycleScope.launch {
            runCatching { navigator.ask("window.__wfDual && window.__wfDual.off()") }
            scheduleDual(200)
        }
    }

    fun clearDual() {
        dualJob?.cancel()
        lifecycleScope.launch {
            dualCache.clear()
            dualMap = mutableMapOf()
            runCatching { navigator.ask("window.__wfDual && window.__wfDual.off()") }
            scheduleDual(200)
        }
    }

    private fun translateChapter(item: TocItem) {
        val dest = chapterStart(item) ?: return
        if (!settings.dual) app.readerSettings.update { it.copy(dual = true) }
        aim(dest)
        navigator.go(dest, animated = false)
        ui.sheet = null
        ui.panelsVisible = false
    }

    private suspend fun applyColumns(s: ReaderSettings) {
        val two = s.columns == "2" && !s.scroll
        val script = if (two) {
            "(function(){var d=document,s=d.getElementById('wf-cols');if(!s){s=d.createElement('style');s.id='wf-cols';(d.head||d.documentElement).appendChild(s);}" +
                "s.textContent='html body,html body *{overflow-wrap:break-word!important;word-wrap:break-word!important;" + (if (s.hyphens) "-webkit-hyphens:auto!important;hyphens:auto!important;" else "") + "min-width:0!important}" +
                "html body img,html body svg,html body table{max-width:100%!important}';" +
                "window.__wfCols=true;" +
                "window.__wfColsFix=function(){if(!window.__wfCols)return;var h=d.documentElement,r=h.style,c=false;" +
                "if(r.getPropertyValue('--RS__colCount').trim()!=='2'){r.setProperty('--RS__colCount','2');r.setProperty('--RS__colWidth','auto');c=true;}" +
                "var e=[h,d.body].filter(function(x){return x&&getComputedStyle(x).columnCount==='2';})[0]||h;var cs=getComputedStyle(e);" +
                "var p=(parseFloat(cs.paddingLeft)||0)+(parseFloat(cs.paddingRight)||0);" +
                "if(p<24){r.setProperty('--RS__pageGutter','12px');cs=getComputedStyle(e);p=(parseFloat(cs.paddingLeft)||0)+(parseFloat(cs.paddingRight)||0);}" +
                "var g=Math.round(p*100)/100+'px';if(r.getPropertyValue('--RS__colGap').trim()!==g){r.setProperty('--RS__colGap',g);c=true;}" +
                "if(c)window.dispatchEvent(new Event('resize'));};" +
                "if(!window.__wfColsHook){window.__wfColsHook=true;window.addEventListener('resize',function(){setTimeout(function(){window.__wfColsFix&&window.__wfColsFix();},60);});}" +
                "window.__wfColsFix();})()"
        } else {
            "(function(){window.__wfCols=false;var d=document,s=d.getElementById('wf-cols');if(s)s.remove();var r=d.documentElement.style;if(r.getPropertyValue('--RS__colCount')){r.removeProperty('--RS__colCount');r.removeProperty('--RS__colWidth');r.removeProperty('--RS__colGap');r.removeProperty('--RS__pageGutter');window.dispatchEvent(new Event('resize'));}})()"
        }
        runCatching { navigator.ask(script) }
        runCatching { navigator.ask(feedCall()) }
    }

    private var autoJob: Job? = null
    private var autoHref: String? = null
    private var lastAutoSpeed = -1
    private var lastAutoScrollMode = false

    private val autoActions by lazy {
        AutoActions(
            onStart = ::startAuto,
            onToggle = ::toggleAuto,
            onStop = ::stopAuto,
            onSpeed = ::startSpeed,
            onSpeedClose = ::closeSpeed,
        )
    }

    private var speedSession: SpeedSession? = null

    private fun startSpeed() {
        val pub = publication ?: return
        if (!ReadingModes.allow(app, ReadingMode.Speed, bookId)) return
        ui.sheet = null
        val start = navigator.currentLocator.value
        lifecycleScope.launch {
            val built = withContext(Dispatchers.Default) { runCatching { buildSpeed(pub, start) }.getOrNull() }
            if (built == null || built.words.isEmpty()) {
                Toast.makeText(this@ReaderActivity, tr("Здесь нет текста для скорочтения"), Toast.LENGTH_SHORT).show()
                return@launch
            }
            speedSession = built
            ui.panelsVisible = false
            ui.speed = built
        }
    }

    private fun closeSpeed(index: Int) {
        val locator = speedSession?.locatorAt(index) ?: return
        speedSession = null
        lifecycleScope.launch { runCatching { navigator.go(locator, animated = false) } }
    }

    @OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)
    private suspend fun buildSpeed(pub: Publication, start: Locator): SpeedSession? {
        val content = pub.findService(org.readium.r2.shared.publication.services.content.ContentService::class)?.content(start) ?: return null
        val titles = flattenToc(pub.tableOfContents).associate { it.link.url().toString().substringBefore('#') to it.title }
        val iterator = content.iterator()
        val words = ArrayList<String>()
        val owners = ArrayList<Int>()
        val chapters = ArrayList<Int>()
        val locators = ArrayList<Locator>()
        val chapterTitles = ArrayList<String>()
        var lastHref: String? = null
        var guard = 0
        while (words.size < 80_000 && guard < 200_000 && iterator.hasNext()) {
            guard++
            val element = iterator.next() as? org.readium.r2.shared.publication.services.content.Content.TextualElement ?: continue
            val parts = SpeedText.split(element.text.orEmpty())
            if (parts.isEmpty()) continue
            val href = element.locator.href.toString().substringBefore('#')
            if (href != lastHref) {
                chapterTitles += titles[href] ?: chapterTitles.lastOrNull().orEmpty()
                lastHref = href
            }
            val owner = locators.size
            locators += element.locator
            for (w in parts) {
                words += w
                owners += owner
                chapters += chapterTitles.size - 1
            }
        }
        if (words.isEmpty()) return null
        return SpeedSession(words, owners.toIntArray(), locators, 0, chapters.toIntArray(), chapterTitles)
    }

    private fun startAuto() {
        if (!ReadingModes.allow(app, ReadingMode.Auto, bookId)) return
        endSelection()
        ui.hideAll()
        ui.footnote = null
        ui.autoActive = true
        ui.autoPaused = false
        ui.autoProgress = 0f
        runAuto()
    }

    private fun toggleAuto() {
        if (!ui.autoActive) return
        ui.autoPaused = !ui.autoPaused
        runAuto()
    }

    private fun stopAuto() {
        ui.autoActive = false
        ui.autoPaused = false
        autoJob?.cancel()
        stopAutoScrollJs()
    }

    private fun runAuto() {
        autoJob?.cancel()
        if (!ui.autoActive || ui.autoPaused) {
            stopAutoScrollJs()
            return
        }
        if (settings.scroll) {
            startAutoScrollJs()
            return
        }
        stopAutoScrollJs()
        autoJob = lifecycleScope.launch {
            var elapsed = (ui.autoProgress * AutoScroll.pageDelayMs(settings.autoSpeed)).toLong()
            while (isActive && ui.autoActive && !ui.autoPaused) {
                delay(AUTO_TICK)
                if (ui.sheet != null || ui.selection != null || ui.footnote != null) continue
                elapsed += AUTO_TICK
                val total = AutoScroll.pageDelayMs(settings.autoSpeed)
                ui.autoProgress = (elapsed.toFloat() / total).coerceIn(0f, 1f)
                if (elapsed < total) continue
                elapsed = 0
                ui.autoProgress = 0f
                if (ui.progression >= 0.9995) {
                    stopAuto()
                    break
                }
                turn(forward = true)
            }
        }
    }

    private fun startAutoScrollJs() {
        val px = AutoScroll.pixelsPerSecond(settings.autoSpeed)
        lifecycleScope.launch { runCatching { navigator.ask("window.__wfAuto && window.__wfAuto.start($px)") } }
    }

    private fun stopAutoScrollJs() {
        lifecycleScope.launch { runCatching { navigator.ask("window.__wfAuto && window.__wfAuto.stop()") } }
    }

    private fun onAutoEnd() {
        if (!ui.autoActive || ui.autoPaused || !settings.scroll) return
        if (!feedJump(true, force = true)) stopAuto()
    }

    private val search = SearchState()
    private var searchJob: Job? = null
    private var searchToken = 0

    private val searchActions by lazy {
        SearchActions(
            state = search,
            onSearch = ::runSearch,
            onOpen = ::openSearchHit,
            onClear = ::clearSearch,
        )
    }

    private fun runSearch(query: String) {
        val publication = app.readerSession?.publication ?: return
        app.achievements.event("search")
        searchJob?.cancel()
        lifecycleScope.launch { navigator.applyDecorations(emptyList(), SEARCH_GROUP) }
        search.results.clear()
        search.current = -1
        search.error = null
        search.limited = false
        search.searched = false
        search.running = true
        if (!BookSearch.searchable(publication)) {
            search.error = tr("В этой книге поиск недоступен")
            search.running = false
            return
        }
        val token = ++searchToken
        searchJob = lifecycleScope.launch {
            try {
                BookSearch.find(publication, query, ::searchPlace) { hits ->
                    hits.forEach { hit ->
                        if (search.results.size < SEARCH_LIMIT) {
                            val href = hit.locator.href.toString()
                            search.results.add(
                                SearchHit(
                                    locator = hit.locator,
                                    chapter = chapterFor(href, hit.locator.locations.totalProgression) ?: hit.locator.title,
                                    before = hit.before,
                                    match = hit.match,
                                    after = hit.after,
                                ),
                            )
                        }
                    }
                    if (search.results.size >= SEARCH_LIMIT) {
                        search.limited = true
                        false
                    } else {
                        true
                    }
                }
            } finally {
                if (token == searchToken) {
                    search.running = false
                    search.searched = true
                }
            }
        }
    }

    private fun searchPlace(href: String, progression: Double): Pair<Double?, Int?> {
        val key = href.substringBefore('#')
        val all = positions
        val first = all.indexOfFirst { it.href.toString().substringBefore('#') == key }
        if (first < 0) return null to null
        var last = first
        while (last + 1 < all.size && all[last + 1].href.toString().substringBefore('#') == key) last++
        val count = last - first + 1
        val at = all[(first + (progression * count).toInt()).coerceIn(first, last)]
        val from = all[first].locations.totalProgression
        val to = all.getOrNull(last + 1)?.locations?.totalProgression ?: 1.0
        val total = from?.let { it + (to - it) * progression }
        return total to at.locations.position
    }

    private fun openSearchHit(index: Int) {
        val hit = search.results.getOrNull(index) ?: return
        search.current = index
        ui.sheet = null
        ui.panelsVisible = false
        endSelection()
        rememberReturn()
        veiled {
            aim(hit.locator)
            navigator.go(hit.locator, animated = false)
        }
        lifecycleScope.launch {
            navigator.applyDecorations(
                listOf(Decoration("search-$index", hit.locator, Decoration.Style.Highlight(tint = selectionAccent(), isActive = true))),
                SEARCH_GROUP,
            )
        }
        resyncListening()
    }

    private fun clearSearch() {
        searchToken++
        searchJob?.cancel()
        search.running = false
        search.current = -1
        search.results.clear()
        search.searched = false
        search.limited = false
        search.error = null
        lifecycleScope.launch { navigator.applyDecorations(emptyList(), SEARCH_GROUP) }
    }

    private fun showFootnote(raw: String, url: String) {
        endSelection()
        val cleaned = raw.trim()
            .replace(Regex("^[\\[(]?\\d{1,4}[\\])]?[.)]?\\s+"), "")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
            .ifBlank { raw.trim() }
        if (cleaned.isBlank()) return
        ui.panelsVisible = false
        ui.person = null
        ui.translate = null
        ui.footnote = FootnoteInfo(cleaned, url)
        app.feedback.play(FeedbackSound.Open)
    }

    private fun closeCard(): Boolean {
        when {
            ui.person != null -> ui.person = null
            ui.word != null -> ui.word = null
            ui.translate != null -> translateActions.onClose()
            else -> return false
        }
        app.feedback.play(FeedbackSound.Close)
        return true
    }

    private val tapListener = object : InputListener {
        override fun onTap(event: TapEvent): Boolean {
            if (ui.footnote != null) {
                ui.footnote = null
                app.feedback.play(FeedbackSound.Close)
                return true
            }
            if (closeCard()) return true
            if (ui.selection != null) {
                endSelection()
                return true
            }
            if (ui.panelsVisible || ui.sheet != null) {
                ui.hideAll()
                return true
            }
            val s = settings
            val x = event.point.x
            val y = event.point.y
            if (mySession != null) {
                val width = navigator.publicationView.width.toFloat()
                if (s.edgeTaps && !s.scroll && width > 0f && (x < width * s.edgeZone || x > width * (1 - s.edgeZone))) return plainTap(x)
                lifecycleScope.launch {
                    val spot = sentenceAt(x, y) ?: run {
                        kotlinx.coroutines.delay(140)
                        sentenceAt(x, y)
                    }
                    if (spot == null) {
                        com.flerty.wikiflerty.tts.ReadAloud.trace?.invoke("tap no sentence at ${x.toInt()},${y.toInt()}")
                        plainTap(x)
                        return@launch
                    }
                    app.feedback.play(FeedbackSound.Tick)
                    app.readAloud.jumpTo(navigator.currentLocator.value, spot.second, spot.third, fallback = visibleStart())
                }
                return true
            }
            return plainTap(x)
        }
    }

    private fun plainTap(at: Float): Boolean {
        val s = settings
        val x = if (mirrored) navigator.publicationView.width - at else at
        if (s.edgeTaps && !s.scroll) {
            val width = navigator.publicationView.width.toFloat()
            if (width > 0f) {
                if (x < width * s.edgeZone) {
                    manualTurn(forward = s.leftTapForward)
                    return true
                }
                if (x > width * (1 - s.edgeZone)) {
                    manualTurn(forward = true)
                    return true
                }
            }
        }
        ui.panelsVisible = true
        app.feedback.play(FeedbackSound.Open)
        return true
    }

    private suspend fun webJs(web: android.webkit.WebView, script: String): String? =
        kotlinx.coroutines.withTimeoutOrNull(1200) {
            kotlinx.coroutines.suspendCancellableCoroutine<String?> { c ->
                web.evaluateJavascript(script) { r -> if (c.isActive) c.resume(r) }
            }
        }

    private fun jsString(raw: String?): String? {
        if (raw.isNullOrEmpty() || raw == "null") return null
        return runCatching { org.json.JSONArray("[$raw]").optString(0) }.getOrNull()?.takeIf { it.isNotBlank() && it != "null" }
    }

    private suspend fun sentenceAt(x: Float, y: Float): Triple<String, String, Double>? {
        val web = currentWebView() as? android.webkit.WebView ?: return null
        if (web.width <= 0 || web.height <= 0) return null
        val fx = x / web.width
        val fy = y / web.height
        if (fx !in 0f..1f || fy !in 0f..1f) return null
        val raw = jsString(webJs(web, "window.__wfSentenceAt ? window.__wfSentenceAt($fx, $fy) : ''"))
        if (raw == null) return null
        val o = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return null
        val text = o.optString("text").takeIf { it.length >= 2 } ?: return null
        val head = o.optString("head").takeIf { it.length >= 2 } ?: text
        return Triple(text, head, o.optDouble("prog", 0.0).coerceIn(0.0, 1.0))
    }

    override fun finish() {
        super.finish()
        ReaderTransitions.closing(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ReaderTransitions.install(this)
        val session = app.readerSession

        if (session == null) {
            supportFragmentManager.fragmentFactory = EpubNavigatorFragment.createDummyFactory()
            super.onCreate(savedInstanceState)
            finish()
            return
        }

        ReadingModes.attach(this) {
            when {
                ui.speed != null -> ReadingMode.Speed
                ui.autoActive -> ReadingMode.Auto
                else -> null
            }
        }
        fonts = FontCatalog.available(this)
        lifecycleScope.launch {
            UserFonts.entries.collect { own ->
                if (fonts.filter { it.own }.map { it.id } == own.map { it.id }) return@collect
                fonts = FontCatalog.available(this@ReaderActivity)
                refreshBoot()
                injectUserFonts()
                if (::navigator.isInitialized) navigator.submitPreferences(settings.toEpubPreferences(fonts, pageDecorOn()))
            }
        }
        publication = session.publication
        bookId = session.bookId
        openedSession = session
        if (app.library.books.value.firstOrNull { it.id == bookId }?.pdfText == true) {
            pdfMap = com.flerty.wikiflerty.data.convert.PdfPageMap.load(this, bookId)
        }
        PdfViewNav.toPages = if (pdfMap != null && app.library.books.value.firstOrNull { it.id == bookId }?.let { app.library.pdfFile(it).exists() } == true) {
            { openPdfPages() }
        } else null
        bookAuthor = session.publication.metadata.authors.joinToString(", ") { it.name }
        loadHeroes(session.bookId)
        ui.comicMode = ComicModes.get(this, bookId)
        ReaderPageBg.changed = pageBgHook
        ui.onComicMode = ::setComicMode
        val initial = settings
        refreshBoot()
        supportFragmentManager.registerFragmentLifecycleCallbacks(object : androidx.fragment.app.FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentViewCreated(fm: androidx.fragment.app.FragmentManager, f: androidx.fragment.app.Fragment, v: View, savedInstanceState: Bundle?) {
                rasterWebViews(v)
                clearPageBacks(v)
                showSoon(f, v)
            }
        }, true)
        PageGate.open((session.initialLocator?.href ?: session.publication.readingOrder.firstOrNull()?.url())?.toString())

        supportFragmentManager.fragmentFactory = EpubNavigatorFactory(session.publication)
            .createFragmentFactory(
                initialLocator = session.initialLocator,
                initialPreferences = initial.toEpubPreferences(fonts, pageDecorOn()),
                listener = this,
                paginationListener = object : EpubNavigatorFragment.PaginationListener {
                    override fun onPageLoaded() {
                        bookArea.removeCallbacks(gateOpen)
                        bookArea.postDelayed(gateOpen, 120)
                        injectScripts()
                        if (revealed) bookArea.postDelayed({ freeNavigator() }, 150)
                        preRasterPages()
                        if (!revealed) {
                            revealed = true
                            lifecycleScope.launch {
                                if (::navigator.isInitialized) {
                                    kotlinx.coroutines.withTimeoutOrNull(900) {
                                        runCatching { navigator.ask(selectionScript) }
                                        runCatching { navigator.ask("window.__wfBionic && window.__wfBionic(${settings.bionic})") }
                                        runCatching { navigator.ask(kitCall()) }
                                        runCatching { navigator.ask(peopleJs()) }
                                        delay(160)
                                        runCatching { navigator.ask("1") }
                                    }
                                }
                                revealPages()
                            }
                        }
                    }
                },
                configuration = navigatorConfiguration(),
            )

        super.onCreate(savedInstanceState)
        com.flerty.wikiflerty.ui.HighRefresh.apply(window)
        setContentView(R.layout.activity_reader)
        setupFullPageBg()
        ui.handleColor = selectionAccent()
        ui.onHandleDrag = { phase, start, x, y -> onHandleDrag(phase, start, x, y) }
        ui.onSelectionNext = { selectionNextPage() }
        startJsQueue()
        ReaderReveal.run = { x, y, apply -> themeReveal(x, y, apply) }
        bookArea = findViewById(R.id.book_area)
        if (app.veilNext) {
            app.veilNext = false
            revealOnLoad = true
            bookArea.alpha = VEIL
            bookArea.postDelayed({ if (revealOnLoad) { revealOnLoad = false; veilIn(0) } }, 2500)
        }
        bookArea.postDelayed(blankWatch, 1000)
        snapshot = findViewById(R.id.page_snapshot)
        curl = PageCurlView(this).also { v ->
            v.elevation = 17 * resources.displayMetrics.density
            v.outlineProvider = null
            (bookArea as android.view.ViewGroup).addView(v, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            bookArea.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                val d = resources.displayMetrics.density
                val edge = (32 * d).toInt()
                val tall = minOf((200 * d).toInt(), v.height)
                val top = v.height - tall
                v.systemGestureExclusionRects = listOf(Rect(0, top, edge, v.height), Rect(v.width - edge, top, v.width, v.height))
            }
        }
        snapshot.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                val cut = snapCut
                if (snapBare) outline.setEmpty() else outline.setRect(0, 0, view.width, if (cut in 1 until view.height) cut else view.height)
            }
        }
        snapshot.elevation = 16 * resources.displayMetrics.density
        pageZoom = PageZoomView(this).also { v ->
            v.onShown = {
                ui.panelsVisible = false
                zoomBack.isEnabled = true
            }
            v.onHidden = { zoomBack.isEnabled = false }
            (window.decorView as android.view.ViewGroup).addView(v, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
        }
        onBackPressedDispatcher.addCallback(this, zoomBack)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        val root = findViewById<View>(R.id.reader_root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            systemBars = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars())
            applyBookMargins(settings)
            insets
        }
        applyWindowSettings(initial)

        if (savedInstanceState == null) {
            val opened = runCatching {
                supportFragmentManager.commitNow {
                    add(R.id.navigator_container, EpubNavigatorFragment::class.java, Bundle(), NAVIGATOR_TAG)
                }
            }
            if (opened.isFailure) {
                android.widget.Toast.makeText(this, tr("Системный WebView обновляется — попробуй открыть книгу через минуту"), android.widget.Toast.LENGTH_LONG).show()
                finish()
                return
            }
        }
        navigator = supportFragmentManager.findFragmentByTag(NAVIGATOR_TAG) as? EpubNavigatorFragment ?: run {
            finish()
            return
        }
        navigator.addInputListener(tapListener)
        lifecycleScope.launch {
            androidx.compose.runtime.snapshotFlow { ui.bookmarked }.collect { showRibbon(it, animate = !turning) }
        }
        if (savedInstanceState == null) {
            navContainer.alpha = VEIL
            navContainer.postDelayed({
                if (!revealed) {
                    revealed = true
                    revealPages()
                }
            }, 2500)
        } else {
            revealed = true
        }

        navigator.addDecorationListener(
            NOTES_GROUP,
            object : DecorableNavigator.Listener {
                override fun onDecorationActivated(event: DecorableNavigator.OnActivatedEvent): Boolean {
                    val note = app.notes.notes.value.firstOrNull { it.id == event.decoration.id } ?: return false
                    ui.openEditor(NoteDraft(note.id, note.locator, note.text, note.note, note.color, fromList = false))
                    app.feedback.play(FeedbackSound.Open)
                    return true
                }
            },
        )
        val bookNotes = app.notes.notes.map { list ->
            list.filter { it.bookId == session.bookId }.sortedBy { it.progression }
        }
        val bookMarks = app.bookmarks.bookmarks.map { list ->
            list.filter { it.bookId == session.bookId }.sortedBy { it.progression }
        }
        val bookArt = app.illustrations.items.map { list -> list.filter { it.bookId == session.bookId } }
        val peopleKey = app.library.books.value.firstOrNull { it.id == session.bookId }?.statsKey
        val bookPeople = app.characters.characters.map { list ->
            list.filter { it.bookId == session.bookId || (peopleKey != null && peopleKey in it.books) }.sortedBy { it.name.lowercase() }
        }
        lifecycleScope.launch {
            app.dictionary.entries.map { list -> list.sortedByDescending { it.createdAt } }.distinctUntilChanged().collect { list ->
                wordsNow = list
                ui.word = ui.word?.let { w -> list.firstOrNull { it.id == w.id } }
                if (settings.markWords) applyPeople()
            }
        }
        lifecycleScope.launch {
            bookPeople.distinctUntilChanged().collect { list ->
                peopleNow = list
                ui.person = ui.person?.let { p -> list.firstOrNull { it.id == p.id } }
                applyPeople()
            }
        }

        val book = app.library.books.value.firstOrNull { it.id == session.bookId }
        val title = book?.title ?: session.publication.metadata.title.orEmpty()
        bookTitle = title
        offerPreviously(book, session.idleSince)
        val toc = flattenToc(session.publication.tableOfContents)
        baseToc = toc
        applyToc()
        var cover by mutableStateOf<ImageBitmap?>(null)

        if (!com.flerty.wikiflerty.ui.Tips.readerCoachDone(this)) ui.coach = true
        findViewById<ComposeView>(R.id.reader_overlay).setContent {
            CompositionLocalProvider(LocalFeedback provides app.feedback) {
                WikiFlertyTheme {
                    val raw by app.readerSettings.settings.collectAsState()
                    val current = local(raw)
                    val notes by bookNotes.collectAsState(initial = emptyList())
                    val marks by bookMarks.collectAsState(initial = emptyList())
                    val people by bookPeople.collectAsState(initial = emptyList())
                    val art by bookArt.collectAsState(initial = emptyList())
                    ReaderOverlay(
                        state = ui,
                        settings = current,
                        fonts = fonts,
                        title = title,
                        cover = cover,
                        toc = tocState.value,
                        onDualClear = ::clearDual,
                        tocActions = TocActions(
                            custom = tocCustom.value,
                            busy = tocBusy.value,
                            onFind = ::findChapters,
                            onAdd = { title -> addChapter(title, navigator.currentLocator.value) },
                            onRename = ::renameChapter,
                            onReset = ::resetToc,
                            onListen = ::listenChapter,
                            onBookmark = ::bookmarkChapter,
                            onTranslate = ::translateChapter,
                        ),
                        onSettingsChange = { transform -> app.readerSettings.update(transform) },
                        onTocSelect = { item ->
                            val target = item.locator
                            val dest = target ?: session.publication.locatorFromLink(item.link)
                            rememberReturn()
                            veiled {
                                if (dest != null) { aim(dest); navigator.go(dest, animated = false) } else navigator.go(item.link, animated = false)
                                resyncListening()
                            }
                        },
                        onBack = { finish() },
                        notes = notes,
                        noteActions = noteActions,
                        ai = aiBridge,
                        onEdgeTap = { left, at -> onStripTap(left, at.x, at.y) },
                        onBrightnessPreview = { value -> setWindowBrightness(value) },
                        onMarkFinished = {
                            ui.askFinished = false
                            app.appScope.launch { app.library.setStatus(bookId, ReadStatus.Finished) }
                            rateBook = true
                        },
                        tts = ttsActions,
                        bookLanguage = session.publication.metadata.language?.code,
                        onInstallVoices = { ReadAloud.installVoices(this@ReaderActivity) },
                        onSeek = ::seekTo,
                        search = searchActions,
                        auto = autoActions,
                        bookmarks = marks,
                        bookmarkActions = bookmarkActions,
                        quoteActions = quoteActions,
                        people = people,
                        peopleActions = peopleActions,
                        translateActions = translateActions,
                        onReturn = ::goReturn,
                        illustrations = art,
                        illustrationActions = illustrationActions,
                        bookId = bookId,
                        onCoachDone = {
                            ui.coach = false
                            com.flerty.wikiflerty.ui.Tips.markReaderCoach(this@ReaderActivity)
                        },
                        onFootnoteGo = { url ->
                            rememberReturn()
                            veiled {
                                runCatching { navigator.ask("window.__wfGo && window.__wfGo(${org.json.JSONObject.quote(url)})") }
                            }
                        },
                    )
                    com.flerty.wikiflerty.ui.AchievementToast()
                    if (rateBook) com.flerty.wikiflerty.ui.RatingSheet(session.bookId, celebrate = true, onOpenNext = { next -> rateBook = false; openNext(next.id) }) { rateBook = false }
                }
            }
        }

        lifecycleScope.launch {
            book?.let { app.library.coverFile(it) }?.takeIf { it.exists() }?.let { file ->
                coverPath = file.path
                cover = withContext(Dispatchers.IO) {
                    com.flerty.wikiflerty.ui.CoverCache.load(file, maxWidth = 160)
                }
            }
        }

        lifecycleScope.launch {
            app.customToc.items.map { it[session.bookId] }.distinctUntilChanged().collect { applyToc() }
        }

        lifecycleScope.launch {
            positions = withContext(Dispatchers.Default) {
                runCatching { session.publication.positions() }.getOrDefault(emptyList())
            }
            ui.totalPositions = positions.size
            baseMarks = withContext(Dispatchers.Default) {
                val firstAt = HashMap<String, Float>()
                positions.forEach { loc ->
                    val key = loc.href.toString().substringBefore('#')
                    if (key !in firstAt) firstAt[key] = (loc.locations.totalProgression ?: 0.0).toFloat()
                }
                toc.mapNotNull { item ->
                    val key = item.link.href.toString().substringBefore('#')
                    firstAt[key]?.let { ChapterMark(it, item) }
                }.distinctBy { it.at to it.item.depth }.sortedBy { it.at }
            }
            applyToc()
            if (!coverWatch) {
                coverWatch = true
                lifecycleScope.launch {
                    androidx.compose.runtime.snapshotFlow { ui.flagTop }.collect {
                        if (::navigator.isInitialized) runCatching { navigator.ask("window.__wfCover=${coverCss()}") }
                    }
                }
            }
            session.peekFrom?.let { from ->
                if (ui.returnTo == null) {
                    peekHold = true
                    ui.returnTo = from
                    lifecycleScope.launch {
                        androidx.compose.runtime.snapshotFlow { ui.returnTo }.collect { r ->
                            if (r == null && peekHold) {
                                peekHold = false
                                if (::navigator.isInitialized) pendingLocator = navigator.currentLocator.value
                                flushProgress()
                            }
                        }
                    }
                }
            }
            if (ui.chapter.isNullOrBlank()) ui.chapter = chapterFor(ui.currentHref.orEmpty(), ui.progression)
            val total = ui.totalPositions
            app.appScope.launch { app.library.setPositions(session.bookId, total) }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    navigator.currentLocator.collect { locator ->
                        val href = locator.href.toString()
                        if (href != injectedHref) {
                            injectedHref = href
                            injectScripts()
                        }
                        if (carryHref != null) landCarry(href)
                        if (href != autoHref) {
                            autoHref = href
                            if (ui.autoActive && !ui.autoPaused && settings.scroll) startAutoScrollJs()
                        }
                        val total = locator.locations.totalProgression
                        if (swipeState == SwipeState.Dragging || curlHide != null) {
                            heldProgress = (total ?: ui.progression) to locator.locations.position
                        } else {
                            heldProgress = null
                            ui.progression = total ?: ui.progression
                            ui.position = locator.locations.position
                        }
                        ui.chapter = if (tocCustom.value) chapterFor(href, total) else locator.title?.takeIf { it.isNotBlank() } ?: chapterFor(href, total)
                        ui.currentHref = href
                        hasImages(href)
                        inkSurface()
                        val turnKey = href + "|" + (locator.locations.progression ?: 0.0)
                        if (turnKey != lastTurnKey) {
                            val first = lastTurnKey == null
                            lastTurnKey = turnKey
                            val every = com.flerty.wikiflerty.ui.EInk.refresh
                            var flashed = false
                            if (!first && com.flerty.wikiflerty.ui.EInk.on && every > 0 && !settings.scroll) {
                                inkTurns++
                                if (inkTurns >= every) {
                                    inkTurns = 0
                                    ui.inkFlash++
                                    flashed = true
                                }
                            }
                            if (!first && com.flerty.wikiflerty.ui.EInk.on && !settings.scroll) inkImages(href, flashed)
                        }
                        updatePageCount(locator)
                        val position = locator.locations.position
                        val previous = lastPosition
                        positionBefore = previous
                        if (position != null && previous != null && position > previous && position - previous <= 3) {
                            pagesSinceTrack += position - previous
                        }
                        if (position != null) lastPosition = position
                        trackReading()
                        refreshBookmarkState()
                        maybeAskFinished(locator.locations.totalProgression ?: 0.0)
                        pendingLocator = locator
                        saveTimer?.cancel()
                        saveTimer = launch {
                            delay(1200)
                            flushProgress()
                        }
                    }
                }
                launch {
                    bookNotes.collect { notes -> showHighlights(notes) }
                }
                launch {
                    bookMarks.collect { refreshBookmarkState() }
                }
                launch { followListening() }
                ui.onAudioHere = { audioFromPage() }
                ui.onOpenNext = { id -> openNext(id) }
                launch { followAudio() }
                launch {
                    app.readAloud.problems.collect { problem -> ui.ttsProblem = problem }
                }
                launch {
                    app.readAloud.sleep.collect { ui.ttsSleep = it }
                }
                launch {
                    app.readerSettings.settings.collect { raw ->
                        val s = local(raw)
                        val look = "${s.scroll}|${s.columns}|${s.font}|${s.justify}|${s.hyphens}|${s.bold}|${s.italic}|${s.kitStyle}|${s.bionic}|${s.dual}"
                        val veil = lastLook != null && lastLook != look && com.flerty.wikiflerty.ui.Motion.enabled
                        val heavy = lastScrollLook != null && lastScrollLook != s.scroll
                        lastLook = look
                        if (veil) veilOut()
                        navigator.submitPreferences(s.toEpubPreferences(fonts, pageDecorOn()))
                        applyWindowSettings(s)
                        applyListeningSettings(s)
                        val layoutKey = "${s.margins}|${s.fontSize}|${s.lineHeight}|${s.font}"
                        val kitKey = "$bookKit|${s.pageTheme.id}|${s.photoBg}|${s.photoDim}"
                        if (lastScrollLook != null && lastScrollLook != s.scroll) {
                            applyPageBg()
                            bookArea.postDelayed({ applyPageBg() }, 300)
                            bookArea.postDelayed({ applyPageBg() }, 900)
                        }
                        lastScrollLook = s.scroll
                        if (veil) veilIn(if (heavy) 400 else 220)
                        if (kitKey != lastKitLook) {
                            lastKitLook = kitKey
                            applyKitTexture()
                            inkSurface()
                            launch { runCatching { navigator.ask(kitCall()) } }
                            applyPageBg()
                        }
                        if (lastMarkWords != null && s.markWords != lastMarkWords) {
                            lastMarkWords = s.markWords
                            if (!s.markWords) ui.word = null
                            applyPeople()
                        }
                        lastMarkWords = s.markWords
                        val flag = s.heroFlag.takeIf { it != 0L }?.let { c -> "rgb(${(c shr 16) and 0xFF}, ${(c shr 8) and 0xFF}, ${c and 0xFF})" }
                        if (flag != TextSelection.flagColor) {
                            TextSelection.flagColor = flag
                            launch { runCatching { navigator.ask(TextSelection.flagCall()) } }
                        }
                        applyDual(s)
                        launch { runCatching { navigator.ask("window.__wfScroll=${s.scroll}") } }
                        if (s.bionic != lastBionic) {
                            lastBionic = s.bionic
                            launch {
                                runCatching { navigator.ask("window.__wfBionic && window.__wfBionic(${s.bionic})") }
                                runCatching { navigator.ask(peopleJs()) }
                            }
                        }
                        if (s.columns != lastColumns || s.scroll != lastColumnsScroll || layoutKey != lastColumnsLayout) {
                            lastColumns = s.columns
                            lastColumnsScroll = s.scroll
                            lastColumnsLayout = layoutKey
                            launch {
                                applyColumns(s)
                                delay(400)
                                applyColumns(s)
                            }
                        }
                        val speedChanged = s.autoSpeed != lastAutoSpeed || s.scroll != lastAutoScrollMode
                        lastAutoSpeed = s.autoSpeed
                        lastAutoScrollMode = s.scroll
                        if (speedChanged && ui.autoActive && !ui.autoPaused && (s.scroll || autoJob?.isActive != true)) runAuto()
                    }
                }
                launch {
                    var night = settings.isNightNow
                    while (isActive) {
                        delay(30_000)
                        val now = settings.isNightNow
                        if (now != night) {
                            night = now
                            navigator.submitPreferences(settings.toEpubPreferences(fonts, pageDecorOn()))
                            applyWindowSettings(settings)
                        }
                    }
                }
            }
        }
    }

    private suspend fun followListening() {
        app.readAloud.session.collectLatest { session ->
            if (session == null || session.bookId != bookId) {
                ui.ttsActive = false
                ui.ttsPlaying = false
                lastTtsHighlight = null
                lastTtsWord = null
                navigator.applyDecorations(emptyList(), TTS_GROUP)
                navigator.applyDecorations(emptyList(), TTS_WORD_GROUP)
                preRasterPages()
                return@collectLatest
            }
            ui.ttsActive = true
            preRasterPages()
            coroutineScope {
                launch {
                    session.navigator.playback.collect { ui.ttsPlaying = it.playWhenReady }
                }
                launch {
                    kotlinx.coroutines.flow.combine(session.navigator.location, app.readAloud.seeking) { l, busy -> l to busy }.collect { (location, busy) ->
                        if (busy) return@collect
                        val locator = location.utteranceLocator
                        val wordTint = settings.ttsWordColor
                        val word = location.tokenLocator
                        val sameLine = locator == lastTtsHighlight
                        if (sameLine && word == lastTtsWord) return@collect
                        lastTtsHighlight = locator
                        lastTtsWord = word
                        val strength = settings.ttsStrength.toFloat()
                        if (!sameLine) navigator.applyDecorations(listOf(Decoration("tts", locator, TtsMark(settings.ttsColor.toInt(), strength, false))), TTS_GROUP)
                        navigator.applyDecorations(
                            listOfNotNull(word?.let { Decoration("tts-word", it, TtsMark(wordTint.toInt(), if (wordTint == 0L) 0f else (strength + 0.12f).coerceAtMost(0.95f), wordTint != 0L)) }),
                            TTS_WORD_GROUP,
                        )
                        if (word != null && settings.ttsFollow) followWord(word)
                        if (studio) {
                            android.util.Log.i("WFStudio", "tts line=" + locator.href + " t=" + locator.text.highlight?.take(60) + " | word=" + word?.text?.highlight + " before=" + word?.text?.before?.takeLast(20))
                            lifecycleScope.launch {
                                delay(250)
                                val v = runCatching { navigator.ask("(function(){var r=[];document.querySelectorAll('[data-group]').forEach(function(g){var n=0,s='';g.querySelectorAll('*').forEach(function(e){if(e.style.position!=='absolute')return;n++;if(n<3){var b=e.getBoundingClientRect();s+=Math.round(b.left)+','+Math.round(b.top)+' '+Math.round(b.width)+'x'+Math.round(b.height)+' ';}});r.push(g.getAttribute('data-group')+'='+n+' '+s)});var e=document.scrollingElement;return r.join(' ; ')+' | sx='+(e&&e.scrollLeft)+' sy='+(e&&e.scrollTop)})()") }.getOrNull()
                                android.util.Log.i("WFStudio", "tts marks " + v)
                            }
                        }
                        if (sameLine) return@collect
                        if (settings.ttsFollow && !turning && android.os.SystemClock.uptimeMillis() - manualTurnAt > 1500) {
                            navigator.go(locator, animated = false)
                            refreshPages()
                        }
                    }
                }
            }
        }
    }

    private var lastAudioMark: org.readium.r2.shared.publication.Locator? = null

    private fun audioFromPage() {
        lifecycleScope.launch {
            val ab = app.audiobooks.forBook(bookId)?.takeIf { app.audioSync.has(it.id) } ?: return@launch
            val base = visibleElement() ?: navigator.currentLocator.value
            val snippet = pageSnippet()
            val at = if (snippet.isNullOrBlank()) base else base.copy(text = org.readium.r2.shared.publication.Locator.Text(highlight = snippet))
            val ms = withContext(Dispatchers.Default) { app.audioSync.msFor(ab.id, at) }
            if (ms == null) {
                android.widget.Toast.makeText(this@ReaderActivity, tr("На этой странице нет сопоставленного текста"), android.widget.Toast.LENGTH_SHORT).show()
                return@launch
            }
            if (!ReadingModes.allow(app, ReadingMode.Audio, bookId)) return@launch
            app.audio.open(ab.id, play = false)
            app.audio.seekGlobal(ms)
            app.audio.play()
            manualTurnAt = 0L
            if (app.audio.state.value.playing) android.widget.Toast.makeText(this@ReaderActivity, tr("Аудио с этой страницы"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private var audioFollowJob: Job? = null
    private val studio by lazy { packageName.endsWith(".studio") }

    private suspend fun followAudio() {
        var lastIdx = -2
        var lastId: String? = null
        var checkAt = 0L
        while (true) {
            val s = app.audio.state.value
            val ab = app.audiobooks.find(s.bookId)
            val linked = ab != null && ab.bookId == bookId && app.audioSync.has(ab.id)
            if (ui.audioLinked != linked) ui.audioLinked = linked
            val playing = linked && s.playing
            if (ui.audioPlaying != playing) ui.audioPlaying = playing
            if (!linked || ab == null) {
                if (lastIdx != -2) {
                    lastIdx = -2
                    lastAudioMark = null
                    audioFollowJob?.cancel()
                    navigator.applyDecorations(emptyList(), AUDIO_GROUP)
                }
                kotlinx.coroutines.withTimeoutOrNull(3_000) { app.audio.state.first { it.bookId != s.bookId } }
                continue
            }
            if (lastId != ab.id) {
                lastId = ab.id
                lastIdx = -2
            }
            val points = app.audioSync.warm(ab.id)
            val global = ab.offsetOf(s.track) + app.audio.positionNow() + if (s.playing) AUDIO_LEAD else 0L
            val idx = app.audioSync.indexAt(ab.id, global)
            val point = points.getOrNull(idx)
            val fresh = idx != lastIdx
            if (fresh && navAlive) {
                if (studio) android.util.Log.i("WFStudio", "audio t=$global idx=$idx " + point?.locator?.text?.highlight?.take(40))
                lastIdx = idx
                lastAudioMark = point?.locator
                navigator.applyDecorations(
                    listOfNotNull(point?.let { Decoration("audio", it.locator, TtsMark(settings.ttsColor.toInt(), settings.ttsStrength.toFloat(), false)) }),
                    AUDIO_GROUP,
                )
            }
            val clock = android.os.SystemClock.uptimeMillis()
            if (point != null && s.playing && settings.ttsFollow && !turning && ui.selection == null && clock - manualTurnAt > 4000 && (fresh || (clock >= checkAt && audioFollowJob?.isActive != true))) {
                checkAt = clock + 700
                val stop = minOf(point.end, points.getOrNull(idx + 1)?.ms ?: point.end)
                val f = ((global - point.ms).toFloat() / (stop - point.ms).coerceAtLeast(1)).coerceIn(0f, 0.999f)
                val loc = point.locator
                audioFollowJob?.cancel()
                audioFollowJob = lifecycleScope.launch {
                    if (fresh) delay(90)
                    if (!navAlive) return@launch
                    val out = runCatching { navigator.ask(AUDIO_OUT_JS.replace("__F__", "%.3f".format(java.util.Locale.US, f))) }.getOrNull().orEmpty()
                    if (!out.contains("out") || turning || !navAlive || android.os.SystemClock.uptimeMillis() - manualTurnAt < 4000) return@launch
                    runCatching { if (!fresh && out.contains("next") && !settings.scroll) navigator.goForward(animated = false) else navigator.go(loc, animated = false) }
                    refreshPages()
                }
            }
            if (app.audio.state.value.playing) {
                val left = (points.getOrNull(app.audioSync.indexAt(ab.id, global) + 1)?.ms ?: Long.MAX_VALUE) - global
                delay((left / 2).coerceIn(50, 240))
            } else {
                kotlinx.coroutines.withTimeoutOrNull(500) { app.audio.state.first { it.playing } }
            }
        }
    }

    private var ttsSettingsSeen: ReaderSettings? = null
    private var ttsPageJob: Job? = null

    private val navAlive: Boolean
        get() = !isFinishing && !isDestroyed && runCatching { navigator.view != null && navigator.isAdded }.getOrDefault(false)

    private fun followWord(word: org.readium.r2.shared.publication.Locator) {
        ttsPageJob?.cancel()
        ttsPageJob = lifecycleScope.launch {
            delay(160)
            if (!navAlive || turning || android.os.SystemClock.uptimeMillis() - manualTurnAt < 1500) return@launch
            val out = runCatching { navigator.ask(TTS_WORD_OUT_JS) }.getOrNull().orEmpty()
            if (!out.contains("out") || !navAlive) return@launch
            runCatching { if (out.contains("next") && !settings.scroll) navigator.goForward(animated = false) else navigator.go(word, animated = false) }
            refreshPages()
        }
    }

    private fun applyListeningSettings(s: ReaderSettings) {
        val before = ttsSettingsSeen
        ttsSettingsSeen = s
        val session = mySession ?: return
        if (before == null) return
        if (before.ttsEngine != s.ttsEngine) {
            val pub = publication ?: return
            val from = session.navigator.location.value.utteranceLocator
            app.readAloud.start(pub, bookId, from, s)
            return
        }
        if (before.ttsVoice != s.ttsVoice || before.ttsSpeed != s.ttsSpeed || before.ttsPitch != s.ttsPitch) {
            app.readAloud.apply(s)
        }
        if (before.ttsColor != s.ttsColor || before.ttsWordColor != s.ttsWordColor || before.ttsStrength != s.ttsStrength) {
            lastTtsHighlight = null
            lastTtsWord = null
        }
    }

    private suspend fun showHighlights(notes: List<Note>) {
        val decorations = notes.mapNotNull { note ->
            val locator = ChapterSplit.fix(note.locator?.takeUnless { PdfLocators.isPage(it) }) ?: return@mapNotNull null
            Decoration(
                id = note.id,
                locator = locator,
                style = Decoration.Style.Highlight(tint = note.color.toInt()),
            )
        }
        navigator.applyDecorations(decorations, NOTES_GROUP)
    }

    private fun navigatorConfiguration() = EpubNavigatorFragment.Configuration {
        servedAssets += "fonts/.*"
        decorationTemplates = decorationTemplates.copy().apply { set(TtsMark::class, TtsMark.template) }
        disablePageTurnsWhileScrolling = true
        selectionActionModeCallback = selectionCallback
        registerJavascriptInterface(TextSelection.BRIDGE) {
            TextSelectionBridge(
                onEvent = { type -> runOnUiThread { onSelectionEvent(type) } },
                onFootnote = { text, url -> runOnUiThread { showFootnote(text, url) } },
                onHandles = { data -> runOnUiThread { onHandles(data) } },
                onBoot = { bootScript },
            )
        }
        val accent = selectionAccent()
        readiumCssRsProperties = RsProperties(
            selectionBackgroundColor = CssColor(
                "rgba(${android.graphics.Color.red(accent)}, ${android.graphics.Color.green(accent)}, " +
                    "${android.graphics.Color.blue(accent)}, 0.38)",
            ),
        )
        fonts.filter { it.own && it.css != null }.forEach { entry ->
            val name = java.io.File(entry.file!!).name
            val url = org.readium.r2.shared.util.AbsoluteUrl("https://readium_package/${UserFonts.PATH}$name")
            if (url != null) {
                addFontFamilyDeclaration(org.readium.r2.navigator.preferences.FontFamily(entry.css!!)) {
                    addFontFace {
                        addSource(url)
                        setFontStyle(FontStyle.NORMAL)
                        setFontWeight(100..900)
                    }
                }
            }
        }
        fonts.filter { it.bundled && it.css != null }.forEach { entry ->
            val regular = "fonts/${entry.regular}"
            val italic = entry.italic?.let { "fonts/$it" }
            val bold = entry.bold?.let { "fonts/$it" }

            addFontFamilyDeclaration(org.readium.r2.navigator.preferences.FontFamily(entry.css!!)) {
                addFontFace {
                    addSource(regular)
                    setFontStyle(FontStyle.NORMAL)
                    if (entry.variable) setFontWeight(100..900) else setFontWeight(FontWeight.NORMAL)
                }
                if (bold != null) {
                    addFontFace {
                        addSource(bold)
                        setFontStyle(FontStyle.NORMAL)
                        setFontWeight(FontWeight.BOLD)
                    }
                }
                if (italic != null) {
                    addFontFace {
                        addSource(italic)
                        setFontStyle(FontStyle.ITALIC)
                        if (entry.variable) setFontWeight(100..900) else setFontWeight(FontWeight.NORMAL)
                    }
                }
            }

            if (italic != null) {
                addFontFamilyDeclaration(org.readium.r2.navigator.preferences.FontFamily(entry.italicFamilyName)) {
                    addFontFace {
                        addSource(italic)
                        setFontStyle(FontStyle.NORMAL)
                        if (entry.variable) setFontWeight(100..900) else setFontWeight(FontWeight.NORMAL)
                    }
                    addFontFace {
                        addSource(italic)
                        setFontStyle(FontStyle.ITALIC)
                        if (entry.variable) setFontWeight(100..900) else setFontWeight(FontWeight.NORMAL)
                    }
                }
            }
        }
    }

    private fun selectionAccent(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getColor(android.R.color.system_accent1_300)
        } else {
            0xFF8FB3FF.toInt()
        }

    private class CssColor(private val css: String) : org.readium.r2.navigator.epub.css.Color {
        override fun toCss(): String = css
    }

    private fun contextAround(locator: org.readium.r2.shared.publication.Locator): String {
        val before = locator.text.before.orEmpty().takeLast(280)
        val after = locator.text.after.orEmpty().take(280)
        val highlight = locator.text.highlight.orEmpty()
        return (before + highlight + after).replace(Regex("\\s+"), " ").trim()
    }

    private fun startAi(action: AiAction, question: String?) {
        app.achievements.event("ai")
        ui.chatFromHistory = false
        chat.job?.cancel()
        chat.bubbles.clear()
        chat.error = null
        chat.savedToDictionary = false
        chat.savedToNotes = false
        chat.action = action
        chat.recordId = java.util.UUID.randomUUID().toString()
        chat.bookId = bookId
        chat.createdAt = System.currentTimeMillis()
        val provider = app.ai.current() ?: return
        val settings = app.ai.settings.value
        chat.provider = provider
        chat.model = settings.modelFor(provider)
        val prompt = AiPrompts.first(action, chat.fragment, chat.context, settings, question)
        val shown = if (action == AiAction.Ask) question.orEmpty().trim() else action.title
        chat.bubbles.add(AiBubble(fromUser = true, shown = shown, sent = prompt))
        sendAi()
    }

    private fun startChapterAi(action: AiAction) {
        ui.chatFromHistory = false
        val locator = navigator.currentLocator.value
        val progression = locator.locations.progression ?: 0.0
        chat.job?.cancel()
        chat.bubbles.clear()
        chat.error = null
        chat.action = action
        chat.fragment = if (action == AiAction.Previously) bookTitle else locator.title?.takeIf { it.isNotBlank() } ?: bookTitle
        chat.context = ""
        chat.streaming = true
        lifecycleScope.launch {
            if (action == AiAction.Previously) {
                val text = bookTextSoFar(36_000)
                chat.streaming = false
                if (text.isBlank()) {
                    chat.error = tr("Не удалось прочитать текст книги")
                    return@launch
                }
                chat.context = text
                startAi(action, null)
                return@launch
            }
            val end = (progression + pageSpan).coerceIn(0.05, 1.0)
            val raw = runCatching { navigator.ask(CHAPTER_TEXT_JS.replace("__END__", end.toString())) }.getOrNull()
            val text = raw?.let { runCatching { org.json.JSONTokener(it).nextValue() as? String }.getOrNull() }.orEmpty()
            chat.streaming = false
            if (text.isBlank()) {
                chat.error = tr("Не удалось прочитать текст главы")
                return@launch
            }
            chat.context = text
            startAi(action, null)
        }
    }

    private fun followUpAi(text: String) {
        if (chat.streaming || chat.provider == null) return
        chat.bubbles.add(AiBubble(fromUser = true, shown = text, sent = text))
        chat.savedToDictionary = false
        chat.savedToNotes = false
        sendAi()
    }

    private fun retryAi() {
        if (chat.streaming) return
        if (chat.bubbles.lastOrNull()?.fromUser == false) chat.bubbles.removeAt(chat.bubbles.lastIndex)
        if (chat.bubbles.isNotEmpty()) sendAi()
    }

    private fun switchModel(provider: AiProvider, model: String) {
        chat.job?.cancel()
        chat.provider = provider
        chat.model = model
        app.ai.store.update { it.copy(models = it.models + (provider.id to model), provider = provider.id) }
        lifecycleScope.launch {
            chat.job?.join()
            if (chat.bubbles.lastOrNull()?.fromUser == false) chat.bubbles.removeAt(chat.bubbles.lastIndex)
            if (chat.bubbles.isNotEmpty()) sendAi()
        }
    }

    private fun sendAi() {
        val provider = chat.provider ?: return
        chat.error = null
        val history = trimmedHistory(chat.bubbles.map { ChatMessage(it.fromUser, it.sent) })
        val links = chat.action in setOf(AiAction.Ask, AiAction.Recap, AiAction.Previously, AiAction.Quiz)
        val system = AiPrompts.system(bookTitle, bookAuthor, app.ai.settings.value, if (::navigator.isInitialized) aiPlace() else null, links)
        chat.bubbles.add(AiBubble(fromUser = false, shown = "", sent = ""))
        chat.streaming = true
        chat.job = lifecycleScope.launch {
            val answer = StringBuilder()
            try {
                var attempt = 0
                while (true) {
                    try {
                        app.ai.chat(provider, chat.model, system, history).collect { piece ->
                            chat.retryNote = null
                            answer.append(piece)
                            val text = answer.toString()
                            if (chat.bubbles.isNotEmpty()) chat.bubbles[chat.bubbles.lastIndex] = AiBubble(false, text, text)
                        }
                        break
                    } catch (e: AiBusyException) {
                        if (answer.isNotEmpty() || attempt >= 2) throw e
                        attempt++
                        chat.retryNote = tr("Модель перегружена, пробую ещё раз ({0} из 2)…", attempt)
                        delay(if (attempt == 1) 2_000L else 5_000L)
                    }
                }
                if (answer.isEmpty()) throw AiException(tr("Модель вернула пустой ответ. Попробуй другую модель."))
            } catch (e: CancellationException) {
                if (answer.isEmpty()) dropEmptyAnswer()
                throw e
            } catch (e: Exception) {
                if (answer.isEmpty()) dropEmptyAnswer()
                chat.error = e.message ?: tr("Не удалось получить ответ")
            } finally {
                chat.retryNote = null
                chat.streaming = false
                if (answer.isNotEmpty()) saveHistory()
            }
        }
    }

    private fun dropEmptyAnswer() {
        val last = chat.bubbles.lastOrNull()
        if (last != null && !last.fromUser && last.shown.isEmpty()) chat.bubbles.removeAt(chat.bubbles.lastIndex)
    }

    private fun saveToDictionary() {
        val answer = chat.lastAnswer?.let(::quoteMarks) ?: return
        val word = chat.fragment.trim().let { if (it.length > 80) it.take(80) + "…" else it }
        lifecycleScope.launch {
            app.dictionary.add(word, answer, chat.context.take(400), bookId, bookTitle, chat.locator)
            chat.savedToDictionary = true
            Toast.makeText(this@ReaderActivity, tr("Добавлено в словарь"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun findQuote(quote: String) {
        val segments = quote.split(Regex("[«»\"“”„.,!?;:…()\\[\\]—–]"))
            .map { seg -> seg.trim().split(Regex("\\s+")).filter { it.isNotBlank() } }
            .filter { it.size >= 2 || (it.size == 1 && it[0].length >= 7) }
            .sortedByDescending { it.size }
        if (segments.isEmpty()) return
        val here = ui.progression
        lifecycleScope.launch {
            for (words in segments.take(3)) {
                val query = words.take(6).joinToString(" ")
                search.query = query
                runSearch(query)
                searchJob?.join()
                if (search.results.isEmpty()) continue
                val before = search.results.withIndex().lastOrNull { (it.value.locator.locations.totalProgression ?: 0.0) <= here + 0.002 }
                val index = (before ?: search.results.withIndex().first()).index
                rememberReturn()
                openSearchHit(index)
                return@launch
            }
            Toast.makeText(this@ReaderActivity, tr("Не нашёл это место в книге"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun aiPlace(): String {
        val percent = (ui.progression * 100).toInt().coerceIn(0, 100)
        val chapter = ui.chapter?.takeIf { it.isNotBlank() }
        return (if (chapter != null) tr("глава «{0}», ", chapter) else "") + tr("прочитано {0}% книги", percent)
    }

    private fun offerPreviously(book: com.flerty.wikiflerty.data.Book?, idleSince: Long?) {
        if (book == null || idleSince == null || idleSince <= 0) return
        val days = ((System.currentTimeMillis() - idleSince) / (24 * 60 * 60 * 1000L)).toInt()
        if (days < 5 || book.progress !in 0.02..0.98) return
        if (app.ai.current() == null) return
        ui.onPreviously = {
            startChapterAi(AiAction.Previously)
            ui.sheet = ReaderSheet.AiChat
        }
        lifecycleScope.launch {
            delay(2200)
            if (isFinishing) return@launch
            ui.previously = days
            delay(20_000)
            ui.previously = null
        }
    }

    private fun rememberFact(key: String, fact: String) {
        lifecycleScope.launch {
            app.dictionary.add(key, fact, chat.context.take(400), bookId, bookTitle, chat.locator)
            Toast.makeText(this@ReaderActivity, tr("Добавлено в карточки"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveAnswerAsNote() {
        val answer = chat.lastAnswer?.let(::quoteMarks) ?: return
        val locator = chat.locator ?: return
        lifecycleScope.launch {
            app.notes.create(bookId, locator, chat.fragment, answer, settings.markerColor, ui.chapter)
            chat.savedToNotes = true
            Toast.makeText(this@ReaderActivity, tr("Сохранено в заметки"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshBookmarkState() {
        bookmarkJob?.cancel()
        bookmarkJob = lifecycleScope.launch {
            delay(60)
            measurePageSpan()?.let { pageSpan = it }
            ui.bookmarked = bookmarksOnPage(navigator.currentLocator.value).isNotEmpty()
        }
    }

    private suspend fun measurePageSpan(): Double? {
        val raw = runCatching { navigator.ask(PAGE_SPAN_JS) }.getOrNull() ?: return null
        return raw.trim('"', ' ').toDoubleOrNull()?.takeIf { it > 0.0 && it <= 1.0 }
    }

    private fun bookmarksOnPage(locator: Locator): List<Bookmark> {
        val href = locator.href.toString()
        val start = locator.locations.progression ?: return emptyList()
        val end = start + pageSpan
        return app.bookmarks.bookmarks.value.filter { mark ->
            if (mark.bookId != bookId) return@filter false
            val l = mark.locator ?: return@filter false
            val p = l.locations.progression ?: return@filter false
            l.href.toString() == href && p >= start - PAGE_EPSILON && p < end - PAGE_EPSILON
        }
    }

    private fun toggleBookmark() {
        bookmarkJob?.cancel()
        lifecycleScope.launch {
            val locator = navigator.currentLocator.value
            measurePageSpan()?.let { pageSpan = it }
            val existing = bookmarksOnPage(locator)
            if (existing.isNotEmpty()) {
                ui.bookmarked = false
                app.bookmarks.delete(existing.map { it.id })
            } else {
                ui.bookmarked = true
                val first = visibleElement()
                val snippet = first?.text?.let { it.highlight ?: it.after }.orEmpty()
                val created = app.bookmarks.create(bookId, locator, ui.chapter ?: locator.title, snippet)
                ui.nameMark = created
            }
        }
    }

    private fun quoteTypeface(): android.graphics.Typeface? {
        val entry = FontCatalog.find(fonts, settings.font)
        entry.file?.let { path -> return runCatching { android.graphics.Typeface.createFromFile(path) }.getOrNull() }
        val file = entry.regular ?: return if (entry.id == "sans") android.graphics.Typeface.SANS_SERIF else android.graphics.Typeface.SERIF
        return runCatching { android.graphics.Typeface.createFromAsset(assets, "fonts/$file") }.getOrNull()
    }

    private fun quoteTheme() = QuoteTheme(com.flerty.wikiflerty.ui.AppStyle.base, com.flerty.wikiflerty.ui.AppStyle.accent.toInt())

    private suspend fun renderQuote(draft: QuoteDraft, look: QuoteLook, format: QuoteFormat): Bitmap {
        val theme = quoteTheme()
        return withContext(Dispatchers.Default) {
            QuoteCard.render(draft, look, format, theme, QuoteCard.loadCover(draft.coverPath, maxWidth = 480))
        }
    }

    private fun shareQuote(draft: QuoteDraft, look: QuoteLook, format: QuoteFormat) {
        app.achievements.event("quote")
        if (quoteActions.busy) return
        quoteActions.busy = true
        lifecycleScope.launch {
            try {
                val bitmap = renderQuote(draft, look, format)
                val uri = withContext(Dispatchers.IO) {
                    val dir = java.io.File(cacheDir, "share").apply { mkdirs() }
                    val file = java.io.File(dir, "quote.png")
                    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    androidx.core.content.FileProvider.getUriForFile(this@ReaderActivity, "$packageName.files", file)
                }
                val intent = Intent(Intent.ACTION_SEND)
                    .setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                intent.clipData = ClipData.newRawUri("quote", uri)
                startActivity(Intent.createChooser(intent, tr("Поделиться цитатой")))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(this@ReaderActivity, tr("Не удалось поделиться"), Toast.LENGTH_SHORT).show()
            } finally {
                quoteActions.busy = false
            }
        }
    }

    private fun requestSaveQuote(draft: QuoteDraft, look: QuoteLook, format: QuoteFormat) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            pendingQuoteSave = Triple(draft, look, format)
            storagePermission.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        saveQuote(draft, look, format)
    }

    private fun saveQuote(draft: QuoteDraft, look: QuoteLook, format: QuoteFormat) {
        if (quoteActions.busy) return
        quoteActions.busy = true
        lifecycleScope.launch {
            val saved = try {
                val bitmap = renderQuote(draft, look, format)
                withContext(Dispatchers.IO) { writeToGallery(bitmap) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            } finally {
                quoteActions.busy = false
            }
            Toast.makeText(this@ReaderActivity, if (saved) tr("Сохранено в галерею") else tr("Не удалось сохранить"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun writeToGallery(bitmap: Bitmap): Boolean {
        val name = "WikiFlerty_${System.currentTimeMillis()}.png"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = contentResolver
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/WikiFlerty")
                put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            val written = runCatching {
                resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
            }.getOrDefault(false)
            if (!written) {
                resolver.delete(uri, null, null)
                return false
            }
            values.clear()
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } else {
            @Suppress("DEPRECATION")
            val dir = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "WikiFlerty")
            dir.mkdirs()
            val file = java.io.File(dir, name)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            android.media.MediaScannerConnection.scanFile(this, arrayOf(file.path), arrayOf("image/png"), null)
            true
        }
    }

    private fun scrollPage(forward: Boolean) {
        lifecycleScope.launch {
            val moved = runCatching {
                navigator.ask("window.__wfPage ? window.__wfPage(${if (forward) 1 else -1}) : false")
            }.getOrNull()
            if (moved != "true") {
                if (settings.scroll) feedJump(forward, force = true) else go(forward, animated = false)
            }
        }
    }

    private val imageHrefs = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private val imageCache = object : android.util.LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 10).coerceIn(12L * 1024 * 1024, 40L * 1024 * 1024).toInt()) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    private fun inkImages(href: String, flashed: Boolean) {
        val before = inkImage
        inkJob?.cancel()
        if (imageHrefs[href] != true && !before) {
            inkImage = false
            return
        }
        inkJob = lifecycleScope.launch {
            var seen = false
            for (attempt in 0 until 6) {
                delay(if (attempt == 0) 220L else 300L)
                val state = runCatching { navigator.ask(INK_IMAGES_JS) }.getOrNull().orEmpty()
                seen = state.contains("img")
                if (!state.contains("wait")) break
            }
            inkImage = seen
            if ((seen || before) && !flashed) {
                ui.inkFlash++
                inkTurns = 0
            }
        }
    }

    private fun hasImages(href: String) {
        if (imageHrefs.containsKey(href)) return
        val pub = publication ?: return
        imageHrefs[href] = false
        lifecycleScope.launch(Dispatchers.IO) {
            val link = pub.readingOrder.firstOrNull { it.url().toString().substringBefore('#') == href } ?: return@launch
            val res = pub.get(link) ?: return@launch
            val bytes = runCatching { res.read().getOrNull() }.getOrNull()
            runCatching { res.close() }
            val html = bytes?.toString(Charsets.UTF_8) ?: return@launch
            imageHrefs[href] = Regex("<(img|image)\\b", RegexOption.IGNORE_CASE).containsMatchIn(html)
        }
    }

    private fun imageLink(href: String): org.readium.r2.shared.publication.Link? {
        val pub = publication ?: return null
        return (pub.resources + pub.readingOrder).firstOrNull { it.url().toString().substringBefore('#') == href }
    }

    private fun hrefOfImage(src: String): String? {
        val pub = publication ?: return null
        val path = android.net.Uri.decode(runCatching { java.net.URI(src).rawPath }.getOrNull() ?: return null).trimStart('/')
        if (path.isEmpty()) return null
        val links = pub.resources + pub.readingOrder
        val hit = links.map { android.net.Uri.decode(it.url().toString().substringBefore('#')).trimStart('/') to it }
            .filter { (h, _) -> h.isNotEmpty() && (path == h || path.endsWith("/$h")) }
            .maxByOrNull { it.first.length }
        return hit?.second?.url()?.toString()?.substringBefore('#')
    }

    private suspend fun loadImage(href: String, maxSide: Int): ImageBitmap? {
        val key = "$href|$maxSide"
        imageCache.get(key)?.let { return it }
        val link = imageLink(href) ?: return null
        val pub = publication ?: return null
        val image = withContext(Dispatchers.IO) {
            val res = pub.get(link) ?: return@withContext null
            val bytes = runCatching { res.read().getOrNull() }.getOrNull()
            runCatching { res.close() }
            bytes ?: return@withContext null
            runCatching {
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
            }.getOrNull()
        } ?: return null
        imageCache.put(key, image)
        return image
    }

    private fun shareIllustration(open: IllustrationOpen, strokes: List<com.flerty.wikiflerty.data.InkStroke>) {
        lifecycleScope.launch {
            val uri = withContext(Dispatchers.Default) {
                runCatching {
                    val bmp = open.image.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, true)
                    val canvas = android.graphics.Canvas(bmp)
                    val w = bmp.width.toFloat()
                    val h = bmp.height.toFloat()
                    strokes.forEach { s ->
                        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = s.color.toInt()
                            alpha = (255 * 0.9f).toInt()
                            style = android.graphics.Paint.Style.STROKE
                            strokeWidth = (s.width * w).coerceAtLeast(1f)
                            strokeCap = android.graphics.Paint.Cap.ROUND
                            strokeJoin = android.graphics.Paint.Join.ROUND
                        }
                        val p = s.points
                        if (p.size == 2) {
                            paint.style = android.graphics.Paint.Style.FILL
                            canvas.drawCircle(p[0] * w, p[1] * h, paint.strokeWidth / 2f, paint)
                        } else if (p.size >= 4) {
                            val path = android.graphics.Path()
                            path.moveTo(p[0] * w, p[1] * h)
                            var i = 2
                            while (i + 2 < p.size) {
                                path.quadTo(p[i] * w, p[i + 1] * h, (p[i] + p[i + 2]) / 2f * w, (p[i + 1] + p[i + 3]) / 2f * h)
                                i += 2
                            }
                            path.lineTo(p[p.size - 2] * w, p[p.size - 1] * h)
                            canvas.drawPath(path, paint)
                        }
                    }
                    val dir = java.io.File(cacheDir, "share").apply { mkdirs() }
                    val file = java.io.File(dir, "illustration.jpg")
                    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    androidx.core.content.FileProvider.getUriForFile(this@ReaderActivity, "$packageName.files", file)
                }.getOrNull()
            } ?: return@launch
            val intent = android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType("image/jpeg")
                .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.clipData = ClipData.newRawUri("illustration", uri)
            runCatching { startActivity(android.content.Intent.createChooser(intent, tr("Поделиться"))) }
        }
    }

    private fun openImage(src: String) {
        if (ui.illustration != null) return
        lifecycleScope.launch {
            val href = hrefOfImage(src) ?: return@launch
            val image = loadImage(href, 2048) ?: return@launch
            if (ui.selection != null) endSelection()
            ui.hideAll()
            app.feedback.play(FeedbackSound.Open)
            ui.illustration = IllustrationOpen(href, image, ui.chapter, navigator.currentLocator.value.toJSON().toString(), fromGallery = false, title = publication?.metadata?.title)
        }
    }

    private val illustrationActions by lazy {
        IllustrationActions(
            load = { href, side -> loadImage(href, side) },
            onFavorite = { open, on ->
                app.feedback.play(FeedbackSound.Star)
                lifecycleScope.launch { app.illustrations.upsert(bookId, open.href, open.chapter, open.locatorJson) { it.copy(favorite = on) } }
            },
            onStrokes = { open, strokes ->
                lifecycleScope.launch { app.illustrations.upsert(bookId, open.href, open.chapter, open.locatorJson) { it.copy(strokes = strokes) } }
            },
            onOpen = { item ->
                lifecycleScope.launch {
                    val image = loadImage(item.href, 2048) ?: run {
                        Toast.makeText(this@ReaderActivity, tr("Не удалось открыть"), Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    app.feedback.play(FeedbackSound.Open)
                    ui.illustration = IllustrationOpen(item.href, image, item.chapter, item.locatorJson, fromGallery = true, title = publication?.metadata?.title)
                }
            },
            onShare = { open, strokes -> shareIllustration(open, strokes) },
            onGoTo = { open ->
                val locator = ChapterSplit.fix(open.locatorJson?.let { runCatching { org.readium.r2.shared.publication.Locator.fromJSON(org.json.JSONObject(it)) }.getOrNull() })
                ui.illustration = null
                ui.hideAll()
                if (locator != null) {
                    rememberReturn()
                    veiled {
                        aim(locator)
                        navigator.go(locator, animated = false)
                    }
                }
            },
        )
    }

    private fun onStripTap(left: Boolean, winX: Float, winY: Float) {
        if (ui.selection != null) {
            endSelection()
            return
        }
        if (closeCard()) return
        val dualTaps = settings.dual && settings.dualMode == "tap"
        if (peopleNow.isEmpty() && wordsShown().isEmpty() && !dualTaps) {
            stripTurn(left)
            return
        }
        val view = currentWebView() ?: navigator.publicationView
        val loc = IntArray(2).also { view.getLocationInWindow(it) }
        val density = resources.displayMetrics.density
        val x = (winX - loc[0]) / density
        val y = (winY - loc[1]) / density
        lifecycleScope.launch {
            val js = "(function(){if(window.__wfDual&&window.__wfDual.at($x,$y))return \"d:\";var f=window.__wfFlagAt?window.__wfFlagAt($x,$y):\"\";return f?\"p:\"+f:\"\";})()"
            val raw = runCatching { navigator.ask(js) }.getOrNull()
            val hit = raw?.trim()?.let { if (it.startsWith("\"")) runCatching { org.json.JSONArray("[$it]").getString(0) }.getOrNull() else it }.orEmpty()
            when {
                hit.startsWith("d:") -> app.feedback.play(FeedbackSound.Tap)
                hit.startsWith("p:w:") -> {
                    app.feedback.play(FeedbackSound.Open)
                    showWord(hit.removePrefix("p:w:"))
                }
                hit.startsWith("p:") -> {
                    app.feedback.play(FeedbackSound.Open)
                    showPerson(hit.removePrefix("p:"))
                }
                else -> stripTurn(left)
            }
        }
    }

    private fun stripTurn(side: Boolean) {
        val s = settings
        val left = if (mirrored) !side else side
        if (s.edgeTaps && !s.scroll) {
            manualTurn(forward = !left || s.leftTapForward)
        } else {
            ui.panelsVisible = true
        }
    }

    private fun go(forward: Boolean, animated: Boolean): Boolean {
        lastGoAt = android.os.SystemClock.uptimeMillis()
        return if (forward) navigator.goForward(animated = animated) else navigator.goBackward(animated = animated)
    }

    private var manualTurnAt = 0L

    private fun restartAutoTimer() {
        manualTurnAt = android.os.SystemClock.uptimeMillis()
        if (ui.autoActive && !ui.autoPaused && !settings.scroll) {
            ui.autoProgress = 0f
            runAuto()
        }
    }

    private fun manualTurn(forward: Boolean) {
        restartAutoTimer()
        turn(forward)
    }

    private val gateOpen = Runnable { PageGate.release() }

    private var comingWeb = java.lang.ref.WeakReference<android.webkit.WebView>(null)
    private var comingAt = 0L

    private fun pageComing(): Boolean {
        if (!PageGate.guard) return false
        val front = frontWebView() ?: return false
        if (front.visibility == View.VISIBLE && front.alpha > 0.5f && front.progress >= 100) return false
        if (comingWeb.get() !== front) {
            comingWeb = java.lang.ref.WeakReference(front)
            comingAt = SystemClock.uptimeMillis()
        }
        return SystemClock.uptimeMillis() - comingAt < 8_000
    }

    private var owedJob: Job? = null
    private var owedTurns = 0
    private var owedForward = true

    private fun turnLater(forward: Boolean) {
        if (landJob?.isActive == true) return
        if (owedForward != forward) owedTurns = 0
        owedForward = forward
        owedTurns = (owedTurns + 1).coerceAtMost(2)
        if (owedJob?.isActive == true) return
        owedJob = lifecycleScope.launch {
            kotlinx.coroutines.withTimeoutOrNull(4_000) { while (pageComing()) delay(16) }
            delay(40)
            val n = owedTurns
            owedTurns = 0
            owedJob = null
            repeat(n) { k ->
                if (k > 0) delay(180)
                turn(owedForward)
            }
        }
    }

    private fun turn(forward: Boolean) {
        if (settings.scroll) {
            scrollPage(forward)
            return
        }
        if (pageComing()) {
            turnLater(forward)
            return
        }
        when (settings.animation) {
            PageAnimation.None -> go(forward, animated = false)
            PageAnimation.Curl, PageAnimation.Fade, PageAnimation.Cover, PageAnimation.Flip, PageAnimation.Depth -> requestTurn(forward, settings.animation)
        }
        resyncListening(byTurn = true)
    }

    private var capturing = false
    private var pendingTurn: Boolean? = null
    private var pendingCount = 0
    private var curlStart: Runnable? = null
    private val drainTurn = Runnable { drainPending() }

    private fun requestTurn(forward: Boolean, animation: PageAnimation) {
        if (capturing) {
            if (pendingTurn != forward) pendingCount = 0
            pendingTurn = forward
            pendingCount = (pendingCount + 1).coerceAtMost(4)
            return
        }
        if (turning && animation == PageAnimation.Curl && (curl.showing || curlStart != null)) {
            if (pendingTurn != forward) pendingCount = 0
            pendingTurn = forward
            pendingCount = (pendingCount + 1).coerceAtMost(4)
            curlStart?.let {
                curl.removeCallbacks(it)
                it.run()
            }
            curl.hurry(170)
            return
        }
        if (turning) finishTurnNow()
        if (animation == PageAnimation.Curl) curlTurn(forward) else animatedTurn(forward, animation)
    }

    private fun finishTurnNow() {
        curlStart?.let { curl.removeCallbacks(it) }
        curlStart = null
        snapshot.animate().setListener(null).cancel()
        val shown = curl.showing || snapshot.visibility == View.VISIBLE || navContainer.elevation != 0f
        turnAnimator?.cancel()
        curl.cancel()
        curlHide?.let { curl.removeCallbacks(it) }
        curlHide = null
        curl.hide()
        swipeReady = false
        resetTurnViews()
        if (shown) overlayHiddenAt = android.os.SystemClock.uptimeMillis()
        turnPre = null
        turnHold = null
        turnFinished()
    }

    private fun schedulePending() {
        bookArea.removeCallbacks(drainTurn)
        if (pendingCount > 0) bookArea.postDelayed(drainTurn, 110)
    }

    private fun drainPending() {
        val dir = pendingTurn ?: return
        if (pendingCount <= 0) {
            pendingTurn = null
            return
        }
        if (pageComing()) {
            pendingTurn = null
            pendingCount = 0
            turnLater(dir)
            return
        }
        pendingCount--
        if (pendingCount == 0) pendingTurn = null
        val animation = settings.animation
        if (settings.scroll || animation == PageAnimation.None) {
            go(dir, animated = false)
            schedulePending()
            return
        }
        requestTurn(dir, animation)
    }

    private fun animatedTurn(forward: Boolean, animation: PageAnimation) {
        turning = true
        capturing = true
        capturePage { bitmap ->
            capturing = false
            if (bitmap == null) {
                turning = false
                preGo {
                    go(forward, animated = false)
                    holdTurn { turnFinished() }
                }
                schedulePending()
                return@capturePage
            }
            prepareTurn(bitmap, forward, animation)
            preGo {
                val before = navigator.currentLocator.value
                if (!go(forward, animated = false)) {
                    resetTurnViews()
                    pendingTurn = null
                    pendingCount = 0
                    turnHold = null
                    turnFinished()
                    return@preGo
                }
                val (duration, easing) = turnSpec(animation)
                whenTurned(before) { holdTurn { runTurn(1f, duration, easing) { resetTurnViews(); turnFinished() } } }
                schedulePending()
            }
        }
    }

    private var turnSeq = 0

    private fun whenTurned(before: org.readium.r2.shared.publication.Locator, onReady: () -> Unit) {
        val seq = ++turnSeq
        val started = android.os.SystemClock.uptimeMillis()
        val view = bookArea
        var moved = 0
        fun check() {
            if (!turning || seq != turnSeq) return
            val waited = android.os.SystemClock.uptimeMillis() - started
            if (navigator.currentLocator.value != before) moved++
            if (moved >= 2 || waited >= 70) onReady() else view.postOnAnimation { check() }
        }
        view.postOnAnimation { check() }
    }

    private var turnAnimator: android.animation.ValueAnimator? = null
    private var turnForward = true
    private var turnKind = PageAnimation.Fade
    private var turnProgress = 0f
    private val navContainer: View by lazy { findViewById(R.id.page_frame) }
    private val ribbon: RibbonView by lazy { findViewById(R.id.page_ribbon) }
    private var ribbonOn = false

    private fun showRibbon(on: Boolean, animate: Boolean) {
        val accent = com.flerty.wikiflerty.ui.AppColors.Accent
        ribbon.setColors(
            androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.2f).compositeOver(accent).toArgb(),
            accent.toArgb(),
        )
        if (on == ribbonOn) return
        ribbonOn = on
        ribbon.animate().setListener(null).cancel()
        val h = ribbon.height.takeIf { it > 0 }?.toFloat() ?: (28 * resources.displayMetrics.density)
        if (!animate || !com.flerty.wikiflerty.ui.Motion.enabled) {
            ribbon.alpha = 1f
            ribbon.translationY = 0f
            ribbon.visibility = if (on) View.VISIBLE else View.INVISIBLE
            return
        }
        if (on) {
            if (ribbon.visibility != View.VISIBLE) {
                ribbon.alpha = 0f
                ribbon.translationY = -h
                ribbon.visibility = View.VISIBLE
            }
            ribbon.animate().alpha(1f).translationY(0f).setDuration(320).setInterpolator(DecelerateInterpolator(1.6f)).start()
        } else {
            ribbon.animate().alpha(0f).translationY(-h).setDuration(220).setInterpolator(android.view.animation.AccelerateInterpolator(1.2f))
                .withEndAction {
                    ribbon.visibility = View.INVISIBLE
                    ribbon.alpha = 1f
                    ribbon.translationY = 0f
                }.start()
        }
    }

    private fun turnSpec(animation: PageAnimation): Pair<Long, android.animation.TimeInterpolator> = when (animation) {
        PageAnimation.Fade -> 280L to DecelerateInterpolator(1.4f)
        PageAnimation.Flip -> 430L to android.view.animation.AccelerateInterpolator(1.3f)
        PageAnimation.Depth -> 360L to DecelerateInterpolator(1.4f)
        else -> 320L to DecelerateInterpolator(1.4f)
    }

    private fun prepareTurn(bitmap: Bitmap, forward: Boolean, animation: PageAnimation) {
        turnAnimator?.cancel()
        turnForward = forward
        turnKind = animation
        turnProgress = 0f
        decorTurn = pageDecorOn()
        snapshot.elevation = if (decorTurn) 0f else 16 * resources.displayMetrics.density
        snapshot.animate().setListener(null).cancel()
        snapshot.setImageBitmap(bitmap)
        snapshot.alpha = 1f
        snapshot.translationX = 0f
        snapshot.rotationY = 0f
        snapshot.scaleX = 1f
        snapshot.scaleY = 1f
        val w = bookArea.width.toFloat()
        val camera = 9000 * resources.displayMetrics.density
        if (animation == PageAnimation.Flip) {
            snapshot.pivotX = 0f
            snapshot.pivotY = bookArea.height / 2f
            snapshot.cameraDistance = camera
            navContainer.pivotX = 0f
            navContainer.pivotY = bookArea.height / 2f
            navContainer.cameraDistance = camera
        }
        if (incoming(animation, forward)) {
            preRasterPages()
            navContainer.outlineProvider = ViewOutlineProvider.BOUNDS
            navContainer.elevation = if (decorTurn) 0f else 18 * resources.displayMetrics.density
        }
        snapshot.visibility = View.VISIBLE
        ui.pageTurning = true
        applyTurn(0f)
    }

    private var revealed = false

    private fun revealPages() {
        val view = navContainer
        view.postOnAnimation {
            view.postOnAnimation {
                view.animate().alpha(1f).setDuration(if (com.flerty.wikiflerty.ui.Motion.enabled) 240 else 0).setInterpolator(DecelerateInterpolator(1.4f)).start()
            }
        }
    }

    private val lowRam by lazy { getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true }

    private fun rasterWebViews(root: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        fun walk(v: View) {
            if (v is android.webkit.WebView) {
                val want = mySession == null && !lowRam
                if (v.settings.offscreenPreRaster != want) v.settings.offscreenPreRaster = want
                if (!v.settings.blockNetworkLoads) v.settings.blockNetworkLoads = true
                if (v.isVerticalScrollBarEnabled) v.isVerticalScrollBarEnabled = false
                if (v.isHorizontalScrollBarEnabled) v.isHorizontalScrollBarEnabled = false
                return
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
    }

    private class Stuck(val since: Long, var stage: Int = 0, var at: Long = since)

    private val stuck = java.util.WeakHashMap<android.webkit.WebView, Stuck>()

    private fun onScreen(v: View): Boolean {
        val r = Rect()
        if (!v.isShown || !v.getGlobalVisibleRect(r)) return false
        val area = Rect()
        if (!bookArea.getGlobalVisibleRect(area)) return false
        return r.width() > area.width() / 2 && Rect.intersects(r, area)
    }

    private fun wake(v: android.webkit.WebView, rest: Long = 300) {
        v.alpha = 0.02f
        v.visibility = View.VISIBLE
        v.invalidate()
        runCatching {
            v.postVisualStateCallback(SystemClock.uptimeMillis(), object : android.webkit.WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) {
                    if (stuck.remove(v) == null) return
                    v.animate().alpha(1f).setStartDelay(rest).setDuration(if (com.flerty.wikiflerty.ui.Motion.enabled) 180 else 0).start()
                }
            })
        }
    }

    private fun showSoon(fragment: androidx.fragment.app.Fragment, root: View) {
        if (!PageGate.soon) return
        fun find(v: View): android.webkit.WebView? {
            if (v is android.webkit.WebView) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        val web = find(root) ?: return
        if (web.visibility != View.INVISIBLE) return
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            while (web.visibility == View.INVISIBLE && web.progress < 100) delay(24)
            delay(60)
            if (web.visibility != View.INVISIBLE) return@launch
            stuck.getOrPut(web) { Stuck(SystemClock.uptimeMillis()) }
            wake(web, 0)
        }
    }

    private val blankWatch = object : Runnable {
        override fun run() {
            if (!::bookArea.isInitialized) return
            freeNavigator()
            val now = SystemClock.uptimeMillis()
            fun walk(v: View) {
                if (v is android.webkit.WebView) {
                    val waiting = v.visibility == View.INVISIBLE || v.alpha < 0.5f
                    if (!waiting || !onScreen(v.parent as? View ?: v)) {
                        if (!waiting) stuck.remove(v)
                        return
                    }
                    val s = stuck.getOrPut(v) { Stuck(now) }
                    val slow = v.progress < 100
                    when {
                        s.stage in 1..2 && now - s.at <= (if (s.stage == 1) 2500 else 4000) -> wake(v)
                        s.stage == 0 && now - s.at > 2200 -> {
                            s.stage = 1
                            s.at = now
                            wake(v)
                        }
                        s.stage == 1 && now - s.at > (if (slow) 9_000 else 2_500) -> {
                            s.stage = 2
                            s.at = now
                            runCatching { v.reload() }
                            wake(v)
                        }
                        s.stage == 2 && now - s.at > (if (slow) 14_000 else 4_000) && now - lastReboot > 30_000 -> {
                            s.stage = 3
                            reboot()
                        }
                    }
                    return
                }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(bookArea)
            bookArea.removeCallbacks(this)
            bookArea.postDelayed(this, if (stuck.isEmpty()) 1_200 else 600)
        }
    }

    private var restarting = false

    private val navigatorState by lazy {
        runCatching {
            val type = org.readium.r2.navigator.epub.EpubNavigatorFragment::class.java
            val state = type.getDeclaredField("state").apply { isAccessible = true }
            val notify = type.getDeclaredMethod("notifyCurrentLocation").apply { isAccessible = true }
            val ready = Class.forName(type.name + "\$State\$Ready").getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
            val loading = Class.forName(type.name + "\$State\$Loading")
            Triple(state, notify, ready to loading)
        }.getOrNull()
    }

    private fun freeNavigator() {
        if (!::navigator.isInitialized || navigator.view == null) return
        val (field, notify, kinds) = navigatorState ?: return
        runCatching {
            if (!kinds.second.isInstance(field.get(navigator))) return
            val front = frontWebView() ?: return
            if (front.progress < 100 || front.visibility != View.VISIBLE) return
            field.set(navigator, kinds.first)
            notify.invoke(navigator)
        }
    }

    private fun frontWebView(): android.webkit.WebView? {
        var best: android.webkit.WebView? = null
        var most = 0
        val r = Rect()
        fun walk(v: View) {
            if (v is android.webkit.WebView && (v.parent as? View)?.isShown == true && v.getGlobalVisibleRect(r) && r.width() * r.height() > most) {
                most = r.width() * r.height()
                best = v
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(navigator.publicationView)
        return best
    }

    private fun shownPlace(): org.readium.r2.shared.publication.Locator? {
        val url = frontWebView()?.url?.substringBefore('#') ?: return null
        val known = navigator.currentLocator.value.href.toString().substringBefore('#')
        if (known.isEmpty() || url.endsWith("/$known")) return null
        val pub = app.readerSession?.publication ?: return null
        val link = pub.readingOrder.firstOrNull { url.endsWith("/" + it.url().toString()) } ?: return null
        return pub.locatorFromLink(link)
    }

    private fun reboot() {
        if (isFinishing || isDestroyed || !::navigator.isInitialized) return
        if (app.readerSession == null) return
        val now = shownPlace() ?: navigator.currentLocator.value
        val here = goTarget?.takeIf { SystemClock.uptimeMillis() - goTargetAt < 15_000 && it.href.toString().substringBefore('#') != now.href.toString().substringBefore('#') } ?: now
        val start = if (here.locations.progression != null) here.copy(text = org.readium.r2.shared.publication.Locator.Text()) else here
        flushProgress()
        restarting = true
        lastReboot = SystemClock.uptimeMillis()
        app.restartReader(start)
        startActivity(Intent(this, ReaderActivity::class.java))
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private var goTarget: org.readium.r2.shared.publication.Locator? = null
    private var goTargetAt = 0L

    private var landJob: kotlinx.coroutines.Job? = null

    private fun pageShown(): Boolean = (currentWebView() as? android.webkit.WebView)?.let { it.visibility == View.VISIBLE && it.alpha > 0.5f } == true

    private fun aim(target: org.readium.r2.shared.publication.Locator) {
        goTarget = target
        goTargetAt = SystemClock.uptimeMillis()
        if (!::navigator.isInitialized) return
        val href = target.href.toString().substringBefore('#')
        if (navigator.currentLocator.value.href.toString().substringBefore('#') == href) return
        PageGate.open(href)
        landJob?.cancel()
        landJob = lifecycleScope.launch {
            for (attempt in 0..1) {
                val arrived = kotlinx.coroutines.withTimeoutOrNull(if (attempt == 0) 1600L else 2000L) {
                    navigator.currentLocator.first { it.href.toString().substringBefore('#') == href }
                } != null
                if (arrived) {
                    if (pageShown()) return@launch
                    delay(900)
                    if (pageShown()) return@launch
                }
                if (goTarget !== target) return@launch
                if (attempt == 0) navigator.go(target, animated = false)
            }
            val end = SystemClock.uptimeMillis() + 12_000
            while (goTarget === target && SystemClock.uptimeMillis() < end && (frontWebView()?.progress ?: 100) < 100) delay(200)
            kotlinx.coroutines.withTimeoutOrNull(2_500) { while (goTarget === target && !(pageShown() && navigator.currentLocator.value.href.toString().substringBefore('#') == href)) delay(60) }
            if (goTarget === target && pageShown() && navigator.currentLocator.value.href.toString().substringBefore('#') == href) return@launch
            if (goTarget === target && !isFinishing && SystemClock.uptimeMillis() - lastReboot > 20_000) reboot()
        }
    }

    private fun preRasterPages() {
        if (::bookArea.isInitialized) rasterWebViews(bookArea)
    }

    private val inkPainted = java.util.WeakHashMap<android.webkit.WebView, Int>()

    private fun inkSurface() {
        if (!::bookArea.isInitialized) return
        val ink = settings.pageTheme == PageTheme.Ink
        val color = if (ink) settings.pageTheme.background.toInt() else android.graphics.Color.TRANSPARENT
        fun walk(v: View) {
            if (v is android.webkit.WebView) {
                val was = inkPainted[v]
                if (was != color && (ink || was != null)) {
                    v.setBackgroundColor(color)
                    inkPainted[v] = color
                }
                return
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(bookArea)
    }

    private fun refreshPages() {
        if (!::bookArea.isInitialized) return
        bookArea.postDelayed({
            fun walk(v: View) {
                if (v is android.webkit.WebView) {
                    v.invalidate()
                    return
                }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(bookArea)
        }, 160)
    }

    private fun incoming(animation: PageAnimation, forward: Boolean) = when (animation) {
        PageAnimation.Cover -> forward
        PageAnimation.Flip, PageAnimation.Depth -> !forward
        else -> false
    }

    private fun applyTurn(p: Float) {
        turnProgress = p
        val w = bookArea.width.toFloat()
        val forward = turnForward
        when (turnKind) {
            PageAnimation.Fade -> snapshot.alpha = 1f - p
            PageAnimation.Flip -> if (forward) {
                snapshot.rotationY = -95f * p
                snapshot.alpha = 1f - 0.4f * p
            } else {
                navContainer.rotationY = -95f * (1f - p)
                navContainer.alpha = 0.6f + 0.4f * p
                if (snapBare) snapshot.alpha = 1f - p
            }
            PageAnimation.Depth -> if (forward) {
                val k = 1f - 0.16f * p
                snapshot.scaleX = k
                snapshot.scaleY = k
                snapshot.alpha = 1f - p
                snapshot.translationX = -w * 0.12f * p
            } else {
                val k = 0.84f + 0.16f * p
                navContainer.scaleX = k
                navContainer.scaleY = k
                navContainer.alpha = p
                navContainer.translationX = -w * 0.12f * (1f - p)
                if (snapBare) snapshot.alpha = 1f - p
            }
            PageAnimation.Cover -> if (forward) {
                navContainer.translationX = w * (1f - p)
                if (snapBare) snapshot.alpha = 1f - p
            } else snapshot.translationX = w * p
            else -> snapshot.translationX = (if (forward) -w else w) * p
        }
        if (decorTurn) {
            if (!snapBare) {
                snapshot.translationX = 0f
                snapshot.rotationY = 0f
                snapshot.scaleX = 1f
                snapshot.scaleY = 1f
            }
            if (turnKind != PageAnimation.Fade) {
                snapshot.alpha = (1f - p / 0.5f).coerceIn(0f, 1f)
                navContainer.alpha = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
            }
        }
    }

    private fun runTurn(to: Float, duration: Long, easing: android.animation.TimeInterpolator, delay: Long = 0, onEnd: () -> Unit) {
        turnAnimator?.cancel()
        turnAnimator = android.animation.ValueAnimator.ofFloat(turnProgress, to).apply {
            this.duration = duration
            startDelay = delay
            interpolator = easing
            addUpdateListener { applyTurn(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var done = false
                override fun onAnimationEnd(animation: android.animation.Animator) = finish()
                override fun onAnimationCancel(animation: android.animation.Animator) = finish()
                private fun finish() {
                    if (done) return
                    done = true
                    turnAnimator = null
                    onEnd()
                }
            })
            start()
        }
    }

    private fun resetTurnViews() {
        navContainer.translationX = 0f
        navContainer.rotationY = 0f
        navContainer.scaleX = 1f
        navContainer.scaleY = 1f
        navContainer.alpha = 1f
        navContainer.elevation = 0f
        hideSnapshot()
    }

    private fun hideSnapshot() {
        snapshot.visibility = View.GONE
        snapshot.setImageDrawable(null)
        snapshot.translationX = 0f
        snapshot.alpha = 1f
        snapshot.rotationY = 0f
        snapshot.scaleX = 1f
        snapshot.scaleY = 1f
        turning = false
    }

    private fun curlTurn(forward: Boolean) {
        turning = true
        capturing = true
        capturePage { bitmap ->
            capturing = false
            if (bitmap == null) {
                turning = false
                preGo {
                    go(forward, animated = false)
                    holdTurn { turnFinished() }
                }
                schedulePending()
                return@capturePage
            }
            curl.paper = settings.pageTheme.background.toInt()
            snapshot.elevation = if (pageDecorOn()) 0f else 16 * resources.displayMetrics.density
            snapshot.setImageBitmap(bitmap)
            snapshot.alpha = 1f
            snapshot.rotationY = 0f
            snapshot.visibility = View.VISIBLE
            ui.pageTurning = true
            preGo { curlGo(bitmap, forward) }
        }
    }

    private fun preGo(next: () -> Unit) {
        val pre = turnPre
        turnPre = null
        if (pre == null) next() else lifecycleScope.launch { runCatching { pre() }; next() }
    }

    private fun curlGo(bitmap: Bitmap, forward: Boolean) {
        run {
            if (!go(forward, animated = false)) {
                hideSnapshot()
                pendingTurn = null
                pendingCount = 0
                turnHold = null
                turnFinished()
                return
            }
            val start = Runnable {
                curlStart = null
                curl.play(bitmap, forward, duration = if (pendingCount > 0) 340 else 570, onShown = {
                    snapshot.visibility = View.GONE
                    snapshot.setImageDrawable(null)
                }) {
                    curl.hide()
                    turning = false
                    turnFinished()
                    if (pendingCount > 0) {
                        bookArea.removeCallbacks(drainTurn)
                        drainPending()
                    }
                }
            }
            curlStart = start
            holdTurn { if (curlStart === start) curl.postDelayed(start, 60) }
            schedulePending()
        }
    }

    private enum class SwipeState { Idle, Watching, Ignored, Dragging }

    private var swipeState = SwipeState.Idle
    private var swipeX0 = 0f
    private var swipeRawX0 = 0f
    private var lastGoAt = 0L
    private var overlayHiddenAt = 0L
    private var swipeY0 = 0f
    private var swipeX = 0f
    private var swipeY = 0f
    private var swipeDown = 0L
    private var swipeForward = true
    private var swipeReady = false
    private var swipeReleased = false
    private var swipeComplete = false
    private var swipeVelocity: android.view.VelocityTracker? = null
    private var curlHide: Runnable? = null
    private var heldProgress: Pair<Double, Int?>? = null

    private fun releaseHeldProgress() {
        val held = heldProgress ?: return
        heldProgress = null
        ui.progression = held.first
        ui.position = held.second
    }

    private fun swipeAllowed(): Boolean {
        val s = settings
        if (s.scroll) return false
        if (s.animation == PageAnimation.None) return false
        return ui.sheet == null && ui.selection == null && ui.footnote == null && ui.illustration == null
    }

    private fun overPanels(ev: android.view.MotionEvent): Boolean {
        if (!ui.panelsVisible) return false
        val loc = IntArray(2).also { window.decorView.getLocationOnScreen(it) }
        val y = ev.rawY - loc[1]
        return y <= ui.topPanelBottom || y >= ui.bottomPanelTop
    }

    private lateinit var pageZoom: PageZoomView
    private var zoomHeld = false

    private val zoomBack = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (::pageZoom.isInitialized) pageZoom.close()
            isEnabled = false
        }
    }

    private fun zoomAllowed(): Boolean =
        ui.sheet == null && ui.illustration == null && ui.selection == null && ui.footnote == null && swipeState != SwipeState.Dragging && !turning

    private fun startZoom(ev: android.view.MotionEvent) {
        val ticket = pageZoom.begin(ev)
        val web = currentWebView() as? android.webkit.WebView
        if (web == null || web.width <= 0 || web.height <= 0) {
            pageZoom.fail(ticket)
            return
        }
        val at = IntArray(2).also { web.getLocationInWindow(it) }
        val fx = ((ev.getX(0) + ev.getX(1)) / 2f - at[0]) / web.width
        val fy = ((ev.getY(0) + ev.getY(1)) / 2f - at[1]) / web.height
        lifecycleScope.launch {
            val raw = jsString(webJs(web, "window.__wfImgBox ? window.__wfImgBox($fx, $fy) : ''"))
            val box = raw?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
            val href = box?.optString("src")?.let { hrefOfImage(it) }
            val image = href?.let { loadImage(it, 2560) }
            if (box == null || image == null) {
                pageZoom.fail(ticket)
                return@launch
            }
            val rect = android.graphics.RectF(
                at[0] + box.optDouble("l").toFloat() * web.width,
                at[1] + box.optDouble("t").toFloat() * web.height,
                at[0] + (box.optDouble("l") + box.optDouble("w")).toFloat() * web.width,
                at[1] + (box.optDouble("t") + box.optDouble("h")).toFloat() * web.height,
            )
            pageZoom.show(ticket, image.asAndroidBitmap(), rect)
        }
    }

    private var brightState = 0
    private var brightX0 = 0f
    private var brightY0 = 0f
    private var brightFrom = 0.5f
    private var brightValue = 0.5f

    private fun brightnessGesture(ev: android.view.MotionEvent): Boolean {
        val s = settings
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                brightState = 0
                if (!s.brightnessSwipe || s.scroll || ui.sheet != null || ui.selection != null || ui.panelsVisible || overPanels(ev)) return false
                val area = areaOrigin()
                val edge = 28f * resources.displayMetrics.density
                val x = ev.rawX - area[0]
                val y = ev.rawY - area[1]
                if (x < 0f || x > edge || y < 0f || y > bookArea.height) return false
                brightState = 1
                brightX0 = ev.rawX
                brightY0 = ev.rawY
                return false
            }
            android.view.MotionEvent.ACTION_POINTER_DOWN -> {
                if (brightState == 1) brightState = 0
                return brightState == 2
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (brightState == 1) {
                    val slop = android.view.ViewConfiguration.get(this).scaledTouchSlop * 1.5f
                    val dx = ev.rawX - brightX0
                    val dy = ev.rawY - brightY0
                    if (kotlin.math.abs(dy) > slop && kotlin.math.abs(dy) > kotlin.math.abs(dx) * 1.6f) {
                        brightState = 2
                        brightFrom = if (s.brightness < 0) 0.5f else s.brightness.toFloat()
                        brightY0 = ev.rawY
                        brightValue = brightFrom
                        val cancel = android.view.MotionEvent.obtain(ev).apply { action = android.view.MotionEvent.ACTION_CANCEL }
                        super.dispatchTouchEvent(cancel)
                        cancel.recycle()
                        swipeVelocity?.recycle()
                        swipeVelocity = null
                        swipeState = SwipeState.Ignored
                        ui.brightnessHint = (brightValue * 100).roundToInt()
                    } else if (kotlin.math.abs(dx) > slop) {
                        brightState = 0
                    }
                }
                if (brightState == 2) {
                    val span = (bookArea.height * 0.8f).coerceAtLeast(1f)
                    brightValue = (brightFrom - (ev.rawY - brightY0) / span).coerceIn(0.03f, 1f)
                    ui.brightnessHint = (brightValue * 100).roundToInt()
                    setWindowBrightness(brightValue.toDouble())
                    return true
                }
                return false
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                val active = brightState == 2
                brightState = 0
                if (active) {
                    ui.brightnessHint = null
                    val v = brightValue.toDouble()
                    app.readerSettings.update { it.copy(brightness = v) }
                    return true
                }
                return false
            }
        }
        return brightState == 2
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (!::curl.isInitialized) return super.dispatchTouchEvent(ev)
        if (::pageZoom.isInitialized) {
            if (pageZoom.shown || zoomHeld) {
                pageZoom.touch(ev)
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP || ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) zoomHeld = false
                if (!pageZoom.shown && !pageZoom.owns && !zoomHeld) zoomBack.isEnabled = false
                return true
            }
            if (ev.actionMasked == android.view.MotionEvent.ACTION_POINTER_DOWN && ev.pointerCount == 2 && zoomAllowed() && !overPanels(ev)) {
                val cancel = android.view.MotionEvent.obtain(ev).apply { action = android.view.MotionEvent.ACTION_CANCEL }
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
                swipeVelocity?.recycle()
                swipeVelocity = null
                swipeState = SwipeState.Ignored
                zoomHeld = true
                startZoom(ev)
                return true
            }
        }
        if (brightnessGesture(ev)) return true
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                swipeVelocity?.recycle()
                swipeVelocity = null
                val area = areaOrigin()
                val inside = ev.rawX >= area[0] && ev.rawX <= area[0] + bookArea.width && ev.rawY >= area[1] && ev.rawY <= area[1] + bookArea.height
                swipeState = if (inside && swipeAllowed() && !overPanels(ev) && !TouchShields.hit(ev.x, ev.y)) SwipeState.Watching else SwipeState.Ignored
                if (swipeState == SwipeState.Watching) {
                    swipeRawX0 = ev.rawX
                    swipeX0 = localX(ev.rawX, area)
                    swipeY0 = ev.rawY - area[1]
                    swipeX = swipeX0
                    swipeY = swipeY0
                    swipeDown = ev.eventTime
                    swipeVelocity = android.view.VelocityTracker.obtain().also { it.addMovement(ev) }
                }
            }
            android.view.MotionEvent.ACTION_POINTER_DOWN -> if (swipeState == SwipeState.Watching) swipeState = SwipeState.Ignored
        }
        when (swipeState) {
            SwipeState.Watching -> {
                swipeVelocity?.addMovement(ev)
                if (ev.actionMasked == android.view.MotionEvent.ACTION_MOVE) {
                    val area = areaOrigin()
                    val x = localX(ev.rawX, area)
                    val y = ev.rawY - area[1]
                    val dx = x - swipeX0
                    val dy = y - swipeY0
                    val slop = android.view.ViewConfiguration.get(this).scaledTouchSlop
                    if (kotlin.math.abs(dx) > slop && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.1f) {
                        swipeState = SwipeState.Dragging
                        swipeX = x
                        swipeY = y
                        val cancel = android.view.MotionEvent.obtain(ev).apply { action = android.view.MotionEvent.ACTION_CANCEL }
                        super.dispatchTouchEvent(cancel)
                        cancel.recycle()
                        ui.panelsVisible = false
                        restartAutoTimer()
                        if (pageComing()) {
                            swipeState = SwipeState.Ignored
                            turnLater(dx < 0)
                            return true
                        }
                        startSwipe(forward = dx < 0)
                        return true
                    } else if (ev.eventTime - swipeDown > android.view.ViewConfiguration.getLongPressTimeout() && kotlin.math.abs(dx) < slop * 2 && kotlin.math.abs(dy) < slop * 2) {
                        swipeState = SwipeState.Ignored
                    }
                }
                if (swipeState == SwipeState.Watching && (ev.actionMasked == android.view.MotionEvent.ACTION_MOVE || ev.actionMasked == android.view.MotionEvent.ACTION_UP)) {
                    val still = android.view.MotionEvent.obtain(ev)
                    still.offsetLocation(swipeRawX0 - ev.rawX, 0f)
                    val handled = super.dispatchTouchEvent(still)
                    still.recycle()
                    if (ev.actionMasked == android.view.MotionEvent.ACTION_UP) swipeState = SwipeState.Idle
                    return handled
                }
            }
            SwipeState.Dragging -> {
                swipeVelocity?.addMovement(ev)
                val area = areaOrigin()
                swipeX = localX(ev.rawX, area)
                swipeY = ev.rawY - area[1]
                when (ev.actionMasked) {
                    android.view.MotionEvent.ACTION_MOVE -> if (swipeReady) {
                        if (settings.animation == PageAnimation.Curl) curl.drag(swipeCornerX(), swipeCornerY()) else applyTurn(swipeProgress())
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        val tracker = swipeVelocity
                        tracker?.computeCurrentVelocity(1000)
                        val vx = (tracker?.xVelocity ?: 0f).let { if (mirrored) -it else it }
                        tracker?.recycle()
                        swipeVelocity = null
                        val dist = if (swipeForward) swipeX0 - swipeX else swipeX - swipeX0
                        val fling = 700 * resources.displayMetrics.density
                        val towards = if (swipeForward) -vx else vx
                        val w = bookArea.width.toFloat().coerceAtLeast(1f)
                        val shown = if (settings.animation == PageAnimation.Curl) {
                            (if (swipeForward) w - swipeCornerX() else swipeCornerX()) / w
                        } else {
                            swipeProgress()
                        }
                        val enough = shown > 0.3f || dist > w * 0.22f
                        swipeComplete = ev.actionMasked == android.view.MotionEvent.ACTION_UP &&
                            (towards > fling || (enough && towards > -fling))
                        swipeReleased = true
                        swipeState = SwipeState.Idle
                        if (swipeComplete || !swipeReady) releaseHeldProgress()
                        if (swipeReady) endSwipe()
                    }
                }
                return true
            }
            else -> Unit
        }
        return super.dispatchTouchEvent(ev)
    }

    private val mirrored: Boolean get() = ui.comicMode == ComicModes.RTL

    private fun areaOrigin(): IntArray {
        val parent = IntArray(2).also { (bookArea.parent as View).getLocationOnScreen(it) }
        return intArrayOf(parent[0] + bookArea.left, parent[1] + bookArea.top)
    }

    private fun localX(rawX: Float, origin: IntArray): Float {
        val x = rawX - origin[0]
        return if (mirrored) bookArea.width - x else x
    }

    private fun applyComicMirror() {
        if (!::navigator.isInitialized) return
        lifecycleScope.launch {
            runCatching {
                navigator.ask(
                    "(function(){var r=document.documentElement;r.classList.toggle('wf-webtoon',${ui.comicMode == ComicModes.WEBTOON});return !!document.querySelector('div.page[id^=page]');})()",
                )
            }.getOrNull()?.let { if (it.trim() == "true") ui.comic = true }
        }
    }

    private fun setComicMode(mode: String) {
        val before = ui.comicMode
        if (before == mode) return
        ComicModes.set(this, bookId, mode)
        ui.comicMode = mode
        val restart = before == ComicModes.WEBTOON || mode == ComicModes.WEBTOON
        if (!com.flerty.wikiflerty.ui.Motion.enabled) {
            if (restart) reboot() else applyComicMirror()
            return
        }
        lifecycleScope.launch {
            veilOut()
            if (restart) {
                app.veilNext = true
                reboot()
            } else {
                applyComicMirror()
                veilIn(420)
            }
        }
    }

    private fun swipeCornerX(): Float {
        val w = bookArea.width.toFloat()
        return if (swipeForward) {
            val k = w * 1.15f / maxOf(swipeX0, w * 0.35f)
            (w - (swipeX0 - swipeX).coerceAtLeast(0f) * k).coerceAtLeast(-w)
        } else {
            val k = w * 1.15f / maxOf(w - swipeX0, w * 0.35f)
            ((swipeX - swipeX0).coerceAtLeast(0f) * k).coerceAtMost(2 * w)
        }
    }

    private fun swipeCornerY(): Float {
        val w = bookArea.width.toFloat()
        val h = bookArea.height.toFloat()
        val cx = swipeCornerX()
        val t = (if (swipeForward) (w - cx) else cx) / (2 * w)
        val lift = kotlin.math.sin(Math.PI * t.coerceIn(0f, 1f)).toFloat() * h * 0.12f
        return (h - lift - (swipeY0 - swipeY) * 0.6f).coerceIn(h * 0.35f, h)
    }

    private fun startSwipe(forward: Boolean) {
        swipeForward = forward
        swipeReady = false
        swipeReleased = false
        swipeComplete = false
        bookArea.removeCallbacks(drainTurn)
        pendingTurn = null
        pendingCount = 0
        if (turning) finishTurnNow()
        val animation = settings.animation
        turning = true
        capturing = true
        capturePage { bitmap ->
            capturing = false
            if (bitmap == null) {
                turning = false
                swipeReady = false
                return@capturePage
            }
            if (animation == PageAnimation.Curl) {
                snapshot.elevation = if (pageDecorOn()) 0f else 16 * resources.displayMetrics.density
                snapshot.setImageBitmap(bitmap)
                snapshot.alpha = 1f
                snapshot.rotationY = 0f
                snapshot.translationX = 0f
                snapshot.visibility = View.VISIBLE
                ui.pageTurning = true
                if (!go(forward, animated = false)) {
                    hideSnapshot()
                    swipeReady = false
                    return@capturePage
                }
                curl.paper = settings.pageTheme.background.toInt()
                curl.begin(bitmap, forward, onShown = {
                    if (swipeState == SwipeState.Dragging || swipeReleased) {
                        snapshot.visibility = View.GONE
                        snapshot.setImageDrawable(null)
                    }
                })
                swipeReady = true
                if (swipeReleased) endSwipe() else curl.drag(swipeCornerX(), swipeCornerY())
            } else {
                prepareTurn(bitmap, forward, animation)
                if (!go(forward, animated = false)) {
                    resetTurnViews()
                    swipeReady = false
                    return@capturePage
                }
                swipeReady = true
                if (swipeReleased) endSwipe() else applyTurn(swipeProgress())
            }
        }
    }

    private fun afterRender(block: () -> Unit) {
        var hide: Runnable? = null
        hide = Runnable {
            curl.postOnAnimation {
                curl.postOnAnimation {
                    if (curlHide === hide) {
                        curlHide = null
                        block()
                        releaseHeldProgress()
                    }
                }
            }
        }
        curlHide = hide
        curl.postDelayed(hide, 150)
    }

    private fun swipeProgress(): Float {
        val w = bookArea.width.toFloat().coerceAtLeast(1f)
        val dist = if (swipeForward) swipeX0 - swipeX else swipeX - swipeX0
        return (dist / (w * 0.85f)).coerceIn(0f, 1f)
    }

    private fun endSwipe() {
        val animation = settings.animation
        val forward = swipeForward
        if (animation != PageAnimation.Curl) {
            swipeReady = false
            val (full, _) = turnSpec(animation)
            val complete = swipeComplete
            val target = if (complete) 1f else 0f
            val share = kotlin.math.abs(target - turnProgress)
            runTurn(target, (90 + full * share).toLong(), DecelerateInterpolator(1.3f)) {
                if (complete) {
                    resetTurnViews()
                    resyncListening(byTurn = true)
                } else {
                    go(!forward, animated = false)
                    afterRender {
                        resetTurnViews()
                    }
                }
            }
            return
        }
        swipeReady = false
        curl.release(swipeComplete) { done ->
            if (done) {
                curl.hide()
                turning = false
                resyncListening(byTurn = true)
            } else {
                go(!forward, animated = false)
                afterRender {
                    curl.hide()
                    turning = false
                }
            }
        }
    }

    private var revealing = false

    private fun themeReveal(x: Float, y: Float, apply: () -> Unit) {
        val decor = window.decorView as? android.view.ViewGroup
        if (revealing || !com.flerty.wikiflerty.ui.Motion.enabled || decor == null || decor.width == 0 || decor.height == 0) {
            apply()
            return
        }
        revealing = true
        val cx = if (x >= 0f) x else decor.width / 2f
        val cy = if (y >= 0f) y else decor.height / 2f
        val ring = selectionAccent()
        fun show(bitmap: Bitmap?) {
            if (bitmap == null) {
                revealing = false
                apply()
                return
            }
            val cover = RevealCover(this, bitmap, cx, cy, ring)
            decor.addView(cover, android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
            cover.post {
                apply()
                var finished = false
                val end = {
                    if (!finished) {
                        finished = true
                        decor.removeView(cover)
                        bitmap.recycle()
                        revealing = false
                    }
                }
                cover.postDelayed({ cover.start(end) }, 120)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            try {
                PixelCopy.request(window, bitmap, { result -> show(if (result == PixelCopy.SUCCESS) bitmap else null) }, Handler(Looper.getMainLooper()))
            } catch (e: IllegalArgumentException) {
                show(null)
            }
        } else {
            show(runCatching { decor.drawToBitmap() }.getOrNull())
        }
    }

    private fun capturePage(onReady: (Bitmap?) -> Unit) {
        val now = android.os.SystemClock.uptimeMillis()
        val settle = maxOf(0L, 90L - (now - lastGoAt))
        val overlay = now - overlayHiddenAt < 50L
        if (settle > 0L || overlay) {
            val view = bookArea
            val run = Runnable { view.postOnAnimation { view.postOnAnimation { copyPage(onReady) } } }
            if (settle > 0L) view.postDelayed(run, settle) else run.run()
            return
        }
        copyPage(onReady)
    }

    private var snapCut = 0
    private var snapBare = false
    private var decorTurn = false

    private fun bareTurns() = pageDecorOn() && !settings.scroll && settings.animation != PageAnimation.Curl && settings.animation != PageAnimation.Fade && settings.animation != PageAnimation.None

    private val pageRing = arrayOfNulls<Bitmap>(2)
    private var pageRingAt = 0
    private var ownShot = false
    private val dropRing = Runnable { pageRing.fill(null) }

    private fun pageShot(w: Int, h: Int, clear: Boolean): Bitmap {
        if (ownShot) {
            ownShot = false
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }
        bookArea.removeCallbacks(dropRing)
        bookArea.postDelayed(dropRing, 20_000)
        pageRingAt = (pageRingAt + 1) % pageRing.size
        val ready = pageRing[pageRingAt]
        if (ready != null && !ready.isRecycled && ready.width == w && ready.height == h) {
            if (clear) ready.eraseColor(android.graphics.Color.TRANSPARENT)
            return ready
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { pageRing[pageRingAt] = it }
    }

    private fun textLayer(): Bitmap? = runCatching {
        val frame = findViewById<View>(R.id.page_frame) ?: return null
        if (frame.width == 0 || frame.height == 0) return null
        val b = pageShot(bookArea.width, bookArea.height, true)
        val c = android.graphics.Canvas(b)
        c.translate(frame.left.toFloat(), frame.top.toFloat())
        frame.draw(c)
        var seen = 0
        val sx = maxOf(1, b.width / 36)
        val sy = maxOf(1, b.height / 60)
        var y = 0
        while (y < b.height && seen < 6) {
            var x = 0
            while (x < b.width) {
                if (android.graphics.Color.alpha(b.getPixel(x, y)) > 40) seen++
                x += sx
            }
            y += sy
        }
        if (seen < 6) null else b
    }.getOrNull()

    private fun eraseFlag(bitmap: Bitmap, top: Int): Bitmap {
        val y = (ui.flagTop - top).roundToInt()
        val cut = !settings.scroll && settings.showFlag && y > 0 && y < bitmap.height
        snapCut = if (cut && pageDecorOn()) y else 0
        snapBare = false
        snapshot.invalidateOutline()
        if (!cut) return bitmap
        runCatching {
            val canvas = android.graphics.Canvas(bitmap)
            val paint = android.graphics.Paint()
            if (pageDecorOn()) paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
            else paint.color = settings.pageTheme.background.toInt()
            canvas.drawRect(0f, y.toFloat(), bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
        }
        return bitmap
    }

    private var cleanCapture = false

    private fun drawPage(): Bitmap? = runCatching {
        val area = bookArea
        val b = pageShot(area.width, area.height, false)
        val c = android.graphics.Canvas(b)
        c.drawColor(settings.pageTheme.background.toInt())
        val bg = findViewById<View>(R.id.page_bg_full)
        if (bg != null && bg.visibility == View.VISIBLE && bg.width > 0) {
            c.save()
            c.translate((bg.left - area.left).toFloat(), (bg.top - area.top).toFloat())
            bg.draw(c)
            c.restore()
        }
        area.draw(c)
        b
    }.getOrNull()

    private fun copyPage(onReady: (Bitmap?) -> Unit) {
        val view = bookArea
        if (view.width == 0 || view.height == 0) {
            onReady(null)
            return
        }
        snapBare = false
        val clean = cleanCapture && findViewById<View>(R.id.page_texture)?.visibility != View.VISIBLE
        cleanCapture = false
        if (bareTurns()) {
            val layer = textLayer()
            if (layer != null) {
                snapBare = true
                snapCut = 0
                snapshot.invalidateOutline()
                onReady(layer)
                return
            }
        }
        if (clean) {
            val drawn = drawPage()
            if (drawn != null) {
                onReady(drawn)
                return
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val bitmap = pageShot(view.width, view.height, false)
            val location = IntArray(2)
            view.getLocationInWindow(location)
            val rect = Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
            try {
                PixelCopy.request(
                    window,
                    rect,
                    bitmap,
                    { result ->
                        if (result == PixelCopy.SUCCESS) {
                            bitmap.setPixel(0, 0, bitmap.getPixel(0, 0))
                            onReady(eraseFlag(bitmap, location[1]))
                        } else {
                            onReady(null)
                        }
                    },
                    Handler(Looper.getMainLooper()),
                )
            } catch (e: IllegalArgumentException) {
                onReady(null)
            }
        } else {
            onReady(runCatching { view.drawToBitmap() }.getOrNull())
        }
    }

    private fun applyWindowSettings(s: ReaderSettings) {
        val background = s.pageTheme.background.toInt()
        findViewById<View>(R.id.reader_root)?.setBackgroundColor(background)
        window.decorView.setBackgroundColor(background)

        setWindowBrightness(s.brightness)

        if (s.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        val orientation = when (ScreenOrientation.of(s.orientation)) {
            ScreenOrientation.Auto -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ScreenOrientation.Portrait -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            ScreenOrientation.Landscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        if (requestedOrientation != orientation) requestedOrientation = orientation

        applySystemBars(s)
        applyBookMargins(s)
    }

    private fun setWindowBrightness(value: Double) {
        val attributes = window.attributes
        attributes.screenBrightness = if (value < 0) {
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        } else {
            value.toFloat().coerceIn(0.01f, 1f)
        }
        window.attributes = attributes
    }

    private fun applySystemBars(s: ReaderSettings) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = s.pageTheme.isLight
            isAppearanceLightNavigationBars = s.pageTheme.isLight
            if (s.fullscreen) {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            } else {
                show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    private fun applyBookMargins(s: ReaderSettings) {
        if (!::bookArea.isInitialized) return
        val density = resources.displayMetrics.density
        val params = bookArea.layoutParams as ViewGroup.MarginLayoutParams
        val bars = if (s.fullscreen) Insets.NONE else systemBars
        val k = s.marginsV.coerceIn(0.0, 3.0)
        val top = bars.top + (20 * k * density).toInt()
        val bottom = bars.bottom + ((if (s.showFlag) 4 + 24 * s.flagSize.coerceIn(0.8, 1.0) + 18 * k else 18 * k) * density).toInt()
        if (params.topMargin != top || params.bottomMargin != bottom) {
            params.topMargin = top
            params.bottomMargin = bottom
            bookArea.layoutParams = params
            applyPageBg()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && app.readerSession != null) applySystemBars(settings)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val s = settings
        val page = when (event.keyCode) {
            KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_NAVIGATE_NEXT -> 1
            KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_NAVIGATE_PREVIOUS -> -1
            else -> 0
        }
        if (page != 0 && ::navigator.isInitialized && mySession == null && ui.sheet == null && ui.selection == null && !ui.panelsVisible) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) manualTurn(forward = page > 0)
            return true
        }
        if (s.volumeKeys && ::navigator.isInitialized && mySession == null &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        ) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                manualTurn(forward = event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun flattenToc(links: List<Link>, depth: Int = 0): List<TocItem> =
        links.flatMap { link ->
            val title = link.title?.trim().orEmpty()
            val self = if (title.isNotEmpty()) listOf(TocItem(title, depth, link)) else emptyList()
            self + flattenToc(link.children, depth + 1)
        }

    private var peekHold = false
    private var coverWatch = false

    private fun openPdfPages() {
        val map = pdfMap ?: return
        getSharedPreferences("pdf_mode", MODE_PRIVATE).edit().putString(bookId, "pages").apply()
        flushProgress()
        val page = if (::navigator.isInitialized) PdfLocators.pageOf(navigator.currentLocator.value, map, map.pages) ?: -1 else -1
        ui.sheet = null
        startActivity(
            Intent(this, PdfReaderActivity::class.java)
                .putExtra(PdfReaderActivity.EXTRA_BOOK, bookId)
                .putExtra(PdfReaderActivity.EXTRA_PAGE, page),
        )
        finish()
    }

    private fun flushProgress() {
        saveTimer?.cancel()
        saveTimer = null
        if (peekHold && ui.returnTo != null) {
            pendingLocator = null
            return
        }
        val locator = pendingLocator ?: return
        pendingLocator = null
        val id = bookId
        val previous = lastSave
        val end = if (endLocator == locator) 1.0 else null
        lastSave = app.appScope.launch {
            previous?.join()
            app.library.saveProgress(id, locator, end)
        }
    }

    private fun trackReading() {
        val now = SystemClock.elapsedRealtime()
        if (visible && lastActivity > 0) {
            val gap = now - lastActivity
            val counted = if (gap <= 5 * 60_000L) gap else 60_000L
            val key = app.library.books.value.firstOrNull { it.id == bookId }?.statsKey ?: bookId
            val listening = app.readAloud.listening.value == bookId
            val timed = !app.libraryPrefs.prefs.value.timerOnly || app.readingTimer.watch.value?.let { it.bookId == bookId && it.running } == true
            if (timed) app.stats.add(key, if (listening) 0L else counted, pagesSinceTrack)
            pagesSinceTrack = 0
        }
        lastActivity = now
    }

    private var finishProbe = -1.0

    private fun maybeAskFinished(progression: Double) {
        val before = finishProbe
        finishProbe = progression
        if (askedFinished || progression < 0.985) return
        if (ui.returnTo != null || before < 0 || progression - before > 0.03) return
        val book = app.library.books.value.firstOrNull { it.id == bookId } ?: return
        askedFinished = true
        if (book.status != ReadStatus.Finished) ui.askFinished = true
        offerNext(book)
    }

    private fun offerNext(book: com.flerty.wikiflerty.data.Book) {
        val (next, series) = com.flerty.wikiflerty.ui.nextInSeries(app.library.books.value, book) ?: return
        ui.nextVolume = NextVolume(next.id, next.title, series.numberLabel, app.library.coverFile(next))
    }

    private fun openNext(id: String) {
        flushProgress()
        val next = app.library.books.value.firstOrNull { it.id == id }
        if (next != null && !next.isPdf && !next.paper) {
            lifecycleScope.launch {
                app.prepareReader(next, null)
                    .onSuccess {
                        restarting = true
                        startActivity(Intent(this@ReaderActivity, ReaderActivity::class.java))
                        ReaderTransitions.opened(this@ReaderActivity)
                        finish()
                    }
                    .onFailure { Toast.makeText(this@ReaderActivity, it.message ?: tr("Не удалось открыть книгу"), Toast.LENGTH_LONG).show() }
            }
            return
        }
        startActivity(
            Intent(this, com.flerty.wikiflerty.ui.MainActivity::class.java)
                .setAction(com.flerty.wikiflerty.ui.ACTION_OPEN_BOOK)
                .putExtra(com.flerty.wikiflerty.ui.EXTRA_BOOK_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }

    override fun onResume() {
        super.onResume()
        if (::bookArea.isInitialized) {
            bookArea.removeCallbacks(blankWatch)
            bookArea.postDelayed(blankWatch, 1000)
        }
        visible = true
        com.flerty.wikiflerty.tts.ReadAloud.readerVisible = true
        lastActivity = SystemClock.elapsedRealtime()
        profileTicker?.cancel()
        profileTicker = lifecycleScope.launch {
            while (true) {
                app.profiles.tick()
                kotlinx.coroutines.delay(60_000)
            }
        }
    }

    private var profileTicker: kotlinx.coroutines.Job? = null
    override fun onPause() {
        profileTicker?.cancel()
        if (::bookArea.isInitialized) bookArea.removeCallbacks(blankWatch)
        if (ui.autoActive && !ui.autoPaused) {
            ui.autoPaused = true
            runAuto()
        }
        trackReading()
        visible = false
        com.flerty.wikiflerty.tts.ReadAloud.readerVisible = false
        app.appScope.launch(Dispatchers.IO) {
            app.stats.save()
            if (isFinishing) app.autoBackup.runIfDue()
        }
        super.onPause()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            imageCache.evictAll()
            pageRing.fill(null)
        }
    }

    override fun onStop() {
        flushProgress()
        saveReturnText()
        super.onStop()
    }

    private var rotateJob: Job? = null
    private var rotateKeep: org.readium.r2.shared.publication.Locator? = null

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        val keep = rotateKeep ?: if (::navigator.isInitialized) navigator.currentLocator.value else null
        super.onConfigurationChanged(newConfig)
        if (keep == null || !::navigator.isInitialized) return
        rotateKeep = keep
        rotateJob?.cancel()
        rotateJob = lifecycleScope.launch {
            for (wait in longArrayOf(350, 500, 700)) {
                delay(wait)
                navigator.go(keep, animated = false)
            }
            delay(400)
            rotateKeep = null
        }
    }

    override fun onDestroy() {
        PdfViewNav.toPages = null
        if (ReaderReveal.run != null) ReaderReveal.run = null
        ReadingModes.detach(this)
        if (ReaderPageBg.changed === pageBgHook) ReaderPageBg.changed = null
        flushProgress()
        super.onDestroy()
        if (isFinishing && !restarting) {
            val current = app.readerSession == null || app.readerSession?.publication === openedSession?.publication
            if (mySession != null) app.readAloud.stop()
            if (current) {
                app.ambient.stopAll()
                app.closeReader()
            }
        } else if (restarting && mySession != null) {
            app.readAloud.stop()
        }
    }

    @OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)
    override fun shouldFollowInternalLink(link: org.readium.r2.shared.publication.Link, context: org.readium.r2.navigator.HyperlinkNavigator.LinkContext?): Boolean {
        rememberReturn()
        return true
    }

    private fun rememberReturn() {
        if (ui.returnTo == null && ::navigator.isInitialized) ui.returnTo = navigator.currentLocator.value
    }

    private fun goReturn() {
        val back = ui.returnTo ?: return
        peekHold = false
        ui.returnTo = null
        val target = if (back.locations.progression != null) back.copy(text = org.readium.r2.shared.publication.Locator.Text()) else back
        veiled {
            aim(target)
            navigator.go(target, animated = false)
            resyncListening()
        }
    }

    private fun resourceIndex(): Int {
        val pub = publication ?: return -1
        val href = navigator.currentLocator.value.href.toString().substringBefore('#')
        return pub.readingOrder.indexOfFirst { it.url().toString().substringBefore('#') == href }
    }

    private fun pageAccent(): Int {
        val kit = com.flerty.wikiflerty.ui.AppStyle.kit
        val a = com.flerty.wikiflerty.ui.AppStyle.accent
        val custom = a != kit.accent && a != kit.accentLight
        return (if (custom) a else if (settings.pageTheme.isLight) kit.accentLight else kit.accent).toInt()
    }

    private fun feedCall(): String {
        val i = resourceIndex()
        val n = publication?.readingOrder?.size ?: 0
        return "window.__wfFeed && window.__wfFeed(${settings.scroll}, ${i > 0}, ${i in 0 until n - 1})"
    }

    private fun onFeedPull(raw: String) {
        val parts = raw.split(':')
        val dir = parts.getOrNull(0)?.toIntOrNull() ?: 0
        if (dir == 0 || !settings.scroll) {
            ui.feedPull = null
            return
        }
        val k = parts.getOrNull(1)?.toFloatOrNull() ?: 0f
        val has = parts.getOrNull(2) == "1"
        val before = ui.feedPull
        val pull = FeedPull(dir, k, has)
        if (pull.ready && before?.ready != true) {
            navigator.publicationView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        }
        ui.feedPull = pull
    }

    private var feedAt = 0L
    private val shiftView: ChapterShiftView by lazy { findViewById(R.id.chapter_shift) }

    private fun chapterTitle(link: org.readium.r2.shared.publication.Link): String {
        val pub = publication ?: return ""
        val href = link.url().toString().substringBefore('#')
        return flattenToc(pub.tableOfContents).firstOrNull { it.link.url().toString().substringBefore('#') == href }?.title
            ?: link.title?.trim().orEmpty()
    }

    private fun shiftKind(): ChapterShiftView.Kind = when (com.flerty.wikiflerty.ui.AppStyle.kit) {
        com.flerty.wikiflerty.ui.Kit.Library -> ChapterShiftView.Kind.Library
        com.flerty.wikiflerty.ui.Kit.Zen -> ChapterShiftView.Kind.Zen
        com.flerty.wikiflerty.ui.Kit.Comic -> ChapterShiftView.Kind.Comic
        com.flerty.wikiflerty.ui.Kit.News -> ChapterShiftView.Kind.News
        com.flerty.wikiflerty.ui.Kit.Sea -> ChapterShiftView.Kind.Sea
        com.flerty.wikiflerty.ui.Kit.Clay -> ChapterShiftView.Kind.Clay
        com.flerty.wikiflerty.ui.Kit.NewYear -> ChapterShiftView.Kind.Library
        com.flerty.wikiflerty.ui.Kit.Ink -> ChapterShiftView.Kind.News
    }

    private fun feedJump(forward: Boolean, force: Boolean = false): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        if (!force && (now - feedAt < 700 || !settings.scroll)) return false
        if (shiftView.active) return true
        val pub = publication ?: return false
        val i = resourceIndex()
        if (i < 0) return false
        val link = pub.readingOrder.getOrNull(if (forward) i + 1 else i - 1) ?: return false
        val base = pub.locatorFromLink(link) ?: return false
        feedAt = now
        val target = if (forward) base.copyWithLocations(progression = 0.0) else base.copyWithLocations(progression = 0.9999)
        aim(target)
        val targetHref = link.url().toString().substringBefore('#')
        val samePart = ChapterSplit.sibling(navigator.currentLocator.value.href, link.url())
        if (samePart || !bookKit || settings.animation == PageAnimation.None || com.flerty.wikiflerty.ui.Motion.ms(100) == 0) {
            lifecycleScope.launch {
                navigator.go(target, animated = false)
                resyncListening(byTurn = true)
            }
            return true
        }
        val page = settings.pageTheme
        val title = chapterTitle(link)
        ownShot = true
        capturePage { bitmap ->
            shiftView.start(bitmap, title, forward, shiftKind(), page.background.toInt(), page.text.toInt(), pageAccent(), navContainer, pageDecorOn())
            lifecycleScope.launch {
                navigator.go(target, animated = false)
                kotlinx.coroutines.withTimeoutOrNull(1800) {
                    navigator.currentLocator.first { it.href.toString().substringBefore('#') == targetHref }
                }
                delay(260)
                shiftView.reveal()
                resyncListening(byTurn = true)
            }
        }
        return true
    }

    override fun onExternalLinkActivated(url: AbsoluteUrl) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.toString())))
        } catch (_: ActivityNotFoundException) {
        }
    }

    private companion object {
        private const val VEIL = 0.004f
        var lastReboot = 0L
        private const val PAGE_SNIPPET_JS = "(function(){if(!document.caretRangeFromPoint||!document.body)return '';var w=window.innerWidth,h=window.innerHeight,xs=[14,w*0.2,w*0.4,w*0.6];for(var y=4;y<h;y+=6){for(var i=0;i<xs.length;i++){var r=document.caretRangeFromPoint(xs[i],y);if(!r)continue;var n=r.startContainer;if(!n||n.nodeType!==3||!/\\S/.test(n.data))continue;var p=n.parentNode;if(p&&/^(SCRIPT|STYLE|TITLE)$/i.test(p.nodeName))continue;var b=n.parentElement&&n.parentElement.getBoundingClientRect();if(b&&(b.right<=0||b.left>=w))continue;var o=Math.min(r.startOffset,n.data.length);while(o>0&&/\\S/.test(n.data.charAt(o-1)))o--;var out=n.data.slice(o);var tw=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT,null);tw.currentNode=n;var m;while(out.length<200&&(m=tw.nextNode())){var q=m.parentNode;if(q&&/^(SCRIPT|STYLE)$/i.test(q.nodeName))continue;out+=m.data;}return out.slice(0,200);}}return '';})()"
        private const val INK_IMAGES_JS = "(function(){var w=window.innerWidth,h=window.innerHeight,img=false,wait=false;var els=document.querySelectorAll('img,image,svg,video,canvas');for(var i=0;i<els.length;i++){var r=els[i].getBoundingClientRect();if(r.width<24||r.height<24)continue;if(r.right<=1||r.left>=w-1||r.bottom<=1||r.top>=h-1)continue;img=true;if(els[i].tagName==='IMG'&&!els[i].complete)wait=true;}return (img?'img':'none')+(wait?' wait':'');})()"
        private const val TTS_WORD_OUT_JS = "(function(){var c=document.querySelector('[data-group=\"tts-word\"]');if(!c)return '';var bs=c.querySelectorAll('*');var w=window.innerWidth,h=window.innerHeight,seen=false,right=false,any=false;for(var i=0;i<bs.length;i++){if(bs[i].style.position!=='absolute')continue;var r=bs[i].getBoundingClientRect();if(!r.width&&!r.height)continue;any=true;if(r.right>1&&r.left<w-1&&r.bottom>1&&r.top<h-1){seen=true;break;}if(r.left>=w-1||r.top>=h-1)right=true;}if(!any||seen)return 'in';return right?'out-next':'out';})()"
        const val MIN_TEXT_FOR_RATIO = 2500
        private const val TRACE_JS = "(function(){window.__wfTrace=[];var t0=Date.now();function rec(k,v){window.__wfTrace.push((Date.now()-t0)+' '+k+'='+v+' '+String(new Error().stack).split('\\n').slice(2,6).join(' < '));}if(!window.__wfTraced){window.__wfTraced=1;var d=Object.getOwnPropertyDescriptor(Element.prototype,'scrollLeft');Object.defineProperty(Element.prototype,'scrollLeft',{get:function(){return d.get.call(this)},set:function(v){rec('sl',v);d.set.call(this,v)},configurable:true});['scrollTo','scroll','scrollBy'].forEach(function(n){var o=window[n];window[n]=function(a,b){rec(n,JSON.stringify([a,b]));return o.apply(window,arguments)};var e=Element.prototype[n];Element.prototype[n]=function(a,b){rec('el.'+n,JSON.stringify([a,b]));return e.apply(this,arguments)};});var si=Element.prototype.scrollIntoView;Element.prototype.scrollIntoView=function(){rec('intoView','');return si.apply(this,arguments)};}var last=-1;window.addEventListener('scroll',function(){var x=document.scrollingElement.scrollLeft;if(x!==last){window.__wfTrace.push((Date.now()-t0)+' scroll '+x);last=x;}},true);})()"
        private const val PAGE_COUNT_JS = "(function(){var e=document.scrollingElement;if(!e)return '';var w=window.innerWidth,h=window.innerHeight;if(e.scrollWidth>w+4){var n=Math.max(1,Math.round(e.scrollWidth/w));var c=Math.min(n,Math.round(Math.abs(e.scrollLeft)/w)+1);return c+'|'+n;}var n2=Math.max(1,Math.ceil((e.scrollHeight-4)/h));var c2=Math.min(n2,Math.floor((e.scrollTop+4)/h)+1);return c2+'|'+n2;})()"

        const val NAVIGATOR_TAG = "navigator"
        const val NOTES_GROUP = "notes"
        const val TTS_GROUP = "tts"
        const val TTS_WORD_GROUP = "tts-word"
        const val AUDIO_GROUP = "audio"
        private const val AUDIO_LEAD = 200L
        private const val AUDIO_OUT_JS = "(function(f){var c=document.querySelector('[data-group=\"audio\"]');if(!c)return '';var bs=[],all=c.querySelectorAll('*');for(var i=0;i<all.length;i++){if(all[i].style.position!=='absolute')continue;var r=all[i].getBoundingClientRect();if(r.width||r.height)bs.push(r);}if(!bs.length)return '';var W=window.innerWidth;bs.sort(function(a,b){var pa=Math.floor((a.left+1)/W),pb=Math.floor((b.left+1)/W);return pa!==pb?pa-pb:(Math.abs(a.top-b.top)>2?a.top-b.top:a.left-b.left);});var r=bs[Math.min(bs.length-1,Math.floor(f*bs.length))];var w=window.innerWidth,h=window.innerHeight;if(r.right>1&&r.left<w-1&&r.bottom>1&&r.top<h-1)return 'in';return (r.left>=w-1||r.top>=h-1)?'out-next':'out';})(__F__)"
        const val SEARCH_GROUP = "search"
        const val AUTO_TICK = 100L
        const val SEARCH_LIMIT = 500
        const val PAGE_EPSILON = 0.0005
        const val CHAPTER_TEXT_JS =
            "(function(){var t=(document.body.innerText||'').replace(/\\n{3,}/g,'\\n\\n');" +
                "var n=Math.min(t.length,Math.ceil(t.length*__END__)+600);" +
                "return t.substring(Math.max(0,n-14000),n);})()"
        const val PAGE_SPAN_JS =
            "(function(){var e=document.scrollingElement||document.documentElement;" +
                "var w=e.scrollWidth,h=e.scrollHeight,iw=window.innerWidth,ih=window.innerHeight;" +
                "if(w>iw+4)return iw/w;if(h>ih+4)return ih/h;return 1;})()"
    }
}

private class RevealCover(
    context: android.content.Context,
    private val bitmap: Bitmap,
    private val cx: Float,
    private val cy: Float,
    private val ring: Int,
) : View(context) {
    private var progress = 0f
    private val hole = android.graphics.Path()
    private val stroke = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE }

    private var animator: android.animation.ValueAnimator? = null
    private var skipped = false
    private var onDone: (() -> Unit)? = null

    init {
        isClickable = false
        isFocusable = false
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) finishNow()
        return false
    }

    fun finishNow() {
        if (skipped) return
        skipped = true
        val a = animator
        if (a != null) a.end() else post { onDone?.invoke() }
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val far = maxOf(maxOf(kotlin.math.hypot(cx, cy), kotlin.math.hypot(w - cx, cy)), maxOf(kotlin.math.hypot(cx, h - cy), kotlin.math.hypot(w - cx, h - cy)))
        val r = far * progress
        canvas.save()
        if (r > 0f) {
            hole.reset()
            hole.addCircle(cx, cy, r, android.graphics.Path.Direction.CW)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) canvas.clipOutPath(hole)
            else @Suppress("DEPRECATION") canvas.clipPath(hole, android.graphics.Region.Op.DIFFERENCE)
        }
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        canvas.restore()
        if (progress > 0f && progress < 1f) {
            val d = resources.displayMetrics.density
            val fade = 1f - progress
            stroke.color = ring
            stroke.alpha = (140 * fade).toInt()
            stroke.strokeWidth = 2.5f * d
            canvas.drawCircle(cx, cy, r, stroke)
            stroke.alpha = (46 * fade).toInt()
            stroke.strokeWidth = 6f * d
            canvas.drawCircle(cx, cy, r + 6f * d, stroke)
        }
    }

    fun start(done: () -> Unit) {
        onDone = done
        if (skipped) {
            done()
            return
        }
        animator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = com.flerty.wikiflerty.ui.Motion.ms(480).toLong()
            interpolator = android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f)
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) = done()
            })
            start()
        }
    }
}

object StudioProbe {
    @Volatile var end: FloatArray? = null
}

object StudioFlags {
    @Volatile var carryOld = false
}
