package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun rememberBook(bookId: String?): com.flerty.wikiflerty.data.Book? {
    if (bookId == null) return null
    val app = LocalContext.current.applicationContext as App
    val flow = remember(bookId) { app.library.books.map { app.library.find(bookId) }.distinctUntilChanged() }
    val book by flow.collectAsStateWithLifecycle(remember(bookId) { app.library.find(bookId) })
    return book
}

@Composable
fun BookCover(bookId: String?, width: Dp, modifier: Modifier = Modifier, title: String? = null, px: Int = 160) {
    val app = LocalContext.current.applicationContext as App
    val book = rememberBook(bookId)
    val file = remember(book?.coverFileName) { book?.let { app.library.coverFile(it) } }
    val cover = rememberCover(file, px)
    val fade = rememberCoverFade(cover != null)
    val coverShape = appCorner(6)
    Box(
        modifier
            .size(width = width, height = width * 1.5f)
            .then(if (kitCoverShadow) Modifier.kitCover(coverShape) else Modifier.shadow(4.dp, coverShape, ambientColor = Color(0x66503010), spotColor = Color(0x66503010)).kitCover(coverShape))
            .background(AppColors.Field)
            .background(AppColors.Accent.copy(alpha = 0.16f))
            .border(1.dp, AppColors.PanelBorder, coverShape),
        contentAlignment = Alignment.Center,
    ) {
        val image = cover
        when {
            image != null -> Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().then(if (fade.isRunning || fade.value < 1f) Modifier.graphicsLayer { alpha = fade.value } else Modifier))
            book != null && androidx.compose.runtime.remember(file) { file == null || !file.exists() } -> GeneratedCover(book.title, book.author, Modifier.fillMaxSize())
            book != null -> Unit
            title != null && bookId?.startsWith("peer:") == true -> GeneratedCover(title, "", Modifier.fillMaxSize())
            else -> Icon(AppIcons.Book, null, tint = AppColors.Accent, modifier = Modifier.size(width * 0.5f))
        }
    }
}

@Composable
fun CoverStack(bookIds: List<String>, width: Dp, modifier: Modifier = Modifier) {
    val shown = bookIds.take(4)
    if (shown.isEmpty()) {
        BookCover(null, width, modifier)
        return
    }
    val step = width * 0.42f
    val angles = listOf(-8f, 5f, -3f, 7f)
    val replay = rememberReplay()
    val spread = rememberGrow(1f, replay, androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 170f, visibilityThreshold = FINE))
    Box(modifier.replays(replay).size(width = width + step * (shown.size - 1) + 4.dp, height = width * 1.5f + 6.dp), contentAlignment = Alignment.CenterStart) {
        shown.forEachIndexed { i, id ->
            BookCover(
                id,
                width,
                Modifier
                    .graphicsLayer {
                        val t = spread.value
                        translationX = step.toPx() * i * t
                        rotationZ = if (shown.size == 1) 0f else angles[i] * t
                        if (shown.size == 1) {
                            val k = 0.8f + 0.2f * t
                            scaleX = k
                            scaleY = k
                        }
                    },
            )
        }
    }
}

@Composable
fun BookChoiceButton(selectedId: String?, allIds: List<String>, fallbackTitle: String?, count: Int, onClick: () -> Unit) {
    val shape = appCorner(16)
    Row(
        Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .fieldSurface(shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selectedId == null) CoverStack(allIds, 26.dp) else BookCover(selectedId, 30.dp)
        Text(
            if (selectedId == null) tr("Все книги") else bookTitle(selectedId, fallbackTitle),
            color = AppColors.Text,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        CountBadge(count)
        Icon(AppIcons.Chevron, null, tint = AppColors.Muted, modifier = Modifier.size(18.dp).rotate(90f))
    }
}

@Composable
fun bookTitle(bookId: String?, fallback: String?): String {
    val app = LocalContext.current.applicationContext as App
    val book = rememberBook(bookId)
    if (book != null) return book.title
    val synced by app.sync.store.state.collectAsStateWithLifecycle()
    return synced.let { app.syncedTitle(bookId) } ?: fallback ?: tr("Удалённая книга")
}

data class BookChoice(val id: String, val title: String?, val count: Int)

@Composable
fun BookPickerSheet(
    title: String,
    choices: List<BookChoice>,
    total: Int,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val shown = remember(choices, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) choices else choices.filter { (it.title ?: "").lowercase().contains(q) }
    }
    AppSheet(onDismiss = onDismiss, title = title) {
        val close = sheetClose(onDismiss)
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.heightIn(max = sheetHeight()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (choices.size > 8) item(key = "search") {
                SearchField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = tr("Название книги"))
            }
            if (query.isBlank()) item(key = "all") {
                BookChoiceRow(selectedId == null, total, { CoverStack(choices.map { it.id }, 28.dp) }, tr("Все книги")) {
                    onSelect(null)
                    close()
                }
            }
            items(shown.size, key = { shown[it].id }) { i ->
                Reveal {
                    val c = shown[i]
                    BookChoiceRow(selectedId == c.id, c.count, { BookCover(c.id, 34.dp) }, bookTitle(c.id, c.title)) {
                        onSelect(c.id)
                        close()
                    }
                }
            }
        }
    }
}

@Composable
private fun BookChoiceRow(selected: Boolean, count: Int, cover: @Composable () -> Unit, title: String, onClick: () -> Unit) {
    val shape = appCorner(14)
    Row(
        Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Pop, pressedScale = 0.98f, onClick = onClick)
            .background(if (selected) AppColors.Accent.copy(alpha = 0.14f) else AppColors.Line.copy(alpha = 0.45f))
            .border(1.dp, if (selected) AppColors.Accent.copy(alpha = 0.45f) else AppColors.PanelBorder, shape)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        cover()
        Text(
            title,
            color = if (selected) AppColors.Accent else AppColors.Text,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        CountBadge(count)
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            Pop(selected) { Icon(AppIcons.Check, null, tint = AppColors.Accent, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
fun BookTag(
    bookId: String?,
    fallbackTitle: String?,
    modifier: Modifier = Modifier,
    coverWidth: Dp = 34.dp,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val app = LocalContext.current.applicationContext as App
    val books by app.library.books.collectAsStateWithLifecycle()
    val book = remember(books, bookId) { app.library.find(bookId) }
    val synced by app.sync.store.state.collectAsStateWithLifecycle()
    val title = book?.title ?: synced.let { app.syncedTitle(bookId) } ?: fallbackTitle ?: tr("Удалённая книга")
    val shape = appCorner(14)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.Line.copy(alpha = 0.55f))
            .border(1.dp, AppColors.PanelBorder, shape)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BookCover(bookId, coverWidth, title = fallbackTitle)
        Text(
            title,
            color = AppColors.Text,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 4.dp),
        )
        trailing()
    }
}
