package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.audio.Audiobook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object AudioNav {
    var player by mutableStateOf(false)
    var importing by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var openText by mutableStateOf<String?>(null)
    var cloud by mutableStateOf(false)
}

fun audioTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = s % 3600 / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

fun audioLeft(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(0)
    val h = m / 60
    return when {
        h > 0 -> tr("{0} ч {1} мин", h, m % 60)
        m > 0 -> tr("{0} мин", m)
        else -> tr("меньше минуты")
    }
}

@Composable
private fun AudioCover(id: String, title: String, modifier: Modifier, corner: Dp = 14.dp) {
    val app = LocalContext.current.applicationContext as App
    val bitmap by produceState<android.graphics.Bitmap?>(null, id) {
        value = withContext(Dispatchers.IO) {
            val f = app.audiobooks.cover(id)
            if (!f.exists()) return@withContext null
            runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, o)
                var sample = 1
                while (o.outWidth / sample > 900) sample *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }
    val shape = appCorner(corner.value.toInt())
    Box(modifier.clip(shape).background(AppColors.Field), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) {
            Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(AppColors.Accent.copy(alpha = 0.55f), AppColors.Accent.copy(alpha = 0.18f))),
                ),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(8.dp)) {
                    Icon(AppIcons.Headphones, null, tint = AppColors.Text, modifier = Modifier.size(26.dp))
                    Text(title, color = AppColors.Text, fontSize = 10.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, lineHeight = 12.sp)
                }
            }
        }
    }
}

@Composable
fun AudioShelf(modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as App
    val books by app.audiobooks.books.collectAsStateWithLifecycle()
    val state by app.audio.state.collectAsStateWithLifecycle()
    if (books.isEmpty()) return
    val sorted = remember(books) { books.sortedByDescending { it.lastPlayedAt ?: it.addedAt } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(AppIcons.Headphones, null, tint = AppColors.Accent, modifier = Modifier.size(17.dp))
            Text(tr("Аудиокниги"), color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${books.size}", color = AppColors.Faint, fontSize = 12.sp)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(sorted.size, key = { sorted[it].id }) { i ->
                val b = sorted[i]
                AudioCard(b, playing = state.bookId == b.id && state.playing) {
                    app.audio.open(b.id, play = false)
                    AudioNav.player = true
                }
            }
            item(key = "add") { AudioAddCard { AudioNav.importing = true } }
        }
    }
}

