package com.flerty.wikiflerty.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.sync.Reviews
import com.flerty.wikiflerty.tr
import kotlinx.coroutines.launch

private fun avgText(v: Float): String = String.format(com.flerty.wikiflerty.Lang.locale, "%.1f", v)

private fun reviewAgo(at: Long): String {
    val d = ((System.currentTimeMillis() - at) / 86_400_000L).coerceAtLeast(0)
    return when {
        d < 1 -> tr("сегодня")
        d < 2 -> tr("вчера")
        d < 30 -> tr("{0} дн. назад", d)
        else -> java.text.SimpleDateFormat("d MMM yyyy", com.flerty.wikiflerty.Lang.locale).format(java.util.Date(at))
    }
}

@Composable
internal fun CommunityRating(book: Book) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    if (!app.account.available) return
    val scope = rememberCoroutineScope()
    val cache by app.reviews.cache.collectAsStateWithLifecycle()
    val key = remember(book.title, book.author) { app.reviews.key(book) }
    var all by remember { mutableStateOf(false) }
    LaunchedEffect(key, book.rating, book.review) { app.reviews.load(book) }
    val s = cache[key]
    Appear(s != null && s.count > 0) {
        val shown = remember { arrayOfNulls<Reviews.Summary>(1) }
        if (s != null && s.count > 0) shown[0] = s
        shown[0]?.let { sum ->
            Column(
                Modifier.fillMaxWidth().fieldSurface(appCorner(18)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RatingHeader(sum)
                sum.reviews.take(2).forEach { r ->
                    ReviewItem(r, mine = r.login == app.account.state.value.login,
                        onLike = { scope.launch { app.reviews.like(book, r).onFailure { Toast.makeText(context, it.message ?: tr("Не получилось"), Toast.LENGTH_SHORT).show() } } },
                        onReport = { scope.launch { app.reviews.report(book, r).onSuccess { Toast.makeText(context, tr("Жалоба отправлена"), Toast.LENGTH_SHORT).show() } } },
                    )
                }
                if (sum.total > 2) {
                    val shape = appCorner(14)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f) { all = true }
                            .border(1.dp, AppColors.PanelBorder, shape).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.Chat, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
                        Text(tr("Все отзывы · {0}", sum.total), color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 10.dp))
                        Icon(AppIcons.Chevron, null, tint = AppColors.Faint, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
    if (all) ReviewsSheet(book) { all = false }
}

@Composable
private fun RatingHeader(sum: Reviews.Summary) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(avgText(sum.avg), color = AppColors.Accent, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            StarRating(sum.avg, 13.dp, gap = 2.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val max = (sum.dist.maxOrNull() ?: 0).coerceAtLeast(1)
            for (i in 4 downTo 0) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${i + 1}", color = AppColors.Faint, fontSize = 10.sp, modifier = Modifier.width(10.dp))
                    Box(Modifier.weight(1f).height(5.dp).clip(appCorner(3)).background(AppColors.Line)) {
                        Box(Modifier.fillMaxWidth(sum.dist.getOrElse(i) { 0 }.toFloat() / max).height(5.dp).clip(appCorner(3)).background(StarYellow))
                    }
                }
            }
            Text(
                tr("WikiFlerty · {0}", com.flerty.wikiflerty.Lang.plural(sum.count, tr("{0} оценка", sum.count), tr("{0} оценки", sum.count), tr("{0} оценок", sum.count))),
                color = AppColors.Muted, fontSize = 11.5.sp, maxLines = 1, modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun ReviewItem(r: Reviews.Review, mine: Boolean, onLike: () -> Unit, onReport: () -> Unit) {
    var open by remember(r.login, r.text) { mutableStateOf(!r.spoiler) }
    var asking by remember { mutableStateOf(false) }
    val shape = appCorner(14)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(AppColors.Line.copy(alpha = 0.22f)).border(1.dp, AppColors.PanelBorder, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ClubAvatar(r.login, 30.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(r.login, color = AppColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (mine) Box(Modifier.clip(appCorner(7)).background(AppColors.AccentSoft).padding(horizontal = 6.dp, vertical = 1.dp)) {
                        Text(tr("твой"), color = AppColors.Accent, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (r.stars > 0f) StarRating(r.stars, 11.dp, gap = 1.dp)
                    Text(reviewAgo(r.at), color = AppColors.Faint, fontSize = 11.sp)
                }
            }
            if (!mine) {
                Box(Modifier.size(30.dp).liveClick(CircleShape, sound = FeedbackSound.More, pressedScale = 0.88f) { asking = !asking }, contentAlignment = Alignment.Center) {
                    Icon(AppIcons.More, tr("Ещё"), tint = AppColors.Faint, modifier = Modifier.size(16.dp))
                }
            }
        }
        AnimatedContent(open, transitionSpec = { fadeIn(Motion.tween(200)) togetherWith fadeOut(Motion.tween(140)) }, label = "review-spoiler") { shown ->
            if (shown) {
                Text(r.text, color = AppColors.Text, fontSize = 14.sp, lineHeight = 20.sp)
            } else {
                Row(
                    Modifier.fillMaxWidth().clip(appCorner(10)).liveClick(appCorner(10), sound = FeedbackSound.Reveal, pressedScale = 0.98f) { open = true }
                        .background(AppColors.Line.copy(alpha = 0.5f)).padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(AppIcons.EyeOff, null, tint = AppColors.Muted, modifier = Modifier.size(15.dp))
                    Text(tr("Спойлер — нажми, чтобы открыть"), color = AppColors.Muted, fontSize = 13.sp)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val likeShape = appCorner(12)
            Row(
                Modifier.height(32.dp)
                    .liveClick(likeShape, sound = FeedbackSound.React, pressedScale = 0.9f, enabled = !mine, onClick = onLike)
                    .background(if (r.liked) Color(0xFFE88A9A).copy(alpha = 0.2f) else Color.Transparent, likeShape)
                    .border(1.dp, if (r.liked) Color(0xFFE88A9A).copy(alpha = 0.6f) else AppColors.PanelBorder, likeShape)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(if (r.liked) AppIcons.HeartFilled else AppIcons.Heart, tr("Полезно"), tint = Color(0xFFE88A9A), modifier = Modifier.size(14.dp))
                Text(if (r.likes > 0) r.likes.toString() else tr("Полезно"), color = AppColors.Text, fontSize = 12.sp)
            }
            Appear(asking) {
                ActionPill(tr("Пожаловаться"), AppIcons.Alert) {
                    asking = false
                    onReport()
                }
            }
        }
    }
}

@Composable
fun ReviewsSheet(book: Book, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val cache by app.reviews.cache.collectAsStateWithLifecycle()
    val sum = cache[app.reviews.key(book)]
    val items = remember { mutableStateListOf<Reviews.Review>() }
    var loaded by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        app.reviews.list(book, 0).onSuccess {
            items.addAll(it)
            more = it.size >= 50
        }
        loaded = true
    }
    AppSheet(onDismiss, title = tr("Отзывы")) {
        if (sum != null) RatingHeader(sum)
        AnimatedContent(loaded, transitionSpec = { fadeIn(Motion.tween(220)) togetherWith fadeOut(Motion.tween(140)) }, label = "reviews") { ready ->
            if (!ready) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { KitSpinner(Modifier.size(28.dp)) }
            } else if (items.isEmpty()) {
                HintNote(tr("Отзывов пока нет — твой может стать первым"), AppIcons.Chat)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.forEachIndexed { i, r ->
                        ReviewItem(r, mine = r.login == app.account.state.value.login,
                            onLike = {
                                scope.launch {
                                    app.reviews.like(book, r).onSuccess { n -> items[i] = n }.onFailure { Toast.makeText(context, it.message ?: tr("Не получилось"), Toast.LENGTH_SHORT).show() }
                                }
                            },
                            onReport = { scope.launch { app.reviews.report(book, r).onSuccess { Toast.makeText(context, tr("Жалоба отправлена"), Toast.LENGTH_SHORT).show() } } },
                        )
                    }
                    if (more) {
                        CardButton(tr("Показать ещё"), AppIcons.Plus, Modifier.fillMaxWidth()) {
                            scope.launch {
                                app.reviews.list(book, items.size).onSuccess {
                                    items.addAll(it)
                                    more = it.size >= 50
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
