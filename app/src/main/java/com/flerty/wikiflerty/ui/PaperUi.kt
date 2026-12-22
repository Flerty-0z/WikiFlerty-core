package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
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
import androidx.compose.runtime.key
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.PaperSession
import com.flerty.wikiflerty.data.inRound
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SessionFormat = DateTimeFormatter.ofPattern("d MMM, HH:mm", com.flerty.wikiflerty.Lang.locale)
private val MonthsGen = listOf(tr("января"), tr("февраля"), tr("марта"), tr("апреля"), tr("мая"), tr("июня"), tr("июля"), tr("августа"), tr("сентября"), tr("октября"), tr("ноября"), tr("декабря"))

private fun dayMonth(d: LocalDate): String = "${d.dayOfMonth} ${MonthsGen[d.monthValue - 1]}"

internal fun clock(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
}

private fun pagesWord(n: Int) = StatsCalc.plural(n, tr("страница"), tr("страницы"), tr("страниц"))

@Composable
fun PaperBookSheet(book: Book?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    var title by remember { mutableStateOf(book?.title.orEmpty()) }
    var author by remember { mutableStateOf(book?.author.orEmpty()) }
    var pages by remember { mutableStateOf(book?.positions?.takeIf { it > 0 }?.toString().orEmpty()) }
    var cover by remember { mutableStateOf<Uri?>(null) }
    var removeCover by remember { mutableStateOf(false) }
    var newSpine by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var dropSpine by remember { mutableStateOf(false) }
    var newBack by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var dropBack by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) { cover = uri; removeCover = false } }
    val camera = rememberCoverShot { cover = it; removeCover = false }
    val preview by produceState<ImageBitmap?>(null, cover) {
        value = cover?.let { uri ->
            withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }) }?.asImageBitmap() }.getOrNull()
            }
        }
    }
    val total = pages.toIntOrNull()
    val ready = title.isNotBlank() && total != null && total in 1..20000

    var editing by remember { mutableIntStateOf(-1) }
    var searching by remember { mutableStateOf(false) }
    val details = rememberFactsDraft(book)
    var looking by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val scan = rememberLauncherForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { result ->
        val raw = result.contents ?: return@rememberLauncherForActivityResult
        val code = com.flerty.wikiflerty.data.BookMetaReader.isbn(raw)
        if (code == null) {
            android.widget.Toast.makeText(context, tr("Это не ISBN. Наведи камеру на штрихкод на обороте книги"), android.widget.Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        looking = code
        scope.launch {
            val found = com.flerty.wikiflerty.data.BookLookup.isbn(code)
            if (found == null) {
                looking = null
                details.fill(mapOf(com.flerty.wikiflerty.data.BookFacts.Isbn to code))
                android.widget.Toast.makeText(context, tr("Книга с ISBN {0} не нашлась — заполни вручную", code), android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            title = found.title
            author = found.author
            found.pages?.let { pages = it.toString() }
            details.fill(found.facts)
            found.cover?.let { url ->
                withContext(Dispatchers.IO) {
                    runCatching {
                        val file = java.io.File(context.cacheDir, "isbn-cover-${System.currentTimeMillis()}.jpg")
                        java.net.URL(url).openStream().use { input -> file.outputStream().use { input.copyTo(it) } }
                        if (file.length() > 2048) Uri.fromFile(file) else null
                    }.getOrNull()
                }?.let { cover = it; removeCover = false }
            }
            looking = null
        }
    }

    AppSheet(onDismiss, title = if (book == null) tr("Бумажная книга") else tr("Изменить книгу")) {
        val close = sheetClose(onDismiss)
        val picked = rememberUriBitmap(cover)
        val hasFile = book != null && book.coverFileName != null && !removeCover
        val savedSpine = rememberSpine(book?.id)
        val shownSpine = if (dropSpine) null else newSpine ?: savedSpine
        val spinePick = rememberSpinePick(shownSpine, onSpine = { newSpine = it; dropSpine = false }, onRemove = { newSpine = null; dropSpine = true })
        spinePick.sheet()
        val savedBack = rememberBack(book?.id)
        val shownBack = if (dropBack) null else newBack ?: savedBack
        val backPick = rememberSpinePick(shownBack, onSpine = { newBack = it; dropBack = false }, onRemove = { newBack = null; dropBack = true }, back = true)
        backPick.sheet()
        CoverHero(
            spine = shownSpine,
            onSpine = spinePick.open,
            back = shownBack,
            onBack = backPick.open,
            coverFile = if (hasFile) app.library.coverFile(book!!) else null,
            image = picked,
            title = title,
            author = author,
            removable = picked != null || hasFile,
            onRemove = { if (cover != null) cover = null else removeCover = true },
            onGallery = { pick.launch("image/*") },
            onCamera = camera,
            onSearch = {
                if (title.isNotBlank()) searching = true
                else android.widget.Toast.makeText(context, tr("Сначала укажи название"), android.widget.Toast.LENGTH_SHORT).show()
            },
        )
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PaperField(title, tr("Название"), AppIcons.Book) { editing = 0 }
            PaperField(author, tr("Автор"), AppIcons.Pencil) { editing = 1 }
            PaperField(pages, tr("Сколько страниц в книге"), AppIcons.Pages) { editing = 2 }
            FactsEditor(details)
        }
        if (book == null) {
            ScanRow(looking) {
                scan.launch(
                    com.journeyapps.barcodescanner.ScanOptions()
                        .setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.EAN_13)
                        .setPrompt(tr("Наведи камеру на штрихкод ISBN на обороте книги"))
                        .setBeepEnabled(false)
                        .setOrientationLocked(false),
                )
            }
        }
        AppButton(if (book == null) tr("Добавить на полку") else tr("Сохранить"), primary = true, modifier = Modifier.fillMaxWidth()) {
            if (!ready) return@AppButton
            val spineNow = newSpine
            val spineDrop = dropSpine
            val backNow = newBack
            val backDrop = dropBack
            app.appScope.launch {
                val id = if (book == null) {
                    val added = app.library.addPaper(title, author, total!!, cover)
                    if (details.changed()) details.save(app, added.id)
                    added.id
                } else {
                    app.library.editPaper(book.id, title, author, total!!, cover)
                    if (cover == null && removeCover) app.library.removeCover(book.id)
                    if (details.changed()) details.save(app, book.id)
                    book.id
                }
                if (spineNow != null) Spines.save(context, id, spineNow) else if (spineDrop) Spines.remove(context, id)
                if (backNow != null) Backs.save(context, id, backNow) else if (backDrop) Backs.remove(context, id)
            }
            close()
        }
        Appear(!ready && (title.isNotEmpty() || pages.isNotEmpty())) {
            Text(tr("Нужны название и число страниц"), color = AppColors.Faint, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
        }
        if (searching) {
            CoverSearchSheet(title, author, onDismiss = { searching = false }) { uri, _ -> cover = uri }
        }
        when (editing) {
            0 -> TextInputSheet(tr("Название"), title, tr("Название книги"), onDismiss = { editing = -1 }, icon = AppIcons.Book) { title = it }
            1 -> TextInputSheet(tr("Автор"), author, tr("Автор книги"), onDismiss = { editing = -1 }, icon = AppIcons.Pencil, maxLength = 120) { author = it }
            2 -> TextInputSheet(tr("Страниц в книге"), pages, tr("Например, 320"), onDismiss = { editing = -1 }, icon = AppIcons.Pages, number = true, maxLength = 5) { pages = it }
        }
    }
}

@Composable
fun rememberCoverShot(onShot: (Uri) -> Unit): () -> Unit {
    val context = LocalContext.current
    var shot by remember { mutableStateOf<Uri?>(null) }
    val latest by androidx.compose.runtime.rememberUpdatedState(onShot)
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) shot?.let(latest) }
    val launch = {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "cover-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        shot = uri
        runCatching { camera.launch(uri) }
        Unit
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) launch() }
    return {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) launch() else permission.launch(android.Manifest.permission.CAMERA)
    }
}

