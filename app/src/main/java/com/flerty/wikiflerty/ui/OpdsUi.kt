package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.flerty.wikiflerty.data.OpdsFeed
import com.flerty.wikiflerty.data.OpdsFormats
import com.flerty.wikiflerty.data.OpdsStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object OpdsNav {
    var catalog by mutableStateOf<OpdsCatalog?>(null)
    val stack = mutableStateListOf<String>()
    var query by mutableStateOf("")

    val title: String get() = catalog?.title ?: tr("Каталоги")

    fun open(c: OpdsCatalog) {
        catalog = c
        stack.clear()
        stack.add(c.url)
        query = ""
    }

    fun back(): Boolean {
        if (catalog == null) return false
        if (query.isNotBlank()) {
            query = ""
            return true
        }
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
            return true
        }
        catalog = null
        stack.clear()
        return true
    }
}

private val coverCache = mutableMapOf<String, ImageBitmap>()
private val feedCache = mutableMapOf<String, OpdsFeed>()

@Composable
fun CatalogsScreen(modifier: Modifier, onOpenBook: (Book) -> Unit) {
    val catalog = OpdsNav.catalog
    Crossfade(catalog?.id to OpdsNav.stack.lastOrNull(), animationSpec = Motion.fade(220), label = "opds-page", modifier = modifier) { (id, url) ->
        val c = OpdsNav.catalog
        if (id == null || c == null || url == null) CatalogList() else FeedPage(c, url, onOpenBook)
    }
}

@Composable
private fun CatalogList() {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val catalogs by app.opds.catalogs.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<OpdsCatalog?>(null) }
    var removing by remember { mutableStateOf<OpdsCatalog?>(null) }
    val free = OpdsStore.suggested.filter { s -> catalogs.none { it.url == s.url } }
    var lastFree by remember { mutableStateOf(free) }
    if (free.isNotEmpty()) lastFree = free
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TabbedFrame(tr("Мои каталоги"), icon = AppIcons.Globe, trailing = { CountBadge(catalogs.size) }) {
            Column(Modifier.padding(vertical = 8.dp).animateContentSize(Motion.tween(240)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimatedVisibility(catalogs.isEmpty(), enter = expandVertically(Motion.tween(260)) + fadeIn(Motion.fade(200)), exit = shrinkVertically(Motion.tween(220)) + fadeOut(Motion.fade(120))) {
                    Text(tr("Пока пусто — добавь адрес каталога"), color = AppColors.Faint, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
                }
                catalogs.forEach { c ->
                    androidx.compose.runtime.key(c.id) {
                        val shown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
                        AnimatedVisibility(shown, enter = expandVertically(Motion.tween(280)) + fadeIn(Motion.tween(240, 60))) {
                        CatalogRow(c, trailing = {
                            Box(Modifier.size(38.dp).liveClick(CircleShape, sound = FeedbackSound.Open) { editing = c }, contentAlignment = Alignment.Center) {
                                Icon(AppIcons.Pencil, tr("Изменить"), tint = AppColors.Muted, modifier = Modifier.size(17.dp))
                            }
                        }) { OpdsNav.open(c) }
                        }
                    }
                }
                ActionPill(tr("Добавить каталог"), AppIcons.Plus) { adding = true }
            }
        }
        AnimatedVisibility(free.isNotEmpty(), enter = expandVertically(Motion.tween(260)) + fadeIn(Motion.fade(200)), exit = shrinkVertically(Motion.tween(220)) + fadeOut(Motion.fade(140))) {
            TabbedFrame(tr("Свободные библиотеки"), icon = AppIcons.Book) {
                Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    lastFree.forEach { s ->
                        CatalogRow(s, trailing = {
                            Box(Modifier.size(38.dp).liveClick(CircleShape, sound = FeedbackSound.Add) { app.opds.add(s) }, contentAlignment = Alignment.Center) {
                                Icon(AppIcons.Plus, tr("Добавить"), tint = AppColors.Accent, modifier = Modifier.size(18.dp))
                            }
                        }) { OpdsNav.open(s) }
                    }
                }
            }
        }
        HintNote(tr("OPDS — открытый формат каталогов книг. Адрес даёт библиотека, сайт с книгами или твой сервер Calibre. Книги скачиваются прямо на полку."), AppIcons.Info)
    }
    if (adding) CatalogSheet(null, onDismiss = { adding = false })
    editing?.let { c -> CatalogSheet(c, onDismiss = { editing = null }, onRemove = { editing = null; removing = c }) }
    removing?.let { c ->
        ConfirmSheet(
            title = tr("Удалить каталог?"),
            text = tr("«{0}» пропадёт из списка. Скачанные книги останутся на полке.", c.title),
            confirm = tr("Удалить"),
            icon = AppIcons.Globe,
            onConfirm = { app.opds.remove(c.id) },
            onDismiss = { removing = null },
        )
    }
}

