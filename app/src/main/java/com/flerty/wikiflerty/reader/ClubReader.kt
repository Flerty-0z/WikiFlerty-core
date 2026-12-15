package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.ui.riseIn
import com.flerty.wikiflerty.ui.countPop
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.sync.Clubs
import com.flerty.wikiflerty.tr
import com.flerty.wikiflerty.ui.AppColors
import com.flerty.wikiflerty.ui.AppIcons
import com.flerty.wikiflerty.ui.ClubAvatar
import com.flerty.wikiflerty.ui.FeedbackSound
import com.flerty.wikiflerty.ui.Motion
import com.flerty.wikiflerty.ui.appCorner
import com.flerty.wikiflerty.ui.clubColor
import com.flerty.wikiflerty.ui.fieldSurface
import com.flerty.wikiflerty.ui.liveClick
import com.flerty.wikiflerty.ui.sheetReveal
import kotlinx.coroutines.launch

internal object ClubReaderNav {
    var club by mutableStateOf<Clubs.Club?>(null)
    var note by mutableStateOf<Long?>(null)
    var nextHidden = false
    var go: ((Clubs.Note) -> Unit)? = null
    var show: ((Long) -> Unit)? = null
}

@Composable
internal fun ToTextLink(onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).liveClick(CircleShape, sound = FeedbackSound.Go, pressedScale = 0.94f, onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(tr("к тексту"), color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Icon(AppIcons.Chevron, null, tint = AppColors.Accent, modifier = Modifier.size(13.dp))
    }
}

