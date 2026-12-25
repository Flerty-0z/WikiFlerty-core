package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.tr
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.BookCharacter
import com.flerty.wikiflerty.data.CharacterRole
import com.flerty.wikiflerty.ui.ActionLabel
import com.flerty.wikiflerty.ui.ActionButton
import androidx.compose.ui.focus.focusRequester
import com.flerty.wikiflerty.ui.AppColors
import com.flerty.wikiflerty.ui.AppIcons
import com.flerty.wikiflerty.ui.AppSheet
import com.flerty.wikiflerty.ui.ConfirmSheet
import com.flerty.wikiflerty.ui.FeedbackSound
import com.flerty.wikiflerty.ui.FitText
import com.flerty.wikiflerty.ui.HintNote
import com.flerty.wikiflerty.ui.KitSpinner
import com.flerty.wikiflerty.ui.Motion
import com.flerty.wikiflerty.ui.SmallCover
import com.flerty.wikiflerty.ui.TabbedFrame
import com.flerty.wikiflerty.ui.TextInputSheet
import com.flerty.wikiflerty.ui.accentContent
import com.flerty.wikiflerty.ui.accentHighlight
import com.flerty.wikiflerty.ui.appCorner
import com.flerty.wikiflerty.ui.fieldSurface
import com.flerty.wikiflerty.ui.liveClick
import com.flerty.wikiflerty.ui.sheetClose
import com.flerty.wikiflerty.ui.sheetReveal
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

fun roleIcon(role: String): ImageVector = when (CharacterRole.of(role) ?: CharacterRole.entries.firstOrNull { it.title.equals(role, true) }) {
    CharacterRole.Main -> AppIcons.StarFilled
    CharacterRole.Love -> AppIcons.HeartFilled
    CharacterRole.Villain -> AppIcons.Fire
    CharacterRole.Support -> AppIcons.Person
    else -> AppIcons.Person
}

