package com.flerty.wikiflerty

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import android.app.Application
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.LibraryRepository
import com.flerty.wikiflerty.data.NotesRepository
import com.flerty.wikiflerty.data.DictionaryRepository
import com.flerty.wikiflerty.ai.AiManager
import com.flerty.wikiflerty.reader.ReaderSession
import com.flerty.wikiflerty.reader.ReaderSettingsStore
import com.flerty.wikiflerty.reader.ReadiumServices
import com.flerty.wikiflerty.ui.Feedback
import com.flerty.wikiflerty.ui.StyleStore
import com.flerty.wikiflerty.sync.Backup
import com.flerty.wikiflerty.sync.SyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.collectLatest
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator

class App : Application() {
    lateinit var readium: ReadiumServices
        private set

    lateinit var library: LibraryRepository
        private set
    val imports by lazy { com.flerty.wikiflerty.system.ImportQueue(this) }

    lateinit var style: StyleStore
        private set

    lateinit var readerSettings: ReaderSettingsStore
        private set

    lateinit var notes: NotesRepository
        private set

    lateinit var dictionary: DictionaryRepository
        private set

    lateinit var bookmarks: com.flerty.wikiflerty.data.BookmarksRepository
    lateinit var characters: com.flerty.wikiflerty.data.CharactersRepository
        private set

    lateinit var sync: SyncManager
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val autoInfoLock = kotlinx.coroutines.sync.Mutex()

    val readAloud: com.flerty.wikiflerty.tts.ReadAloud by lazy { com.flerty.wikiflerty.tts.ReadAloud(this) }

    val audiobooks: com.flerty.wikiflerty.audio.AudiobookRepository by lazy { com.flerty.wikiflerty.audio.AudiobookRepository(this) }


    val audio: com.flerty.wikiflerty.audio.AudioPlayer by lazy { com.flerty.wikiflerty.audio.AudioPlayer(this) }

    val audioSync: com.flerty.wikiflerty.audio.AudioSync by lazy { com.flerty.wikiflerty.audio.AudioSync(this) }

    val illustrations: com.flerty.wikiflerty.data.IllustrationsRepository by lazy { com.flerty.wikiflerty.data.IllustrationsRepository(this) }
    val customToc: com.flerty.wikiflerty.data.CustomTocRepository by lazy { com.flerty.wikiflerty.data.CustomTocRepository(this) }

    val flashcards: com.flerty.wikiflerty.data.FlashcardStore by lazy { com.flerty.wikiflerty.data.FlashcardStore(this) }

    val stats: com.flerty.wikiflerty.data.ReadingStatsStore by lazy { com.flerty.wikiflerty.data.ReadingStatsStore(this) }

    val achievements: com.flerty.wikiflerty.data.AchievementStore by lazy { com.flerty.wikiflerty.data.AchievementStore(this) }

    val readingTimer by lazy { com.flerty.wikiflerty.system.ReadingTimer(this) }

    val paper: com.flerty.wikiflerty.data.PaperSessionStore by lazy { com.flerty.wikiflerty.data.PaperSessionStore(this) }

    val aiHistory by lazy { com.flerty.wikiflerty.data.AiHistoryStore(this) }

    val heroes by lazy { com.flerty.wikiflerty.data.HeroStore(this) }


    val ambient: com.flerty.wikiflerty.system.AmbientPlayer by lazy { com.flerty.wikiflerty.system.AmbientPlayer(this) }

    val streakFreeze: com.flerty.wikiflerty.data.StreakFreezeStore by lazy { com.flerty.wikiflerty.data.StreakFreezeStore(this) }

    val libraryPrefs: com.flerty.wikiflerty.data.LibraryPrefsStore by lazy { com.flerty.wikiflerty.data.LibraryPrefsStore(this) }

    val ai: AiManager by lazy { AiManager(this) }
    val opds: com.flerty.wikiflerty.data.OpdsStore by lazy { com.flerty.wikiflerty.data.OpdsStore(this) }
    val profiles: com.flerty.wikiflerty.reader.ReadingProfiles by lazy { com.flerty.wikiflerty.reader.ReadingProfiles(this) }

    val crashLog: com.flerty.wikiflerty.system.CrashLog by lazy { com.flerty.wikiflerty.system.CrashLog(this) }

    val autoBackup: com.flerty.wikiflerty.system.AutoBackup by lazy { com.flerty.wikiflerty.system.AutoBackup(this) }

    fun syncedTitle(bookId: String?): String? {
        val fp = bookId?.takeIf { it.startsWith("fp:") }?.removePrefix("fp:") ?: return null
        return sync.store.state.value.foreignBooks.firstOrNull { it.fingerprint == fp }?.title?.takeIf { it.isNotBlank() }
    }

    val backgroundAudio: com.flerty.wikiflerty.system.BackgroundAudio by lazy { com.flerty.wikiflerty.system.BackgroundAudio(this) }