@Composable
internal fun NotesWithClub(notes: List<com.flerty.wikiflerty.data.Note>, onOpen: (com.flerty.wikiflerty.data.Note) -> Unit, onEdit: (com.flerty.wikiflerty.data.Note) -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val club = ClubReaderNav.club
    val st by app.clubs.open.collectAsStateWithLifecycle()
    val me = app.clubs.me
    val state = st?.takeIf { club != null && it.club.id == club.id }
    val theirs = remember(state, me) { state?.notes?.filter { it.from != me }?.sortedBy { it.p }.orEmpty() }
    if (club == null || state == null) {
        BookNotesList(notes = notes, onOpen = onOpen, onEdit = onEdit)
        return
    }
    var tab by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.flerty.wikiflerty.ui.SettingSegmented(null, listOf(tr("Мои · {0}", notes.size), tr("Клуб · {0}", theirs.size)), tab) { tab = it }
        androidx.compose.animation.AnimatedContent(
            tab,
            transitionSpec = { androidx.compose.animation.fadeIn(Motion.tween(220)) togetherWith androidx.compose.animation.fadeOut(Motion.tween(140)) },
            label = "notes-club",
        ) { t ->
            if (t == 0) {
                BookNotesList(notes = notes, onOpen = onOpen, onEdit = onEdit)
            } else {
                val ahead = state.locked.sumOf { it.count }
                androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (theirs.isEmpty()) item(key = "none") {
                        Text(tr("Участники пока не оставили заметок до твоего места"), color = AppColors.Faint, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
                    }
                    items(theirs.size, key = { theirs[it].id }) { i -> ClubNoteCard(theirs[i]) }
                    if (ahead > 0) item(key = "ahead") {
                        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(AppIcons.Lock, null, tint = AppColors.Faint, modifier = Modifier.size(14.dp))
                            Text(tr("ещё {0} — дальше по тексту", ahead), color = AppColors.Faint, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClubNoteCard(n: Clubs.Note) {
    val shape = appCorner(14)
    val tint = clubColor(n.from)
    Column(
        Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f) { ClubReaderNav.show?.invoke(n.id) }
            .fieldSurface(shape)
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClubAvatar(n.from, 24.dp)
            Text(com.flerty.wikiflerty.sync.Names.of(n.from), color = tint, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(ago(n.at), color = AppColors.Faint, fontSize = 11.5.sp, maxLines = 1, modifier = Modifier.padding(end = 6.dp))
        }
        var open by remember(n.id) { mutableStateOf(false) }
        var long by remember(n.id) { mutableStateOf(false) }
        if (n.excerpt.isNotBlank()) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(3.dp).fillMaxHeight().clip(appCorner(2)).background(tint))
                com.flerty.wikiflerty.ui.ExpandingText(
                    "«" + n.excerpt.trim() + "»", expanded = open, lines = 3, color = AppColors.Text.copy(alpha = 0.85f), fontSize = 14.sp, lineHeight = 20.sp,
                    modifier = Modifier.weight(1f).padding(end = 6.dp), onOverflow = { if (it) long = true }, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                )
            }
        }
        if (n.text.isNotBlank()) {
            com.flerty.wikiflerty.ui.ExpandingText(
                n.text, expanded = open, lines = 3, color = AppColors.Text, fontSize = 14.sp, lineHeight = 20.sp,
                modifier = Modifier.fillMaxWidth().padding(end = 6.dp), onOverflow = { if (it) long = true },
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            long,
            enter = androidx.compose.animation.fadeIn(Motion.tween(200)) + androidx.compose.animation.expandVertically(Motion.tween(300)),
            exit = androidx.compose.animation.fadeOut(Motion.tween(140)) + androidx.compose.animation.shrinkVertically(Motion.tween(260)),
        ) { com.flerty.wikiflerty.ui.FoldToggle(open) { open = !open } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val reacts = n.reacts.values.sumOf { it.size }
            if (reacts > 0) Text("♥ $reacts", color = AppColors.Muted, fontSize = 12.sp)
            if (n.replies.isNotEmpty()) Text("💬 ${n.replies.size}", color = AppColors.Muted, fontSize = 12.sp)
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            ToTextLink { ClubReaderNav.go?.invoke(n) }
        }
    }
}

private val ClubReactions: List<Pair<String, Pair<ImageVector, Color>>> = listOf(
    "heart" to (AppIcons.Heart to Color(0xFFE88A9A)),
    "flame" to (AppIcons.Fire to Color(0xFFE8A458)),
    "thumb" to (AppIcons.Thumb to Color(0xFFE0B04A)),
    "smile" to (AppIcons.Smile to Color(0xFFB9C46A)),
    "mark" to (AppIcons.Bookmark to Color(0xFF8FB4E0)),
)

@Composable
internal fun ClubMarks(modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as App
    val st by app.clubs.open.collectAsStateWithLifecycle()
    val me = app.clubs.me
    val others = st?.club?.members.orEmpty().filter { it.login != me && it.at > 0 }
    if (others.isEmpty()) return
    BoxWithConstraints(modifier) {
        val w = maxWidth
        others.forEach { m ->
            androidx.compose.runtime.key(m.login) {
            val x by androidx.compose.animation.core.animateDpAsState((w - 14.dp) * m.p.toFloat().coerceIn(0f, 1f), Motion.tween(700), label = "club-mark")
            Box(
                Modifier.offset(x = x, y = (-9).dp).countPop((m.p * 1000).toInt(), listOf(clubColor(m.login)), sparks = 6, reach = 1.2f).size(14.dp).clip(CircleShape)
                    .background(clubColor(m.login))
                    .border(1.5.dp, AppColors.Panel, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text(com.flerty.wikiflerty.sync.Names.of(m.login).take(1).uppercase(), color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
    }
}

@Composable
internal fun ClubNoteToggle(noteId: String?) {
    val app = LocalContext.current.applicationContext as App
    val club = ClubReaderNav.club ?: return
    val hidden by app.clubs.hidden.collectAsStateWithLifecycle()
    var fresh by remember { mutableStateOf(!ClubReaderNav.nextHidden) }
    val visible = if (noteId != null) noteId !in hidden else fresh
    SwitchRow(tr("Видно клубу"), visible, icon = AppIcons.People) { v ->
        if (noteId != null) app.clubs.setHidden(noteId, !v) else {
            fresh = v
            ClubReaderNav.nextHidden = !v
        }
    }
}

private fun ago(at: Long): String {
    val m = ((System.currentTimeMillis() - at) / 60_000).coerceAtLeast(0)
    return when {
        m < 1 -> tr("сейчас")
        m < 60 -> tr("{0} мин", m)
        m < 60 * 24 -> tr("{0} ч", m / 60)
        else -> tr("{0} дн", m / 60 / 24)
    }
}

@Composable
internal fun ClubNotePage() {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val st by app.clubs.open.collectAsStateWithLifecycle()
    val note = st?.notes?.firstOrNull { it.id == ClubReaderNav.note }
    val club = st?.club
    val me = app.clubs.me
    var replying by remember { mutableStateOf(false) }
    if (note == null || club == null) {
        Text(tr("Заметка удалена"), color = AppColors.Faint, fontSize = 14.sp, modifier = Modifier.padding(vertical = 24.dp))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ClubAvatar(note.from, 40.dp)
            Column(Modifier.weight(1f)) {
                Text(com.flerty.wikiflerty.sync.Names.of(note.from), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(ago(note.at), color = AppColors.Faint, fontSize = 12.sp)
            }
        }
        if (note.excerpt.isNotBlank()) {
            var open by remember(note.id) { mutableStateOf(false) }
            var long by remember(note.id) { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().clip(appCorner(2)).background(clubColor(note.from)))
                    com.flerty.wikiflerty.ui.ExpandingText(
                        note.excerpt, expanded = open, lines = 3, color = AppColors.Text.copy(alpha = 0.85f), fontSize = 14.5.sp, lineHeight = 21.sp,
                        modifier = Modifier.weight(1f), onOverflow = { if (it) long = true },
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (long || open) {
                    Row(
                        Modifier.padding(start = 9.dp).clip(CircleShape)
                            .liveClick(CircleShape, sound = if (open) FeedbackSound.Collapse else FeedbackSound.Expand) { open = !open }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        androidx.compose.animation.AnimatedContent(
                            open,
                            transitionSpec = { androidx.compose.animation.fadeIn(Motion.tween(220)) togetherWith androidx.compose.animation.fadeOut(Motion.tween(160)) },
                            label = "club-note-more",
                        ) { o -> Text(if (o) tr("Свернуть") else tr("Развернуть"), color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                        val turn by androidx.compose.animation.core.animateFloatAsState(if (open) -90f else 90f, Motion.tween(240), label = "club-note-turn")
                        Icon(AppIcons.Chevron, null, tint = AppColors.Accent, modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = turn })
                    }
                }
                Spacer(Modifier.weight(1f))
                if (note.loc.isNotBlank()) ToTextLink { ClubReaderNav.go?.invoke(note) }
                }
            }
        }
        if (note.text.isNotBlank()) {
            com.flerty.wikiflerty.ui.FoldText(note.text, AppColors.Text, 15.sp, 22.sp, Modifier.fillMaxWidth().sheetReveal().fieldSurface(appCorner(16)).padding(14.dp))
        }
        if (note.loc.isNotBlank() && note.excerpt.isBlank()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { ToTextLink { ClubReaderNav.go?.invoke(note) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClubReactions.forEach { (kind, pair) ->
                val who = note.reacts[kind].orEmpty()
                val mine = me != null && me in who
                val shape = appCorner(14)
                val bg by androidx.compose.animation.animateColorAsState(if (mine) pair.second.copy(alpha = 0.22f) else AppColors.Line.copy(alpha = 0.4f), Motion.tween(220), label = "react-bg")
                val edge by androidx.compose.animation.animateColorAsState(if (mine) pair.second.copy(alpha = 0.6f) else AppColors.PanelBorder, Motion.tween(220), label = "react-edge")
                Row(
                    Modifier.height(38.dp).widthIn(min = 44.dp)
                        .countPop(who.size, listOf(pair.second, AppColors.Accent))
                        .liveClick(shape, sound = FeedbackSound.React, pressedScale = 0.88f) { scope.launch { app.clubs.react(club, note, kind) } }
                        .background(bg, shape)
                        .border(1.dp, edge, shape)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(pair.first, null, tint = pair.second, modifier = Modifier.size(16.dp))
                    if (who.isNotEmpty()) Text(who.size.toString(), color = AppColors.Text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (note.replies.isNotEmpty()) {
            Text(tr("Ответы · {0}", note.replies.size), color = AppColors.Faint, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                note.replies.forEachIndexed { i, r ->
                    Row(Modifier.riseIn(r.id, i), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ClubAvatar(r.from, 30.dp)
                        Column(
                            Modifier.weight(1f, fill = false)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 14.dp))
                                .background(AppColors.Line.copy(alpha = 0.45f))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(r.text, color = AppColors.Text, fontSize = 14.sp, lineHeight = 20.sp)
                            Text(com.flerty.wikiflerty.sync.Names.of(r.from) + " · " + ago(r.at), color = AppColors.Faint, fontSize = 11.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Row(
            Modifier.padding(top = 4.dp).fillMaxWidth().height(48.dp).clip(CircleShape)
                .liveClick(CircleShape, sound = FeedbackSound.Open, pressedScale = 0.98f) { replying = true }
                .background(AppColors.Line.copy(alpha = 0.35f))
                .border(1.dp, AppColors.PanelBorder, CircleShape)
                .padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tr("Ответить…"), color = AppColors.Faint, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f))
            Box(Modifier.size(36.dp).clip(CircleShape).background(AppColors.Accent), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Send, null, tint = AppColors.OnAccent, modifier = Modifier.size(16.dp))
            }
        }
    }
    if (replying) {
        com.flerty.wikiflerty.ui.TextInputSheet(tr("Ответ"), "", tr("Твой ответ…"), onDismiss = { replying = false }, icon = AppIcons.Reply, maxLength = 1000, multiline = true, action = tr("Отправить")) { text ->
            if (text.isNotBlank()) scope.launch {
                app.clubs.reply(club, note, text.trim()).onFailure {
                    android.widget.Toast.makeText(context, it.message ?: tr("Не получилось"), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
