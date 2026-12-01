package com.flerty.wikiflerty.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.OpdsCatalog
import com.flerty.wikiflerty.data.OpdsEntry
import com.flerty.wikiflerty.data.OpdsFormats
import com.flerty.wikiflerty.sync.Clubs
import com.flerty.wikiflerty.tr
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private data class Hit(val catalog: OpdsCatalog, val entry: OpdsEntry, val score: Int)

private sealed interface Search {
    object Loading : Search
    object NoCatalogs : Search
    object Empty : Search
    object Failed : Search
    data class Found(val hits: List<Hit>) : Search
}

internal var clubSearchTrace: ((String) -> Unit)? = null

internal suspend fun clubSearchProbe(app: App, title: String, author: String): String = searchCatalogs(app, title, author).let { if (it is Search.Found) "found ${it.hits.size}: " + it.hits.joinToString { h -> h.entry.title } else it.toString() }

private suspend fun searchCatalogs(app: App, title: String, author: String): Search {
    val catalogs = app.opds.catalogs.value
    if (catalogs.isEmpty()) return Search.NoCatalogs
    val failed = java.util.concurrent.atomic.AtomicInteger(0)
    val hits = coroutineScope {
        catalogs.map { c ->
            async {
                withTimeoutOrNull(45_000) {
                    runCatching {
                        val template = app.opds.fetch(c, c.url).search
                        clubSearchTrace?.invoke("${c.title} template=$template")
                        if (template == null) return@runCatching emptyList()
                        var feed = app.opds.fetch(c, app.opds.searchUrl(template, title))
                        clubSearchTrace?.invoke("${c.title} found=${feed.entries.size} books=${feed.entries.count { it.isBook }} first=${feed.entries.take(4).joinToString { it.title + "|" + it.author + "|" + it.nav }}")
                        if (feed.entries.none { it.isBook }) {
                            val kind = feed.entries.firstOrNull { e ->
                                val n = e.nav ?: return@firstOrNull false
                                "searchType=books" in n || e.title.contains("книг", true) || e.title.equals("books", true)
                            }?.nav
                            if (kind != null) feed = app.opds.fetch(c, kind)
                        }
                        val direct = feed.entries.filter { it.isBook }
                        val entries = if (direct.isNotEmpty()) direct else {
                            feed.entries.filter { it.nav != null && app.clubs.score(it.title, it.author, title, author) > 0 }
                                .sortedByDescending { app.clubs.score(it.title, it.author, title, author) }
                                .take(3)
                                .flatMap { e ->
                                    runCatching { app.opds.fetch(c, e.nav!!).entries.filter { it.isBook } }
                                        .onFailure { clubSearchTrace?.invoke("${c.title} nav error=$it") }
                                        .getOrDefault(emptyList())
                                }
                        }
                        entries
                            .filter { OpdsFormats.sorted(it.files).isNotEmpty() }
                            .distinctBy { it.id }
                            .map { Hit(c, it, app.clubs.score(it.title, it.author, title, author)) }
                            .filter { it.score > 0 }
                            .also { clubSearchTrace?.invoke("${c.title} hits=${it.size}") }
                    }.onFailure { failed.incrementAndGet(); clubSearchTrace?.invoke("${c.title} error=$it") }.getOrDefault(emptyList())
                } ?: emptyList<Hit>().also { failed.incrementAndGet() }.also { if (it.isEmpty()) clubSearchTrace?.invoke("${c.title} empty or timeout") }
            }
        }.awaitAll().flatten()
    }
    val top = hits.sortedByDescending { it.score }.take(8)
    return when {
        top.isNotEmpty() -> Search.Found(top)
        failed.get() >= catalogs.size -> Search.Failed
        else -> Search.Empty
    }
}