@Composable
private fun AudioCard(book: Audiobook, playing: Boolean, onClick: () -> Unit) {
    val shape = appCorner(16)
    val pulse = rememberInfiniteTransition(label = "audio-card")
    val glow by pulse.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "audio-glow")
    Column(
        Modifier
            .width(124.dp)
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.95f, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            AudioCover(book.id, book.title, Modifier.fillMaxWidth().aspectRatio(1f), 16.dp)
            if (playing) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).background(AppColors.Accent.copy(alpha = glow), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Headphones, null, tint = AppColors.OnAccent, modifier = Modifier.size(14.dp)) }
            }
        }
        Text(book.title, color = AppColors.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp)
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(AppColors.Line)) {
            Box(Modifier.fillMaxWidth(book.progress.coerceAtLeast(0.02f)).height(4.dp).background(AppColors.Accent, CircleShape))
        }
        Text(tr("осталось ") + audioLeft(book.totalMs - book.elapsedMs), color = AppColors.Faint, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun AudioAddCard(onClick: () -> Unit) {
    val shape = appCorner(16)
    Box(
        Modifier
            .width(124.dp)
            .aspectRatio(1f)
            .liveClick(shape, sound = FeedbackSound.Add, pressedScale = 0.94f, onClick = onClick)
            .border(1.5.dp, AppColors.Accent.copy(alpha = 0.45f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(AppIcons.Plus, null, tint = AppColors.Accent, modifier = Modifier.size(22.dp))
            Text(tr("Аудиокнига"), color = AppColors.Accent, fontSize = 12.sp)
        }
    }
}

@Composable
fun AudioImportHost() {
    val app = LocalContext.current.applicationContext as App
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    fun done(b: Audiobook?) {
        AudioNav.busy = false
        if (b == null) {
            android.widget.Toast.makeText(context, tr("Не нашлось аудиофайлов"), android.widget.Toast.LENGTH_LONG).show()
        } else {
            app.audio.open(b.id, play = false)
            AudioNav.player = true
        }
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            AudioNav.busy = true
            scope.launch { done(runCatching { app.audiobooks.importFolder(uri) }.getOrNull()) }
        }
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            AudioNav.busy = true
            scope.launch { done(runCatching { app.audiobooks.importFiles(uris) }.getOrNull()) }
        }
    }
    if (AudioNav.importing) {
        AppSheet(onDismiss = { AudioNav.importing = false }, title = tr("Аудиокнига")) {
            val close = sheetClose { AudioNav.importing = false }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AudioChoice(AppIcons.Folder, tr("Папка"), tr("Все аудиофайлы из папки — по порядку")) {
                    close()
                    runCatching { folder.launch(null) }
                }
                AudioChoice(AppIcons.Headphones, tr("Файлы"), tr("MP3, M4B, M4A, OGG, FLAC — один или несколько")) {
                    close()
                    runCatching { files.launch(arrayOf("audio/*")) }
                }
                if (app.account.available && app.account.state.collectAsStateWithLifecycle().value.login != null) {
                    LaunchedEffect(Unit) { app.audioCloud.refresh() }
                    val remote by app.audioCloud.remote.collectAsStateWithLifecycle()
                    val books by app.audiobooks.books.collectAsStateWithLifecycle()
                    val missing = remember(remote, books) { app.audioCloud.missing() }
                    Unfold(missing.isNotEmpty()) {
                        AudioChoice(AppIcons.Cloud, tr("Из облака · {0}", missing.size), tr("Аудиокниги, сохранённые с других устройств")) {
                            close()
                            AudioNav.cloud = true
                        }
                    }
                }
            }
        }
    }
    if (AudioNav.cloud) AudioCloudList(onOpen = { b -> done(b) }) { AudioNav.cloud = false }
    if (AudioNav.busy) {
        AppSheet(onDismiss = {}, title = tr("Добавляю аудиокнигу")) {
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                KitSpinner(Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text(tr("Читаю главы и обложку…"), color = AppColors.Muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun AudioChoice(icon: ImageVector, title: String, hint: String, onClick: () -> Unit) {
    val shape = appCorner(16)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.97f, onClick = onClick).fieldSurface(shape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingIcon(icon)
        Column(Modifier.weight(1f)) {
            Text(title, color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(hint, color = AppColors.Muted, fontSize = 12.sp)
        }
    }
}

@Composable
fun AudioMiniPlayer(modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as App
    val state by app.audio.state.collectAsStateWithLifecycle()
    val books by app.audiobooks.books.collectAsStateWithLifecycle()
    val book = remember(books, state.bookId) { books.firstOrNull { it.id == state.bookId } }
    AnimatedVisibility(
        visible = book != null && !AudioNav.player,
        enter = slideInVertically(Motion.spring()) { it } + fadeIn(Motion.fade(200)),
        exit = slideOutVertically(Motion.tween(200)) { it } + fadeOut(Motion.fade(160)),
        modifier = modifier,
    ) {
        val b = book ?: return@AnimatedVisibility
        val shape = appCorner(18)
        val chapter = b.chapters.getOrNull(b.chapterAt(state.track, state.positionMs))
        val progress = if (b.totalMs > 0) ((b.offsetOf(state.track) + state.positionMs).toFloat() / b.totalMs).coerceIn(0f, 1f) else 0f
        Column(
            Modifier
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .fillMaxWidth()
                .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f) { AudioNav.player = true }
                .panelSurface(shape, elevation = 8.dp),
        ) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AudioCover(b.id, b.title, Modifier.size(44.dp), 10.dp)
                Column(Modifier.weight(1f)) {
                    Text(b.title, color = AppColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(chapter?.title.orEmpty(), color = AppColors.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                PlayButton(state.playing, 42.dp) { app.audio.toggle() }
                Box(
                    Modifier.size(38.dp).liveClick(CircleShape, sound = FeedbackSound.Close, pressedScale = 0.88f) { app.audio.close() },
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Close, tr("Закрыть плеер"), tint = AppColors.Faint, modifier = Modifier.size(17.dp)) }
            }
            Box(Modifier.fillMaxWidth().height(3.dp).background(AppColors.Line)) {
                Box(Modifier.fillMaxWidth(progress).height(3.dp).background(AppColors.Accent))
            }
        }
    }
}

@Composable
private fun PlayButton(playing: Boolean, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .liveClick(CircleShape, sound = if (playing) FeedbackSound.Pause else FeedbackSound.Play, pressedScale = 0.88f, onClick = onClick)
            .background(AppColors.Accent, CircleShape)
            .semantics { contentDescription = if (playing) tr("Пауза") else tr("Слушать") },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            playing,
            transitionSpec = { (fadeIn(Motion.tween(160)) + scaleIn(Motion.tween(200), initialScale = 0.6f)) togetherWith (fadeOut(Motion.tween(120)) + scaleOut(Motion.tween(160), targetScale = 0.6f)) },
            label = "audio-play",
        ) { on ->
            Icon(if (on) AppIcons.Pause else AppIcons.Play, null, tint = AppColors.OnAccent, modifier = Modifier.size(size * 0.46f))
        }
    }
}

private enum class AudioPanel { Main, Chapters, Speed, Sleep, Link, Delete, Cloud }

@Composable
fun AudioPlayerHost() {
    if (!AudioNav.player) return
    val app = LocalContext.current.applicationContext as App
    val state by app.audio.state.collectAsStateWithLifecycle()
    val books by app.audiobooks.books.collectAsStateWithLifecycle()
    val book = remember(books, state.bookId) { books.firstOrNull { it.id == state.bookId } }
    if (book == null) {
        LaunchedEffect(Unit) { AudioNav.player = false }
        return
    }
    var panel by remember { mutableStateOf(AudioPanel.Main) }
    AppSheet(onDismiss = { AudioNav.player = false }, title = null) {
        AudioMain(book) { panel = it }
        if (panel != AudioPanel.Main) {
            val title = when (panel) {
                AudioPanel.Chapters -> tr("Главы")
                AudioPanel.Speed -> tr("Скорость")
                AudioPanel.Sleep -> tr("Таймер сна")
                AudioPanel.Link -> tr("Текст этой книги")
                AudioPanel.Delete -> tr("Убрать аудиокнигу?")
                AudioPanel.Cloud -> tr("Аудиокнига в облаке")
                AudioPanel.Main -> ""
            }
            AppSheet(onDismiss = { panel = AudioPanel.Main }, title = title) {
                val back = sheetClose { panel = AudioPanel.Main }
                when (panel) {
                    AudioPanel.Chapters -> AudioChapters(book, back)
                    AudioPanel.Speed -> AudioSpeed(state.speed, back)
                    AudioPanel.Sleep -> AudioSleep(back)
                    AudioPanel.Link -> AudioLink(book, back)
                    AudioPanel.Delete -> AudioDelete(book, back)
                    AudioPanel.Cloud -> AudioCloudPanel(book)
                    AudioPanel.Main -> Unit
                }
            }
        }
    }
}

@Composable
private fun AudioMain(book: Audiobook, open: (AudioPanel) -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val state by app.audio.state.collectAsStateWithLifecycle()
    val ch = book.chapterAt(state.track, state.positionMs)
    val global = book.offsetOf(state.track) + state.positionMs
    val total = book.totalMs.coerceAtLeast(1)
    var drag by remember { mutableStateOf<Long?>(null) }
    val shownMs = drag ?: global
    val breathe by animateFloatAsState(if (state.playing) 1f else 0.94f, Motion.spring(), label = "audio-cover")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            AudioCover(book.id, book.title, Modifier.size(88.dp).graphicsLayer { scaleX = breathe; scaleY = breathe }, 14.dp)
            Column(Modifier.weight(1f)) {
                Text(book.title, color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 21.sp)
                if (book.author.isNotBlank()) Text(book.author, color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
                    AnimatedContent(audioTime(shownMs), transitionSpec = { fadeIn(Motion.fade(160)) togetherWith fadeOut(Motion.fade(120)) }, label = "audio-now") { t ->
                        Text(t, color = AppColors.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Text(" / " + audioTime(total), color = AppColors.Muted, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(bottom = 3.dp))
                }
            }
        }
        BookTimeline(
            book = book,
            positionMs = shownMs,
            onDrag = { drag = it },
            onDone = {
                drag?.let { app.audio.seekGlobal(it) }
                drag = null
            },
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("начало"), color = AppColors.Faint, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(tr("осталось {0}", audioTime(((total - shownMs) / state.speed).toLong().coerceAtLeast(0))), color = AppColors.Accent, fontSize = 12.sp, maxLines = 1)
            Text(tr("конец"), color = AppColors.Faint, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
        }
        Row(
            Modifier.fillMaxWidth().fieldSurface(RoundedCornerShape(40.dp)).padding(6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundTool(AppIcons.SkipPrev, tr("Предыдущая глава"), FeedbackSound.SkipBack, size = 44.dp) { app.audio.prevChapter() }
            RoundTool(AppIcons.Rewind, tr("Назад на 15 секунд"), FeedbackSound.SkipBack, label = "15", size = 48.dp) { app.audio.skip(-15_000) }
            PlayButton(state.playing, 64.dp) { app.audio.toggle() }
            RoundTool(AppIcons.FastForward, tr("Вперёд на 30 секунд"), FeedbackSound.SkipNext, label = "30", size = 48.dp) { app.audio.skip(30_000) }
            RoundTool(AppIcons.SkipNext, tr("Следующая глава"), FeedbackSound.SkipNext, size = 44.dp) { app.audio.nextChapter() }
        }
        state.error?.let { HintNote(it, AppIcons.Info) }
        val sleepLeft = if (state.sleepAt > 0) audioLeft(state.sleepAt - System.currentTimeMillis()) else if (state.sleepChapter) tr("до конца главы") else null
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoTool(AppIcons.Speed, tr("Скорость"), speedLabel(state.speed), Modifier.weight(1f)) { open(AudioPanel.Speed) }
                InfoTool(AppIcons.Moon, tr("Таймер сна"), sleepLeft ?: tr("выкл"), Modifier.weight(1f), active = sleepLeft != null) { open(AudioPanel.Sleep) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoTool(AppIcons.Toc, tr("Главы"), "${ch + 1} / ${book.chapters.size.coerceAtLeast(1)}", Modifier.weight(1f)) { open(AudioPanel.Chapters) }
                InfoTool(AppIcons.Link, tr("Книга"), if (book.bookId != null) tr("связана") else tr("не связана"), Modifier.weight(1f), active = book.bookId != null) { open(AudioPanel.Link) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val near = app.audio.markNear(book, state.track, state.positionMs) != null
                LabelTool(AppIcons.Bookmark, if (near) tr("Убрать") else tr("Закладка"), Modifier.weight(1f), active = near, sound = FeedbackSound.Bookmark) {
                    val added = app.audio.toggleMark()
                    android.widget.Toast.makeText(app, if (added) tr("Закладка на ") + audioTime(app.audio.positionNow()) else tr("Закладка убрана"), android.widget.Toast.LENGTH_SHORT).show()
                }
                if (app.account.available) {
                    val remote by app.audioCloud.remote.collectAsStateWithLifecycle()
                    val inCloud = remote.any { it.id == book.id }
                    LabelTool(AppIcons.Cloud, tr("Облако"), Modifier.weight(1f), active = inCloud) { open(AudioPanel.Cloud) }
                }
                LabelTool(AppIcons.Trash, tr("Удалить"), Modifier.weight(1f), sound = FeedbackSound.Trash) { open(AudioPanel.Delete) }
            }
        }
    }
}

@Composable
private fun InfoTool(icon: ImageVector, title: String, value: String, modifier: Modifier, active: Boolean = false, onClick: () -> Unit) {
    val shape = appCorner(14)
    Row(
        modifier.heightIn(min = 54.dp).liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.95f, onClick = onClick).fieldSurface(shape, selected = active).semantics(mergeDescendants = true) { contentDescription = title }.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = AppColors.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            AnimatedContent(value, transitionSpec = { fadeIn(Motion.fade(180)) togetherWith fadeOut(Motion.fade(120)) }, label = "info-tool") { v ->
                Text(v, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LabelTool(icon: ImageVector, label: String, modifier: Modifier, active: Boolean = false, sound: FeedbackSound = FeedbackSound.Open, onClick: () -> Unit) {
    val shape = appCorner(14)
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(active) {
        pop.snapTo(0.84f)
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f))
    }
    Row(
        modifier.height(46.dp).liveClick(shape, sound = sound, pressedScale = 0.94f, onClick = onClick).fieldSurface(shape, selected = active).semantics(mergeDescendants = true) { contentDescription = label }.padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(17.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value })
        FitText(label, AppColors.Text, 12.sp)
    }
}

@Composable
private fun BookTimeline(book: Audiobook, positionMs: Long, onDrag: (Long) -> Unit, onDone: () -> Unit) {
    val palette = spinePalette()
    val heights = remember(book.id, book.chapters, book.tracks) { spineHeights(book) }
    val count = book.chapters.size.coerceAtLeast(1)
    val starts = remember(book.id, book.chapters, book.tracks) { LongArray(count) { book.chapterStart(it) } }
    val ends = remember(book.id, book.chapters, book.tracks) { LongArray(count) { book.chapterEnd(it) } }
    fun place(ms: Long): Float {
        if (book.chapters.isEmpty()) return (ms.toFloat() / book.totalMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        var i = starts.indexOfLast { it <= ms }.coerceAtLeast(0)
        if (i >= count) i = count - 1
        val f = ((ms - starts[i]).toFloat() / (ends[i] - starts[i]).coerceAtLeast(1)).coerceIn(0f, 1f)
        return ((i + f) / count).coerceIn(0f, 1f)
    }
    fun timeAt(x: Float): Long {
        val v = x.coerceIn(0f, 0.9999f) * count
        if (book.chapters.isEmpty()) return (x.coerceIn(0f, 1f) * book.totalMs).toLong()
        val i = v.toInt().coerceIn(0, count - 1)
        return starts[i] + ((v - i) * (ends[i] - starts[i])).toLong()
    }
    val target = place(positionMs)
    val head by animateFloatAsState(target, Motion.tween(160), label = "timeline-head")
    val current = if (book.chapters.isEmpty()) -1 else (head * count).toInt().coerceIn(0, count - 1)
    val title = book.chapters.getOrNull(current)?.title.orEmpty()
    val latestDrag by androidx.compose.runtime.rememberUpdatedState(onDrag)
    val latestDone by androidx.compose.runtime.rememberUpdatedState(onDone)
    val feedback = LocalFeedback.current
    val accent = AppColors.Accent
    val headColor = AppColors.Text
    Column(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(28.dp)) {
            val chipWidth = 160.dp
            val x = (maxWidth * head - chipWidth / 2).coerceIn(0.dp, (maxWidth - chipWidth).coerceAtLeast(0.dp))
            Box(Modifier.offset(x = x).width(chipWidth), contentAlignment = Alignment.Center) {
                AnimatedContent(title, transitionSpec = { fadeIn(Motion.fade(180)) togetherWith fadeOut(Motion.fade(120)) }, label = "timeline-chip") { t ->
                    if (t.isNotBlank()) {
                        Text(
                            t, color = AppColors.Text, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.background(AppColors.Field, appCorner(10)).border(1.dp, accent.copy(alpha = 0.55f), appCorner(10)).padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
        androidx.compose.foundation.Canvas(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .padding(horizontal = 10.dp)
                .semantics { contentDescription = tr("Позиция в книге") }
                .pointerInput(count) {
                    detectTapGestures { p ->
                        latestDrag(timeAt(p.x / size.width))
                        feedback?.play(FeedbackSound.Tick)
                        latestDone()
                    }
                }
                .pointerInput(count) {
                    detectHorizontalDragGestures(
                        onDragStart = { p -> latestDrag(timeAt(p.x / size.width)) },
                        onDragEnd = { latestDone() },
                        onDragCancel = { latestDone() },
                    ) { change, _ ->
                        change.consume()
                        latestDrag(timeAt(change.position.x / size.width))
                    }
                },
        ) {
            val sub = if (count < 24) (24 + count - 1) / count else 1
            val n = count * sub
            val gap = (if (n > 40) 1.5f else 3f).dp.toPx()
            val w = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f)
            val edge = head * size.width
            val r = androidx.compose.ui.geometry.CornerRadius(minOf(w / 3f, 4.dp.toPx()))
            for (k in 0 until n) {
                val i = k / sub
                val x = k * (w + gap)
                val wobble = if (sub > 1) 0.8f + 0.2f * (((k * 7919 + i * 104729) % 97) / 96f) else 1f
                val h = size.height * (heights.getOrNull(i) ?: 0.7f) * wobble
                val top = size.height - h
                val tl = androidx.compose.ui.geometry.Offset(x, top)
                val sz = androidx.compose.ui.geometry.Size(w, h)
                val rest = palette[i % palette.size]
                when {
                    x + w <= edge -> drawRoundRect(accent, tl, sz, r)
                    x >= edge -> drawRoundRect(rest, tl, sz, r, alpha = 0.85f)
                    else -> {
                        drawRoundRect(rest, tl, sz, r, alpha = 0.85f)
                        clipRect(right = edge) { drawRoundRect(accent, tl, sz, r) }
                    }
                }
            }
            drawLine(headColor, androidx.compose.ui.geometry.Offset(edge, 0f), androidx.compose.ui.geometry.Offset(edge, size.height), strokeWidth = 2.dp.toPx())
        }
        Box(Modifier.fillMaxWidth()) {
            Plank(null, false, null)
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.matchParentSize().padding(horizontal = 10.dp)) {
                Box(
                    Modifier
                        .offset(x = maxWidth * head - 8.dp, y = 0.dp)
                        .size(16.dp)
                        .background(headColor, CircleShape)
                        .border(3.dp, accent.copy(alpha = 0.45f), CircleShape),
                )
            }
        }
    }
}

private fun spineHeights(book: Audiobook): FloatArray {
    val offsets = LongArray(book.tracks.size + 1)
    book.tracks.forEachIndexed { i, t -> offsets[i + 1] = offsets[i] + t.durationMs }
    val starts = book.chapters.map { offsets[it.track.coerceIn(0, book.tracks.size)] + it.startMs }
    val lens = starts.mapIndexed { i, st -> ((if (i + 1 < starts.size) starts[i + 1] else offsets.last()) - st).coerceAtLeast(1) }
    val max = lens.maxOrNull()?.toFloat() ?: 1f
    return FloatArray(lens.size) { 0.38f + 0.62f * (lens[it] / max) }
}

private fun waveHeights(seed: Int, count: Int): FloatArray {
    val r = java.util.Random(seed.toLong())
    val raw = FloatArray(count)
    var a = 0.5f
    var b = 0.5f
    for (i in 0 until count) {
        a += (r.nextFloat() - 0.5f) * 0.55f
        a = a.coerceIn(0.1f, 1f)
        b = b * 0.6f + a * 0.4f
        raw[i] = (0.22f + 0.78f * (b * 0.7f + r.nextFloat() * 0.3f)).coerceIn(0.18f, 1f)
    }
    return raw
}

@Composable
private fun RoundTool(icon: ImageVector, description: String, sound: FeedbackSound, label: String? = null, size: Dp = 52.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).liveClick(CircleShape, sound = sound, pressedScale = 0.86f, onClick = onClick).fieldSurface(CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = AppColors.Text, modifier = Modifier.size(if (label != null) 18.dp else 21.dp).graphicsLayer { translationY = if (label != null) -5.dp.toPx() else 0f })
        if (label != null) Text(label, color = AppColors.Muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
    }
}

@Composable
private fun PanelHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(40.dp).liveClick(CircleShape, sound = FeedbackSound.Back, pressedScale = 0.88f, onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Back, tr("Назад"), tint = AppColors.Text, modifier = Modifier.size(18.dp))
        }
        Text(title, color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AudioChapters(book: Audiobook, onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val state by app.audio.state.collectAsStateWithLifecycle()
    val current = book.chapterAt(state.track, state.positionMs)
    val palette = spinePalette()
    val heights = remember(book.id, book.chapters, book.tracks) { spineHeights(book) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (book.marks.isNotEmpty()) {
            Text(tr("Закладки"), color = AppColors.Faint, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            Ribbon(book.marks, key = { "${it.track}:${it.ms}:${it.at}" }, preview = 5, maxHeight = 300.dp, spacing = 4.dp) { _, m ->
                val at = book.offsetOf(m.track) + m.ms
                val title = book.chapters.getOrNull(book.chapterAt(m.track, m.ms))?.title.orEmpty()
                ChapterRow(AppIcons.Bookmark, title, audioTime(at), false) {
                    app.audio.seekTo(m.track, m.ms)
                    onBack()
                }
            }
            Text(tr("Главы"), color = AppColors.Faint, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        book.chapters.forEachIndexed { i, c ->
            val on = i == current
            val shape = appCorner(12)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).liveClick(shape, sound = FeedbackSound.Go, pressedScale = 0.98f) {
                    app.audio.chapter(i)
                    onBack()
                }
                    .then(if (on) Modifier.background(AppColors.Accent.copy(alpha = 0.14f), shape) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.width(10.dp).height((16 + 24 * heights[i]).dp).background(palette[i % palette.size], androidx.compose.foundation.shape.RoundedCornerShape(2.dp)).then(if (on) Modifier.border(1.5.dp, AppColors.Accent, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)) else Modifier))
                Text(c.title, color = if (on) AppColors.Accent else AppColors.Text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(audioTime(book.chapterEnd(i) - book.chapterStart(i)), color = AppColors.Faint, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ChapterRow(icon: ImageVector?, title: String, time: String, active: Boolean, onClick: () -> Unit) {
    val shape = appCorner(12)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).liveClick(shape, sound = FeedbackSound.Go, pressedScale = 0.98f, onClick = onClick)
            .then(if (active) Modifier.background(AppColors.Accent.copy(alpha = 0.14f), shape) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
        if (active) Box(Modifier.width(3.dp).height(18.dp).background(AppColors.Accent, CircleShape))
        Text(title, color = if (active) AppColors.Accent else AppColors.Text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(time, color = AppColors.Faint, fontSize = 12.sp)
    }
}

private val SpeedOptions = listOf(0.75f, 1f, 1.15f, 1.25f, 1.5f, 1.75f, 2f, 2.5f)

private fun speedLabel(v: Float) = "%.2f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.') + "×"

@Composable
private fun AudioSpeed(speed: Float, onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val feedback = LocalFeedback.current
    var pick by remember { mutableStateOf(SpeedOptions.indexOfFirst { kotlin.math.abs(it - speed) < 0.01f }.coerceAtLeast(1)) }
    val sweep = 270f
    val startAngle = 135f
    fun angleOf(i: Int) = startAngle + sweep * i / (SpeedOptions.size - 1)
    val needle by animateFloatAsState(angleOf(pick), Motion.spring(), label = "speed-needle")
    val accent = AppColors.Accent
    val track = AppColors.Line
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier
                .size(280.dp)
                .pointerInput(Unit) {
                    fun select(p: androidx.compose.ui.geometry.Offset) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        var a = Math.toDegrees(kotlin.math.atan2((p.y - cy).toDouble(), (p.x - cx).toDouble())).toFloat()
                        if (a < 0) a += 360f
                        var rel = a - startAngle
                        if (rel < 0) rel += 360f
                        if (rel > sweep) rel = if (rel - sweep < (360f - sweep) / 2) sweep else 0f
                        val i = kotlin.math.round(rel / sweep * (SpeedOptions.size - 1)).toInt().coerceIn(0, SpeedOptions.lastIndex)
                        if (i != pick) {
                            pick = i
                            feedback?.play(FeedbackSound.Tick)
                            app.audio.setSpeed(SpeedOptions[i])
                        }
                    }
                    detectDragGestures(onDragStart = { select(it) }) { change, _ -> select(change.position) }
                }
                .pointerInput(Unit) {
                    detectTapGestures { p ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        var a = Math.toDegrees(kotlin.math.atan2((p.y - cy).toDouble(), (p.x - cx).toDouble())).toFloat()
                        if (a < 0) a += 360f
                        var rel = a - startAngle
                        if (rel < 0) rel += 360f
                        if (rel <= sweep + 10f) {
                            val i = kotlin.math.round(rel.coerceAtMost(sweep) / sweep * (SpeedOptions.size - 1)).toInt().coerceIn(0, SpeedOptions.lastIndex)
                            pick = i
                            feedback?.play(FeedbackSound.Pick)
                            app.audio.setSpeed(SpeedOptions[i])
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val radius = maxWidth.value / 2f - 26f
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val stroke = 8.dp.toPx()
                val r = size.minDimension / 2f - 26.dp.toPx()
                val tl = androidx.compose.ui.geometry.Offset(size.width / 2f - r, size.height / 2f - r)
                val sz = androidx.compose.ui.geometry.Size(r * 2, r * 2)
                drawArc(track, startAngle, sweep, false, tl, sz, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                drawArc(accent, startAngle, needle - startAngle, false, tl, sz, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                val rad = Math.toRadians(needle.toDouble())
                val c = androidx.compose.ui.geometry.Offset(size.width / 2f + (r * kotlin.math.cos(rad)).toFloat(), size.height / 2f + (r * kotlin.math.sin(rad)).toFloat())
                drawCircle(accent, 11.dp.toPx(), c)
                drawCircle(accent.copy(alpha = 0.25f), 18.dp.toPx(), c)
            }
            SpeedOptions.forEachIndexed { i, v ->
                val rad = Math.toRadians(angleOf(i).toDouble())
                val lr = radius - 34f
                Text(
                    speedLabel(v),
                    color = if (i == pick) AppColors.Accent else AppColors.Muted,
                    fontSize = 12.sp,
                    fontWeight = if (i == pick) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.offset((lr * kotlin.math.cos(rad)).toFloat().dp, (lr * kotlin.math.sin(rad)).toFloat().dp),
                )
            }
            AnimatedContent(pick, transitionSpec = { (fadeIn(Motion.tween(160)) + scaleIn(Motion.tween(200), initialScale = 0.85f)) togetherWith fadeOut(Motion.tween(100)) }, label = "speed-value") { i ->
                Text(speedLabel(SpeedOptions[i]), color = AppColors.Accent, fontSize = 40.sp, fontWeight = FontWeight.Bold)
            }
        }
        AppButton(tr("Готово"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Confirm) { onBack() }
    }
}

@Composable
private fun AudioSleep(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val state by app.audio.state.collectAsStateWithLifecycle()
    val options = listOf(15 to tr("15 минут"), 30 to tr("30 минут"), 45 to tr("45 минут"), 60 to tr("1 час"), -1 to tr("До конца главы"), 0 to tr("Выключить"))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (m, label) ->
            val on = when {
                m == -1 -> state.sleepChapter
                m == 0 -> state.sleepAt == 0L && !state.sleepChapter
                else -> false
            }
            ChapterRow(AppIcons.Moon, label, "", on) {
                app.audio.sleep(m)
                onBack()
            }
        }
    }
}

@Composable
private fun AudioLink(book: Audiobook, onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val library by app.library.books.collectAsStateWithLifecycle()
    val words = remember(book.title) { book.title.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 } }
    val books = remember(library) { library.filter { !it.paper && !it.isPdf } }
    val linkedBook = library.firstOrNull { it.id == book.bookId }
    var picking by remember { mutableStateOf(book.bookId == null) }
    androidx.compose.animation.AnimatedContent(
        targetState = picking || linkedBook == null,
        transitionSpec = {
            (androidx.compose.animation.fadeIn(Motion.tween(240, 60)) togetherWith androidx.compose.animation.fadeOut(Motion.fade(140)))
                .using(androidx.compose.animation.SizeTransform(clip = false) { _, _ -> androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 420f) })
        },
        label = "audio-link",
    ) { pick ->
        if (pick) {
            BookPickList(
                title = tr("Текст аудиокниги"),
                books = books,
                selected = listOfNotNull(book.bookId),
                onToggle = { b ->
                    if (b.id == book.bookId) {
                        app.audioSync.clear(book.id)
                        app.audiobooks.update(book.id) { it.copy(bookId = null) }
                    } else {
                        if (book.bookId != null) app.audioSync.clear(book.id)
                        app.audiobooks.update(book.id) { it.copy(bookId = b.id) }
                        picking = false
                    }
                },
                sortKey = { b -> -words.count { b.title.lowercase().contains(it) } },
            )
        } else {
            val shown = remember { arrayOfNulls<com.flerty.wikiflerty.data.Book>(1) }
            if (linkedBook != null) shown[0] = linkedBook
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                shown[0]?.let { b ->
                    val shape = appCorner(16)
                    Row(
                        Modifier.fillMaxWidth().sheetReveal().fieldSurface(shape).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BookCover(b.id, 34.dp)
                        Column(Modifier.weight(1f)) {
                            Text(b.title, color = AppColors.Text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (b.author.isNotBlank()) Text(b.author, color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        ActionPill(tr("Сменить"), AppIcons.Link) { picking = true }
                    }
                }
                AudioSyncCard(book)
            }
        }
    }
}

@Composable
private fun AudioDelete(book: Audiobook, onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HintNote(tr("Аудиокнига пропадёт из библиотеки. Сами файлы на телефоне останутся."), AppIcons.Trash)
        AppButton(tr("Убрать"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Trash) {
            if (app.audio.state.value.bookId == book.id) app.audio.close()
            app.audiobooks.remove(book.id)
            AudioNav.player = false
        }
    }
}

@Composable
fun AudioPlank(modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as App
    val books by app.audiobooks.books.collectAsStateWithLifecycle()
    val state by app.audio.state.collectAsStateWithLifecycle()
    if (books.isEmpty()) return
    val manual by app.audiobooks.manual.collectAsStateWithLifecycle()
    val sorted = remember(books, manual) { if (manual) books else books.sortedByDescending { it.lastPlayedAt ?: it.addedAt } }
    val byId = remember(books) { books.associateBy { it.id } }
    val ids = sorted.map { it.id }
    val order = remember { androidx.compose.runtime.mutableStateListOf<String>().apply { addAll(ids) } }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragX by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var from by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var target by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var dropped by remember { mutableStateOf<String?>(null) }
    var settle by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val offs = remember { androidx.compose.runtime.mutableStateMapOf<String, Float>() }
    val goals = remember { HashMap<String, Float>() }
    val jobs = remember { HashMap<String, kotlinx.coroutines.Job>() }
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val step = with(density) { 90.dp.toPx() }
    val feedback = LocalFeedback.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val spring = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.8f, stiffness = 520f)
    fun slide(key: String, to: Float) {
        if ((goals[key] ?: 0f) == to) return
        goals[key] = to
        jobs[key]?.cancel()
        jobs[key] = scope.launch {
            androidx.compose.animation.core.animate(offs[key] ?: 0f, to, animationSpec = spring) { v, _ -> offs[key] = v }
        }
    }
    fun aim() {
        order.forEachIndexed { i, key ->
            val want = when {
                key == dragId -> 0f
                target > from && i in (from + 1)..target -> -step
                target < from && i in target until from -> step
                else -> 0f
            }
            slide(key, want)
        }
    }
    fun resetShifts() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        goals.clear()
        offs.clear()
    }
    LaunchedEffect(ids, dragId) {
        if (dragId == null && order.toList() != ids) {
            order.clear()
            order.addAll(ids)
        }
    }
    val scroll = androidx.compose.foundation.rememberScrollState()
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(scroll, enabled = dragId == null).padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            order.forEach { id ->
                val b = byId[id] ?: return@forEach
                androidx.compose.runtime.key(id) {
                val playing = state.bookId == b.id && state.playing
                val shape = appCorner(10)
                val pulse = rememberInfiniteTransition(label = "audio-plank")
                val glow by pulse.animateFloat(0.4f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "audio-plank-glow")
                val dragging = dragId == id
                val lift by androidx.compose.animation.core.animateFloatAsState(if (dragging) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 420f), label = "audio-lift")
                Box(
                    Modifier
                        .zIndex(if (dragging || dropped == id) 1f else 0f)
                        .graphicsLayer {
                            translationX = when {
                                dragging -> dragX
                                dropped == id -> settle
                                else -> offs[id] ?: 0f
                            }
                            translationY = -6.dp.toPx() * lift
                            val sc = 1f + 0.08f * lift
                            scaleX = sc
                            scaleY = sc
                            rotationZ = -3f * lift
                            shadowElevation = 14.dp.toPx() * lift
                            this.shape = shape
                        }
                        .pointerInput(id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    resetShifts()
                                    dropped = null
                                    from = order.indexOf(id)
                                    target = from
                                    dragId = id
                                    dragX = 0f
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    feedback?.play(FeedbackSound.Pick)
                                },
                                onDragEnd = {
                                    val moved = target - from
                                    val left = dragX - moved * step
                                    if (moved != 0) {
                                        order.removeAt(from)
                                        order.add(target, id)
                                    }
                                    resetShifts()
                                    dropped = id
                                    settle = left
                                    dragId = null
                                    dragX = 0f
                                    feedback?.play(FeedbackSound.Place)
                                    if (moved != 0) app.audiobooks.reorder(order.toList())
                                    scope.launch {
                                        androidx.compose.animation.core.animate(left, 0f, animationSpec = spring) { v, _ -> settle = v }
                                        if (dropped == id) dropped = null
                                    }
                                },
                                onDragCancel = {
                                    val left = dragX
                                    resetShifts()
                                    dropped = id
                                    settle = left
                                    dragId = null
                                    dragX = 0f
                                    scope.launch {
                                        androidx.compose.animation.core.animate(left, 0f, animationSpec = spring) { v, _ -> settle = v }
                                        if (dropped == id) dropped = null
                                    }
                                },
                            ) { change, delta ->
                                change.consume()
                                val min = -from * step
                                val max = (order.lastIndex - from) * step
                                dragX = (dragX + delta.x).coerceIn(min - step * 0.3f, max + step * 0.3f)
                                val next = (from + kotlin.math.round(dragX / step).toInt()).coerceIn(0, order.lastIndex)
                                if (next != target) {
                                    target = next
                                    feedback?.play(FeedbackSound.Tick)
                                    aim()
                                }
                            }
                        },
                ) {
                Box(
                    Modifier
                        .size(78.dp)
                        .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.94f) {
                            app.audio.open(b.id, play = false)
                            AudioNav.player = true
                        }
                        .semantics(mergeDescendants = true) { contentDescription = tr("Аудиокнига «{0}»", b.title) },
                ) {
                    AudioCover(b.id, b.title, Modifier.fillMaxSize(), 10.dp)
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.35f))) {
                        Box(Modifier.fillMaxWidth(b.progress.coerceAtLeast(0.03f)).height(3.dp).background(AppColors.Accent))
                    }
                    if (playing) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(5.dp).size(22.dp).background(AppColors.Accent.copy(alpha = glow), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(AppIcons.Headphones, null, tint = AppColors.OnAccent, modifier = Modifier.size(12.dp)) }
                    }
                }
                }
                }
            }
            val addShape = appCorner(10)
            Box(
                Modifier.size(78.dp).liveClick(addShape, sound = FeedbackSound.Add, pressedScale = 0.92f) { AudioNav.importing = true }
                    .border(1.5.dp, AppColors.Accent.copy(alpha = 0.4f), addShape)
                    .semantics { contentDescription = tr("Добавить аудиокнигу") },
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Plus, null, tint = AppColors.Accent, modifier = Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(2.dp))
        Plank(tr("Аудиокниги · {0}", books.size), false, null)
    }
}

