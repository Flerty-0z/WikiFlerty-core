package com.flerty.wikiflerty.studio

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Achievement
import com.flerty.wikiflerty.data.Achievements
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.BookCharacter
import com.flerty.wikiflerty.data.Bookmark
import com.flerty.wikiflerty.data.DayEntry
import com.flerty.wikiflerty.data.DictionaryEntry
import com.flerty.wikiflerty.reader.FootnoteInfo
import com.flerty.wikiflerty.reader.NextVolume
import com.flerty.wikiflerty.reader.PersonDraft
import com.flerty.wikiflerty.reader.ReaderSheet
import com.flerty.wikiflerty.reader.ReaderUiState
import com.flerty.wikiflerty.reader.TranslateInfo
import com.flerty.wikiflerty.sync.OtherReaders
import com.flerty.wikiflerty.system.ReadingSessionResult
import com.flerty.wikiflerty.tts.ReadAloud
import com.flerty.wikiflerty.ui.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.readium.r2.shared.publication.Locator
import java.time.LocalDate

object Gallery {
    private var activity: java.lang.ref.WeakReference<Activity>? = null
    private var shown by mutableStateOf("")
    private var tick by mutableStateOf(0)
    private var host: ComposeView? = null

    fun watch(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) { activity = java.lang.ref.WeakReference(a) }
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivityCreated(a: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(a: Activity) = Unit
            override fun onActivityStopped(a: Activity) = Unit
            override fun onActivitySaveInstanceState(a: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) = Unit
        })
    }

    fun current(): Activity? = activity?.get()

    fun show(name: String): Boolean {
        val a = activity?.get() ?: return false
        if (name.startsWith("r-")) return reader(a, name.removePrefix("r-"))
        val app = a.applicationContext as App
        if (name == "toast") {
            push(app)
            return true
        }
        if (name == "crash") {
            java.io.File(a.filesDir, "crashes").mkdirs()
            app.getSharedPreferences("crash_log", 0).edit().putBoolean("unseen", true).commit()
        }
        val root = a.findViewById<ViewGroup>(android.R.id.content) ?: return false
        val old = host
        if (old == null || old.context !== a || old.parent == null) {
            val view = ComposeView(a)
            host = view
            view.setContent {
                CompositionLocalProvider(LocalFeedback provides app.feedback) {
                    WikiFlertyTheme { key(tick) { if (shown.isNotEmpty()) Window(app, shown) } }
                }
            }
            root.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        tick++
        shown = name
        return true
    }

    fun clear() {
        shown = ""
        tick++
        host?.let { (it.parent as? ViewGroup)?.removeView(it) }
        host = null
        AudioNav.busy = false
        SettingsNav.news = false
        val a = activity?.get() ?: return
        state(a)?.let(::reset)
        queue(a.applicationContext as App)?.value = emptyList()
    }

    @Suppress("UNCHECKED_CAST")
    private fun queue(app: App): MutableStateFlow<List<Achievement>>? = runCatching {
        app.achievements.javaClass.getDeclaredField("_queue").apply { isAccessible = true }.get(app.achievements) as MutableStateFlow<List<Achievement>>
    }.getOrNull()

    private fun push(app: App) {
        queue(app)?.value = listOf(Achievements.all[3])
    }

    private fun state(a: Activity): ReaderUiState? = runCatching {
        a.javaClass.getDeclaredField("ui").apply { isAccessible = true }.get(a) as? ReaderUiState
    }.getOrNull()

    private fun reset(s: ReaderUiState) {
        s.askFinished = false
        s.nextVolume = null
        s.previously = null
        s.ttsProblem = null
        s.footnote = null
        s.person = null
        s.personDraft = null
        s.word = null
        s.translate = null
        s.returnTo = null
        s.autoActive = false
        s.autoCollapsed = false
        s.ttsActive = false
        s.ttsCollapsed = false
        s.ttsPlaying = false
        s.audioLinked = false
        s.brightnessHint = null
        s.coach = false
        s.nameMark = null
        s.flagStyle = false
        s.sheet = null
        s.panelsVisible = false
    }

    private fun reader(a: Activity, name: String): Boolean {
        val s = state(a) ?: return false
        val app = a.applicationContext as App
        val book = app.library.books.value.firstOrNull { !it.paper } ?: return false
        val now = System.currentTimeMillis()
        reset(s)
        when (name) {
            "finished" -> s.askFinished = true
            "next" -> s.nextVolume = NextVolume(book.id, "Дозор на краю леса", "2", app.library.coverFile(book))
            "previously" -> s.previously = 12
            "problem" -> s.ttsProblem = ReadAloud.Problem("Этот голос ещё не скачан. Скачай его в настройках чтения вслух", openVoices = true)
            "problem2" -> s.ttsProblem = ReadAloud.Problem("Этому голосу нужен интернет. Выбери голос без интернета или подключись к сети")
            "footnote" -> s.footnote = FootnoteInfo("Фижмы — широкая юбка на каркасе из китового уса, мода XVIII века. Автор вспоминает платья, которые носили при дворе Елизаветы Петровны.", "#n1")
            "person" -> s.person = person(book, now)
            "persondraft" -> s.personDraft = PersonDraft(null, "Савельич", "")
            "profile" -> app.characters.characters.value.firstOrNull()?.let { s.personDraft = PersonDraft(it.id, it.name, it.note) }
            "word" -> s.word = word(book, now)
            "translate" -> s.translate = TranslateInfo("Береги честь смолоду", "en", word = false, loading = false, error = "Нет связи с переводчиком")
            "translating" -> s.translate = TranslateInfo("Береги честь смолоду", "en", word = false, loading = true)
            "return" -> s.returnTo = Locator(org.readium.r2.shared.util.Url("a.xhtml")!!, org.readium.r2.shared.util.mediatype.MediaType.XHTML)
            "auto" -> { s.autoActive = true; s.autoPaused = true }
            "automini" -> { s.autoActive = true; s.autoCollapsed = true; s.autoPaused = true; s.autoProgress = 0.4f }
            "tts" -> { s.ttsActive = true; s.ttsPlaying = true }
            "ttsmini" -> { s.ttsActive = true; s.ttsCollapsed = true; s.ttsPlaying = true }
            "audio" -> { s.audioLinked = true; s.audioPlaying = true }
            "brightness" -> s.brightnessHint = 62
            "coach" -> s.coach = true
            "markname" -> s.nameMark = Bookmark("g", book.id, "{}", "Глава I", "Береги платье снову, а честь смолоду", 0.12, now)
            "flag" -> s.flagStyle = true
            "quote" -> {
                s.quote = com.flerty.wikiflerty.reader.QuoteDraft("Береги платье снову, а честь смолоду", "Капитанская дочка", "Александр Пушкин", app.library.coverFile(book)?.path, null)
                s.sheet = ReaderSheet.Quote
            }
            else -> {
                val sheet = ReaderSheet.entries.firstOrNull { it.name.equals(name, true) } ?: return false
                s.sheet = sheet
            }
        }
        return true
    }

    private fun person(book: Book, now: Long) = BookCharacter(
        "g", book.id, "Савельич", "Верный слуга Петра Гринёва, вырастил его с детства", now, now,
        role = "Слуга и наставник", looks = "Седой, в старом тулупе", ties = "Пётр Гринёв", fate = "Остаётся с Гринёвыми",
    )

    private fun word(book: Book, now: Long) = DictionaryEntry(
        "g", "недоросль", "Молодой дворянин, не достигший совершеннолетия и ещё не поступивший на службу.",
        "Я жил недорослем, гоняя голубей и играя в чехарду с дворовыми мальчишками.", book.id, book.title, null, now,
    )

    private fun sample(app: App): StatsView {
        val books = app.library.books.value.filter { !it.paper }.distinctBy { it.title }.take(8)
        val today = LocalDate.now()
        val days = HashMap<String, Map<String, DayEntry>>()
        for (i in 0..340) {
            if (i % 9 == 4 || i % 23 == 7) continue
            val b = books[(i / 40) % books.size]
            val min = 18L + (i * 37 % 55) + if (i in 90..150) 30 else 0
            days[today.minusDays(i.toLong()).toString()] = mapOf(b.statsKey to DayEntry(min * 60_000, (min * 0.8).toInt()))
        }
        val done = books.take(6).mapIndexed { i, b -> b.copy(status = com.flerty.wikiflerty.data.ReadStatus.Finished, rating = 5f - (i % 3) * 0.5f, finishedAt = System.currentTimeMillis() - i * 24L * 86_400_000 - 3_600_000) } + books.drop(6)
        return StatsView("", days, done, 30, false, 12, false, emptyList(), emptyMap(), com.flerty.wikiflerty.data.AchievementProgress(), emptySet())
    }

    @Composable
    private fun Page(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize()) {
            AppBackground()
            Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) { content() }
        }
    }

    @Composable
    private fun Window(app: App, name: String) {
        val off = {}
        val books = app.library.books.value
        val text = books.firstOrNull { it.title.contains("Капитанская", true) } ?: books.first { !it.paper }
        val paper = books.firstOrNull { it.paper } ?: text
        val cover = books.firstNotNullOfOrNull { app.library.coverFile(it) }
        val now = System.currentTimeMillis()
        when (name) {
            "crash" -> AppSheet(onDismiss = off, title = "Ошибка приложения") {
                HintNote("В прошлый раз WikiFlerty закрылось неожиданно. Отправь отчёт разработчику — в нём только техническая информация, без книг и ключей", AppIcons.Alert)
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton("Отправить", primary = true, modifier = Modifier.weight(1f)) {}
                    AppButton("Не сейчас", primary = false, modifier = Modifier.weight(1f)) {}
                }
            }
            "eink" -> ConfirmSheet("Это электронная книга?", "Режим E-Ink убирает анимации и декор и делает всё чёрно-белым. Выключить можно в настройках.", "Включить", danger = false, onConfirm = off, onDismiss = off)
            "focus" -> ConfirmSheet("Фокус-режим", "Пока идёт сеанс, телефон будет в режиме «Не беспокоить», а после — вернётся как было.\n\nДля этого нужен доступ: в открывшихся настройках найди WikiFlerty и включи его.", "Открыть", danger = false, onConfirm = off, onDismiss = off)
            "remove" -> ConfirmSheet("Удалить книгу?", "«${text.title}» исчезнет с полки вместе с заметками и закладками.", "Удалить", onConfirm = off, onDismiss = off)
            "news" -> LaunchedEffect(Unit) { SettingsNav.news = true }
            "player" -> LaunchedEffect(Unit) { AudioNav.player = true }
            "audiobusy" -> LaunchedEffect(Unit) { AudioNav.busy = true }
            "freeze" -> FreezeSheet(off)
            "duplicates" -> DuplicatesSheet(off)
            "rating" -> RatingSheet(text.id, celebrate = true, onDismiss = off)
            "year" -> YearReviewDialog(sample(app), null, off)
            "month" -> YearReviewDialog(sample(app), java.time.YearMonth.now(), off)
            "yearempty" -> YearReviewDialog(null, null, off)
            "lookup" -> BookLookupSheet(text, off)
            "coversearch" -> CoverSearchSheet(text.title, text.author, off) { _, _ -> }
            "covernone" -> CoverSearchSheet("Щщщ ъъъ", "Ыыы", off) { _, _ -> }
            "tagactions" -> TagActionsSheet("классика", 4, off)
            "tagcloud" -> TagCloudSheet(emptyList(), {}, off)
            "series" -> SeriesSheet(books.firstNotNullOfOrNull { it.series.firstOrNull()?.name } ?: "Повести", null, null, null, off)
            "ownword" -> OwnWordSheet("", off)
            "cards" -> FlashcardSettingsSheet(off)
            "number" -> NumberInputSheet("Сколько страниц в день", "стр.", 30, 1..999, off, onClear = off) {}
            "export" -> ExportSheet("Экспорт заметок", listOf(
                ExportFormat("md", "Markdown", "Для Obsidian и заметок", "n.md", "text/markdown") { "" },
                ExportFormat("txt", "Текст", "Обычный файл", "n.txt", "text/plain") { "" },
                ExportFormat("json", "JSON", "Для переноса", "n.json", "application/json") { "" },
            ), off)
            "crop" -> cover?.let { SpineCropDialog(Uri.fromFile(it), off, off) {} }
            "cropback" -> cover?.let { SpineCropDialog(Uri.fromFile(it), off, off, back = true) {} }
            "winterback" -> SpineCropDialog(Uri.fromFile(java.io.File(app.filesDir, "back_photo.jpg")), off, off, back = true) { bmp ->
                books.firstOrNull { it.title.startsWith("Ночь перед") }?.let { b -> app.appScope.launch { Backs.save(app, b.id, bmp) } }
                clear()
            }
            "spine" -> { val p = rememberSpinePick(null, {}, off); p.sheet(); LaunchedEffect(Unit) { p.open() } }
            "back" -> { val p = rememberSpinePick(null, {}, off, back = true); p.sheet(); LaunchedEffect(Unit) { p.open() } }
            "otherreaders" -> {
                val items = listOf(
                    OtherReaders.Item("Капитанская дочка", "Александр Пушкин", "dochka.epub", 0.42, null, null, now, false, false, true, 5f, emptyList()),
                    OtherReaders.Item("Мёртвые души", "Николай Гоголь", "dushi.epub", 1.0, null, null, now, true, false, false, 4f, emptyList()),
                    OtherReaders.Item("Обломов", "Иван Гончаров", "oblomov.epub", 0.1, null, null, now, false, true, false, null, emptyList()),
                )
                OtherReadersSheet(OtherReaders.Backup(OtherReaders.Source.MoonReader, items), items.mapIndexed { i, it -> OtherReaders.Match(it, if (i == 0) text else null) }, off)
            }
            "support" -> SupportSheet(app, off)
            "privacy" -> PrivacySheet(off)
            "achshare" -> AchievementShareSheet(Achievements.all[3], now, off)
            "session" -> SessionSheet(paper, SessionForm(null, 34, 58, now - 2_700_000, 2_700_000, true), {}, off)
            "manual" -> ManualReadSheet(app, text, LocalDate.now(), off)
            "day" -> DayEditSheet(app, text, LogDay(LocalDate.now(), DayEntry(ms = 2_700_000, pages = 24), null), off)
            "catalog" -> CatalogSheet(null, off)
            "emptylibrary" -> Page { EmptyLibrary({}, {}, Modifier.fillMaxSize()) }
            "emptydict" -> Page { DictionaryEmpty(Modifier.fillMaxSize()) }
            "deckdone" -> Page { FinishedView(18, 15, app.dictionary.entries.value, true, {}, {}, Modifier.fillMaxSize().padding(horizontal = 16.dp)) }
            "welcome0", "welcome1", "welcome2", "welcome3", "welcome4", "welcome5" -> WelcomeTour(name.last().digitToInt()) {}
            "watch" -> AppSheet(off, title = "Время чтения") {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) { WatchResult(app, text, ReadingSessionResult(text.id, 2_460_000, 0.12), off) }
            }
            "dupcard" -> AppSheet(off, title = "Вид и сортировка") { DuplicatesCard(listOf(books.take(2), books.drop(2).take(2)), books) {} }
            "nextseries" -> AppSheet(off, title = "О книге") { NextInSeriesCard(text, text.series.firstOrNull() ?: com.flerty.wikiflerty.data.BookSeries("Школьная классика", 2.0), app.library.coverFile(text)) {} }
            "snackbar" -> Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 90.dp), contentAlignment = Alignment.BottomCenter) {
                Snackbar(Modifier.padding(12.dp)) { Text("Не удалось открыть книгу: файл повреждён") }
            }
        }
    }
}
