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
import androidx.compose.foundation.layout.fillMaxHeight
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
                Modifier.fillMaxWidth().sheetReveal().fieldSurface(appCorner(18)).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SummaryLine(sum, Modifier.padding(horizontal = 14.dp).liveClick(appCorner(12), sound = FeedbackSound.Open, pressedScale = 0.98f) { all = true })
                val list = sum.reviews.take(3)
                if (list.isNotEmpty()) {
                    val extra = sum.total > list.size
                    val count = list.size + if (extra) 1 else 0
                    val pager = androidx.compose.foundation.pager.rememberPagerState { count }
                    androidx.compose.foundation.pager.HorizontalPager(
                        pager,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = if (count > 1) 44.dp else 14.dp),
                        pageSpacing = 8.dp,
                        verticalAlignment = Alignment.Top,
                    ) { i ->
                        val r = list.getOrNull(i)
                        if (r == null) {
                            MoreCard(sum.total) { all = true }
                        } else {
                            ReviewItem(r, mine = r.login == app.account.state.value.login, compact = true,
                                onLike = { scope.launch { app.reviews.like(book, r).onFailure { Toast.makeText(context, it.message ?: tr("Не получилось"), Toast.LENGTH_SHORT).show() } } },
                                onReport = { scope.launch { app.reviews.report(book, r).onSuccess { Toast.makeText(context, tr("Жалоба отправлена"), Toast.LENGTH_SHORT).show() } } },
                                onOpen = { all = true },
                            )
                        }
                    }
                    if (count > 1) PagerDots(count, pager.currentPage)
                }
            }
        }
    }
    if (all) ReviewsSheet(book) { all = false }
}

@Composable
private fun SummaryLine(sum: Reviews.Summary, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(avgText(sum.avg), color = AppColors.Accent, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        StarRating(sum.avg, 13.dp, gap = 2.dp)
        Text("· ${sum.count}", color = AppColors.Muted, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
        val max = (sum.dist.maxOrNull() ?: 0).coerceAtLeast(1)
        Row(Modifier.height(22.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (i in 0..4) {
                val f = animatedShare((sum.dist.getOrElse(i) { 0 }.toFloat() / max).coerceAtLeast(0.14f), 80 * i, 520).coerceAtLeast(0.01f)
                Box(Modifier.width(6.dp).fillMaxHeight(f).clip(appCorner(2)).background(StarYellow))
            }
        }
    }
}

@Composable
private fun PagerDots(count: Int, current: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
        repeat(count) { i ->
            val on = i == current
            val w by androidx.compose.animation.core.animateDpAsState(if (on) 16.dp else 5.dp, Motion.tween(220), label = "dot")
            val c by androidx.compose.animation.animateColorAsState(if (on) AppColors.Accent else AppColors.Line, Motion.tween(220), label = "dot-c")
            Box(Modifier.width(w).height(5.dp).clip(CircleShape).background(c))
        }
    }
}

@Composable
private fun MoreCard(total: Int, onClick: () -> Unit) {
    val shape = appCorner(14)
    Column(
        Modifier.fillMaxWidth().height(ReviewCardHeight).clip(shape).liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .border(1.dp, AppColors.PanelBorder, shape).padding(12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(AppIcons.Chat, null, tint = AppColors.Accent, modifier = Modifier.size(22.dp))
        Text(tr("Все отзывы · {0}", total), color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    }
}

private val ReviewCardHeight = 152.dp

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
                        Box(Modifier.fillMaxWidth(animatedShare(sum.dist.getOrElse(i) { 0 }.toFloat() / max, 70 * (4 - i))).height(5.dp).clip(appCorner(3)).background(StarYellow))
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
private fun ReviewItem(r: Reviews.Review, mine: Boolean, onLike: () -> Unit, onReport: () -> Unit, compact: Boolean = false, onOpen: (() -> Unit)? = null) {
    var open by remember(r.login, r.text) { mutableStateOf(!r.spoiler) }
    var asking by remember { mutableStateOf(false) }
    val shape = appCorner(14)
    Column(
        Modifier.fillMaxWidth().then(if (compact) Modifier.height(ReviewCardHeight) else Modifier).clip(shape)
            .then(if (onOpen != null) Modifier.liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.99f, onClick = onOpen) else Modifier)
            .background(AppColors.Line.copy(alpha = 0.22f)).border(1.dp, AppColors.PanelBorder, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ClubAvatar(r.login, 30.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(com.flerty.wikiflerty.sync.Names.of(r.login), color = AppColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    SupportMark(r.login)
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
                Text(r.text, color = AppColors.Text, fontSize = 14.sp, lineHeight = 20.sp, maxLines = if (compact) 2 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
            } else {
                Row(
                    Modifier.fillMaxWidth().clip(appCorner(10)).liveClick(appCorner(10), sound = FeedbackSound.Reveal, pressedScale = 0.98f) { open = true }
                        .background(AppColors.Line.copy(alpha = 0.5f)).padding(horizontal = 10.dp, vertical = if (compact) 7.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(AppIcons.EyeOff, null, tint = AppColors.Muted, modifier = Modifier.size(15.dp))
                    Text(tr("Спойлер — нажми, чтобы открыть"), color = AppColors.Muted, fontSize = 13.sp, lineHeight = 16.sp)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val likeShape = appCorner(12)
            Row(
                Modifier.height(32.dp)
                    .countPop(r.likes, listOf(Color(0xFFE88A9A), AppColors.Accent))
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
                        Box(Modifier.riseIn(r.login, i)) {
                        ReviewItem(r, mine = r.login == app.account.state.value.login,
                            onLike = {
                                scope.launch {
                                    app.reviews.like(book, r).onSuccess { n -> items[i] = n }.onFailure { Toast.makeText(context, it.message ?: tr("Не получилось"), Toast.LENGTH_SHORT).show() }
                                }
                            },
                            onReport = { scope.launch { app.reviews.report(book, r).onSuccess { Toast.makeText(context, tr("Жалоба отправлена"), Toast.LENGTH_SHORT).show() } } },
                        )
                        }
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