@Composable
fun AudioContinueStrip(modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as App
    val live by app.audio.state.collectAsStateWithLifecycle()
    val books by app.audiobooks.books.collectAsStateWithLifecycle()
    val kept = remember { arrayOfNulls<Pair<Audiobook, com.flerty.wikiflerty.audio.AudioState>>(1) }
    books.firstOrNull { it.id == live.bookId }?.let { kept[0] = it to live }
    val (b, state) = kept[0] ?: return
    val shape = appCorner(16)
    val chapter = b.chapters.getOrNull(b.chapterAt(state.track, state.positionMs))
    val global = b.offsetOf(state.track) + state.positionMs
    val progress = if (b.totalMs > 0) (global.toFloat() / b.totalMs).coerceIn(0f, 1f) else 0f
    Row(
        modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f) { AudioNav.player = true }
            .fieldSurface(shape)
            .border(1.dp, AppColors.Accent.copy(alpha = 0.3f), shape)
            .padding(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        AudioCover(b.id, b.title, Modifier.size(46.dp), 8.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(b.title, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(AppIcons.Headphones, null, tint = AppColors.Accent, modifier = Modifier.size(12.dp))
                Text((chapter?.title.orEmpty()) + tr(" · осталось ") + audioLeft(((b.totalMs - global) / state.speed).toLong()), color = AppColors.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(AppColors.Accent.copy(alpha = 0.2f))) {
                Box(Modifier.fillMaxWidth(progress).height(3.dp).background(AppColors.Accent, CircleShape))
            }
        }
        PlayButton(state.playing, 40.dp) { app.audio.toggle() }
        Box(
            Modifier.size(32.dp).liveClick(CircleShape, sound = FeedbackSound.Close, pressedScale = 0.86f) { app.audio.close() },
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Close, tr("Закрыть плеер"), tint = AppColors.Faint, modifier = Modifier.size(15.dp)) }
    }
}