@Composable
internal fun PersonAvatar(person: BookCharacter, size: Dp, modifier: Modifier = Modifier, height: Dp = size, shape: androidx.compose.ui.graphics.Shape = CircleShape) {
    val app = LocalContext.current.applicationContext as App
    val image by produceState<ImageBitmap?>(null, person.id, person.avatarAt) {
        value = withContext(Dispatchers.IO) {
            val file = app.characters.avatar(person.id)
            if (file.exists()) runCatching { android.graphics.BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull() else null
        }
    }
    Box(
        modifier
            .size(size, height)
            .clip(shape)
            .background(Brush.linearGradient(listOf(AppColors.Accent.copy(alpha = 0.32f), AppColors.Accent.copy(alpha = 0.12f))))
            .border(1.5.dp, AppColors.Accent.copy(alpha = 0.45f), shape),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = image
        if (bmp != null) {
            Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                person.name.trim().take(1).uppercase(),
                color = AppColors.Accent,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun RoleBadge(role: String, modifier: Modifier = Modifier) {
    if (role.isBlank()) return
    Row(
        modifier.clip(appCorner(9)).background(AppColors.AccentSoft).padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(roleIcon(role), null, tint = AppColors.Accent, modifier = Modifier.size(11.dp))
        Text(CharacterRole.title(role), color = AppColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RoleChip(title: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val shape = appCorner(13)
    val on by androidx.compose.animation.core.animateFloatAsState(if (selected) 1f else 0f, Motion.tween(240), label = "role-chip")
    val tint by androidx.compose.animation.animateColorAsState(if (selected) accentContent else AppColors.Muted, Motion.fade(240), label = "role-chip-icon")
    val ink by androidx.compose.animation.animateColorAsState(if (selected) accentContent else AppColors.Text, Motion.fade(240), label = "role-chip-text")
    Box(
        Modifier
            .heightIn(min = 36.dp)
            .liveClick(shape, sound = FeedbackSound.Toggle, pressedScale = 0.94f, onClick = onClick)
            .fieldSurface(shape),
    ) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha = on }.accentHighlight(shape))
        Row(
            Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(14.dp))
            Text(title, color = ink, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun <T : Any> ChipLane(list: List<T>, key: (T) -> Any, state: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(), chip: @Composable (T) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(
        Modifier.fillMaxWidth().height(40.dp),
        state = state,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(list.size, key = { key(list[it]) }) { i ->
            Box(
                Modifier.animateItem(
                    fadeInSpec = androidx.compose.animation.core.tween(Motion.ms(240), Motion.ms(60)),
                    placementSpec = androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 420f),
                    fadeOutSpec = androidx.compose.animation.core.tween(Motion.ms(140)),
                ),
            ) { chip(list[i]) }
        }
    }
}

@Composable
private fun SmallAction(icon: ImageVector, description: String, sound: FeedbackSound = FeedbackSound.Toggle, active: Boolean = false, danger: Boolean = false, tint: Color? = null, onClick: () -> Unit) {
    val shape = appCorner(11)
    Box(
        Modifier
            .size(34.dp)
            .liveClick(shape, sound = sound, pressedScale = 0.86f, onClick = onClick)
            .then(if (active) Modifier.clip(shape).background(AppColors.AccentSoft) else Modifier)
            .border(1.dp, if (danger) AppColors.Bad.copy(alpha = 0.45f) else if (active) AppColors.Accent.copy(alpha = 0.4f) else AppColors.PanelBorder, shape),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = tint ?: if (danger) AppColors.Bad else if (active) AppColors.Accent else AppColors.Muted, modifier = Modifier.size(16.dp)) }
}

@Composable
private fun ProfileSection(title: String, icon: ImageVector, text: String, hint: String, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    TabbedFrame(title, icon = icon, trailing = trailing) {
        Box(
            Modifier
                .fillMaxWidth()
                .liveClick(appCorner(10), sound = FeedbackSound.Edit, pressedScale = 0.99f, onClick = onClick)
                .padding(vertical = 10.dp),
        ) {
            if (text.isBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(AppIcons.Pencil, null, tint = AppColors.Faint, modifier = Modifier.size(14.dp))
                    Text(hint, color = AppColors.Faint, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                Text(text, color = AppColors.Text, fontSize = 14.5.sp, lineHeight = 21.sp)
            }
        }
    }
}

private class ProfileField(val title: String, val hint: String, val value: String, val max: Int, val multiline: Boolean, val apply: (BookCharacter, String) -> BookCharacter)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PersonProfileSheet(
    person: BookCharacter,
    homeBookId: String,
    aiBusy: Boolean,
    aiError: String?,
    actions: PeopleActions,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit = {},
) {
    val app = LocalContext.current.applicationContext as App
    val books by app.library.books.collectAsStateWithLifecycle()
    var field by remember { mutableStateOf<ProfileField?>(null) }
    var fateShown by remember(person.id) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var quoteDrop by remember { mutableStateOf<String?>(null) }
    var flagging by remember { mutableStateOf(false) }
    val readerSettings by app.readerSettings.settings.collectAsStateWithLifecycle()
    var linking by remember { mutableStateOf(false) }
    var customRole by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? -> if (uri != null) actions.onAvatar(person.id, uri) }
    val hasAvatar = remember(person.id, person.avatarAt) { app.characters.avatar(person.id).exists() }
    val linked = remember(books, person.books) { person.books.mapNotNull { key -> books.firstOrNull { it.statsKey == key } } }
    val home = remember(books, person.bookId) { books.firstOrNull { it.id == person.bookId } }
    val people by app.characters.characters.collectAsStateWithLifecycle()
    var tab by remember(person.id) { mutableIntStateOf(0) }
    var rolesOpen by remember(person.id) { mutableStateOf(false) }
    var tieEdit by remember { mutableStateOf<Int?>(null) }
    var next by remember { mutableStateOf<String?>(null) }
    val circle = remember(people, person.id, person.bookId, person.books, home) {
        people.filter { o ->
            o.id != person.id && (o.bookId == person.bookId || (home != null && home.statsKey in o.books) || o.books.any { it in person.books })
        }
    }
    val ties = remember(person.ties, circle) { parseTies(person.ties, circle) }
    AppSheet({ val n = next; if (n != null) { next = null; onOpen(n) } else onDismiss() }) {
        val close = sheetClose(onDismiss)
        val openPerson: (String) -> Unit = { id -> next = id; close() }
        val editName = {
            field = ProfileField(tr("Имя"), tr("Имя персонажа"), person.name, 80, false) { c, v -> if (v.isBlank()) c else c.copy(name = v) }
        }
        val editNote = {
            field = ProfileField(tr("Кто это"), tr("Пара слов о персонаже"), person.note, 3000, true) { c, v -> c.copy(note = v) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction(AppIcons.Pencil, tr("Изменить имя"), FeedbackSound.Edit, onClick = editName)
            val aiShape = appCorner(11)
            Row(
                Modifier
                    .height(34.dp)
                    .liveClick(aiShape, sound = FeedbackSound.Open, pressedScale = 0.94f) { if (!aiBusy) actions.onAi(person.id) }
                    .accentHighlight(aiShape)
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnimatedContent(aiBusy, transitionSpec = { fadeIn(Motion.fade(200)) togetherWith fadeOut(Motion.fade(140)) }, label = "person-ai") { busy ->
                    if (busy) KitSpinner(Modifier.size(15.dp), accentContent) else Icon(AppIcons.Sparkle, null, tint = accentContent, modifier = Modifier.size(15.dp))
                }
                Text(tr("ИИ"), color = accentContent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            val flagTint by androidx.compose.animation.animateColorAsState(
                if (person.color != 0L) Color(person.color) else if (readerSettings.heroFlag != 0L) Color(readerSettings.heroFlag) else AppColors.Accent,
                Motion.fade(240),
                label = "person-flag",
            )
            SmallAction(AppIcons.Flag, tr("Цвет флажка"), FeedbackSound.Open, tint = flagTint) { flagging = true }
            SmallAction(AppIcons.Trash, tr("Удалить персонажа"), FeedbackSound.Trash, danger = true) { confirmDelete = true }
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(38.dp).liveClick(CircleShape, sound = FeedbackSound.Close, pressedScale = 0.88f, onClick = close),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Close, tr("Закрыть"), tint = AppColors.Muted, modifier = Modifier.size(18.dp)) }
        }
        Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val card = appCorner(16)
            Box(Modifier.padding(start = 2.dp, top = 4.dp, bottom = 4.dp).graphicsLayer { rotationZ = -2.5f }) {
                PersonAvatar(
                    person,
                    96.dp,
                    Modifier.liveClick(card, sound = FeedbackSound.Open, pressedScale = 0.95f) { pick.launch("image/*") },
                    height = 118.dp,
                    shape = card,
                )
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 6.dp, y = 6.dp)
                        .size(28.dp)
                        .liveClick(CircleShape, sound = if (hasAvatar) FeedbackSound.Trash else FeedbackSound.Open, pressedScale = 0.85f) {
                            if (hasAvatar) actions.onAvatar(person.id, null) else pick.launch("image/*")
                        }
                        .background(AppColors.Panel)
                        .border(1.dp, AppColors.PanelBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(if (hasAvatar) AppIcons.Close else AppIcons.Camera, if (hasAvatar) tr("Убрать фото") else tr("Выбрать фото"), tint = AppColors.Muted, modifier = Modifier.size(14.dp)) }
            }
            Column(Modifier.weight(1f).padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    person.name,
                    color = AppColors.Text,
                    fontSize = 22.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.liveClick(appCorner(10), sound = FeedbackSound.Edit, pressedScale = 0.98f, onClick = editName),
                )
                if (person.role.isNotBlank()) {
                    Text("@" + CharacterRole.title(person.role).lowercase().replace(' ', '_'), color = AppColors.Faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val pill = appCorner(12)
                Row(
                    Modifier
                        .padding(top = 2.dp)
                        .heightIn(min = 34.dp)
                        .liveClick(pill, sound = FeedbackSound.Toggle, pressedScale = 0.95f) { rolesOpen = !rolesOpen }
                        .then(if (person.role.isNotBlank()) Modifier.accentHighlight(pill) else Modifier.fieldSurface(pill))
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val on = person.role.isNotBlank()
                    Icon(if (on) roleIcon(person.role) else AppIcons.Plus, null, tint = if (on) accentContent else AppColors.Muted, modifier = Modifier.size(14.dp))
                    Text(if (on) CharacterRole.title(person.role) else tr("Роль"), color = if (on) accentContent else AppColors.Text, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        com.flerty.wikiflerty.ui.Gate(rolesOpen) {
            val current = CharacterRole.title(person.role)
            val roles = remember(people, person.role) {
                (listOf(person.role) + people.map { it.role } + CharacterRole.entries.map { it.title }).filter { it.isNotBlank() }.map { CharacterRole.title(it) }.distinct().take(30)
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp).horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RoleChip(tr("Своя"), AppIcons.Plus, false) { customRole = true }
                roles.forEach { r ->
                    val on = person.role.isNotBlank() && current == r
                    RoleChip(r, roleIcon(r), on) {
                        actions.onUpdate(person.copy(role = if (on) "" else r))
                        rolesOpen = false
                    }
                }
            }
        }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stamp(person.quotes.size, tr("цитаты"), Modifier.weight(1f)) { tab = 2 }
            Stamp(ties.size, tr("связи"), Modifier.weight(1f)) { tab = 1 }
            Stamp(linked.size + 1, tr("книги"), Modifier.weight(1f)) { tab = 0 }
        }
        com.flerty.wikiflerty.ui.AppearValue(aiError) { HintNote(it, AppIcons.Alert) }
        DossierTabs(listOf(tr("О нём"), tr("Связи"), tr("Цитаты")), tab) { tab = it }
        AnimatedContent(
            tab,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (fadeIn(Motion.fade(220)) + androidx.compose.animation.slideInHorizontally(Motion.tween(300)) { it / 6 * dir }) togetherWith
                    (fadeOut(Motion.fade(140)) + androidx.compose.animation.slideOutHorizontally(Motion.tween(260)) { -it / 6 * dir }) using
                    androidx.compose.animation.SizeTransform(clip = false) { _, _ -> Motion.tween(300) }
            },
            label = "person-tab",
        ) { page ->
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (page) {
                    0 -> {
                        DossierSection(tr("Кто это")) { EditableText(person.note, tr("Пара слов о персонаже"), editNote) }
                        DossierSection(tr("Другие имена")) {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                RoleChip(tr("Добавить"), AppIcons.Plus, false) {
                                    field = ProfileField(tr("Другое имя"), tr("Прозвище, титул или должность"), "", 60, false) { c, v ->
                                        val n = v.trim()
                                        if (n.isEmpty() || c.knownAs(n)) c else c.copy(aliases = c.aliases + n)
                                    }
                                }
                                person.aliases.forEachIndexed { i, a ->
                                    RoleChip(a, AppIcons.Person, false) {
                                        field = ProfileField(tr("Другое имя"), tr("Оставь пустым, чтобы убрать"), a, 60, false) { c, v ->
                                            val n = v.trim()
                                            val list = c.aliases.toMutableList()
                                            if (i !in list.indices) c else {
                                                if (n.isEmpty()) list.removeAt(i) else list[i] = n
                                                c.copy(aliases = list.distinctBy { it.lowercase() })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        DossierSection(tr("Внешность")) {
                            EditableText(person.looks, tr("Как он выглядит")) {
                                field = ProfileField(tr("Внешность"), tr("Как он выглядит"), person.looks, 2000, true) { c, v -> c.copy(looks = v) }
                            }
                        }
                        val fateLocked = person.fateHidden && !fateShown && person.fate.isNotBlank()
                        DossierSection(
                            tr("Судьба"),
                            trailing = {
                                val visible = !person.fateHidden || fateShown || person.fate.isBlank()
                                SmallAction(if (visible) AppIcons.Eye else AppIcons.EyeOff, tr("Скрывать как спойлер"), if (visible) FeedbackSound.Uncheck else FeedbackSound.Check, active = !visible) {
                                    when {
                                        person.fateHidden && !fateShown -> fateShown = true
                                        person.fateHidden -> fateShown = false
                                        else -> {
                                            fateShown = false
                                            actions.onUpdate(person.copy(fateHidden = true))
                                        }
                                    }
                                }
                            },
                        ) {
                            FateText(person.fate, fateLocked) {
                                if (fateLocked) fateShown = true
                                else field = ProfileField(tr("Судьба"), tr("Что с ним стало"), person.fate, 3000, true) { c, v -> c.copy(fate = v) }
                            }
                        }
                        DossierSection(tr("Встречается в")) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                com.flerty.wikiflerty.ui.Ribbon(linked, key = { it.id }, preview = 3, maxHeight = 360.dp, spacing = 8.dp) { _, b ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        SmallCover(app.library.coverFile(b), Modifier.size(width = 30.dp, height = 45.dp), title = b.title, author = b.author)
                                        Text(b.title, color = AppColors.Text, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        SmallAction(AppIcons.Close, tr("Отвязать книгу"), FeedbackSound.Uncheck) { actions.onUpdate(person.copy(books = person.books - b.statsKey)) }
                                    }
                                }
                                ProfileButton(tr("Привязать книгу"), AppIcons.Plus) { linking = true }
                            }
                        }
                    }
                    1 -> {
                        Column {
                            ProfileLabel(tr("Связи") + " · " + ties.size, Modifier.padding(bottom = 4.dp))
                            if (ties.isEmpty()) {
                                Text(tr("Связей пока нет"), color = AppColors.Faint, fontSize = 14.sp, modifier = Modifier.padding(vertical = 10.dp))
                            }
                            ties.forEachIndexed { i, t ->
                                androidx.compose.runtime.key(i, t.name) {
                                    TieRow(t, divider = i > 0, onClick = { tieEdit = i }, onOpen = t.person?.let { p -> { openPerson(p.id) } })
                                }
                            }
                            Row(
                                Modifier.padding(top = 6.dp).heightIn(min = 40.dp).liveClick(appCorner(10), sound = FeedbackSound.Add, pressedScale = 0.96f) { tieEdit = -1 }.padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Icon(AppIcons.Plus, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
                                Text(tr("Добавить связь"), color = AppColors.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ProfileLabel(tr("Цитаты") + " · " + person.quotes.size)
                            person.quotes.forEach { q -> androidx.compose.runtime.key(q) { QuoteCard(q) { quoteDrop = q } } }
                            ProfileButton(tr("Добавить цитату"), AppIcons.Plus) {
                                field = ProfileField(tr("Цитата"), tr("Реплика персонажа"), "", 600, true) { c, v -> if (v.isBlank()) c else c.copy(quotes = (c.quotes + v).distinct()) }
                            }
                        }
                    }
                }
            }
        }
        tieEdit?.let { index ->
            val start = ties.getOrNull(index)
            TieSheet(
                person = person,
                circle = circle,
                start = start,
                onOpen = { id -> tieEdit = null; openPerson(id) },
                onSave = { name, what, other, back ->
                    val line = if (what.isBlank()) name else "$name — $what"
                    val lines = tieLines(person.ties).toMutableList()
                    if (start != null && index in lines.indices) lines[index] = line else lines.add(line)
                    actions.onUpdate(person.copy(ties = lines.joinToString("\n")))
                    val before = start?.person
                    if (before != null && before.id != other?.id) actions.onUpdate(before.copy(ties = dropTie(before.ties, person)))
                    if (other != null && back.isNotBlank()) actions.onUpdate(other.copy(ties = putTie(other.ties, person, back)))
                },
                onDelete = if (start == null) null else ({
                    val lines = tieLines(person.ties).toMutableList()
                    if (index in lines.indices) lines.removeAt(index)
                    actions.onUpdate(person.copy(ties = lines.joinToString("\n")))
                    start.person?.let { p -> actions.onUpdate(p.copy(ties = dropTie(p.ties, person))) }
                }),
                onDismiss = { tieEdit = null },
            )
        }
        field?.let { f ->
            TextInputSheet(f.title, f.value, f.hint, onDismiss = { field = null }, maxLength = f.max, multiline = f.multiline) { text ->
                actions.onUpdate(f.apply(person, text.trim()))
            }
        }
        if (customRole) {
            TextInputSheet(tr("Своя роль"), "", tr("Например, наставник"), onDismiss = { customRole = false }, icon = AppIcons.Pencil, maxLength = 40) { text ->
                actions.onUpdate(person.copy(role = text.trim()))
            }
        }
        if (linking) {
            BookLinkSheet(
                books = books.filter { it.id != person.bookId && it.statsKey !in person.books },
                series = (home ?: books.firstOrNull { it.id == homeBookId })?.series?.map { it.name.lowercase() }.orEmpty(),
                onApply = { list -> actions.onUpdate(person.copy(books = (person.books + list.map { it.statsKey }).distinct())) },
                onDismiss = { linking = false },
            )
        }
        if (flagging) {
            FlagColorSheet(
                readerSettings,
                tr("Флажок · {0}", person.name),
                person.color,
                onPick = { v -> actions.onUpdate(person.copy(color = v)) },
                onDismiss = { flagging = false },
            )
        }
        quoteDrop?.let { q ->
            ConfirmSheet(
                title = tr("Удалить цитату?"),
                text = "«" + q.trim().trim('«', '»', '"').take(120) + "»",
                confirm = tr("Удалить"),
                onConfirm = { actions.onUpdate(person.copy(quotes = person.quotes - q)) },
                onDismiss = { quoteDrop = null },
            )
        }
        if (confirmDelete) {
            ConfirmSheet(
                title = tr("Удалить персонажа?"),
                text = tr("Профиль и флажки в тексте исчезнут."),
                confirm = tr("Удалить"),
                onConfirm = {
                    actions.onDelete(person.id)
                    onDismiss()
                },
                onDismiss = { confirmDelete = false },
            )
        }
    }
}

@Composable
private fun ProfileLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), color = AppColors.Faint, fontSize = 11.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = modifier)
}

@Composable
private fun FateText(fate: String, locked: Boolean, onClick: () -> Unit) {
    val blur by androidx.compose.animation.core.animateFloatAsState(if (locked) 1f else 0f, Motion.tween(420), label = "fate-blur")
    Box(Modifier.fillMaxWidth().liveClick(appCorner(10), sound = FeedbackSound.Add, pressedScale = 0.99f, onClick = onClick).then(if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) Modifier.animateContentSize(Motion.tween(380)) else Modifier).padding(vertical = 2.dp)) {
        when {
            fate.isBlank() -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(AppIcons.Plus, null, tint = AppColors.Muted, modifier = Modifier.size(14.dp))
                Text(tr("Что с ним стало"), color = AppColors.Muted, fontSize = 14.sp, maxLines = 1)
            }
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S -> com.flerty.wikiflerty.ui.ExpandingText(
                fate,
                expanded = !locked,
                lines = 2,
                color = AppColors.Text,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.fillMaxWidth().graphicsLayer {
                    if (blur > 0.01f) {
                        val r = 9.dp.toPx() * blur
                        renderEffect = androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Decal)
                    }
                    alpha = 1f - 0.3f * blur
                },
            )
            locked -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AppIcons.EyeOff, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
                Text(tr("Спойлер — нажми, чтобы открыть"), color = AppColors.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            else -> Text(fate, color = AppColors.Text, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun ProfileButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    val shape = appCorner(12)
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.97f, onClick = onClick)
            .border(1.dp, AppColors.Accent.copy(alpha = 0.35f), shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(17.dp))
        FitText(text, AppColors.Accent, 13.sp, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun BookLinkSheet(books: List<Book>, series: List<String>, onApply: (List<Book>) -> Unit, onDismiss: () -> Unit) {
    val picked = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    AppSheet(onDismiss, title = tr("Привязать книгу")) {
        val close = sheetClose(onDismiss)
        if (books.isEmpty()) {
            HintNote(tr("Других книг в библиотеке нет"), AppIcons.Info)
        } else {
            com.flerty.wikiflerty.ui.BookPickList(
                tr("Книги"),
                books,
                picked,
                onToggle = { b -> if (b.id in picked) picked.remove(b.id) else picked.add(b.id) },
                sortKey = { b -> if (b.series.any { it.name.lowercase() in series }) 0 else 1 },
                note = { b -> b.series.firstOrNull()?.label ?: b.author.takeIf { it.isNotBlank() } },
            )
            com.flerty.wikiflerty.ui.AppButton(if (picked.isEmpty()) tr("Выбери книги") else tr("Привязать · {0}", picked.size), primary = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth(), labeled = true) {
                if (picked.isEmpty()) return@AppButton
                val ids = picked.toSet()
                onApply(books.filter { it.id in ids })
                close()
            }
        }
    }
}

class PersonFound(val role: String, val who: String, val looks: String, val ties: String, val fate: String, val quotes: List<String>)

object PersonPassages {
    private fun stems(name: String): List<String> = name.lowercase().replace('ё', 'е').split(Regex("[^\\p{L}]+"))
        .filter { it.length >= 3 }
        .map { if (it.length > 5) it.dropLast(2) else if (it.length > 3) it.dropLast(1) else it }

    fun pick(text: String, name: String, budget: Int = 26_000): String {
        val keys = stems(name)
        if (keys.isEmpty()) return ""
        val paragraphs = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        val hits = paragraphs.indices.filter { i ->
            val low = paragraphs[i].lowercase().replace('ё', 'е')
            keys.any { low.contains(it) }
        }
        if (hits.isEmpty()) return ""
        val order = hits.take(8) + hits.drop(8).reversed()
        val chosen = java.util.TreeSet<Int>()
        var used = 0
        for (i in order) {
            for (j in (i - 1)..(i + 1)) {
                if (j in paragraphs.indices && chosen.add(j)) used += minOf(paragraphs[j].length, 1400) + 1
            }
            if (used > budget) break
        }
        return chosen.joinToString("\n") { paragraphs[it].take(1400) }
    }

    fun parse(raw: String): PersonFound? = runCatching {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return@runCatching null
        val j = JSONObject(raw.substring(start, end + 1))
        fun text(key: String): String = when (val v = j.opt(key)) {
            null, JSONObject.NULL -> ""
            is org.json.JSONArray -> (0 until v.length()).joinToString("\n") { v.optString(it).trim() }
            else -> v.toString().trim()
        }
        val quotes = j.optJSONArray("quotes")?.let { a -> (0 until a.length()).map { a.optString(it).trim().trim('«', '»', '"') }.filter { it.length in 3..500 } }.orEmpty()
        val role = text("role").trim().trim('.', '"', '«', '»').take(40).let { r ->
            CharacterRole.entries.firstOrNull { r.equals(it.id, true) }?.title ?: r.replaceFirstChar { it.uppercase() }
        }
        PersonFound(role, text("who"), text("looks"), text("ties"), text("fate"), quotes.take(3))
    }.getOrNull()
}

private class Tie(val name: String, val what: String, val person: BookCharacter?)

private fun tieLines(text: String): List<String> =
    text.split('\n', ';').map { it.trim().trimStart('-', '•', '—').trim() }.filter { it.isNotEmpty() }

private fun tieSplit(line: String): Pair<String, String> {
    val parts = line.split(Regex("\\s+[—–-]\\s+|:\\s*"), limit = 2)
    return parts[0].trim().take(40) to parts.getOrNull(1)?.trim().orEmpty()
}

private fun BookCharacter.matches(name: String): Boolean =
    knownAs(name) || this.name.split(' ').firstOrNull()?.equals(name, true) == true

private fun parseTies(text: String, people: List<BookCharacter>): List<Tie> =
    tieLines(text).take(24).map { line ->
        val (name, what) = tieSplit(line)
        Tie(name, what, people.firstOrNull { it.matches(name) })
    }

private fun dropTie(text: String, who: BookCharacter): String =
    tieLines(text).filterNot { who.matches(tieSplit(it).first) }.joinToString("\n")

private fun putTie(text: String, who: BookCharacter, what: String): String {
    val lines = tieLines(text).toMutableList()
    val line = "${who.name} — $what"
    val at = lines.indexOfFirst { who.matches(tieSplit(it).first) }
    if (at >= 0) lines[at] = line else lines.add(line)
    return lines.joinToString("\n")
}

private val tiePairs: List<Pair<List<String>, Pair<String, String>>> = listOf(
    listOf("жена", "муж", "супруг", "супруга") to ("муж" to "жена"),
    listOf("жених", "невеста") to ("жених" to "невеста"),
    listOf("брат", "сестра") to ("брат" to "сестра"),
    listOf("отец", "мать", "папа", "мама") to ("сын" to "дочь"),
    listOf("сын", "дочь") to ("отец" to "мать"),
    listOf("дедушка", "бабушка", "дед") to ("внук" to "внучка"),
    listOf("внук", "внучка") to ("дедушка" to "бабушка"),
    listOf("дядя", "тётя", "тетя") to ("племянник" to "племянница"),
    listOf("племянник", "племянница") to ("дядя" to "тётя"),
    listOf("кузен", "кузина") to ("кузен" to "кузина"),
    listOf("друг", "подруга") to ("друг" to "подруга"),
    listOf("лучший друг", "лучшая подруга") to ("лучший друг" to "лучшая подруга"),
    listOf("возлюбленный", "возлюбленная") to ("возлюбленный" to "возлюбленная"),
    listOf("враг") to ("враг" to "враг"),
    listOf("соперник", "соперница") to ("соперник" to "соперница"),
    listOf("наставник", "наставница", "учитель", "учительница") to ("ученик" to "ученица"),
    listOf("ученик", "ученица") to ("наставник" to "наставница"),
    listOf("начальник", "начальница", "босс") to ("подчинённый" to "подчинённая"),
    listOf("подчинённый", "подчинённая", "помощник", "помощница") to ("начальник" to "начальница"),
    listOf("слуга", "служанка") to ("хозяин" to "хозяйка"),
    listOf("хозяин", "хозяйка") to ("слуга" to "служанка"),
    listOf("сосед", "соседка") to ("сосед" to "соседка"),
    listOf("коллега") to ("коллега" to "коллега"),
    listOf("напарник", "напарница") to ("напарник" to "напарница"),
    listOf("союзник", "союзница") to ("союзник" to "союзница"),
)

private val tiePresets = listOf(
    "друг", "подруга", "враг", "жена", "муж", "брат", "сестра", "отец", "мать", "сын", "дочь",
    "возлюбленный", "возлюбленная", "наставник", "ученик", "соперник", "коллега", "сосед", "соседка", "помощник", "начальник", "союзник",
)

private fun tieBack(what: String): List<String> {
    val w = what.trim().lowercase()
    if (w.isEmpty()) return emptyList()
    val hit = tiePairs.firstOrNull { w in it.first } ?: tiePairs.firstOrNull { p -> p.first.any { w.startsWith("$it ") } } ?: return emptyList()
    return listOf(hit.second.first, hit.second.second).distinct()
}

private val maleA = setOf("илья", "никита", "фома", "кузьма", "лука", "савва", "данила", "миша", "саша", "ваня", "петя", "коля", "дима", "гоша", "лёша", "алёша", "серёжа", "витя", "паша", "вова", "толя", "костя", "гриша", "федя", "сеня", "яша", "лёва", "стёпа", "юра", "слава", "жора", "миля")

private fun looksFemale(name: String): Boolean {
    val first = name.trim().split(' ').firstOrNull()?.lowercase().orEmpty()
    return first.length > 2 && (first.endsWith("а") || first.endsWith("я")) && first !in maleA
}

@Composable
private fun Stamp(value: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    val accent = AppColors.Accent
    Column(
        modifier
            .height(58.dp)
            .liveClick(appCorner(12), sound = FeedbackSound.Segment, pressedScale = 0.96f, onClick = onClick)
            .drawBehind {
                val s = 1.2.dp.toPx()
                drawRoundRect(
                    accent.copy(alpha = 0.55f),
                    topLeft = androidx.compose.ui.geometry.Offset(s / 2, s / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - s, size.height - s),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(s, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("$value", color = accent, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = AppColors.Faint, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun DossierTabs(titles: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val pos by androidx.compose.animation.core.animateFloatAsState(selected.toFloat(), Motion.tween(340), label = "dossier-tabs")
    val shape = appCorner(14)
    val inner = appCorner(11)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(46.dp).fieldSurface(shape).padding(4.dp)) {
        val w = maxWidth / titles.size
        Box(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset((w.toPx() * pos).toInt(), 0) }
                .width(w)
                .fillMaxSize()
                .accentHighlight(inner),
        )
        Row(Modifier.fillMaxSize()) {
            titles.forEachIndexed { i, t ->
                val on = i == selected
                val color by androidx.compose.animation.animateColorAsState(if (on) accentContent else AppColors.Muted, Motion.fade(220), label = "dossier-tab-color")
                Box(
                    Modifier.weight(1f).fillMaxSize().liveClick(inner, sound = FeedbackSound.Segment, pressedScale = 0.96f) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) { com.flerty.wikiflerty.ui.WeightText(t, on, color = color, fontSize = 13.5.sp, on = FontWeight.Bold, off = FontWeight.Normal) }
            }
        }
    }
}

@Composable
private fun DossierSection(label: String, trailing: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    val bar = AppColors.Accent.copy(alpha = 0.7f)
    com.flerty.wikiflerty.ui.LiveColumn(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val w = 2.dp.toPx()
                drawRoundRect(bar, size = androidx.compose.ui.geometry.Size(w, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w))
            }
            .padding(start = 14.dp, top = 2.dp, bottom = 2.dp),
        spacing = 6.dp,
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            ProfileLabel(label, Modifier.weight(1f))
            trailing?.invoke()
        }
        content()
    }
}

@Composable
private fun EditableText(text: String, hint: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().liveClick(appCorner(10), sound = FeedbackSound.Add, pressedScale = 0.99f, onClick = onClick).padding(vertical = 2.dp)) {
        if (text.isBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(AppIcons.Plus, null, tint = AppColors.Muted, modifier = Modifier.size(14.dp))
                Text(hint, color = AppColors.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text(text, color = AppColors.Text, fontSize = 14.5.sp, lineHeight = 21.sp)
        }
    }
}

@Composable
private fun TieRow(tie: Tie, divider: Boolean, onClick: () -> Unit, onOpen: (() -> Unit)?) {
    val line = AppColors.PanelBorder
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { if (divider) drawRect(line, size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx())) }
            .heightIn(min = 64.dp)
            .liveClick(appCorner(12), sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (tie.person != null) {
            PersonAvatar(tie.person, 42.dp)
        } else {
            Box(Modifier.size(42.dp).clip(CircleShape).background(AppColors.AccentSoft).border(1.5.dp, AppColors.Accent.copy(alpha = 0.3f), CircleShape), contentAlignment = Alignment.Center) {
                Text(tie.name.take(1).uppercase(), color = AppColors.Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(tie.name, color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (tie.what.isNotBlank()) Text(tie.what, color = AppColors.Faint, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onOpen != null) {
            Box(
                Modifier.size(36.dp).liveClick(appCorner(11), sound = FeedbackSound.Open, pressedScale = 0.86f, onClick = onOpen),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Chevron, tr("Открыть анкету"), tint = AppColors.Muted, modifier = Modifier.size(18.dp)) }
        }
    }
}

@Composable
private fun QuoteCard(text: String, onRemove: () -> Unit) {
    val shape = appCorner(14)
    Row(
        Modifier.fillMaxWidth().fieldSurface(shape).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        com.flerty.wikiflerty.ui.FoldText(
            "«" + text.trim().trim('«', '»', '"') + "»",
            AppColors.Text,
            16.sp,
            23.sp,
            Modifier.weight(1f).padding(top = 6.dp),
            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
        )
        Box(
            Modifier.align(Alignment.Top).size(40.dp).liveClick(CircleShape, sound = FeedbackSound.Trash, onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Trash, tr("Убрать цитату"), tint = AppColors.Muted, modifier = Modifier.size(18.dp)) }
    }
}

@Composable
private fun TieField(value: String, hint: String, focus: androidx.compose.ui.focus.FocusRequester? = null, onChange: (String) -> Unit) {
    val shape = appCorner(14)
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = { if (it.length <= 60) onChange(it) },
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(color = AppColors.Text, fontSize = 15.sp),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(AppColors.Accent),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .fieldSurface(shape)
            .padding(horizontal = 14.dp)
            .then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
        decorationBox = { inner ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(hint, color = AppColors.Faint, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                inner()
            }
        },
    )
}

@Composable
private fun TieSheet(
    person: BookCharacter,
    circle: List<BookCharacter>,
    start: Tie?,
    onOpen: (String) -> Unit,
    onSave: (String, String, BookCharacter?, String) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(start?.name.orEmpty()) }
    var what by remember { mutableStateOf(start?.what.orEmpty()) }
    var back by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val other = remember(name, circle) { name.trim().takeIf { it.isNotEmpty() }?.let { n -> circle.firstOrNull { it.matches(n) } } }
    val options = remember(what) { tieBack(what) }
    val guess = remember(options, person.name) { if (options.size > 1 && looksFemale(person.name)) options[1] else options.firstOrNull().orEmpty() }
    val existing = remember(other, person) { other?.let { o -> tieLines(o.ties).map(::tieSplit).firstOrNull { person.matches(it.first) }?.second }.orEmpty() }
    val reverse = back ?: existing.takeIf { it.isNotBlank() && start != null && what == start.what } ?: guess
    val pool = remember(circle, person.ties) {
        val taken = tieLines(person.ties).map { tieSplit(it).first.lowercase() }.toSet()
        circle.filter { c -> c.name.lowercase() !in taken || start?.person?.id == c.id }.sortedBy { it.name.lowercase() }
    }
    var nameTyped by remember { mutableStateOf(false) }
    var whatTyped by remember { mutableStateOf(false) }
    val names = remember(name, pool, nameTyped) {
        val q = if (nameTyped) name.trim() else ""
        val hit = if (q.isEmpty()) emptyList() else pool.filter { c -> c.name.contains(q, true) || c.aliases.any { it.contains(q, true) } }
        (hit + pool).distinctBy { it.id }.take(16)
    }
    val presets = remember(what, whatTyped) {
        val q = if (whatTyped) what.trim().lowercase() else ""
        val hit = if (q.isEmpty()) emptyList() else tiePresets.filter { it.startsWith(q) }
        (hit + tiePresets).distinct()
    }
    AppSheet({ val o = open; if (o != null) onOpen(o) else onDismiss() }, title = if (start == null) tr("Новая связь") else tr("Связь")) {
        val close = sheetClose(onDismiss)
        if (start == null) {
            androidx.compose.runtime.LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(420)
                runCatching { focus.requestFocus() }
            }
        }
        val linked = start?.person
        if (linked != null) {
            ProfileButton(tr("Анкета · {0}", linked.name), AppIcons.Person) { open = linked.id; close() }
        }
        ProfileLabel(tr("Кто"))
        TieField(name, tr("Имя персонажа"), focus) { name = it; nameTyped = true }
        if (pool.isNotEmpty()) {
            val nameLane = androidx.compose.foundation.lazy.rememberLazyListState()
            androidx.compose.runtime.LaunchedEffect(name.trim().isEmpty()) { if (name.isEmpty()) nameLane.animateScrollToItem(0) }
            ChipLane(names, { it.id }, nameLane) { c -> RoleChip(c.name, AppIcons.Person, other?.id == c.id) { name = c.name; nameTyped = false } }
        }
        ProfileLabel(tr("Кем приходится"))
        TieField(what, tr("Например, друг")) { what = it; back = null; whatTyped = true }
        val tieLane = androidx.compose.foundation.lazy.rememberLazyListState()
        val tieHead = remember { arrayOf(presets.firstOrNull()) }
        if (tieHead[0] != presets.firstOrNull()) {
            tieHead[0] = presets.firstOrNull()
            androidx.compose.runtime.SideEffect { tieLane.requestScrollToItem(0) }
        }
        ChipLane(presets, { it }, tieLane) { p -> RoleChip(p, AppIcons.Plus, what.trim().equals(p, true)) { what = p; back = null; whatTyped = false } }
        androidx.compose.animation.AnimatedContent(
            other?.name.orEmpty(),
            transitionSpec = { androidx.compose.animation.fadeIn(Motion.tween(220, 60)) togetherWith androidx.compose.animation.fadeOut(Motion.fade(120)) },
            label = "tie-other",
        ) { n -> ProfileLabel(if (n.isEmpty()) tr("Обратная связь") else tr("У {0} появится", n)) }
        val first = person.name.split(' ').first()
        val shown = (listOf(existing) + options + listOf(reverse)).filter { it.isNotBlank() }.distinct()
        val ready = other != null && what.isNotBlank()
        androidx.compose.animation.Crossfade(ready, Modifier.fillMaxWidth().height(40.dp), animationSpec = Motion.fade(200), label = "tie-back") { on ->
            if (on) {
                ChipLane(shown.map { it to false } + listOf("" to true), { if (it.second) "\u0000none" else it.first }) { (o, none) ->
                    if (none) RoleChip(tr("Не добавлять"), AppIcons.Close, reverse.isBlank()) { back = "" }
                    else RoleChip("$first — $o", AppIcons.Person, o == reverse && reverse.isNotBlank()) { back = o }
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    Text(
                        if (other == null) tr("Появится, если выбрать персонажа из списка") else tr("Впиши или выбери, кем приходится"),
                        color = AppColors.Faint, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onDelete != null) com.flerty.wikiflerty.ui.TrashSquare(tr("Удалить связь"), 46.dp) { onDelete(); close() }
            ActionButton(if (start == null) tr("Добавить") else tr("Сохранить"), enabled = name.isNotBlank(), busy = false, modifier = Modifier.weight(1f)) {
                onSave(name.trim(), what.trim(), other, if (other != null && what.isNotBlank()) reverse.trim() else "")
                close()
            }
        }
    }
}
