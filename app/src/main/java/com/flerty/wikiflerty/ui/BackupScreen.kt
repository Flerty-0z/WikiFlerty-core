package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Icon
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.sync.Backup
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun BackupContent() {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val state by app.sync.store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var includeBooks by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            scope.launch {
                busy = tr("Сохраняю…")
                runCatching { Backup.export(app, context, uri, includeBooks) }
                    .onSuccess { toast(tr("Сохранено")) }
                    .onFailure { toast(it.message ?: tr("Не удалось сохранить")) }
                busy = null
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                busy = tr("Загружаю…")
                runCatching { Backup.import(app, context, uri) }
                    .onSuccess { report ->
                        val books = Backup.lastImportedBooks
                        toast((if (books > 0) tr("Книг добавлено: {0}. ", books) else "") + report.describe())
                    }
                    .onFailure { toast(it.message ?: tr("Не удалось загрузить файл")) }
                busy = null
            }
        }
    }

    HintNote(tr("Всё в одном файле: прогресс, заметки, закладки, словарь, статистика и настройки."), AppIcons.Backup)

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BackupButton(tr("Экспорт"), tr("Сохранить файл"), Modifier.weight(1f), enabled = busy == null, filled = true) {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            exportLauncher.launch("WikiFlerty-$date.wikiflerty")
        }
        BackupButton(tr("Импорт"), tr("Загрузить файл"), Modifier.weight(1f), enabled = busy == null, filled = false) {
            importLauncher.launch(arrayOf("*/*"))
        }
    }
    busy?.let {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            com.flerty.wikiflerty.ui.KitSpinner(Modifier.size(16.dp), AppColors.Accent)
            Spacer(Modifier.width(8.dp))
            Text(it, color = AppColors.Muted, fontSize = 13.sp)
        }
    }

    ServerGate { CloudBackupGroup() }

    OtherReadersGroup()

    AutoBackupGroup()

    SettingsGroup(tr("В файле")) {
        SettingSwitch(tr("Вместе с книгами"), includeBooks, hint = tr("Файл будет больше"), icon = AppIcons.Book) {
            includeBooks = it
        }
        SettingSwitch(tr("Переносить настройки"), state.syncSettings, hint = tr("Оформление и опции чтения"), icon = AppIcons.Options) { v ->
            app.sync.store.update { it.copy(syncSettings = v) }
        }
    }
}

@Composable
private fun OtherReadersGroup() {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<Pair<com.flerty.wikiflerty.sync.OtherReaders.Backup, List<com.flerty.wikiflerty.sync.OtherReaders.Match>>?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        reading = true
        scope.launch {
            com.flerty.wikiflerty.sync.OtherReaders.read(context, uri)
                .onSuccess { b -> found = b to com.flerty.wikiflerty.sync.OtherReaders.match(app, b) }
                .onFailure { Toast.makeText(context, it.message ?: tr("Не удалось прочитать копию"), Toast.LENGTH_LONG).show() }
            reading = false
        }
    }
    TabbedFrame(tr("Из другой читалки"), icon = AppIcons.Download) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Moon+ Reader" to ".mrstd · .mrpro", "ReadEra" to ".bak").forEach { (name, ext) ->
                    Column(
                        Modifier
                            .weight(1f)
                            .liveClick(appCorner(14), sound = FeedbackSound.Open, pressedScale = 0.96f, enabled = !reading) { pick.launch(arrayOf("*/*")) }
                            .fieldSurface(appCorner(14))
                            .padding(start = 12.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SettingIcon(AppIcons.Book, 32.dp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                name,
                                color = AppColors.Text,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            HelpFlag(help == name) { help = if (help == name) null else name }
                        }
                        Text(ext, color = AppColors.Faint, fontSize = 11.5.sp, maxLines = 1)
                    }
                }
            }
            val helps = mapOf(
                "Moon+ Reader" to tr("Сделай резервную копию в настройках Moon+ Reader и выбери здесь этот файл. Перенесутся прогресс, выделения с заметками и цветом, закладки, избранное и оценки. Файлов книг в копии нет — добавь их в библиотеку заранее, повторный перенос ничего не задвоит."),
                "ReadEra" to tr("Сделай резервную копию в настройках ReadEra и выбери здесь этот файл. Перенесутся прогресс, цитаты с заметками, закладки, статусы «Прочитано» и «В планах», избранное и оценки. Файлов книг в копии нет — добавь их в библиотеку заранее, повторный перенос ничего не задвоит."),
            )
            var lastHelp by remember { mutableStateOf("Moon+ Reader") }
            help?.let { lastHelp = it }
            HelpReveal(help != null, helps[lastHelp].orEmpty(), top = 8.dp)
            Appear(reading) {
                Row(Modifier.padding(start = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    KitSpinner(Modifier.size(16.dp), AppColors.Accent)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Читаю копию…"), color = AppColors.Muted, fontSize = 13.sp)
                }
            }
        }
    }
    found?.let { (backup, matches) -> OtherReadersSheet(backup, matches) { found = null } }
}