@Composable
private fun AudioSyncCard(book: Audiobook) {
    val app = LocalContext.current.applicationContext as App
    val states by app.audioSync.state.collectAsStateWithLifecycle()
    val st = states[book.id]
    val has = remember(st) { app.audioSync.has(book.id) }
    val running = st != null && st.stage in setOf("model", "listen", "match")
    val done = !running && st?.stage != "error" && has
    val count = remember(has, st) { if (has) app.audioSync.points(book.id).size else 0 }
    val coverage = remember(has, st) { if (has) (app.audioSync.coverage(book.id) * 100).toInt() else 0 }
    val fill = when {
        running && st?.stage == "match" -> 1f
        running -> st?.progress ?: 0f
        done -> 1f
        else -> 0f
    }
    val shape = appCorner(16)
    Column(
        Modifier.fillMaxWidth().fieldSurface(shape).animateContentSize(Motion.tween(260)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (done) tr("Готово") else tr("Сопоставление"), color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            androidx.compose.animation.AnimatedContent(
                targetState = when {
                    done -> "ok"
                    running -> "run"
                    else -> "idle"
                },
                transitionSpec = { androidx.compose.animation.fadeIn(Motion.fade(220)) togetherWith androidx.compose.animation.fadeOut(Motion.fade(140)) },
                label = "sync-badge",
            ) { mode ->
                when (mode) {
                    "ok" -> Text(
                        tr("совпало {0}%", coverage),
                        color = AppColors.Good,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.background(AppColors.Good.copy(alpha = 0.14f), appCorner(8)).padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                    "run" -> Text(if (st?.stage == "match") "" else "${((st?.progress ?: 0f) * 100).toInt()}%", color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    else -> Spacer(Modifier.size(1.dp))
                }
            }
        }
        SyncShelf(fill, pulse = running && st?.stage == "match")
        val (icon, line) = when {
            st?.stage == "model" -> AppIcons.Download to tr("скачиваю распознавание речи")
            st?.stage == "listen" -> AppIcons.Headphones to tr("слушаю аудио")
            st?.stage == "match" -> AppIcons.Search to tr("сверяю с текстом")
            st?.stage == "error" -> AppIcons.Info to st.message
            done -> AppIcons.Check to tr("{0} {1} с подсветкой", count, countWord(count, tr("предложение"), tr("предложения"), tr("предложений")))
            else -> AppIcons.Link to tr("ещё не сделано")
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = if (st?.stage == "error") AppColors.Accent else if (done) AppColors.Good else AppColors.Accent, modifier = Modifier.size(14.dp))
            Text(line, color = if (st?.stage == "error") AppColors.Accent else AppColors.Muted, fontSize = 12.sp)
        }
        if (running) {
            AppButton(tr("Остановить"), primary = false, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Close) { app.audioSync.cancel(book.id) }
        } else {
            if (!has) {
                HintNote(
                    if (com.flerty.wikiflerty.audio.AsrModel.ready(app)) tr("Телефон прослушает аудиокнигу без интернета и найдёт, где какое предложение. Это делается один раз.")
                    else tr("Телефон прослушает аудиокнигу и найдёт, где какое предложение. Один раз скачается распознавание речи — {0} МБ, дальше всё без интернета.", com.flerty.wikiflerty.audio.AsrModel.SIZE_MB),
                    AppIcons.Info,
                )
            }
            if (done && book.bookId != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp)
                            .liveClick(appCorner(12), sound = FeedbackSound.Go, pressedScale = 0.9f) {
                                app.audioSync.clear(book.id)
                                app.audioSync.start(book.id)
                            }
                            .fieldSurface(appCorner(12))
                            .border(1.dp, AppColors.PanelBorder, appCorner(12)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Rotate, tr("Сопоставить заново"), tint = AppColors.Muted, modifier = Modifier.size(19.dp)) }
                    AppButton(tr("Открыть в книге"), primary = true, modifier = Modifier.weight(1f), labeled = true, sound = FeedbackSound.Read) {
                        AudioNav.openText = book.id
                    }
                }
            } else {
                AppButton(if (has) tr("Сопоставить заново") else tr("Сопоставить с текстом"), primary = !has, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Go) {
                    if (has) app.audioSync.clear(book.id)
                    app.audioSync.start(book.id)
                }
            }
        }
    }
}

