package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.ReadStatus
import kotlinx.coroutines.launch

object Duplicates {
    private const val PREFS = "duplicates"

    private fun norm(s: String): String =
        s.lowercase().replace('ё', 'е').replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ").filter { it.isLetterOrDigit() }

    private fun key(book: Book): String? {
        val title = norm(book.title)
        if (title.length < 2) return null
        return title + "|" + norm(book.author)
    }

    fun groupKey(group: List<Book>): String = group.map { it.id }.sorted().joinToString(",")

    private fun ignored(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet("ignored", emptySet()).orEmpty()

    fun ignore(context: Context, group: List<Book>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putStringSet("ignored", ignored(context) + groupKey(group)).apply()
    }

    private var cacheBooks: List<Book>? = null
    private var cacheSkip: Set<String>? = null
    private var cacheCount = 0

    fun peek(books: List<Book>): Int? = synchronized(this) { if (books === cacheBooks) cacheCount else null }

    fun count(context: Context, books: List<Book>): Int {
        val skip = ignored(context)
        synchronized(this) { if (books === cacheBooks && skip == cacheSkip) return cacheCount }
        val n = find(context, books).size
        synchronized(this) {
            cacheBooks = books
            cacheSkip = skip
            cacheCount = n
        }
        return n
    }

    fun find(context: Context, books: List<Book>): List<List<Book>> {
        val skip = ignored(context)
        val pool = books.filter { !it.paper }
        val parent = HashMap<String, String>()
        fun root(id: String): String {
            var r = id
            while (parent[r] != null && parent[r] != r) r = parent[r]!!
            return r
        }
        fun join(a: String, b: String) {
            val ra = root(a)
            val rb = root(b)
            if (ra != rb) parent[ra] = rb
        }
        pool.forEach { parent[it.id] = it.id }
        pool.filter { it.fingerprint != null }.groupBy { it.fingerprint }.values.forEach { same -> same.zipWithNext { a, b -> join(a.id, b.id) } }
        pool.mapNotNull { b -> key(b)?.let { it to b } }.groupBy({ it.first }, { it.second }).values.forEach { same -> same.zipWithNext { a, b -> join(a.id, b.id) } }
        return pool.groupBy { root(it.id) }.values
            .filter { it.size > 1 }
            .filter { groupKey(it) !in skip }
            .map { group -> group.sortedWith(compareByDescending<Book> { score(it) }.thenByDescending { it.lastReadAt ?: it.addedAt }) }
            .sortedByDescending { it.first().lastReadAt ?: it.first().addedAt }
    }

    private fun score(book: Book): Double = when (book.status) {
        ReadStatus.Finished -> 3.0
        ReadStatus.Reading -> 2.0
        ReadStatus.Planned -> 1.0
        ReadStatus.New, ReadStatus.Abandoned -> 0.0
    } + book.progress

    private fun rank(status: ReadStatus): Int = when (status) {
        ReadStatus.Finished -> 3
        ReadStatus.Reading -> 2
        ReadStatus.Planned -> 1
        ReadStatus.New, ReadStatus.Abandoned -> 0
    }

    suspend fun merge(app: App, keepId: String, others: List<Book>) {
        var keep = app.library.find(keepId) ?: return
        others.filter { it.id != keepId }.forEach { o ->
            app.notes.remapBook(o.id, keep.id)
            app.bookmarks.remapBook(o.id, keep.id)
            app.characters.remapBook(o.id, keep.id)
            app.illustrations.remapBook(o.id, keep.id)
            app.dictionary.remapBook(o.id, keep.id)
            app.aiHistory.rename(o.id, keep.id)
            app.heroes.rename(o.id, keep.id)
            if (rank(o.status) > rank(keep.status)) app.library.setStatus(keep.id, o.status)
            if (o.favorite && !keep.favorite) app.library.setFavorite(keep.id, true)
            val shelves = (keep.shelves + o.shelves).distinct()
            if (shelves != keep.shelves) app.library.setShelves(keep.id, shelves)
            val tags = (keep.tags + o.tags).distinct()
            if (tags != keep.tags) app.library.setTags(keep.id, tags)
            if (keep.rating == null && keep.review.isBlank() && (o.rating != null || o.review.isNotBlank())) app.library.setRating(keep.id, o.rating, o.review)
            if (keep.series.isEmpty() && o.series.isNotEmpty()) o.series.forEach { s -> app.library.addToSeries(keep.id, s.name, s.number) }
            val sameText = o.fingerprint != null && o.fingerprint == keep.fingerprint
            if (sameText && o.progress > keep.progress) app.library.applyProgress(keep.id, o.locatorJson, o.progress, o.lastReadAt ?: System.currentTimeMillis())
            app.libraryPrefs.replace { p -> if (o.id in p.bookOrder) p.copy(bookOrder = p.bookOrder.filter { it != o.id }) else p }
            app.library.delete(o)
            keep = app.library.find(keepId) ?: return
        }
    }
}

@Composable
fun DuplicatesSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val books by app.library.books.collectAsStateWithLifecycle()
    val notes by app.notes.notes.collectAsStateWithLifecycle()
    val marks by app.bookmarks.bookmarks.collectAsStateWithLifecycle()
    var tick by remember { mutableStateOf(0) }
    val groups = remember(books, tick) { Duplicates.find(context, books) }
    val chosen = remember { mutableStateMapOf<String, String>() }
    var busy by remember { mutableStateOf<String?>(null) }
    AppSheet(onDismiss, title = tr("Дубликаты")) {
        if (groups.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(AppIcons.Check, null, tint = AppColors.Accent, modifier = Modifier.size(30.dp))
                Text(tr("Повторов не нашлось"), color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("Каждая книга в библиотеке одна"), color = AppColors.Muted, fontSize = 13.sp)
            }
            return@AppSheet
        }
        HintNote(tr("Выбери, какую копию оставить. Заметки, закладки, персонажи и слова переедут в неё, остальные копии удалятся."), AppIcons.Copy)
        Ribbon(groups, key = { Duplicates.groupKey(it) }, preview = 4, maxHeight = 520.dp, spacing = 12.dp) { _, group ->
            val gk = Duplicates.groupKey(group)
            val keep = chosen[gk]?.takeIf { id -> group.any { it.id == id } } ?: group.first().id
            val dim by animateFloatAsState(if (busy == gk) 0.5f else 1f, Motion.fade(200), label = "dup-dim")
            TabbedFrame(group.first().title, icon = AppIcons.Copy, modifier = Modifier.graphicsLayer { alpha = dim }, trailing = { CountBadge(group.size) }) {
                Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { b ->
                        CopyRow(
                            book = b,
                            notes = notes.count { it.bookId == b.id },
                            marks = marks.count { it.bookId == b.id },
                            size = app.library.bookFile(b).length(),
                            selected = b.id == keep,
                        ) { chosen[gk] = b.id }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        AppButton(tr("Разные книги"), primary = false, modifier = Modifier.weight(1f)) {
                            Duplicates.ignore(context, group)
                            tick++
                        }
                        AppButton(tr("Объединить"), primary = true, modifier = Modifier.weight(1f), sound = FeedbackSound.Success) {
                            if (busy != null) return@AppButton
                            busy = gk
                            app.appScope.launch {
                                Duplicates.merge(app, keep, group)
                                busy = null
                                tick++
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyRow(book: Book, notes: Int, marks: Int, size: Long, selected: Boolean, onClick: () -> Unit) {
    val shape = appCorner(14)
    val edge by animateColorAsState(if (selected) AppColors.Accent else AppColors.Faint, Motion.fade(200), label = "copy-edge")
    Row(
        Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Check, pressedScale = 0.98f, onClick = onClick)
            .fieldSurface(shape, selected = selected)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BookCover(book.id, 34.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                listOfNotNull(book.author.takeIf { it.isNotBlank() }, if (book.isPdf) "PDF" else null).joinToString(" · ").ifEmpty { book.title },
                color = AppColors.Text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val facts = listOfNotNull(
                if (book.progress > 0.0) "${(book.progress * 100).toInt().coerceIn(1, 100)}%" else book.status.title.lowercase(),
                notes.takeIf { it > 0 }?.let { tr("заметок: {0}", it) },
                marks.takeIf { it > 0 }?.let { tr("закладок: {0}", it) },
                sizeText(size),
                tr("добавлена {0}", java.text.SimpleDateFormat("d.MM.yy", com.flerty.wikiflerty.Lang.locale).format(java.util.Date(book.addedAt))),
            )
            Text(facts.joinToString(" · "), color = AppColors.Faint, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.size(22.dp).clip(CircleShape).border(1.5.dp, edge, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val dot by animateFloatAsState(if (selected) 1f else 0f, Motion.tween(200), label = "copy-dot")
            Box(Modifier.size(12.dp).graphicsLayer { scaleX = dot; scaleY = dot }.clip(CircleShape).background(AppColors.Accent))
        }
    }
}

private fun sizeText(size: Long): String? = when {
    size <= 0 -> null
    size < 1024 * 1024 -> tr("{0} КБ", (size / 1024).coerceAtLeast(1))
    else -> String.format(java.util.Locale.US, tr("%.1f МБ"), size / 1048576.0)
}