@Composable
private fun OtherReadersSheet(backup: com.flerty.wikiflerty.sync.OtherReaders.Backup, matches: List<com.flerty.wikiflerty.sync.OtherReaders.Match>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<String?>(null) }
    var report by remember { mutableStateOf<com.flerty.wikiflerty.sync.OtherReaders.Report?>(null) }
    val have = matches.filter { it.book != null }
    val lost = matches.filter { it.book == null }
    AppSheet(onDismiss = onDismiss, title = backup.source.title) {
        val close = sheetClose(onDismiss)
        Column(Modifier.animateContentSize(Motion.tween(260)), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val notes = have.sumOf { m -> m.item.marks.count { !it.bookmark } }
            val marks = have.sumOf { m -> m.item.marks.count { it.bookmark } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("${have.size}" to tr("книг"), "$notes" to tr("выделений"), "$marks" to tr("закладок")).forEach { (v, t) ->
                    Column(Modifier.weight(1f).fieldSurface(appCorner(14)).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(v, color = AppColors.Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(t, color = AppColors.Muted, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
            if (have.isNotEmpty()) {
                TabbedFrame(tr("Найдены в библиотеке"), icon = AppIcons.Check, trailing = { CountBadge(have.size) }) {
                    Ribbon(have, key = { it.item.title + it.item.file }, modifier = Modifier.padding(vertical = 8.dp), preview = 4, spacing = 6.dp) { _, m ->
                        OtherBookRow(m, true)
                    }
                }
            }
            if (lost.isNotEmpty()) {
                TabbedFrame(tr("Нет в библиотеке"), icon = AppIcons.Alert, trailing = { CountBadge(lost.size) }) {
                    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Ribbon(lost, key = { it.item.title + it.item.file }, preview = 3, spacing = 6.dp) { _, m -> OtherBookRow(m, false) }
                        HintNote(tr("Добавь файлы этих книг через «+» → «Скан» или «Файл» и перенеси копию ещё раз — повторов не будет."), AppIcons.FolderSearch)
                    }
                }
            }
            val done = report
            Crossfade(done != null, animationSpec = Motion.fade(220), label = "other-done") { finished ->
                if (finished && done != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HintNote(
                            buildString {
                                append(tr("Готово: книг {0}, прогресс у {1}, выделений {2}, закладок {3}.", done.books, done.progress, done.notes, done.bookmarks))
                                if (done.skipped > 0) append(tr(" Не нашлись в тексте: {0}.", done.skipped))
                            },
                            AppIcons.Check,
                        )
                        AppButton(tr("Закрыть"), primary = false, modifier = Modifier.fillMaxWidth()) { close() }
                    }
                } else if (step != null) {
                    Row(
                        Modifier.fillMaxWidth().height(48.dp).fieldSurface(appCorner(12)).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        KitSpinner(Modifier.size(18.dp), AppColors.Accent)
                        Text(step.orEmpty(), color = AppColors.Muted, fontSize = 14.sp)
                    }
                } else {
                    AppButton(if (have.isEmpty()) tr("Нечего переносить") else tr("Перенести"), primary = have.isNotEmpty(), modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Download) {
                        if (have.isEmpty()) return@AppButton
                        step = tr("Переношу…")
                        scope.launch {
                            runCatching {
                                com.flerty.wikiflerty.sync.OtherReaders.apply(app, matches) { i, n -> step = tr("Переношу книгу {0} из {1}…", i + 1, n) }
                            }.onSuccess { report = it }
                                .onFailure { Toast.makeText(context, it.message ?: tr("Не получилось"), Toast.LENGTH_LONG).show() }
                            step = null
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OtherBookRow(m: com.flerty.wikiflerty.sync.OtherReaders.Match, found: Boolean) {
    Row(
        Modifier.fillMaxWidth().fieldSurface(appCorner(12)).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(if (found) AppIcons.Check else AppIcons.Book, null, tint = if (found) AppColors.Good else AppColors.Faint, modifier = Modifier.size(18.dp))
        Column(Modifier.weight(1f)) {
            Text(m.item.title, color = AppColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            val extra = listOfNotNull(
                m.item.author.takeIf { it.isNotBlank() },
                m.item.ratio?.let { "${(it * 100).toInt()}%" },
                m.item.marks.size.takeIf { it > 0 }?.let { tr("отметок: {0}", it) },
            ).joinToString(" · ")
            if (extra.isNotBlank()) Text(extra, color = AppColors.Faint, fontSize = 11.5.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

private var cloudBackupsCache: List<com.flerty.wikiflerty.sync.Account.CloudBackup>? = null

@Composable
private fun CloudBackupGroup() {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val account = app.account
    val state by account.state.collectAsStateWithLifecycle()
    if (!account.available || !state.signedIn) return
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(cloudBackupsCache) }
    var busy by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf<com.flerty.wikiflerty.sync.Account.CloudBackup?>(null) }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    fun reload() = scope.launch { account.backups().onSuccess { cloudBackupsCache = it; list = it } }
    LaunchedEffect(Unit) { reload() }
    val day = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val shown = remember { SimpleDateFormat("d MMMM", com.flerty.wikiflerty.Lang.locale) }
    TabbedFrame(tr("Облачные копии"), icon = AppIcons.Cloud, trailing = { CountBadge(list?.size ?: 0) }) {
        Column(Modifier.padding(vertical = 8.dp)) {
            androidx.compose.animation.AnimatedVisibility(
                visible = !list.isNullOrEmpty(),
                enter = androidx.compose.animation.expandVertically(Motion.tween(320), expandFrom = Alignment.Top) + androidx.compose.animation.fadeIn(Motion.tween(260, 80)),
                exit = androidx.compose.animation.shrinkVertically(Motion.tween(240)) + androidx.compose.animation.fadeOut(Motion.fade(160)),
            ) {
            Ribbon(list.orEmpty(), key = { it.day }, modifier = Modifier.padding(bottom = 8.dp), preview = 3, spacing = 8.dp) { _, b ->
                val label = runCatching { shown.format(day.parse(b.day)!!) }.getOrDefault(b.day)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(AppColors.Line.copy(alpha = 0.45f), appCorner(14))
                        .border(1.dp, AppColors.PanelBorder, appCorner(14))
                        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingIcon(AppIcons.Calendar, 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(label, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(cloudSize(b.size), color = AppColors.Faint, fontSize = 12.sp)
                    }
                    Box(
                        Modifier.size(40.dp).liveClick(CircleShape, sound = FeedbackSound.Open) { asking = b },
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Rotate, tr("Восстановить"), tint = AppColors.Accent, modifier = Modifier.size(19.dp)) }
                }
            }
            }
            val keep = account.state.collectAsStateWithLifecycle().value.backupKeep
            Box(Modifier.padding(bottom = 8.dp)) {
                HintNote(
                    if (keep <= 3) tr("Бесплатно хранятся 3 последние копии — по одной за день. С тарифом: 30 дней в «Облако+», 90 дней в «Облако++» и «Семье».")
                    else tr("Хранятся копии за последние {0} дней — по одной за день", keep),
                    AppIcons.Calendar,
                )
            }
            AppButton(if (busy) tr("Подожди…") else tr("Сохранить копию сейчас"), primary = false, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Sync) {
                if (busy) return@AppButton
                busy = true
                scope.launch {
                    account.backupNow().onSuccess { toast(tr("Копия сохранена в облако")); reload() }.onFailure { toast(it.message ?: tr("Не получилось")) }
                    busy = false
                }
            }
        }
    }
    asking?.let { b ->
        ConfirmSheet(
            title = tr("Восстановить копию?"),
            text = tr("Вернутся заметки, закладки, слова и персонажи из копии от {0}. То, что есть сейчас, не пропадёт.", runCatching { shown.format(day.parse(b.day)!!) }.getOrDefault(b.day)),
            confirm = tr("Восстановить"),
            danger = false,
            sound = FeedbackSound.Undo,
            onConfirm = {
                scope.launch {
                    account.restore(b.day).onSuccess { toast(it.describe()) }.onFailure { toast(it.message ?: tr("Не получилось")) }
                }
            },
            onDismiss = { asking = null },
        )
    }
}

@Composable
private fun AutoBackupGroup() {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val auto = app.autoBackup
    val config by auto.config.collectAsStateWithLifecycle()
    val running by auto.running.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var enableAfterPick by remember { mutableStateOf(false) }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            auto.setFolder(uri)
            if (enableAfterPick) auto.update { it.copy(enabled = true) }
            scope.launch { auto.runIfDue() }
        }
        enableAfterPick = false
    }
    val folder = auto.folderName()

    SettingsGroup(tr("Автокопия")) {
        SettingSwitch(tr("Автоматически"), config.enabled, hint = tr("Сохранять копию без напоминаний"), icon = AppIcons.Backup) { on ->
            if (on && config.folder == null) {
                enableAfterPick = true
                folderLauncher.launch(null)
            } else {
                auto.update { it.copy(enabled = on) }
                if (on) scope.launch { auto.runIfDue() }
            }
        }
        FolderRow(folder ?: tr("Не выбрана"), onClick = { folderLauncher.launch(config.folderUri) })
        PickerRow(
            tr("Как часто"),
            listOf(
                PickerOption("1", tr("Каждый день")),
                PickerOption("3", tr("Раз в 3 дня")),
                PickerOption("7", tr("Раз в неделю")),
            ),
            config.intervalDays.toString(),
            icon = AppIcons.Clock,
        ) { id -> auto.update { it.copy(intervalDays = id.toInt()) } }
        PickerRow(
            tr("Хранить копий"),
            listOf(3, 5, 10, 20).map { PickerOption(it.toString(), tr("Последние {0}", it)) },
            config.keep.toString(),
            icon = AppIcons.Folder,
        ) { id -> auto.update { it.copy(keep = id.toInt()) } }
        SettingSwitch(tr("Вместе с книгами"), config.includeBooks, hint = tr("Копия будет больше"), icon = AppIcons.Book) { v ->
            auto.update { it.copy(includeBooks = v) }
        }
    }

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val status = when {
            running -> tr("Сохраняю копию…")
            config.lastError != null -> config.lastError
            config.lastTime > 0 -> tr("Последняя: ") + SimpleDateFormat("d MMM, HH:mm", com.flerty.wikiflerty.Lang.locale).format(Date(config.lastTime))
            else -> tr("Копий ещё не было")
        }
        Text(
            status.orEmpty(),
            color = if (config.lastError != null && !running) AppColors.Bad else AppColors.Muted,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 13.sp, stepSize = 0.5.sp),
            modifier = Modifier.weight(1f),
        )
        if (running) {
            com.flerty.wikiflerty.ui.KitSpinner(Modifier.size(18.dp), AppColors.Accent)
        } else if (config.folder != null) {
            ActionPill(tr("Сейчас"), AppIcons.Backup) {
                scope.launch {
                    auto.runNow()
                        .onSuccess { Toast.makeText(context, tr("Копия сохранена"), Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }
}

@Composable
private fun FolderRow(value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingIcon(AppIcons.Folder)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("Папка"), color = AppColors.Text, fontSize = 15.sp, maxLines = 1)
            Text(
                value,
                color = AppColors.Muted,
                maxLines = 1,
                softWrap = false,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
            )
        }
        androidx.compose.material3.Icon(AppIcons.Chevron, null, tint = AppColors.Muted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun BackupButton(
    title: String,
    hint: String,
    modifier: Modifier,
    enabled: Boolean,
    filled: Boolean,
    onClick: () -> Unit,
) {
    val shape = appCorner(16)
    Column(
        modifier
            .heightIn(min = 68.dp)
            .liveClick(shape, sound = FeedbackSound.Open, enabled = enabled, onClick = onClick)
            .then(if (filled) Modifier.accentHighlight(shape) else Modifier.border(1.dp, AppColors.Accent.copy(alpha = 0.4f), shape))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ActionLabel(title, if (filled) accentContent else AppColors.Accent, weight = FontWeight.Bold)
        Text(
            hint,
            color = if (filled) accentContent.copy(alpha = 0.75f) else AppColors.Muted,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
    }
}
