package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flerty.wikiflerty.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class FoundBook(val uri: Uri, val name: String, val folder: String, val size: Long, val known: Boolean)

object BookScanner {
    private val extensions = listOf(".epub", ".fb2", ".fb2.zip", ".txt", ".pdf", ".mobi", ".azw3", ".azw", ".prc", ".docx", ".odt", ".rtf", ".html", ".htm", ".mht", ".mhtml", ".md", ".cbz", ".cbr")
    private const val MIN_TXT = 10 * 1024L
    private const val MAX_DEPTH = 8

    suspend fun scan(context: Context, tree: Uri, knownNames: Set<String>): List<FoundBook> = withContext(Dispatchers.IO) {
        val result = mutableListOf<FoundBook>()
        val root = DocumentsContract.getTreeDocumentId(tree)
        walk(context, tree, root, "", 0, knownNames, result)
        result.sortedWith(compareBy({ it.known }, { it.name.lowercase() }))
    }

    private fun walk(context: Context, tree: Uri, docId: String, path: String, depth: Int, known: Set<String>, out: MutableList<FoundBook>) {
        if (depth > MAX_DEPTH || out.size >= 6000) return
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val folders = mutableListOf<Pair<String, String>>()
        runCatching {
            context.contentResolver.query(children, columns, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2).orEmpty()
                    val size = if (c.isNull(3)) 0L else c.getLong(3)
                    if (name.startsWith(".")) continue
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        folders += id to name
                        continue
                    }
                    val lower = name.lowercase()
                    if (extensions.none { lower.endsWith(it) }) continue
                    if (lower.endsWith(".txt") && size < MIN_TXT) continue
                    val base = baseName(name)
                    out += FoundBook(
                        uri = DocumentsContract.buildDocumentUriUsingTree(tree, id),
                        name = name,
                        folder = path,
                        size = size,
                        known = base in known,
                    )
                }
            }
        }
        folders.forEach { (id, name) -> walk(context, tree, id, if (path.isEmpty()) name else "$path/$name", depth + 1, known, out) }
    }

    fun baseName(name: String): String =
        name.lowercase().removeSuffix(".zip").substringBeforeLast('.').removeSuffix(".fb2").trim()
}

private sealed interface ScanStage {
    data object Pick : ScanStage
    data object Scanning : ScanStage
    data class Found(val folder: String) : ScanStage
}