private fun Modifier.matchParentSizeCompat(): Modifier = this.fillMaxWidth().fillMaxHeight()

@Composable
internal fun rememberUriBitmap(uri: Uri?): android.graphics.Bitmap? {
    val context = LocalContext.current
    val bmp by produceState<android.graphics.Bitmap?>(null, uri) {
        value = uri?.let { u ->
            withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(u)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }) } }.getOrNull()
            }
        }
    }
    return bmp
}

@Composable
internal fun CoverHero(
    coverFile: File?,
    image: android.graphics.Bitmap?,
    title: String,
    author: String,
    removable: Boolean,
    onRemove: () -> Unit,
    onGallery: () -> Unit,
    onCamera: () -> Unit,
    onSearch: () -> Unit,
    spine: android.graphics.Bitmap? = null,
    onSpine: (() -> Unit)? = null,
    back: android.graphics.Bitmap? = null,
    onBack: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) {
            SpinBook(coverFile, title.ifBlank { tr("Название книги") }, author, AppColors.Accent, bookWidth = 104.dp, height = 214.dp, coverImage = image, spineImage = spine, backImage = back)
            CoverRemoveButton(removable, Modifier.align(Alignment.TopEnd).padding(end = 8.dp, top = 4.dp), onRemove)
        }
        Row(Modifier.padding(top = 2.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CoverRound(AppIcons.Image, tr("Из галереи"), onGallery)
            CoverRound(AppIcons.Camera, tr("Сфотографировать"), onCamera)
            CoverRound(AppIcons.Search, tr("Найти в интернете"), onSearch)
            if (onSpine != null) CoverRound(AppIcons.Spine, tr("Корешок"), onSpine)
            if (onBack != null) CoverRound(AppIcons.BookBack, tr("Задняя обложка"), onBack)
        }
    }
}