@Composable
internal fun ClubFindSheet(club: Clubs.Club, onOpenBook: (Book) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val books by app.library.books.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf<Search>(Search.Loading) }
    var busy by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(club.id, attempt) {
        search = Search.Loading
        search = searchCatalogs(app, club.title, club.author)
    }
    AppSheet(onDismiss, title = tr("Книга для клуба")) {
        val close = sheetClose(onDismiss)
        fun done(book: Book) {
            app.clubs.link(club.id, book.id)
            app.feedback.play(FeedbackSound.Add)
            ClubNav.autoOpen = true
            close()
            onOpenBook(book)
        }
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                busy = "file"
                scope.launch {
                    app.library.import(uri)
                        .onSuccess { done(it) }
                        .onFailure { Toast.makeText(context, it.message ?: tr("Не получилось"), Toast.LENGTH_LONG).show() }
                    busy = null
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GeneratedCover(club.title, club.author, Modifier.width(52.dp).height(74.dp).clip(appCorner(6)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(club.title, color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (club.author.isNotBlank()) Text(club.author, color = AppColors.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tr("Клуб {0}", club.owner), color = AppColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        HintNote(tr("Этой книги нет на твоей полке. Скачай её из каталога или выбери свою копию — подойдёт любое издание"), AppIcons.Book)
        if (club.src.isNotBlank()) {
            var got by remember { mutableStateOf(0L) }
            AppButton(
                if (busy == "src") tr("Скачиваю… {0}", String.format(com.flerty.wikiflerty.Lang.locale, "%.1f MB", got / 1_048_576f)) else tr("Скачать книгу клуба"),
                primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Download,
            ) {
                if (busy != null) return@AppButton
                busy = "src"
                got = 0L
                scope.launch {
                    app.clubs.fetchBook(club.id, club.src, club.title, club.author) { got = it }
                        .onSuccess { done(it) }
                        .onFailure { Toast.makeText(context, it.message ?: tr("Не удалось скачать"), Toast.LENGTH_LONG).show() }
                    busy = null
                }
            }
        }
        TabbedFrame(tr("В каталогах"), icon = AppIcons.Search) {
            AnimatedContent(search, transitionSpec = { fadeIn(Motion.tween(220)) togetherWith fadeOut(Motion.tween(140)) }, label = "club-find") { s ->
                Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (s) {
                        Search.Loading -> Row(
                            Modifier.fillMaxWidth().height(56.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        ) {
                            KitSpinner(Modifier.size(20.dp))
                            Text(tr("Ищу в каталогах…"), color = AppColors.Muted, fontSize = 14.sp)
                        }
                        Search.NoCatalogs -> HintNote(tr("Каталогов пока нет — добавь их в разделе «Каталоги»"), AppIcons.Globe)
                        Search.Empty -> HintNote(tr("В каталогах не нашлось — выбери книгу с полки или файл"), AppIcons.Info)
                        Search.Failed -> {
                            HintNote(tr("Каталоги сейчас не отвечают — попробуй ещё раз чуть позже"), AppIcons.Alert)
                            CardButton(tr("Повторить поиск"), AppIcons.Search, Modifier.fillMaxWidth()) { attempt++ }
                        }
                        is Search.Found -> s.hits.forEachIndexed { i, h ->
                            Box(Modifier.riseIn(h.entry.id, i)) {
                            HitRow(h, busy = busy == h.entry.id, enabled = busy == null) {
                                val (format, link) = OpdsFormats.sorted(h.entry.files).first()
                                busy = h.entry.id
                                scope.launch {
                                    runCatching {
                                        val file = app.opds.download(h.catalog, link, listOf(h.entry.title, h.entry.author).filter { it.isNotBlank() }.joinToString(" - "), format)
                                        app.library.import(Uri.fromFile(file)).getOrThrow().also { file.delete() }
                                    }.onSuccess { book ->
                                        app.opds.markDownloaded(h.entry.id, book.id)
                                        app.opds.markSource(book.id, h.catalog, h.entry, format)
                                        done(book)
                                    }.onFailure { e ->
                                        if (e !is kotlinx.coroutines.CancellationException) Toast.makeText(context, e.message ?: tr("Не удалось скачать"), Toast.LENGTH_LONG).show()
                                    }
                                    busy = null
                                }
                            }
                            }
                        }
                    }
                }
            }
        }
        TabbedFrame(tr("Уже есть у тебя?"), icon = AppIcons.Shelf) {
            Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InputField(query, { query = it.take(60) }, tr("Найти на полке"), icon = AppIcons.Search)
                val q = query.trim().lowercase()
                val list = remember(books, q) {
                    if (q.isNotEmpty()) books.filter { q in it.title.lowercase() || q in it.author.lowercase() }.take(5)
                    else books.map { it to app.clubs.score(it.title, it.author, club.title, club.author) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.take(4)
                }
                AnimatedItems(list, key = { it.id }) { b -> ShelfRow(b, enabled = busy == null) { done(b) } }
                CardButton(if (busy == "file") tr("Добавляю…") else tr("Открыть файл"), AppIcons.Folder, Modifier.fillMaxWidth()) {
                    if (busy == null) pick.launch(arrayOf("*/*"))
                }
            }
        }
    }
}

@Composable
private fun HitRow(h: Hit, busy: Boolean, enabled: Boolean, onGet: () -> Unit) {
    val shape = appCorner(14)
    val format = remember(h.entry) { OpdsFormats.sorted(h.entry.files).firstOrNull()?.first.orEmpty() }
    Row(
        Modifier.fillMaxWidth().liveClick(shape, sound = FeedbackSound.Download, pressedScale = 0.98f, enabled = enabled, onClick = onGet).fieldSurface(shape).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RemoteCover(h.entry.cover, h.entry.title, h.entry.author, Modifier.width(40.dp).height(58.dp).clip(appCorner(5)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(h.entry.title, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (h.entry.author.isNotBlank()) Text(h.entry.author, color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(h.catalog.title, format.uppercase()).filter { it.isNotBlank() }.joinToString(" · "), color = AppColors.Faint, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(36.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
            AnimatedContent(busy, transitionSpec = { fadeIn(Motion.tween(180)) togetherWith fadeOut(Motion.tween(120)) }, label = "hit-busy") { b ->
                if (b) KitSpinner(Modifier.size(18.dp)) else Icon(AppIcons.Download, tr("Скачать"), tint = AppColors.Accent, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun ShelfRow(b: Book, enabled: Boolean, onPick: () -> Unit) {
    val shape = appCorner(14)
    Row(
        Modifier.fillMaxWidth().liveClick(shape, sound = FeedbackSound.Pick, pressedScale = 0.98f, enabled = enabled, onClick = onPick).fieldSurface(shape).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(AppIcons.Book, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
        Column(Modifier.weight(1f)) {
            Text(b.title, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (b.author.isNotBlank()) Text(b.author, color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(AppIcons.Chevron, null, tint = AppColors.Faint, modifier = Modifier.size(15.dp))
    }
}