    val feedback: Feedback by lazy { Feedback(this, readerSettings.settings) }

    var readerSession: ReaderSession? = null
        private set

    val coversWarm = kotlinx.coroutines.CompletableDeferred<Unit>()

    override fun onCreate() {
        super.onCreate()
        studioMark("app")
        Lang.init(this)
        com.flerty.wikiflerty.reader.Translator.backup = { text, language ->
            val s = ai.settings.value
            val provider = s.activeProvider
            if (provider == null) null else {
                val out = StringBuilder()
                ai.chat(provider, s.modelFor(provider), "Translate the user's text into $language. Reply with the translation only, keep line breaks.", listOf(com.flerty.wikiflerty.ai.ChatMessage(true, text))).collect { out.append(it) }
                out.toString()
            }
        }
        crashLog.install()
        readium = ReadiumServices(this)
        val early = kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO)
        early.launch {
            libraryPrefs
            stats
            paper
            readingTimer
            achievements
        }
        val lib = early.async { LibraryRepository(this@App, readium) }
        val notesJob = early.async { NotesRepository(this@App) }
        val words = early.async { DictionaryRepository(this@App) }
        val marks = early.async { com.flerty.wikiflerty.data.BookmarksRepository(this@App) }
        val people = early.async { com.flerty.wikiflerty.data.CharactersRepository(this@App) }
        val syncJob = early.async { SyncManager(this@App) }
        com.flerty.wikiflerty.ui.EInk.init(this)
        streakFreeze
        Thread({ android.os.SystemClock.sleep(6_000); runCatching { com.flerty.wikiflerty.reader.FontCatalog.warm(this) }; runCatching { if (android.os.Build.VERSION.SDK_INT >= 24) deleteSharedPreferences("reader_textlen2"); java.io.File(filesDir, "charmap").deleteRecursively(); java.io.File(filesDir, "pet.json").delete() } }, "font-warm").apply { priority = Thread.MIN_PRIORITY }.start()
        style = StyleStore(this)
        readerSettings = ReaderSettingsStore(this)
        studioMark("stores")
        kotlinx.coroutines.runBlocking {
            library = lib.await()
            notes = notesJob.await()
            dictionary = words.await()
            bookmarks = marks.await()
            characters = people.await()
            sync = syncJob.await()
        }