private fun countWord(n: Int, one: String, few: String, many: String): String = com.flerty.wikiflerty.Lang.plural(n, one, few, many)

@Composable
private fun SyncShelf(fill: Float, pulse: Boolean) {
    val palette = spinePalette()
    val total = 18
    val shown by androidx.compose.animation.core.animateFloatAsState(fill, Motion.tween(420), label = "sync-fill")
    val glow = androidx.compose.animation.core.rememberInfiniteTransition(label = "sync-glow")
    val wave by glow.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1400), androidx.compose.animation.core.RepeatMode.Restart), label = "sync-wave")
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            repeat(total) { i ->
                val h = 0.5f + 0.5f * kotlin.math.abs(kotlin.math.sin(i * 1.9f))
                val on = ((shown * total) - i).coerceIn(0f, 1f)
                val lift = if (pulse) (1f - kotlin.math.abs(wave * total - i) / 3f).coerceIn(0f, 1f) else 0f
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(h)
                        .graphicsLayer {
                            alpha = 0.15f + 0.85f * on
                            translationY = -lift * 4.dp.toPx() + (1f - on) * 3.dp.toPx()
                        }
                        .background(palette[i % palette.size], RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp, bottomStart = 1.dp, bottomEnd = 1.dp)),
                )
            }
        }
        Plank(null, false, null)
    }
}