@Composable
private fun CatalogRow(c: OpdsCatalog, trailing: @Composable () -> Unit, onClick: () -> Unit) {
    val shape = appCorner(14)
    Row(
        Modifier.fillMaxWidth().liveClick(shape, sound = FeedbackSound.Go, pressedScale = 0.98f, onClick = onClick).fieldSurface(shape).padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SettingIcon(AppIcons.Globe, 34.dp)
        Column(Modifier.weight(1f)) {
            Text(c.title, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(runCatching { java.net.URL(c.url).host }.getOrDefault(c.url), color = AppColors.Faint, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
private fun CatalogSheet(initial: OpdsCatalog?, onDismiss: () -> Unit, onRemove: () -> Unit = {}) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(initial?.url.orEmpty()) }
    var name by remember { mutableStateOf(initial?.title.orEmpty()) }
    var login by remember { mutableStateOf(initial?.user?.isNotBlank() == true) }
    var user by remember { mutableStateOf(initial?.user.orEmpty()) }
    var pass by remember { mutableStateOf(initial?.pass.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AppSheet(onDismiss = onDismiss, title = if (initial == null) tr("Новый каталог") else tr("Каталог")) {
        val close = sheetClose(onDismiss)
        Column(Modifier.animateContentSize(Motion.tween(240)), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InputField(url, { url = it.trim().take(400); error = null }, tr("Адрес каталога"), icon = AppIcons.Link)
            InputField(name, { name = it.take(40) }, tr("Название (необязательно)"), icon = AppIcons.Pencil)
            Column {
                SettingSwitch(tr("Нужен вход"), login, icon = AppIcons.Lock) { login = it }
                Appear(login) {
                    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        InputField(user, { user = it.trim().take(80) }, tr("Логин"), icon = AppIcons.Person)
                        InputField(pass, { pass = it.take(120) }, tr("Пароль"), secret = true)
                    }
                }
            }
            AnimatedVisibility(error != null, enter = expandVertically(Motion.tween(220)) + fadeIn(Motion.fade(180)), exit = shrinkVertically(Motion.tween(180)) + fadeOut(Motion.fade(120))) {
                HintNote(error.orEmpty(), AppIcons.Alert)
            }
            AppButton(if (busy) tr("Проверяю…") else tr("Сохранить"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Add) {
                if (busy) return@AppButton
                val raw = url.trim()
                if (raw.length < 4) {
                    error = tr("Впиши адрес каталога")
                    return@AppButton
                }
                val full = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
                val draft = OpdsCatalog(initial?.id ?: java.util.UUID.randomUUID().toString(), name.trim(), full, if (login) user else "", if (login) pass else "")
                busy = true
                scope.launch {
                    runCatching { app.opds.check(draft) }
                        .onSuccess { feed ->
                            val title = draft.title.ifBlank { feed.title.ifBlank { runCatching { java.net.URL(full).host }.getOrDefault(tr("Каталог")) } }
                            app.opds.add(draft.copy(title = title.take(40)))
                            feedCache.remove(full)
                            close()
                        }
                        .onFailure { error = it.message ?: tr("Не удалось открыть каталог") }
                    busy = false
                }
            }
            if (initial != null) {
                Text(
                    tr("Удалить каталог"),
                    color = AppColors.Bad,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.CenterHorizontally).liveClick(appCorner(10), sound = FeedbackSound.Trash, onClick = onRemove).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun FeedPage(catalog: OpdsCatalog, url: String, onOpenBook: (Book) -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    var feed by remember(url) { mutableStateOf(feedCache[url]) }
    val extra = remember(url) { mutableStateListOf<OpdsEntry>() }
    var next by remember(url) { mutableStateOf(feedCache[url]?.next) }
    var error by remember(url) { mutableStateOf<String?>(null) }
    var loadingMore by remember(url) { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var found by remember(url) { mutableStateOf<OpdsFeed?>(null) }
    var searching by remember(url) { mutableStateOf(false) }
    var picked by remember { mutableStateOf<OpdsEntry?>(null) }
    LaunchedEffect(url, reload) {
        if (feed != null && reload == 0) return@LaunchedEffect
        error = null
        var stale = false
        if (feed == null) app.opds.cached(catalog, url)?.let { feed = it; next = it.next; stale = true }
        runCatching { app.opds.fetch(catalog, url) }
            .onSuccess { fresh ->
                feedCache[url] = fresh
                if (!stale || extra.isEmpty()) {
                    feed = fresh
                    next = fresh.next
                    extra.clear()
                }
            }
            .onFailure { if (!stale) error = it.message ?: tr("Не удалось открыть каталог") }
    }
    val template = feed?.search ?: feedCache[catalog.url]?.search
    LaunchedEffect(OpdsNav.query, template) {
        val q = OpdsNav.query.trim()
        if (q.length < 2 || template == null) {
            found = null
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(650)
        runCatching { app.opds.fetch(catalog, app.opds.searchUrl(template, q)) }
            .onSuccess { found = it }
            .onFailure { error = it.message }
        searching = false
    }
    val list = found?.entries ?: (feed?.entries.orEmpty() + extra)
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "head") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val heading = feed?.title?.takeIf { it.isNotBlank() && OpdsNav.stack.size > 1 } ?: catalog.title
                TitlePill(heading, icon = AppIcons.Globe)
                if (template != null) {
                    InputField(OpdsNav.query, { OpdsNav.query = it.take(80) }, tr("Поиск в каталоге"), icon = AppIcons.Search)
                }
            }
        }
        if (feed == null && error == null || searching) {
            item(key = "wait") {
                Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) { KitSpinner(Modifier.size(26.dp)) }
            }
        }
        error?.let { e ->
            item(key = "error") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HintNote(e, AppIcons.Alert)
                    ActionPill(tr("Повторить"), AppIcons.Rotate) { reload++ }
                }
            }
        }
        if (!searching && feed != null && list.isEmpty()) {
            item(key = "empty") {
                Text(if (found != null) tr("Ничего не нашлось") else tr("Здесь пусто"), color = AppColors.Faint, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp, horizontal = 4.dp))
            }
        }
        if (!searching) {
            items(remember(list) { list.distinctBy { it.id + it.title } }, key = { "e:" + it.id + it.title }) { entry ->
                Box(Modifier.animateItem()) {
                    if (entry.isBook) {
                        BookEntryRow(entry, app.opds.downloaded(entry.id) != null) { picked = entry }
                    } else {
                        NavEntryRow(entry) {
                            entry.nav?.let {
                                OpdsNav.query = ""
                                OpdsNav.stack.add(it)
                            }
                        }
                    }
                }
            }
        }
        if (found == null && next != null && !searching) {
            item(key = "more") {
                Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
                    if (loadingMore) {
                        KitSpinner(Modifier.size(22.dp))
                    } else {
                        ActionPill(tr("Дальше · загрузить ещё"), AppIcons.Forward) {
                            val n = next ?: return@ActionPill
                            loadingMore = true
                            scope.launch {
                                runCatching { app.opds.fetch(catalog, n) }
                                    .onSuccess { more -> extra.addAll(more.entries.filter { e -> list.none { it.id == e.id } }); next = more.next }
                                    .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_SHORT).show() }
                                loadingMore = false
                            }
                        }
                    }
                }
            }
        }
    }
    picked?.let { e -> EntrySheet(catalog, e, onOpenBook) { picked = null } }
}