@Composable
private fun CoverRound(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .liveClick(CircleShape, sound = FeedbackSound.Open, pressedScale = 0.9f, onClick = onClick)
            .fieldSurface(CircleShape)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(21.dp)) }
}

@Composable
internal fun CoverFrame(onGallery: () -> Unit, onCamera: () -> Unit, onSearch: () -> Unit, cover: @Composable () -> Unit) {
    TabbedFrame(tr("Обложка"), icon = AppIcons.Image) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            cover()
            Column(Modifier.weight(1f).height(126.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverButton(AppIcons.Image, tr("Из галереи"), Modifier.weight(1f), onGallery)
                CoverButton(AppIcons.Camera, tr("Сфотографировать"), Modifier.weight(1f), onCamera)
                CoverButton(AppIcons.Search, tr("Найти в интернете"), Modifier.weight(1f), onSearch)
            }
        }
    }
}

@Composable
internal fun BookFieldsFrame(content: @Composable () -> Unit) {
    TabbedFrame(tr("О книге"), icon = AppIcons.Book) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun ScanRow(looking: String?, onClick: () -> Unit) {
    val shape = appCorner(18)
    Row(
        Modifier
            .fillMaxWidth()
            .sheetReveal()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, enabled = looking == null, onClick = onClick)
            .fieldSurface(shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(appCorner(13))
                .background(Brush.linearGradient(listOf(AppColors.Accent.copy(alpha = 0.28f), AppColors.Accent.copy(alpha = 0.1f))))
                .border(1.dp, AppColors.Accent.copy(alpha = 0.2f), appCorner(13)),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.Crossfade(looking != null, animationSpec = Motion.fade(200), label = "scan-icon") { busy ->
                if (busy) KitSpinner(Modifier.size(22.dp), AppColors.Accent) else Icon(AppIcons.Barcode, null, tint = AppColors.Accent, modifier = Modifier.size(22.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(if (looking != null) tr("Ищу книгу…") else tr("Штрихкод"), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(looking?.let { "ISBN $it" } ?: tr("Всё сразу за секунду"), color = AppColors.Muted, fontSize = 12.5.sp, maxLines = 1)
        }
        Icon(AppIcons.Chevron, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun CoverButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = appCorner(12)
    Row(
        modifier.fillMaxWidth().liveClick(shape, sound = FeedbackSound.Open, onClick = onClick).fieldSurface(shape).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
        Text(
            label,
            color = AppColors.Text,
            maxLines = 1,
            softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 13.sp, stepSize = 0.5.sp),
        )
    }
}

@Composable
internal fun PaperField(value: String, hint: String, icon: androidx.compose.ui.graphics.vector.ImageVector, pencil: Boolean = true, onClick: () -> Unit) {
    val shape = appCorner(16)
    Row(
        Modifier.fillMaxWidth().height(52.dp).liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick).fieldSurface(shape).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = AppColors.Muted, modifier = Modifier.size(18.dp))
        androidx.compose.animation.Crossfade(value.isEmpty(), Modifier.weight(1f).padding(start = 10.dp), animationSpec = Motion.fade(200), label = "paper-field") { empty ->
            Text(
                if (empty) hint else value,
                color = if (empty) AppColors.Faint else AppColors.Text,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (pencil) Icon(AppIcons.Pencil, null, tint = AppColors.Faint, modifier = Modifier.size(15.dp))
    }
}

@Composable
fun PaperMain(book: Book, onEdit: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val all by app.paper.sessions.collectAsStateWithLifecycle()
    val watch by app.paper.stopwatch.collectAsStateWithLifecycle()
    val sessions = remember(all, book.statsKey, book.roundSince) { all.filter { it.book == book.statsKey && it.inRound(book) }.sortedByDescending { it.startAt } }
    val pace = remember(all, book.positions, book.roundSince) { app.paper.pace(book) }
    var form by remember { mutableStateOf<SessionForm?>(null) }
    var celebrate by remember { mutableStateOf(false) }
    val current = sessions.maxOfOrNull { it.toPage } ?: 0
    val mine = watch?.takeIf { it.bookId == book.id }

    AnimatedContent(
        targetState = mine,
        contentKey = { it != null },
        transitionSpec = {
            val enter = fadeIn(Motion.fade(260)) + scaleIn(Motion.tween(320), initialScale = 0.9f)
            val exit = fadeOut(Motion.fade(160)) + scaleOut(Motion.tween(200), targetScale = 0.94f)
            (enter togetherWith exit).using(SizeTransform(clip = false) { _, _ -> Motion.tween(320) })
        },
        label = "paper-session",
    ) { shown ->
        StopwatchShell(active = shown != null) {
            if (shown != null) {
                StopwatchActive(
                    shown,
                    elapsed = shown::elapsed,
                    running = shown.running,
                    onToggle = { if (shown.running) app.paper.pauseStopwatch() else app.paper.startStopwatch(book.id) },
                    onStop = {
                        val elapsed = shown.elapsed()
                        app.paper.pauseStopwatch()
                        form = SessionForm(null, current, current, shown.startedAt, elapsed, fromStopwatch = true)
                    },
                    onCancel = { app.paper.stopStopwatch() },
                )
            } else {
                StopwatchIdle(note = null) { app.paper.startStopwatch(book.id) }
            }
        }
    }

    Appear(sessions.isNotEmpty()) {
        StatPanel(
            tr("Темп"),
            listOf(
                StatCell(tr("Скорость"), pace.pagesPerHour?.let { tr("{0} стр/ч", it.toInt()) } ?: "—", icon = AppIcons.Speed),
                StatCell(tr("Всего"), StatsCalc.duration(pace.totalMs), hint = "${sessions.size} " + StatsCalc.plural(sessions.size, tr("сеанс"), tr("сеанса"), tr("сеансов")), icon = AppIcons.Clock),
                StatCell(
                    tr("Осталось"),
                    when {
                        pace.leftPages == 0 -> tr("Прочитано")
                        pace.leftMs != null -> "≈ " + StatsCalc.duration(pace.leftMs)
                        else -> tr("{0} стр.", pace.leftPages)
                    },
                    hint = if (pace.leftPages > 0) "${pace.leftPages} ${pagesWord(pace.leftPages)}" else null,
                    icon = AppIcons.Pages,
                    content = if (pace.leftPages == 0) {
                        { StatusPill(com.flerty.wikiflerty.data.ReadStatus.Finished, small = false, framed = true) }
                    } else {
                        null
                    },
                ),
                StatCell(
                    tr("Финиш"),
                    pace.finishDate?.let { "≈ " + dayMonth(it) } ?: if (pace.leftPages == 0) "🎉" else "—",
                    hint = pace.leftDays?.takeIf { pace.leftPages > 0 }?.let { tr("через {0}", StatsCalc.days(it)) } ?: if (pace.pagesPerHour == null && pace.leftPages > 0) tr("засеки время сеанса") else null,
                    icon = AppIcons.Calendar,
                ),
            ),
            icon = AppIcons.Speed,
        )
    }

    val allNotes by app.notes.notes.collectAsStateWithLifecycle()
    val quotes = remember(allNotes, book.id) { allNotes.filter { it.bookId == book.id }.sortedByDescending { it.createdAt } }
    val quotesByDay = remember(quotes) { quotes.groupingBy { it.day }.eachCount() }
    var tab by remember(book.id) { mutableIntStateOf(0) }
    TabbedFrame(tr("Сеансы"), icon = AppIcons.Clock, inset = false) {
        val total = book.positions.coerceAtLeast(1)
        val fraction by animateFloatAsState((current.toFloat() / total).coerceIn(0f, 1f), Motion.tween(800), label = "paper")
        var grew by remember { mutableIntStateOf(0) }
        var lastPage by remember { mutableIntStateOf(current) }
        LaunchedEffect(current) {
            if (current > lastPage) grew++
            lastPage = current
        }
        Column(Modifier.sheetResize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BookProgressBlock(current, total, fraction, grew, pace)
            SettingSegmented(null, listOf(tr("Сеансы"), if (quotes.isEmpty()) tr("Цитаты") else tr("Цитаты · {0}", quotes.size)), tab) { tab = it }
            AnimatedContent(
                tab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(Motion.fade(220)) + androidx.compose.animation.slideInHorizontally(Motion.tween(300)) { it / 6 * dir }) togetherWith
                        (fadeOut(Motion.fade(140)) + androidx.compose.animation.slideOutHorizontally(Motion.tween(260)) { -it / 6 * dir }) using
                        SizeTransform(clip = false) { _, _ -> Motion.tween(300) }
                },
                label = "paper-tab",
            ) { page ->
                if (page == 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val today = LocalDate.now()
                        val week = remember(sessions, today) { (6 downTo 0).map { d -> val day = today.minusDays(d.toLong()); sessions.filter { it.day == day }.sumOf { it.pages }.toLong() } }
                        DayBars(week, today, height = 150.dp) { it.toString() }
                        val groups = remember(sessions, today) {
                            val g = sessions.groupBy { it.day }.toList()
                            (if (g.none { it.first == today }) g + (today to emptyList()) else g).sortedByDescending { it.first }
                        }
                        val add = { form = SessionForm(null, current, current, System.currentTimeMillis(), 0L, fromStopwatch = false) }
                        Ribbon(groups, key = { it.first }, preview = 4, maxHeight = 420.dp, spacing = 12.dp) { index, (day, list) ->
                            DayCard(day, list, total, quotesByDay[day] ?: 0, Modifier.riseIn(day.toString(), index), onQuotes = { tab = 1 }, onAdd = if (day == today) add else null) { s ->
                                form = SessionForm(s, s.fromPage, s.toPage, s.startAt, s.durationMs, fromStopwatch = false)
                            }
                        }
                    }
                } else {
                    PaperQuotesPage(book, quotes, current)
                }
            }
        }
    }


    form?.let { f ->
        SessionSheet(book, f, onSaved = { reached ->
            if (f.fromStopwatch) app.paper.stopStopwatch()
            if (reached) celebrate = true
        }) {
            form = null
        }
    }
    if (celebrate) RatingSheet(book.id, celebrate = true) { celebrate = false }
}

data class SessionForm(
    val session: PaperSession?,
    val from: Int,
    val to: Int,
    val startAt: Long,
    val durationMs: Long,
    val fromStopwatch: Boolean,
)

@Composable
internal fun RollingClock(text: String, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.TextUnit = 44.sp) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { i, ch ->
            key(text.length - i) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (slideInVertically(Motion.tween(260)) { -it / 2 } + fadeIn(Motion.fade(200))) togetherWith
                            (slideOutVertically(Motion.tween(220)) { it / 2 } + fadeOut(Motion.fade(160)))
                    },
                    label = "digit",
                ) { c ->
                    Text(c.toString(), color = AppColors.Text, fontSize = size, fontWeight = FontWeight.Black, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun BookProgressBlock(current: Int, total: Int, fraction: Float, grew: Int, pace: com.flerty.wikiflerty.data.PaperPace) {
    val done = current >= total
    val shape = appCorner(16)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(AppColors.Accent.copy(alpha = 0.12f), AppColors.Field)))
            .border(1.dp, AppColors.Accent.copy(alpha = 0.3f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            androidx.compose.animation.AnimatedContent(
                current,
                transitionSpec = {
                    (androidx.compose.animation.slideInVertically(Motion.tween(320)) { it / 2 } + fadeIn(Motion.fade(220))) togetherWith
                        (androidx.compose.animation.slideOutVertically(Motion.tween(260)) { -it / 2 } + fadeOut(Motion.fade(160)))
                },
                label = "paper-current",
            ) { n ->
                Text(
                    "$n",
                    color = AppColors.Accent,
                    fontSize = 40.sp,
                    lineHeight = 42.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    modifier = Modifier.sparkBurst(grew, listOf(AppColors.AccentLight, AppColors.Accent, StarYellow), count = 10, reach = 1.4f),
                )
            }
            Text(tr("/ {0} стр.", total), color = AppColors.Muted, fontSize = 14.sp, maxLines = 1, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp).weight(1f))
            Text("${(fraction * 100).toInt()}%", color = AppColors.Accent, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.align(Alignment.Top).padding(top = 4.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(AppColors.Line)) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(AppColors.AccentLight, AppColors.Accent))),
                )
            }
            val faint = AppColors.Faint
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(5.dp)) {
                for (k in 1..9) {
                    val x = size.width * k / 10f
                    drawLine(faint, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), strokeWidth = 1.2.dp.toPx())
                }
            }
        }
        if (done) {
            StatusPill(com.flerty.wikiflerty.data.ReadStatus.Finished, small = true, framed = true)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pace.pagesPerHour?.let { SessionPill(AppIcons.Speed, tr("{0} стр/ч", it.toInt())) }
                pace.leftMs?.let { SessionPill(AppIcons.Clock, "≈ " + StatsCalc.duration(it)) }
            }
        }
    }
}