@Composable
fun FolderScanSheet(onDismiss: () -> Unit, onImport: (List<Uri>) -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    var stage by remember { mutableStateOf<ScanStage>(ScanStage.Pick) }
    var tree by remember { mutableStateOf<Uri?>(null) }
    val found = remember { mutableStateListOf<FoundBook>() }
    val checked = remember { mutableStateListOf<Uri>() }
    val saved = remember { ScanKinds.load(context) }
    var preset by remember { mutableStateOf(saved.first) }
    var kinds by remember { mutableStateOf(saved.second) }
    var tune by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            tree = uri
        } else if (tree == null) onDismiss()
    }
    val asked = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!asked.value) {
            asked.value = true
            runCatching { launcher.launch(null) }.onFailure { onDismiss() }
        }
    }
    LaunchedEffect(tree) {
        val t = tree ?: return@LaunchedEffect
        stage = ScanStage.Scanning
        val known = app.library.books.value.map { it.title.lowercase().trim() }.toSet()
        val list = BookScanner.scan(context, t, known)
        found.clear()
        found.addAll(list)
        checked.clear()
        checked.addAll(list.filter { !it.known && formatLabel(it.name) in kinds }.map { it.uri })
        stage = ScanStage.Found(folderLabel(t))
    }

    if (stage == ScanStage.Pick) return
    AppSheet(onDismiss = onDismiss, title = tr("Найти книги")) {
        val close = sheetClose(onDismiss)
        when (val s = stage) {
            ScanStage.Pick -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HintNote(tr("Выбери папку — например, «Download» или «Books». Найдём книги всех доступных форматов во всех вложенных папках."), AppIcons.FolderSearch)
                AppButton(tr("Выбрать папку"), primary = true, modifier = Modifier.fillMaxWidth()) { launcher.launch(null) }
            }
            ScanStage.Scanning -> Row(
                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.flerty.wikiflerty.ui.KitSpinner(Modifier.size(22.dp), AppColors.Accent)
                Text(tr("Ищу книги…"), color = AppColors.Muted, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp))
            }
            is ScanStage.Found -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val formats = remember(found.size) { found.groupingBy { formatLabel(it.name) }.eachCount() }
                val shown = found.filter { formatLabel(it.name) in kinds }
                var query by remember { mutableStateOf("") }
                val visible = remember(shown, query) {
                    val q = query.trim().lowercase()
                    if (q.isEmpty()) shown else shown.filter { it.name.lowercase().contains(q) || it.folder.lowercase().contains(q) }
                }
                LaunchedEffect(kinds) {
                    checked.clear()
                    checked.addAll(shown.filter { !it.known }.map { it.uri })
                }
                TabbedFrame(s.folder, icon = AppIcons.Folder, trailing = { CountBadge(found.size) }) {
                    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (found.isEmpty()) {
                            Text(tr("Книг в этой папке не нашлось"), color = AppColors.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                        } else {
                            val count = { set: Set<String> -> formats.filterKeys { it in set }.values.sum() }
                            SettingSegmented(
                                null,
                                listOf(tr("Книги · {0}", count(ScanKinds.books)), tr("Всё · {0}", found.size)),
                                ScanKinds.presets.indexOf(preset).coerceAtLeast(0),
                            ) { i ->
                                preset = ScanKinds.presets[i]
                                kinds = ScanKinds.of(preset)
                                ScanKinds.save(context, preset, kinds)
                            }
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        formats.keys.filter { it in kinds }.sortedByDescending { formats[it] }.joinToString(" · ").ifEmpty { tr("Нет файлов этого вида") },
                                        color = AppColors.Muted,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Row(
                                        Modifier.liveClick(appCorner(10), sound = FeedbackSound.Expand) { tune = !tune }.padding(horizontal = 6.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(AppIcons.Sliders, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
                                        Text(tr("Настроить"), color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                Appear(tune) {
                                    androidx.compose.foundation.layout.FlowRow(
                                        modifier = Modifier.padding(top = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        formats.entries.sortedByDescending { it.value }.forEach { (f, n) ->
                                            FormatChip(f, n, f in kinds) {
                                                kinds = if (f in kinds) kinds - f else kinds + f
                                                preset = ScanKinds.presets.firstOrNull { ScanKinds.of(it).intersect(formats.keys) == kinds.intersect(formats.keys) } ?: "custom"
                                                ScanKinds.save(context, preset, kinds)
                                            }
                                        }
                                    }
                                }
                            }
                            if (shown.isEmpty()) {
                                Text(tr("Нет файлов выбранного вида"), color = AppColors.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
                            } else {
                                if (shown.size > 8) SearchField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = tr("Название файла"))
                                if (visible.isEmpty()) Text(tr("Ничего не нашлось"), color = AppColors.Faint, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
                                Ribbon(visible, key = { it.uri.toString() }, preview = 6, maxHeight = 380.dp, spacing = 6.dp) { _, book ->
                                    FoundRow(book, book.uri in checked) {
                                        if (book.uri in checked) checked.remove(book.uri) else checked.add(book.uri)
                                    }
                                }
                            }
                            ActionPill(tr("Другая папка"), AppIcons.FolderSearch) { launcher.launch(null) }
                        }
                    }
                }
                AppButton(
                    if (checked.isEmpty()) tr("Ничего не выбрано") else tr("Добавить: {0}", checked.size),
                    primary = checked.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (checked.isNotEmpty()) {
                        onImport(found.filter { it.uri in checked }.map { it.uri })
                        close()
                    }
                }
            }
        }
    }
}

object ScanKinds {
    val books = setOf("EPUB", "FB2", "MOBI", "AZW3", "TXT", "CBZ", "CBR", "HTML", "MD")
    val docs = setOf("PDF", "DOCX", "RTF", "ODT", "MHT")
    val presets = listOf("books", "all")

    fun of(preset: String): Set<String> = when (preset) {
        "books" -> books
        "docs" -> docs
        else -> books + docs
    }

    fun load(context: Context): Pair<String, Set<String>> {
        val p = context.getSharedPreferences("folder_scan", Context.MODE_PRIVATE)
        val preset = (p.getString("preset", "books") ?: "books").let { if (it == "docs") "all" else it }
        val kinds = p.getStringSet("kinds", null)?.toSet() ?: of(preset)
        return preset to kinds
    }

    fun save(context: Context, preset: String, kinds: Set<String>) {
        context.getSharedPreferences("folder_scan", Context.MODE_PRIVATE).edit().putString("preset", preset).putStringSet("kinds", kinds).apply()
    }
}

@Composable
private fun FormatChip(name: String, count: Int, on: Boolean, onClick: () -> Unit) {
    val shape = appCorner(12)
    Row(
        Modifier
            .heightIn(min = 34.dp)
            .liveClick(shape, sound = if (on) FeedbackSound.Uncheck else FeedbackSound.Check, onClick = onClick)
            .then(if (on) Modifier.accentHighlight(shape) else Modifier.fieldSurface(shape))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(name, color = if (on) accentContent else AppColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text("$count", color = if (on) accentContent.copy(alpha = 0.75f) else AppColors.Faint, fontSize = 12.sp)
    }
}

@Composable
private fun FoundRow(book: FoundBook, checked: Boolean, onToggle: () -> Unit) {
    val shape = appCorner(14)
    Row(
        Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = if (checked) FeedbackSound.Uncheck else FeedbackSound.Check, pressedScale = 0.98f, onClick = onToggle)
            .fieldSurface(shape, selected = checked)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .then(if (checked) Modifier.background(AppColors.Accent) else Modifier.border(1.5.dp, AppColors.Faint, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            Pop(checked) { Icon(AppIcons.Check, null, tint = AppColors.OnAccent, modifier = Modifier.size(14.dp)) }
        }
        Column(Modifier.weight(1f)) {
            Text(
                book.name.substringBeforeLast('.').removeSuffix(".fb2"),
                color = AppColors.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(formatLabel(book.name), sizeLabel(book.size), book.folder.ifEmpty { null }, if (book.known) tr("уже в библиотеке") else null)
                    .joinToString(" · "),
                color = AppColors.Faint,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatLabel(name: String): String {
    val lower = name.lowercase()
    return when {
        lower.endsWith(".epub") -> "EPUB"
        lower.endsWith(".fb2.zip") || lower.endsWith(".fb2") -> "FB2"
        lower.endsWith(".pdf") -> "PDF"
        lower.endsWith(".mobi") || lower.endsWith(".prc") -> "MOBI"
        lower.endsWith(".azw3") || lower.endsWith(".azw") -> "AZW3"
        lower.endsWith(".docx") -> "DOCX"
        lower.endsWith(".odt") -> "ODT"
        lower.endsWith(".rtf") -> "RTF"
        lower.endsWith(".html") || lower.endsWith(".htm") -> "HTML"
        lower.endsWith(".mht") || lower.endsWith(".mhtml") -> "MHT"
        lower.endsWith(".md") -> "MD"
        lower.endsWith(".cbz") -> "CBZ"
        lower.endsWith(".cbr") -> "CBR"
        else -> "TXT"
    }
}

private fun sizeLabel(size: Long): String? = when {
    size <= 0 -> null
    size < 1024 * 1024 -> tr("{0} КБ", (size / 1024).coerceAtLeast(1))
    else -> String.format(java.util.Locale.US, tr("%.1f МБ"), size / 1048576.0)
}

internal fun folderLabel(tree: Uri): String {
    val id = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull().orEmpty()
    val path = id.substringAfter(':', id).trimEnd('/')
    return path.substringAfterLast('/').ifEmpty { tr("Память телефона") }
}