@Composable
private fun NavEntryRow(entry: OpdsEntry, onClick: () -> Unit) {
    val shape = appCorner(14)
    Row(
        Modifier.fillMaxWidth().liveClick(shape, sound = FeedbackSound.Go, pressedScale = 0.98f, onClick = onClick).fieldSurface(shape).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SettingIcon(AppIcons.Folder, 32.dp)
        Column(Modifier.weight(1f)) {
            Text(entry.title, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (entry.summary.isNotBlank()) Text(entry.summary.replace('\n', ' '), color = AppColors.Faint, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(AppIcons.Forward, null, tint = AppColors.Faint, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun RemoteCover(url: String?, title: String, author: String, modifier: Modifier) {
    val app = LocalContext.current.applicationContext as App
    var image by remember(url) { mutableStateOf(url?.let { coverCache[it] }) }
    LaunchedEffect(url) {
        if (url == null || image != null) return@LaunchedEffect
        app.opds.cover(url)?.asImageBitmap()?.let { coverCache[url] = it; image = it }
    }
    Box(modifier) {
        GeneratedCover(title, author, Modifier.fillMaxSize())
        androidx.compose.animation.AnimatedVisibility(image != null, enter = fadeIn(Motion.fade(260)), exit = fadeOut(Motion.fade(120))) {
            image?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
    }
}

@Composable
private fun BookEntryRow(entry: OpdsEntry, have: Boolean, onClick: () -> Unit) {
    val shape = appCorner(14)
    Row(
        Modifier.fillMaxWidth().liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick).fieldSurface(shape).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RemoteCover(entry.cover, entry.title, entry.author, Modifier.width(44.dp).height(64.dp).clip(appCorner(5)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(entry.title, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (entry.author.isNotBlank()) Text(entry.author, color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                OpdsFormats.sorted(entry.files).take(3).forEach { (f, _) -> FormatTag(f) }
                if (have) Icon(AppIcons.Check, tr("Уже на полке"), tint = AppColors.Good, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun FormatTag(format: String) {
    Box(Modifier.clip(appCorner(6)).background(AppColors.AccentSoft).padding(horizontal = 6.dp, vertical = 1.dp)) {
        Text(format.uppercase(), color = AppColors.Accent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun EntrySheet(catalog: OpdsCatalog, entry: OpdsEntry, onOpenBook: (Book) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val books by app.library.books.collectAsStateWithLifecycle()
    val formats = remember(entry) { OpdsFormats.sorted(entry.files) }
    var busy by remember { mutableStateOf<String?>(null) }
    var got by remember { mutableStateOf(0L) }
    var job by remember { mutableStateOf<Job?>(null) }
    val haveId = app.opds.downloaded(entry.id)
    var have by remember { mutableStateOf(books.firstOrNull { it.id == haveId }) }
    var more by remember { mutableStateOf(false) }
    AppSheet(onDismiss = { job?.cancel(); onDismiss() }) {
        val close = sheetClose(onDismiss)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            RemoteCover(entry.cover, entry.title, entry.author, Modifier.width(72.dp).height(104.dp).clip(appCorner(7)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(entry.title, color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (entry.author.isNotBlank()) Text(entry.author, color = AppColors.Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = listOf(entry.year, entry.language.uppercase()).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank()) Text(meta, color = AppColors.Faint, fontSize = 12.sp)
            }
        }
        if (entry.summary.isNotBlank()) {
            Column(
                Modifier.fillMaxWidth().animateContentSize(Motion.tween(260)).liveClick(appCorner(14), sound = if (more) FeedbackSound.Collapse else FeedbackSound.Expand, pressedScale = 0.99f) { more = !more }.fieldSurface(appCorner(14)).padding(12.dp),
            ) {
                Text(entry.summary, color = AppColors.Text, fontSize = 13.5.sp, lineHeight = 19.sp, maxLines = if (more) 40 else 5, overflow = TextOverflow.Ellipsis)
            }
        }
        val current = have
        Crossfade(current != null, animationSpec = Motion.fade(220), label = "opds-have") { ready ->
            if (ready && current != null) {
                AppButton(tr("Открыть"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Go) {
                    close()
                    onOpenBook(current)
                }
            } else if (formats.isEmpty()) {
                HintNote(tr("Каталог не дал файл в формате, который читает приложение"), AppIcons.Alert)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (busy != null) {
                        Row(
                            Modifier.fillMaxWidth().height(48.dp).fieldSurface(appCorner(12)).padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            KitSpinner(Modifier.size(18.dp))
                            Text(tr("Скачиваю {0}…", busy!!.uppercase()), color = AppColors.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            if (got > 0) Text(String.format(com.flerty.wikiflerty.Lang.locale, "%.1f MB", got / 1_048_576f), color = AppColors.Faint, fontSize = 12.sp)
                        }
                    } else {
                        fun get(format: String, link: com.flerty.wikiflerty.data.OpdsLink) {
                            busy = format
                            got = 0L
                            job = scope.launch {
                                runCatching {
                                    val name = listOf(entry.title, entry.author).filter { it.isNotBlank() }.joinToString(" - ")
                                    val file = try {
                                        app.opds.download(catalog, link, name, format) { got = it }
                                    } catch (e: com.flerty.wikiflerty.data.OpdsTimeout) {
                                        val spare = formats.firstOrNull { it.first != format && it.first.startsWith("fb2") } ?: throw e
                                        busy = spare.first
                                        got = 0L
                                        Toast.makeText(context, tr("{0} долго собирается на сервере — скачиваю {1}", format.uppercase(), spare.first.uppercase()), Toast.LENGTH_LONG).show()
                                        app.opds.download(catalog, spare.second, name, spare.first) { got = it }
                                    }
                                    val fmt = busy ?: format
                                    app.library.import(Uri.fromFile(file)).getOrThrow().also { file.delete(); app.opds.markSource(it.id, catalog, entry, fmt) }
                                }.onSuccess { book ->
                                    app.opds.markDownloaded(entry.id, book.id)
                                    have = book
                                    app.feedback.play(FeedbackSound.Add)
                                }.onFailure { e ->
                                    if (e !is kotlinx.coroutines.CancellationException) Toast.makeText(context, e.message ?: tr("Не удалось скачать"), Toast.LENGTH_LONG).show()
                                }
                                busy = null
                            }
                        }
                        val (first, link) = formats.first()
                        AppButton(tr("Скачать {0}", first.uppercase()), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Download) { get(first, link) }
                        if (formats.size > 1) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                formats.drop(1).forEach { (f, l) ->
                                    Box(
                                        Modifier.heightIn(min = 34.dp).liveClick(appCorner(12), sound = FeedbackSound.Download) { get(f, l) }.fieldSurface(appCorner(12)).padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) { Text(f.uppercase(), color = AppColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