        studioMark("ready")
        notes.onDeleted = { sync.noteDeleted(it) }
        dictionary.onDeleted = { sync.wordDeleted(it) }
        bookmarks.onDeleted = { sync.bookmarkDeleted(it) }
        characters.onDeleted = { sync.characterDeleted(it) }
        readerSettings.onChanged = { sync.settingsChanged() }
        sync.store.state.value.let { st ->
            val lib = java.io.File(filesDir, "library_prefs.json")
            val cards = java.io.File(filesDir, "flashcards.json")
            if (st.libraryChangedAt == 0L && lib.exists()) sync.store.update { it.copy(libraryChangedAt = lib.lastModified()) }
            if (st.flashcardsChangedAt == 0L && cards.exists()) sync.store.update { it.copy(flashcardsChangedAt = cards.lastModified()) }
        }
        libraryPrefs.onChanged = { sync.libraryChanged() }
        style.onChanged = { sync.settingsChanged() }
        early.launch {
            flashcards.onChanged = { sync.flashcardsChanged() }
            ai.store.onChanged = { sync.settingsChanged() }
            com.flerty.wikiflerty.sync.Extras.watch(this@App) { sync.settingsChanged() }
        }
        library.onBookAdded = { book ->
            Backup.onBookAdded(this, book)
            if (libraryPrefs.prefs.value.autoInfo && !book.paper && (book.fact(com.flerty.wikiflerty.data.BookFacts.Genres).isBlank() || book.fact(com.flerty.wikiflerty.data.BookFacts.Publisher).isBlank())) {
                appScope.launch {
                    autoInfoLock.withLock {
                        runCatching {
                            val found = com.flerty.wikiflerty.data.BookLookup.auto(book.title, book.author)
                            if (found != null) library.fillDetails(book.id, found.description, found.facts, found.series)
                        }
                        kotlinx.coroutines.delay(500)
                    }
                }
            }
        }
        appScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(2_500)
            imports.resume()
            runCatching { com.flerty.wikiflerty.system.ReturnNotify.schedule(this@App) }
            library.ensureFingerprints()
            library.ensureScan()
            runCatching { library.sweep() }
        }
        backgroundAudio.install()
        appScope.launch {
            kotlinx.coroutines.delay(1_500)
            achievements.start(appScope)
        }
        com.flerty.wikiflerty.system.FocusMode.load(this)
        appScope.launch {
            kotlinx.coroutines.flow.combine(readingTimer.watch, paper.stopwatch, com.flerty.wikiflerty.system.FocusMode.enabled) { w, p, _ ->
                (w?.running == true) || (p?.running == true)
            }.collect { reading -> runCatching { com.flerty.wikiflerty.system.FocusMode.update(this@App, reading) } }
        }
        appScope.launch {
            kotlinx.coroutines.delay(20_000)
            autoBackup.runIfDue()
        }
        studioMark("created")
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var started = 0
            override fun onActivityStarted(activity: android.app.Activity) {
                started++
                if (started == 1) {
                    appScope.launch {
                        kotlinx.coroutines.delay(4_000)
                        com.flerty.wikiflerty.ui.AutoImport.run(this@App)
                    }
                }
            }
            override fun onActivityStopped(activity: android.app.Activity) {
                started = (started - 1).coerceAtLeast(0)
                if (started == 0) appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    library.flush()
                    com.flerty.wikiflerty.ui.CoverCache.saveTones()
                    runCatching { com.flerty.wikiflerty.system.ReturnNotify.schedule(this@App) }
                }
            }
            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) {
                if (shelfWarmed) return
                shelfWarmed = true
                early.launch { warmShelf() }
            }
            override fun onActivityResumed(activity: android.app.Activity) = Unit
            override fun onActivityPaused(activity: android.app.Activity) = Unit
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) = Unit
            override fun onActivityDestroyed(activity: android.app.Activity) = Unit
        })
    }

    fun studioMark(what: String) {
        if (packageName.endsWith(".studio")) android.util.Log.i("WFStudio", "start $what ${android.os.SystemClock.elapsedRealtime() - (if (android.os.Build.VERSION.SDK_INT >= 24) android.os.Process.getStartElapsedRealtime() else 0L)}")
    }

    private var shelfWarmed = false

    private suspend fun warmShelf() = kotlinx.coroutines.coroutineScope {
        val files = runCatching {
            com.flerty.wikiflerty.ui.CoverCache.restoreTones(java.io.File(filesDir, "cover_tones.txt"))
            com.flerty.wikiflerty.ui.warmOrder(library.books.value, libraryPrefs.prefs.value).mapNotNull { library.coverFile(it) }
        }.getOrDefault(emptyList())
        val grid = libraryPrefs.prefs.value.view != com.flerty.wikiflerty.data.LibraryView.Shelves
        fun warm(part: List<java.io.File>) = List(3) { k ->
            async { runCatching { com.flerty.wikiflerty.ui.warmCovers(part.filterIndexed { i, _ -> i % 3 == k }, grid) } }
        }
        val first = if (grid) 9 else 14
        warm(files.take(first)).forEach { it.await() }
        coversWarm.complete(Unit)
        studioMark("covers")
        kotlinx.coroutines.delay(1_200)
        warm(files.drop(first).take(if (grid) 12 else 34)).forEach { it.await() }
        com.flerty.wikiflerty.ui.CoverCache.saveTones()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.flerty.wikiflerty.system.MemoryCare.trim(level)
        if (level >= 10 && readerSession == null) com.flerty.wikiflerty.reader.PageEngine.drop()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        com.flerty.wikiflerty.system.MemoryCare.trim(TRIM_MEMORY_COMPLETE)
    }

    suspend fun prepareReader(book: Book, startAt: Locator? = null): Result<Unit> {
        closeReader()
        val publication = readium.open(library.bookFile(book), split = true).getOrElse { return Result.failure(it) }
        val saved = book.locatorJson?.let {
            runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull()
        }.let { com.flerty.wikiflerty.reader.ChapterSplit.fix(it) }
        val locator = ((startAt?.let { com.flerty.wikiflerty.reader.ChapterSplit.fix(it) }) ?: saved)?.let { com.flerty.wikiflerty.reader.ChapterSplit.settle(publication, it, book.progress) }
        val start = locator?.let { if (it.locations.progression != null) it.copy(text = Locator.Text()) else it }
        val far = startAt != null && saved != null && book.progress > 0.0 &&
            (saved.href.toString().substringBefore('#') != startAt.href.toString().substringBefore('#') ||
                kotlin.math.abs((saved.locations.totalProgression ?: 0.0) - (startAt.locations.totalProgression ?: 0.0)) > 0.002)
        readerSession = ReaderSession(book.id, publication, start, book.lastReadAt, peekFrom = if (far) saved else null)
        if (packageName.endsWith(".studio")) android.util.Log.i("WFStudio", "session ready")
        library.markOpened(book.id)
        return Result.success(Unit)
    }

    @Volatile var veilNext = false

    fun restartReader(at: Locator) {
        val session = readerSession ?: return
        readerSession = ReaderSession(session.bookId, session.publication, at)
    }

    fun closeReader() {
        readerSession?.publication?.close()
        readerSession = null
        com.flerty.wikiflerty.reader.ChapterSplit.clear()
    }
}