@Composable
fun rememberAudioShelf(): List<com.flerty.wikiflerty.audio.Audiobook> {
    val app = LocalContext.current.applicationContext as App
    val books by app.audiobooks.books.collectAsStateWithLifecycle()
    val manual by app.audiobooks.manual.collectAsStateWithLifecycle()
    return remember(books, manual) { if (manual) books else books.sortedByDescending { it.lastPlayedAt ?: it.addedAt } }
}

private fun leftText(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(0)
    return if (m >= 60) tr("{0} ч {1} м", m / 60, m % 60) else tr("{0} м", m)
}

private fun chapterLine(b: com.flerty.wikiflerty.audio.Audiobook): String {
    if (b.chapters.isEmpty()) return tr("Часть {0} из {1}", b.track + 1, b.tracks.size.coerceAtLeast(1))
    val i = b.chapterAt(b.track, b.positionMs)
    val title = b.chapters.getOrNull(i)?.title.orEmpty().trim()
    return title.ifBlank { tr("Глава {0} из {1}", i + 1, b.chapters.size) }
}

@Composable
fun LibrarySectionLabel(icon: ImageVector, title: String, count: Int, modifier: Modifier = Modifier, onAdd: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(14.dp))
        Text(title, color = AppColors.Muted, fontSize = 12.sp, maxLines = 1)
        Text("· $count", color = AppColors.Faint, fontSize = 12.sp, maxLines = 1)
        Box(Modifier.weight(1f).height(1.dp).background(AppColors.Line))
        if (onAdd != null) {
            Box(
                Modifier.size(30.dp).liveClick(CircleShape, sound = FeedbackSound.Add, pressedScale = 0.88f, onClick = onAdd).semantics { contentDescription = tr("Добавить аудиокнигу") },
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Plus, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp)) }
        }
    }
}