@Composable
internal fun SessionPill(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, modifier: Modifier = Modifier) {
    val tint = AppColors.Accent
    val shape = appCorner(10)
    Row(
        modifier
            .clip(shape)
            .background(AppColors.Line.copy(alpha = 0.35f))
            .border(1.dp, AppColors.PanelBorder, shape)
            .padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(appCorner(7))
                .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.26f), tint.copy(alpha = 0.08f))))
                .border(1.dp, tint.copy(alpha = 0.18f), appCorner(7)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = tint, modifier = Modifier.size(11.dp)) }
        FitText(text, AppColors.Text, 11.5.sp, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun DayCard(day: LocalDate, list: List<PaperSession>, total: Int, quotes: Int, modifier: Modifier = Modifier, onQuotes: () -> Unit = {}, onAdd: (() -> Unit)? = null, onEdit: (PaperSession) -> Unit) {
    val pages = list.sumOf { it.pages }
    val ms = list.sumOf { it.durationMs }
    Column(modifier.fillMaxWidth().fieldSurface(appCorner(16))) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            FitText(dayTitle(day), AppColors.Text, 14.sp, Modifier.weight(1f).padding(end = 8.dp), weight = FontWeight.ExtraBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (quotes > 0) SessionPill(AppIcons.Quote, quotes.toString(), Modifier.liveClick(CircleShape, sound = FeedbackSound.Open, pressedScale = 0.92f, onClick = onQuotes))
                if (list.isNotEmpty()) SessionPill(AppIcons.Pages, tr("+{0} стр.", pages))
                if (ms >= 60_000) SessionPill(AppIcons.Clock, StatsCalc.duration(ms))
            }
        }
        list.forEach { s ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.PanelBorder))
            SessionRow(s, total) { onEdit(s) }
        }
        if (onAdd != null) {
            Row(
                Modifier
                    .padding(start = 12.dp, end = 12.dp, top = if (list.isEmpty()) 0.dp else 6.dp, bottom = 12.dp)
                    .fillMaxWidth()
                    .height(44.dp)
                    .liveClick(CircleShape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onAdd)
                    .border(1.dp, AppColors.Accent.copy(alpha = 0.5f), CircleShape),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                Icon(AppIcons.Plus, null, tint = AppColors.Accent, modifier = Modifier.size(15.dp))
                FitText(tr("Добавить сеанс"), AppColors.Accent, 13.5.sp, weight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SessionRow(s: PaperSession, total: Int, onClick: () -> Unit) {
    val time = Instant.ofEpochMilli(s.startAt).atZone(ZoneId.systemDefault())
    val speed = if (s.durationMs >= 60_000 && s.pages > 0) tr("{0} стр/ч", (s.pages / (s.durationMs / 3_600_000.0)).toInt()) else null
    val sub = listOfNotNull(speed, s.note.takeIf { it.isNotBlank() }?.let { "«$it»" }).joinToString(" · ")
    Row(
        Modifier
            .fillMaxWidth()
            .liveClick(appCorner(0), sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.width(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("%02d".format(time.hour), color = AppColors.Muted, fontSize = 15.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Row(Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(2) { Box(Modifier.size(3.dp).clip(CircleShape).background(AppColors.Accent.copy(alpha = 0.8f))) }
            }
            Text("%02d".format(time.minute), color = AppColors.Muted, fontSize = 15.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FitText(tr("Стр. {0} → {1}", s.fromPage, s.toPage), AppColors.Text, 14.sp, weight = FontWeight.Bold)
            if (sub.isNotEmpty()) Text(sub, color = AppColors.Faint, fontSize = 11.5.sp, lineHeight = 15.sp, maxLines = 2)
        }
        if (s.toPage >= total) {
            StatusPill(com.flerty.wikiflerty.data.ReadStatus.Finished, small = true, framed = true)
        } else {
            Text("${s.toPage * 100 / total.coerceAtLeast(1)}%", color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
}


internal fun dayTitle(d: LocalDate): String {
    val today = LocalDate.now()
    return when (d) {
        today -> tr("Сегодня")
        today.minusDays(1) -> tr("Вчера")
        else -> dayMonth(d)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun SessionSheet(book: Book, form: SessionForm, onSaved: (Boolean) -> Unit, onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val feedback = LocalFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current
    val total = book.positions.coerceAtLeast(1)
    var from by remember { mutableIntStateOf(form.from.coerceIn(0, total)) }
    var to by remember { mutableIntStateOf(form.to.coerceIn(0, total)) }
    var minutes by remember { mutableIntStateOf((form.durationMs / 60_000).toInt()) }
    var start by remember { mutableLongStateOf(form.startAt) }
    var note by remember { mutableStateOf(form.session?.note.orEmpty()) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val ok = to > from
    AppSheet(onDismiss, title = if (form.session == null) tr("Сеанс чтения") else tr("Изменить сеанс")) {
        val close = sheetClose(onDismiss)
        if (form.fromStopwatch) {
            Text(tr("На какой странице остановился?"), color = AppColors.Muted, fontSize = 14.sp, maxLines = 1)
        }
        SettingsGroup(null) {
            Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Stepper(tr("С"), AppIcons.Bookmark, from, 0..total) { from = it; if (to < it) to = it }
                Stepper(tr("До"), AppIcons.Pages, to, 0..total) { to = it }
                Text(
                    if (ok) tr("+{0} {1} · {2}% книги", to - from, pagesWord(to - from), to * 100 / total) else tr("В книге {0} стр.", total),
                    color = if (ok) AppColors.Accent else AppColors.Faint,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 44.dp),
                )
            }
        }
        SettingsGroup(null) {
            Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Stepper(tr("Минут"), AppIcons.Clock, minutes, 0..600) { minutes = it }
                val at = Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault())
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingIcon(AppIcons.Calendar)
                    Text(tr("Когда"), color = AppColors.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    QuickChip(dayLabel(at.toLocalDate())) { pickDate = true }
                    QuickChip("%02d:%02d".format(at.hour, at.minute)) { pickTime = true }
                }
            }
        }
        BasicTextField(
            value = note,
            onValueChange = { note = it.take(500) },
            textStyle = TextStyle(color = AppColors.Text, fontSize = 15.sp, lineHeight = 21.sp),
            cursorBrush = SolidColor(AppColors.Accent),
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).fieldSurface(appCorner(16)).padding(14.dp),
            decorationBox = { inner ->
                Box {
                    if (note.isEmpty()) Text(tr("Мысли о прочитанном (необязательно)"), color = AppColors.Faint, fontSize = 15.sp)
                    inner()
                }
            },
        )
        val opened = remember { System.currentTimeMillis() }
        val notesNow by app.notes.notes.collectAsStateWithLifecycle()
        val fresh = remember(notesNow, book.id) { notesNow.filter { it.bookId == book.id && it.createdAt >= opened }.sortedBy { it.createdAt } }
        var quoting by remember { mutableStateOf(false) }
        var quoteEdit by remember { mutableStateOf<com.flerty.wikiflerty.data.Note?>(null) }
        fresh.forEach { q -> androidx.compose.runtime.key(q.id) { PaperQuoteCard(q) { quoteEdit = q } } }
        QuoteAddRow(if (fresh.isEmpty()) tr("Цитата из этого сеанса") else tr("Ещё цитата")) { quoting = true }
        if (quoting) PaperQuoteSheet(book, null, to) { quoting = false }
        quoteEdit?.let { q -> PaperQuoteSheet(book, q, q.paperPage()) { quoteEdit = null } }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (form.session != null) TrashSquare(tr("Удалить сеанс")) { confirmDelete = true }
            AppButton(tr("Сохранить"), primary = true, modifier = Modifier.weight(1f)) {
                if (!ok) return@AppButton
                val ms = minutes * 60_000L
                val existing = form.session
                if (existing == null) {
                    feedback?.play(FeedbackSound.Success, view)
                    app.paper.add(book, from, to, start, ms, note)
                } else {
                    app.paper.update(book, existing.copy(fromPage = from, toPage = to, startAt = start, durationMs = ms, note = note.trim()))
                }
                onSaved(to >= total && (form.session == null || form.session.toPage < total))
                close()
            }
        }
        if (pickDate) {
            val state = rememberDatePickerState(initialSelectedDateMillis = start + ZoneId.systemDefault().rules.getOffset(Instant.ofEpochMilli(start)).totalSeconds * 1000L)
            DatePickerDialog(
                onDismissRequest = { pickDate = false },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { utc ->
                            val day = Instant.ofEpochMilli(utc).atZone(ZoneId.of("UTC")).toLocalDate()
                            val time = Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()).toLocalTime()
                            start = LocalDateTime.of(day, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli().coerceAtMost(System.currentTimeMillis())
                        }
                        pickDate = false
                    }) { ActionLabel(tr("Готово"), AppColors.Accent) }
                },
                dismissButton = { TextButton(onClick = { pickDate = false }) { ActionLabel(tr("Отмена"), AppColors.Muted) } },
            ) { DatePicker(state) }
        }
        if (pickTime) {
            val at = Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault())
            val state = rememberTimePickerState(at.hour, at.minute, is24Hour = true)
            AlertDialog(
                onDismissRequest = { pickTime = false },
                containerColor = AppColors.Panel,
                confirmButton = {
                    TextButton(onClick = {
                        start = at.withHour(state.hour).withMinute(state.minute).toInstant().toEpochMilli()
                        pickTime = false
                    }) { ActionLabel(tr("Готово"), AppColors.Accent) }
                },
                dismissButton = { TextButton(onClick = { pickTime = false }) { ActionLabel(tr("Отмена"), AppColors.Muted) } },
                text = { TimePicker(state) },
            )
        }
        if (confirmDelete) {
            ConfirmSheet(
                title = tr("Удалить сеанс?"),
                text = tr("Страницы и время этого сеанса уберутся из прогресса и статистики."),
                confirm = tr("Удалить"),
                onConfirm = {
                    form.session?.let { app.paper.delete(book, it) }
                    onDismiss()
                },
                onDismiss = { confirmDelete = false },
            )
        }
    }
}

internal fun dayLabel(d: LocalDate): String {
    val today = LocalDate.now()
    return when (d) {
        today -> tr("Сегодня")
        today.minusDays(1) -> tr("Вчера")
        else -> DateTimeFormatter.ofPattern("d MMM", com.flerty.wikiflerty.Lang.locale).format(d)
    }
}

@Composable
internal fun QuickChip(label: String, onClick: () -> Unit) {
    val shape = CircleShape
    Box(
        Modifier.height(32.dp).liveClick(shape, sound = FeedbackSound.Tap, onClick = onClick).border(1.dp, AppColors.Line, shape).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = AppColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

@Composable
internal fun Stepper(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, value: Int, range: IntRange, step: Int = 1, onChange: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (icon != null) SettingIcon(icon)
        Text(label, color = AppColors.Text, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
        StepButton("−") { onChange((value - step).coerceIn(range)) }
        BasicTextField(
            value = text,
            onValueChange = { v ->
                text = v.filter { it.isDigit() }.take(5)
                text.toIntOrNull()?.let { onChange(it.coerceIn(range)) }
            },
            singleLine = true,
            textStyle = TextStyle(color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(AppColors.Accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(64.dp).height(40.dp).fieldSurface(appCorner(12)).padding(horizontal = 6.dp, vertical = 9.dp),
        )
        StepButton("+") { onChange((value + step).coerceIn(range)) }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    val action by androidx.compose.runtime.rememberUpdatedState(onClick)
    val feedback = LocalFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, Motion.tween(120), label = "step")
    Box(
        Modifier
            .size(36.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(if (pressed) AppColors.Accent.copy(alpha = 0.25f) else AppColors.Line)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    pressed = true
                    feedback?.play(FeedbackSound.Tick, view)
                    action()
                    val repeat = scope.launch {
                        delay(420)
                        var pause = 140L
                        while (true) {
                            action()
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                            delay(pause)
                            pause = (pause * 0.88).toLong().coerceAtLeast(35L)
                        }
                    }
                    tryAwaitRelease()
                    repeat.cancel()
                    pressed = false
                })
            },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = AppColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}
