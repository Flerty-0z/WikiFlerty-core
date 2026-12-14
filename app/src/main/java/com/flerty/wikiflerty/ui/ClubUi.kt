package com.flerty.wikiflerty.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.sync.Clubs
import com.flerty.wikiflerty.tr
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

object ClubNav {
    var pendingTitle by mutableStateOf<String?>(null)
    var autoOpen by mutableStateOf(false)
    var openNote by mutableStateOf<Pair<com.flerty.wikiflerty.sync.Clubs.Club, com.flerty.wikiflerty.sync.Clubs.Note>?>(null)
    var pendingNote: Long? = null
}

private val Palette = listOf(0xFF6E8EFF, 0xFFE0475F, 0xFF3E9E66, 0xFFD9922B, 0xFF7653E0, 0xFF1FA392, 0xFFD45A93, 0xFF2F6FD6)

fun clubColor(login: String): Color = Color(Palette[(login.hashCode() and 0x7fffffff) % Palette.size])

@Composable
fun ClubAvatar(login: String, size: Dp = 34.dp, ring: Boolean = false) {
    val c = clubColor(login)
    val shape = appCorner((size.value * 0.32f).toInt())
    Box(
        Modifier.size(size).clip(shape)
            .background(Brush.linearGradient(listOf(c.copy(alpha = 0.95f), c.copy(alpha = 0.55f))))
            .then(if (ring) Modifier.border(2.dp, AppColors.Accent, shape) else Modifier.border(1.dp, Color.White.copy(alpha = 0.18f), shape)),
        contentAlignment = Alignment.Center,
    ) {
        Text(com.flerty.wikiflerty.sync.Names.of(login).take(1).uppercase(), color = Color.White, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
internal fun ClubRow(book: Book) {
    val app = LocalContext.current.applicationContext as App
    val account by app.account.state.collectAsStateWithLifecycle()
    val clubs by app.clubs.clubs.collectAsStateWithLifecycle()
    val invites by app.clubs.invites.collectAsStateWithLifecycle()
    val links by app.clubs.links.collectAsStateWithLifecycle()
    val key = remember(book.title, book.author) { app.clubs.key(book) }
    val club = clubs.firstOrNull { it.book == key || links[it.id] == book.id }
    val invite = invites.firstOrNull { it.book == key || app.clubs.same(book, it.title, it.author) }
    var open by remember { mutableStateOf(ClubNav.autoOpen) }
    LaunchedEffect(Unit) {
        ClubNav.autoOpen = false
        if (account.login != null) app.clubs.refresh()
    }
    val closeAll = LocalSheetCloseAll.current
    val subtitle = when {
        account.login == null -> tr("Нужен аккаунт")
        invite != null -> tr("{0} зовёт читать вместе", com.flerty.wikiflerty.sync.Names.of(invite.from))
        club != null -> club.members.filter { it.login != account.login }.take(2).joinToString(", ") { "${com.flerty.wikiflerty.sync.Names.of(it.login)} ${(it.p * 100).roundToInt()}%" }.ifBlank { tr("Пригласи друзей по логину") }
        else -> tr("До 5 друзей, без спойлеров")
    }
    val onOpen: () -> Unit = {
        if (account.login == null) {
            SettingsNav.account = true
            closeAll?.invoke()
        } else open = true
    }
    val friends = club?.members?.filter { it.login != account.login }.orEmpty()
    if (club != null && invite == null && friends.isNotEmpty()) {
        val done = friends.filter { it.p >= 0.995 }.map { it.login }.toSet()
        var hoppers by remember { mutableStateOf(emptySet<String>()) }
        val finish = rememberCelebration(done) { ctx ->
            val fresh = Celebrations.fresh(ctx, "club-done-${club.id}", done)
            hoppers = fresh
            fresh.isNotEmpty()
        }
        val hop = celebrationRun(finish, 2400, 300, FeedbackSound.FxClub)
        Box(Modifier.confetti(finish, friends.map { clubColor(it.login) } + listOf(CelebrateGold, AppColors.Accent), count = 60, durationMs = 2600)) {
            TrackNavRow(AppIcons.People, tr("Читать вместе"), tr("кто где — без спойлеров"), onOpen) {
                ProgressTrack(
                    book.progress.toFloat(),
                    marks = friends.take(4).map { m ->
                        m.p.toFloat() to @Composable {
                            Box(
                                Modifier.size(22.dp).graphicsLayer {
                                    if (m.login in hoppers) {
                                        val k = hop.value
                                        if (k < 1f) {
                                            val q = phase(k, 0f, 0.55f)
                                            translationY = -kotlin.math.abs(kotlin.math.sin(q * Math.PI.toFloat() * 3f)) * 14.dp.toPx() * (1f - q * 0.4f)
                                            val pop = phase(k, 0.55f, 0.7f) - phase(k, 0.7f, 0.85f)
                                            scaleX = 1f + 0.25f * pop
                                            scaleY = 1f + 0.25f * pop
                                        }
                                    }
                                }.background(clubColor(m.login), CircleShape).border(2.dp, AppColors.Field, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(com.flerty.wikiflerty.sync.Names.of(m.login).take(1).uppercase(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    } + listOf(book.progress.toFloat().coerceAtLeast(0.035f) to @Composable { ClubMeMark() }),
                    fill = AppColors.Accent.copy(alpha = 0.45f),
                )
            }
        }
    } else {
        TrackNavRow(AppIcons.People, tr("Читать вместе"), subtitle, onOpen) {
            ProgressTrack(
                book.progress.toFloat(),
                marks = listOf(0.3f, 0.52f, 0.74f, 0.95f).map { it to @Composable { ClubSeat() } } + listOf(book.progress.toFloat().coerceAtLeast(0.035f) to @Composable { ClubMeMark() }),
                fill = AppColors.Accent.copy(alpha = 0.45f),
            )
        }
    }
    if (open) ClubSheet(book) { open = false }
}

@Composable
fun ClubSheet(book: Book, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val clubs by app.clubs.clubs.collectAsStateWithLifecycle()
    val invites by app.clubs.invites.collectAsStateWithLifecycle()
    val state by app.clubs.open.collectAsStateWithLifecycle()
    val links by app.clubs.links.collectAsStateWithLifecycle()
    val key = remember(book.title, book.author) { app.clubs.key(book) }
    val club = clubs.firstOrNull { it.book == key || links[it.id] == book.id }
    val invite = invites.firstOrNull { it.book == key || app.clubs.same(book, it.title, it.author) }
    val me = app.clubs.me
    var busy by remember { mutableStateOf(false) }
    var inviting by remember { mutableStateOf(false) }
    var members by remember { mutableStateOf(false) }
    var opens by remember { mutableStateOf(0) }
    fun toast(e: Throwable) = Toast.makeText(context, e.message ?: tr("Не получилось"), Toast.LENGTH_SHORT).show()
    val pulse by app.community.pulse.collectAsStateWithLifecycle()
    LaunchedEffect(club?.id) { club?.let { app.clubs.offerSource(it, book) } }
    LaunchedEffect(club?.id, pulse) { club?.let { app.clubs.load(it, book.progress) } }
    AppSheet(onDismiss, title = tr("Читаем вместе")) {
        val stage = when {
            club != null -> 2
            invite != null -> 0
            else -> 1
        }
        AnimatedContent(stage, transitionSpec = { (fadeIn(Motion.fade(220)) togetherWith fadeOut(Motion.fade(140))) using stableSize() }, label = "club-stage") { s ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (s) {
                    0 -> invite?.let { inv ->
                        TabbedFrame(tr("Приглашение"), icon = AppIcons.People) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ClubAvatar(inv.from, 42.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(tr("{0} зовёт читать вместе", com.flerty.wikiflerty.sync.Names.of(inv.from)), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                    Text(tr("В клубе: {0}", inv.members), color = AppColors.Muted, fontSize = 12.5.sp)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AppButton(tr("Отказаться"), primary = false, modifier = Modifier.weight(1f)) {
                                if (busy) return@AppButton
                                busy = true
                                scope.launch { app.clubs.answer(inv, false).onFailure(::toast); busy = false }
                            }
                            AppButton(tr("Принять"), primary = true, modifier = Modifier.weight(1f), labeled = true) {
                                if (busy) return@AppButton
                                busy = true
                                scope.launch {
                                    app.clubs.answer(inv, true).onSuccess { app.clubs.link(inv.id, book.id) }.onFailure(::toast)
                                    busy = false
                                }
                            }
                        }
                    }
                    1 -> {
                        TabbedFrame(tr("Как это работает"), icon = AppIcons.People) {
                            Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                ClubFeature(AppIcons.Percent, tr("Видно, кто где читает"))
                                ClubFeature(AppIcons.Note, tr("Заметки друзей — прямо на полях"))
                                ClubFeature(AppIcons.Heart, tr("Реакции и ответы на заметки"))
                                ClubFeature(AppIcons.Lock, tr("Без спойлеров дальше твоего места"))
                            }
                        }
                        val account by app.account.state.collectAsStateWithLifecycle()
                        val owned = clubs.count { it.owner == me }
                        if (!account.audioCloud && owned >= 2) {
                            HintNote(tr("Бесплатно можно вести 2 клуба одновременно — у тебя уже {0}. С «Облако+» клубов сколько угодно, а вступать в клубы друзей можно всегда.", owned), AppIcons.Lock)
                            val closeAll = LocalSheetCloseAll.current
                            AppButton(tr("Выбрать тариф"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Sheet) {
                                SettingsNav.account = true
                                closeAll?.invoke()
                            }
                        } else AppButton(tr("Создать клуб"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true) {
                            if (busy) return@AppButton
                            busy = true
                            scope.launch {
                                app.clubs.create(book).onSuccess { inviting = true }.onFailure(::toast)
                                busy = false
                            }
                        }
                    }
                    else -> club?.let { cl ->
                        val st = state?.takeIf { it.club.id == cl.id }
                        TabbedFrame(tr("Клуб"), icon = AppIcons.People) {
                            Column(Modifier.padding(vertical = 10.dp)) {
                                MemberStack(cl, me, open = members, onToggle = { members = !members; if (members) opens++ }, onInvite = { inviting = true })
                                Unfold(members) {
                                    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val sorted = cl.members.sortedByDescending { it.p }
                                        AnimatedItems(sorted, key = { it.login }) { m ->
                                            Box {
                                            MemberRow(m, owner = m.login == cl.owner, mine = m.login == me, canKick = cl.owner == me && m.login != me) {
                                                scope.launch { app.clubs.kick(cl, m.login).onFailure(::toast) }
                                            }
                                            }
                                        }
                                        AnimatedItems(cl.invites, key = { "i:$it" }) { login ->
                                            PendingRow(login) { scope.launch { app.clubs.cancel(cl, login).onFailure(::toast) } }
                                        }
                                    }
                                }
                            }
                        }
                        TabbedFrame(tr("Лента клуба"), icon = AppIcons.Note) {
                            Box(Modifier.padding(vertical = 10.dp)) {
                                ClubFeed(cl, st, me)
                            }
                        }
                        DeleteRow(tr("Выйти из клуба")) { scope.launch { app.clubs.leave(cl).onFailure(::toast) } }
                    }
                }
            }
        }
    }
    if (inviting) {
        TextInputSheet(tr("Пригласить друга"), "", tr("Логин друга"), onDismiss = { inviting = false }, icon = AppIcons.People, maxLength = 32, action = tr("Пригласить")) { login ->
            val cl = app.clubs.clubFor(book)
            if (cl != null && login.isNotBlank()) scope.launch {
                app.clubs.invite(cl, login)
                    .onSuccess { Toast.makeText(context, tr("Приглашение отправлено"), Toast.LENGTH_SHORT).show() }
                    .onFailure(::toast)
            }
        }
    }
}

@Composable
private fun ClubFeature(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingIcon(icon, 30.dp)
        Text(text, color = AppColors.Text, fontSize = 14.sp, maxLines = 2)
    }
}

@Composable
private fun MemberRow(m: Clubs.Member, owner: Boolean, mine: Boolean, canKick: Boolean, onKick: () -> Unit) {
    val now = remember { System.currentTimeMillis() }
    val live = m.at > 0 && now - m.at < 5 * 60_000
    Row(
        Modifier.fillMaxWidth().fieldSurface(appCorner(14)).padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box {
            ClubAvatar(m.login, 38.dp)
            if (live) Box(Modifier.align(Alignment.BottomEnd).size(11.dp).clip(CircleShape).background(Color(0xFF3FBF6F)).border(2.dp, AppColors.Panel, CircleShape))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(com.flerty.wikiflerty.sync.Names.of(m.login), color = AppColors.Text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                SupportMark(m.login)
                if (mine) Tag(tr("ты"))
                if (owner) Icon(AppIcons.StarFilled, tr("Создатель клуба"), tint = StarYellow, modifier = Modifier.size(13.dp))
            }
            Text(
                if (m.at == 0L) tr("Ещё не начал(а)") else m.chTitle.ifBlank { tr("Читает") },
                color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Box(Modifier.fillMaxWidth().height(4.dp).clip(appCorner(2)).background(AppColors.Line)) {
                Box(Modifier.fillMaxWidth(animatedShare(m.p.toFloat().coerceIn(0f, 1f))).height(4.dp).clip(appCorner(2)).background(clubColor(m.login)))
            }
        }
        Text("${(m.p * 100).roundToInt()}%", color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (canKick) {
            Box(Modifier.size(32.dp).liveClick(CircleShape, sound = FeedbackSound.Trash, pressedScale = 0.88f, onClick = onKick), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Close, tr("Убрать"), tint = AppColors.Faint, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun Tag(text: String) {
    Box(Modifier.clip(appCorner(7)).background(AppColors.AccentSoft).padding(horizontal = 6.dp, vertical = 1.dp)) {
        Text(text, color = AppColors.Accent, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun PendingRow(login: String, onCancel: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().border(1.dp, AppColors.PanelBorder, appCorner(14)).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.graphicsLayer { alpha = 0.55f }) { ClubAvatar(login, 32.dp) }
        Column(Modifier.weight(1f)) {
            Text(com.flerty.wikiflerty.sync.Names.of(login), color = AppColors.Text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tr("Ждём ответа"), color = AppColors.Faint, fontSize = 12.sp)
        }
        Box(Modifier.size(32.dp).liveClick(CircleShape, sound = FeedbackSound.Trash, pressedScale = 0.88f, onClick = onCancel), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Close, tr("Отменить"), tint = AppColors.Faint, modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
internal fun ClubInvites(onOpenBook: (Book) -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val account by app.account.state.collectAsStateWithLifecycle()
    val invites by app.clubs.invites.collectAsStateWithLifecycle()
    val clubs by app.clubs.clubs.collectAsStateWithLifecycle()
    val links by app.clubs.links.collectAsStateWithLifecycle()
    val books by app.library.books.collectAsStateWithLifecycle()
    var finding by remember { mutableStateOf<Clubs.Club?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var got by remember { mutableStateOf(0L) }
    LaunchedEffect(account.login) { if (account.login != null) app.clubs.refresh() }
    val waiting = remember(clubs, links, books) { app.clubs.waiting() }
    suspend fun fetch(cl: Clubs.Club) {
        if (cl.src.isBlank()) {
            finding = cl
            return
        }
        busy = cl.id
        got = 0L
        app.clubs.fetchBook(cl.id, cl.src, cl.title, cl.author) { got = it }
            .onSuccess { book ->
                app.feedback.play(FeedbackSound.Add)
                ClubNav.autoOpen = true
                onOpenBook(book)
            }
            .onFailure {
                Toast.makeText(context, tr("Не получилось скачать книгу клуба: {0}", it.message ?: ""), Toast.LENGTH_LONG).show()
                finding = cl
            }
        busy = null
    }
    Column {
        AnimatedItems(invites.take(2), key = { it.id }) { inv ->
            InviteBanner(inv, busy = busy == inv.id, onNo = { scope.launch { app.clubs.answer(inv, false) } }) {
                if (busy != null) return@InviteBanner
                busy = inv.id
                scope.launch {
                    app.clubs.answer(inv, true).onSuccess {
                        val book = app.clubs.bookFor(inv.id, inv.book, inv.title, inv.author)
                        val cl = app.clubs.clubs.value.firstOrNull { it.id == inv.id }
                        if (book != null) {
                            app.clubs.link(inv.id, book.id)
                            ClubNav.autoOpen = true
                            onOpenBook(book)
                        } else if (cl != null) {
                            fetch(cl)
                        }
                    }.onFailure { Toast.makeText(context, it.message ?: tr("Не получилось"), Toast.LENGTH_SHORT).show() }
                    busy = null
                }
            }
        }
        AnimatedItems(waiting.take(2), key = { "w:" + it.id }) { cl ->
            WaitingBanner(cl, busy = busy == cl.id, got = if (busy == cl.id) got else 0L) {
                if (busy == null) scope.launch { fetch(cl) }
            }
        }
    }
    finding?.let { cl -> ClubFindSheet(cl, onOpenBook) { finding = null } }
}

@Composable
private fun InviteBanner(inv: Clubs.Invite, busy: Boolean, onNo: () -> Unit, onYes: () -> Unit) {
    val shape = appCorner(18)
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp).fieldSurface(shape)
            .border(1.dp, AppColors.Accent.copy(alpha = 0.3f), shape).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        ClubAvatar(inv.from, 36.dp)
        Column(Modifier.weight(1f)) {
            Text(tr("{0} зовёт читать вместе", com.flerty.wikiflerty.sync.Names.of(inv.from)), color = AppColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(inv.title, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.size(36.dp).liveClick(CircleShape, sound = FeedbackSound.Close, pressedScale = 0.88f, enabled = !busy, onClick = onNo).border(1.dp, AppColors.PanelBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Close, tr("Отказаться"), tint = AppColors.Muted, modifier = Modifier.size(15.dp)) }
        Box(
            Modifier.size(36.dp).liveClick(CircleShape, sound = FeedbackSound.Check, pressedScale = 0.88f, onClick = onYes).background(AppColors.Accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(busy, transitionSpec = { fadeIn(Motion.tween(180)) togetherWith fadeOut(Motion.tween(120)) }, label = "invite-busy") { b ->
                if (b) KitSpinner(Modifier.size(16.dp), color = accentContent) else Icon(AppIcons.Check, tr("Принять"), tint = accentContent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun WaitingBanner(cl: Clubs.Club, busy: Boolean, got: Long, onFind: () -> Unit) {
    val shape = appCorner(18)
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp).liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, enabled = !busy, onClick = onFind)
            .fieldSurface(shape).border(1.dp, AppColors.Accent.copy(alpha = 0.3f), shape).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        SettingIcon(AppIcons.People, 36.dp)
        Column(Modifier.weight(1f)) {
            Text(
                if (busy) tr("Скачиваю книгу клуба…") else tr("Клуб ждёт книгу"),
                color = AppColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            Text(cl.title, color = AppColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        AnimatedContent(busy, transitionSpec = { fadeIn(Motion.tween(180)) togetherWith fadeOut(Motion.tween(120)) }, label = "wait-busy") { b ->
            if (b) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (got > 0) Text(String.format(com.flerty.wikiflerty.Lang.locale, "%.1f MB", got / 1_048_576f), color = AppColors.Faint, fontSize = 12.sp)
                    KitSpinner(Modifier.size(18.dp))
                }
            } else {
                ActionPill(if (cl.src.isNotBlank()) tr("Скачать") else tr("Найти"), if (cl.src.isNotBlank()) AppIcons.Download else AppIcons.Search, onFind)
            }
        }
    }
}

@Composable
private fun MemberStack(cl: Clubs.Club, me: String?, open: Boolean, onToggle: () -> Unit, onInvite: () -> Unit) {
    val shape = appCorner(14)
    Row(
        Modifier.fillMaxWidth().clip(shape).liveClick(shape, sound = if (open) FeedbackSound.Collapse else FeedbackSound.Expand, pressedScale = 0.98f, onClick = onToggle).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val list = cl.members.sortedByDescending { it.p }
        list.forEachIndexed { i, m ->
            Box(Modifier.offset(x = (-8 * i).dp).riseIn(m.login, i)) {
                Box {
                    ClubAvatar(m.login, 36.dp, ring = m.login == me)
                    val live = m.at > 0 && System.currentTimeMillis() - m.at < 5 * 60_000
                    if (live) Box(Modifier.align(Alignment.BottomEnd).size(10.dp).clip(CircleShape).background(Color(0xFF3FBF6F)).border(2.dp, AppColors.Panel, CircleShape))
                }
            }
        }
        if (list.size + cl.invites.size < 5) {
            Box(
                Modifier.offset(x = (-8 * list.size).dp).size(36.dp).clip(appCorner(11)).liveClick(appCorner(11), sound = FeedbackSound.Add, pressedScale = 0.9f, onClick = onInvite)
                    .background(AppColors.Line).border(1.dp, AppColors.PanelBorder, appCorner(11)),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Plus, tr("Пригласить по логину"), tint = AppColors.Muted, modifier = Modifier.size(16.dp)) }
        }
        Text(
            tr("{0} из 5 читают", list.size),
            color = AppColors.Muted, fontSize = 14.sp, maxLines = 1,
            modifier = Modifier.weight(1f).offset(x = (-8 * list.size + 4).dp).padding(start = 8.dp),
        )
        val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 90f else 0f, Motion.tween(220), label = "stack-chev")
        Icon(AppIcons.Chevron, null, tint = AppColors.Faint, modifier = Modifier.size(15.dp).graphicsLayer { rotationZ = turn })
    }
}

private sealed interface FeedItem {
    val at: Long
    data class Ev(val e: Clubs.Event) : FeedItem { override val at get() = e.at }
    data class Nt(val n: Clubs.Note) : FeedItem { override val at get() = n.at }
}

private fun feedAgo(at: Long): String {
    val m = ((System.currentTimeMillis() - at) / 60_000L).coerceAtLeast(0)
    return when {
        m < 1 -> tr("сейчас")
        m < 60 -> tr("{0} мин назад", m)
        m < 24 * 60 -> tr("{0} ч назад", m / 60)
        else -> tr("{0} дн. назад", m / (24 * 60))
    }
}

@Composable
private fun ClubFeed(cl: Clubs.Club, st: Clubs.BookState?, me: String?) {
    if (st == null) {
        Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) { KitSpinner(Modifier.size(20.dp)) }
        return
    }
    var limit by remember(cl.id) { androidx.compose.runtime.mutableIntStateOf(30) }
    val all = remember(st) {
        (st.events.filter { it.kind == "chapter" || it.kind == "join" }.map { FeedItem.Ev(it) } + st.notes.map { FeedItem.Nt(it) })
            .sortedByDescending { it.at }
    }
    val items = remember(all, limit) { all.take(limit) }
    val ahead = st.hiddenEvents + st.locked.sumOf { it.count }
    if (items.isEmpty() && ahead == 0) {
        HintNote(tr("Здесь появятся главы и заметки участников"), AppIcons.Note)
        return
    }
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Box(Modifier.width(2.dp).fillMaxHeight().clip(appCorner(1)).background(AppColors.Line))
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items.forEachIndexed { index, item ->
                Box(Modifier.riseIn(item.at.toString() + item.hashCode(), index)) {
                when (item) {
                    is FeedItem.Ev -> FeedLine(item.e.from, me, when (item.e.kind) {
                        "join" -> tr("присоединился(ась) к клубу")
                        else -> if (item.e.title.isNotBlank()) tr("дочитал(а) главу «{0}»", item.e.title) else tr("дочитал(а) главу")
                    }, item.at)
                    is FeedItem.Nt -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FeedLine(item.n.from, me, tr("оставил(а) заметку"), item.at)
                        FeedNote(item.n) { ClubNav.openNote = cl to item.n }
                    }
                }
                }
            }
            if (all.size > limit) {
                val shape = appCorner(12)
                Row(
                    Modifier.fillMaxWidth().height(40.dp).liveClick(shape, sound = FeedbackSound.More, pressedScale = 0.97f) { limit += 30 }.fieldSurface(shape),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(AppIcons.Clock, null, tint = AppColors.Accent, modifier = Modifier.size(14.dp))
                    Text(tr("Показать раньше · {0}", all.size - limit), color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
            if (ahead > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(AppIcons.Lock, null, tint = AppColors.Faint, modifier = Modifier.size(14.dp))
                    Text(
                        com.flerty.wikiflerty.Lang.plural(ahead, tr("ещё {0} событие после твоего места", ahead), tr("ещё {0} события после твоего места", ahead), tr("ещё {0} событий после твоего места", ahead)),
                        color = AppColors.Faint, fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedLine(login: String, me: String?, text: String, at: Long) {
    Column {
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                pushStyle(androidx.compose.ui.text.SpanStyle(color = clubColor(login), fontWeight = FontWeight.SemiBold))
                append(if (login == me) tr("ты") else com.flerty.wikiflerty.sync.Names.of(login))
                pop()
                append(" ")
                append(text)
            },
            color = AppColors.Text, fontSize = 14.sp, lineHeight = 19.sp,
        )
        Text(feedAgo(at), color = AppColors.Faint, fontSize = 11.5.sp)
    }
}

@Composable
private fun FeedNote(n: Clubs.Note, onOpen: () -> Unit) {
    val shape = appCorner(12)
    var open by remember(n.id) { mutableStateOf(false) }
    var long by remember(n.id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(shape).liveClick(shape, sound = FeedbackSound.Read, pressedScale = 0.98f, onClick = onOpen).background(AppColors.Line.copy(alpha = 0.22f)).border(1.dp, AppColors.PanelBorder, shape).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (n.excerpt.isNotBlank()) {
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(3.dp).fillMaxHeight().clip(appCorner(2)).background(clubColor(n.from)))
                Text(
                    "«" + n.excerpt.trim() + "»",
                    color = AppColors.Text.copy(alpha = 0.85f), fontSize = 13.5.sp, lineHeight = 19.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                    maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                    onTextLayout = { if (it.hasVisualOverflow) long = true },
                )
            }
        }
        if (n.text.isNotBlank()) {
            ExpandingText(
                n.text, expanded = open, lines = 4, color = AppColors.Text, fontSize = 13.5.sp, lineHeight = 19.sp,
                modifier = Modifier.fillMaxWidth(), onOverflow = { if (it) long = true },
            )
        }
        val reacts = n.reacts.values.sumOf { it.size }
        run {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (reacts > 0) Box(Modifier.countPop(reacts, listOf(AppColors.Accent, AppColors.AccentLight))) { FeedPill(AppIcons.Heart, reacts) }
                if (n.replies.isNotEmpty()) Box(Modifier.countPop(n.replies.size, listOf(AppColors.Accent, AppColors.AccentLight))) { FeedPill(AppIcons.Chat, n.replies.size) }
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.clip(CircleShape).liveClick(CircleShape, sound = FeedbackSound.Go, pressedScale = 0.94f, onClick = onOpen).padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(tr("к тексту"), color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Icon(AppIcons.Chevron, null, tint = AppColors.Accent, modifier = Modifier.size(13.dp))
                }
                if (long || open) {
                    Row(
                        Modifier.clip(CircleShape)
                            .liveClick(CircleShape, sound = if (open) FeedbackSound.Collapse else FeedbackSound.Expand) { open = !open }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AnimatedContent(open, transitionSpec = { fadeIn(Motion.tween(220)) togetherWith fadeOut(Motion.tween(160)) }, label = "feed-more") { o ->
                            Text(if (o) tr("Свернуть") else tr("Развернуть"), color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        val turn by androidx.compose.animation.core.animateFloatAsState(if (open) -90f else 90f, Motion.tween(240), label = "feed-turn")
                        Icon(AppIcons.Chevron, null, tint = AppColors.Accent, modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = turn })
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedPill(icon: androidx.compose.ui.graphics.vector.ImageVector, count: Int) {
    Row(
        Modifier.border(1.dp, AppColors.PanelBorder, appCorner(10)).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(13.dp))
        Text("$count", color = AppColors.Text, fontSize = 12.sp)
    }
}

@Composable
fun SupportMark(login: String, size: Dp = 12.dp) {
    val app = LocalContext.current.applicationContext as App
    val list by app.community.supporters.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { app.community.loadSupporters() }
    if (login in list) Icon(AppIcons.HeartFilled, tr("Поддерживает WikiFlerty"), tint = AppColors.Accent, modifier = Modifier.size(size))
}

@Composable
private fun ClubMeMark() {
    Box(
        Modifier.size(22.dp).background(AppColors.Accent, CircleShape).border(2.dp, AppColors.Field, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(tr("Я"), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun ClubSeat() {
    val line = AppColors.Faint
    val field = AppColors.Field
    androidx.compose.foundation.Canvas(Modifier.size(14.dp)) {
        drawCircle(field)
        drawCircle(
            line,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 1.5.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx())),
            ),
        )
    }
}