@Composable
private fun ProgressRing(progress: Float, size: Dp = 14.dp) {
    val track = AppColors.Line
    val fill = AppColors.Accent
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val stroke = 2.5.dp.toPx()
        val inset = stroke / 2f
        val box = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke)
        val tl = androidx.compose.ui.geometry.Offset(inset, inset)
        drawArc(track, 0f, 360f, false, tl, box, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
        drawArc(fill, -90f, 360f * progress.coerceIn(0f, 1f), false, tl, box, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}

@Composable
private fun AudioBadge(playing: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val pulse = rememberInfiniteTransition(label = "audio-badge")
    val glow by pulse.animateFloat(0.45f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "audio-badge-glow")
    Box(
        modifier.size(size).background(AppColors.Accent.copy(alpha = if (playing) glow else 1f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(AppIcons.Headphones, null, tint = AppColors.OnAccent, modifier = Modifier.size(size * 0.55f)) }
}

@Composable
fun AudioGridCell(b: com.flerty.wikiflerty.audio.Audiobook, modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as App
    val state by app.audio.state.collectAsStateWithLifecycle()
    val playing = state.bookId == b.id && state.playing
    val shape = appCorner(10)
    Column(
        modifier
            .fillMaxWidth()
            .liveClick(appCorner(12), sound = FeedbackSound.Open, pressedScale = 0.96f) {
                app.audio.open(b.id, play = false)
                AudioNav.player = true
            }
            .semantics(mergeDescendants = true) { contentDescription = tr("Аудиокнига «{0}»", b.title) },
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape)) {
            AudioCover(b.id, b.title, Modifier.fillMaxSize(), 10.dp)
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.35f))) {
                Box(Modifier.fillMaxWidth(b.progress.coerceAtLeast(0.03f)).height(3.dp).background(AppColors.Accent))
            }
            AudioBadge(playing, 22.dp, Modifier.align(Alignment.TopEnd).padding(5.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ProgressRing(b.progress)
            Text(b.title, color = AppColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(chapterLine(b), color = AppColors.Muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StaticWave(progress: Float, seed: Int, modifier: Modifier = Modifier) {
    val bars = remember(seed) { waveHeights(seed, 36) }
    val played = AppColors.Accent
    val rest = AppColors.Line
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(18.dp)) {
        val n = bars.size
        val gap = 2.dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        val edge = progress * size.width
        val radius = androidx.compose.ui.geometry.CornerRadius(w / 2f, w / 2f)
        for (i in 0 until n) {
            val x = i * (w + gap)
            val h = (size.height * bars[i]).coerceAtLeast(w)
            drawRoundRect(if (x + w / 2f <= edge) played else rest, androidx.compose.ui.geometry.Offset(x, (size.height - h) / 2f), androidx.compose.ui.geometry.Size(w, h), radius)
        }
    }
}

@Composable
fun AudioListBlock(books: List<com.flerty.wikiflerty.audio.Audiobook>, modifier: Modifier = Modifier) {
    if (books.isEmpty()) return
    val app = LocalContext.current.applicationContext as App
    val state by app.audio.state.collectAsStateWithLifecycle()
    val current = books.firstOrNull { it.id == state.bookId } ?: books.maxByOrNull { it.lastPlayedAt ?: it.addedAt } ?: books.first()
    val others = books.filter { it.id != current.id }
    fun openPlayer(b: com.flerty.wikiflerty.audio.Audiobook) {
        app.audio.open(b.id, play = false)
        AudioNav.player = true
    }
    fun playPause(b: com.flerty.wikiflerty.audio.Audiobook) {
        if (state.bookId == b.id) app.audio.toggle() else app.audio.open(b.id, play = true)
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val shape = appCorner(18)
        val playing = state.bookId == current.id && state.playing
        Row(
            Modifier
                .fillMaxWidth()
                .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f) { openPlayer(current) }
                .fieldSurface(shape)
                .border(1.dp, AppColors.Accent.copy(alpha = 0.45f), shape)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AudioCover(current.id, current.title, Modifier.size(76.dp), 10.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (playing) tr("СЕЙЧАС ИГРАЕТ") else tr("ПРОДОЛЖИТЬ СЛУШАТЬ"), color = AppColors.Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(current.title, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    tr("{0} · осталось {1}", chapterLine(current), leftText(((current.totalMs - current.elapsedMs) / current.speed.coerceAtLeast(0.25f)).toLong())),
                    color = AppColors.Muted,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                StaticWave(current.progress, current.id.hashCode(), Modifier.padding(top = 3.dp))
            }
            PlayButton(playing, 48.dp) { playPause(current) }
        }
        others.forEach { b ->
            androidx.compose.runtime.key(b.id) {
                val on = state.bookId == b.id && state.playing
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .liveClick(appCorner(12), sound = FeedbackSound.Open, pressedScale = 0.98f) { openPlayer(b) }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AudioCover(b.id, b.title, Modifier.size(36.dp), 7.dp)
                    Text(b.title, color = AppColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Box(Modifier.width(64.dp).height(3.dp).clip(CircleShape).background(AppColors.Line)) {
                        Box(Modifier.fillMaxWidth(b.progress.coerceAtLeast(0.02f)).fillMaxHeight().background(AppColors.Accent))
                    }
                    Box(
                        Modifier
                            .size(32.dp)
                            .liveClick(CircleShape, sound = FeedbackSound.Tap, pressedScale = 0.88f) { playPause(b) }
                            .border(1.dp, if (on) AppColors.Accent else AppColors.PanelBorder, CircleShape)
                            .semantics { contentDescription = if (on) tr("Пауза") else tr("Слушать") },
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (on) AppIcons.Pause else AppIcons.Play, null, tint = AppColors.Accent, modifier = Modifier.size(14.dp)) }
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .liveClick(appCorner(12), sound = FeedbackSound.Add, pressedScale = 0.98f) { AudioNav.importing = true }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(36.dp).border(1.dp, AppColors.Accent.copy(alpha = 0.4f), appCorner(7)), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Plus, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
            }
            Text(tr("Добавить аудиокнигу"), color = AppColors.Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun AudioCloudPanel(book: Audiobook) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val account by app.account.state.collectAsStateWithLifecycle()
    val remote by app.audioCloud.remote.collectAsStateWithLifecycle()
    val busy by app.audioCloud.busy.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { app.audioCloud.refresh() }
    val inCloud = remote.firstOrNull { it.id == book.id }
    val progress = busy[book.id]
    fun toast(t: String) = android.widget.Toast.makeText(context, t, android.widget.Toast.LENGTH_LONG).show()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        androidx.compose.animation.AnimatedContent(
            when {
                account.login == null -> 0
                progress != null -> 1
                inCloud != null -> 2
                !account.audioCloud -> 3
                else -> 4
            },
            transitionSpec = { androidx.compose.animation.fadeIn(Motion.tween(220)) togetherWith androidx.compose.animation.fadeOut(Motion.tween(140)) },
            label = "audio-cloud",
        ) { stage ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (stage) {
                    0 -> HintNote(tr("Войди в аккаунт, чтобы хранить аудиокниги в облаке"), AppIcons.Person)
                    1 -> {
                        HintNote(tr("Загружаю файлы в облако — можно закрыть окно, загрузка продолжится"), AppIcons.Cloud)
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(AppColors.Line)) {
                            val f by animateFloatAsState(progress ?: 0f, Motion.tween(400), label = "audio-up")
                            Box(Modifier.fillMaxWidth(f.coerceIn(0.02f, 1f)).fillMaxHeight().background(AppColors.Accent))
                        }
                    }
                    2 -> {
                        HintNote(tr("Аудиокнига в облаке: файлы и место прослушивания будут на всех твоих устройствах. Занимает {0}.", cloudSize(inCloud?.size ?: 0L)), AppIcons.Check)
                        DeleteRow(tr("Убрать из облака")) {
                            scope.launch { app.audioCloud.drop(book.id).onFailure { toast(it.message ?: tr("Не получилось")) } }
                        }
                    }
                    3 -> {
                        HintNote(tr("Аудиокниги в облаке — с тарифом «Облако+» и выше: файлы и место прослушивания будут на всех твоих устройствах"), AppIcons.Lock)
                        AppButton(tr("Выбрать тариф"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Sheet) {
                            AudioNav.player = false
                            SettingsNav.account = true
                        }
                    }
                    else -> {
                        val size = remember(book.id) { book.tracks.sumOf { t -> runCatching { context.contentResolver.openAssetFileDescriptor(android.net.Uri.parse(t.uri), "r")?.use { it.length } ?: 0L }.getOrDefault(0L) } }
                        HintNote(tr("Файлы займут место в облаке ({0} из свободных {1}). Место прослушивания будет общим на всех устройствах.", cloudSize(size), cloudSize((account.limit - account.used).coerceAtLeast(0))), AppIcons.Cloud)
                        AppButton(tr("Сохранить в облако"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Sync) {
                            if (account.used + size > account.limit) {
                                toast(tr("Не хватает места в облаке"))
                                return@AppButton
                            }
                            app.appScope.launch {
                                app.audioCloud.upload(book).onFailure { e ->
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { toast(e.message ?: tr("Не получилось")) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioCloudList(onOpen: (Audiobook?) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val remote by app.audioCloud.remote.collectAsStateWithLifecycle()
    val books by app.audiobooks.books.collectAsStateWithLifecycle()
    val busy by app.audioCloud.busy.collectAsStateWithLifecycle()
    val missing = remember(remote, books) { app.audioCloud.missing() }
    AppSheet(onDismiss = onDismiss, title = tr("Из облака")) {
        val closeSheet = sheetClose(onDismiss)
        if (missing.isEmpty()) HintNote(tr("Все аудиокниги из облака уже на этом телефоне"), AppIcons.Check)
        missing.forEachIndexed { i, r ->
            val shape = appCorner(16)
            val p = busy[r.id]
            Row(
                Modifier.fillMaxWidth().riseIn(r.id, i).liveClick(shape, sound = FeedbackSound.Download, pressedScale = 0.98f, enabled = p == null) {
                    app.appScope.launch {
                        val res = app.audioCloud.download(r)
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            res.onSuccess { closeSheet(); onOpen(it) }.onFailure { android.widget.Toast.makeText(context, it.message ?: tr("Не получилось"), android.widget.Toast.LENGTH_LONG).show() }
                        }
                    }
                }.fieldSurface(shape).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SettingIcon(AppIcons.Headphones)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(r.title, color = AppColors.Text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOf(r.author, cloudSize(r.size), audioTime(r.tracks.sumOf { it.ms })).filter { it.isNotBlank() }.joinToString(" · "), color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Unfold(p != null) {
                        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(5.dp).clip(CircleShape).background(AppColors.Line)) {
                            val f by animateFloatAsState(p ?: 0f, Motion.tween(400), label = "audio-down")
                            Box(Modifier.fillMaxWidth(f.coerceIn(0.02f, 1f)).fillMaxHeight().background(AppColors.Accent))
                        }
                    }
                }
                AnimatedContent(p != null, transitionSpec = { fadeIn(Motion.tween(180)) togetherWith fadeOut(Motion.tween(120)) }, label = "audio-dl") { b ->
                    if (b) KitSpinner(Modifier.size(18.dp)) else Icon(AppIcons.Download, tr("Скачать"), tint = AppColors.Accent, modifier = Modifier.size(19.dp))
                }
            }
        }
    }
}
