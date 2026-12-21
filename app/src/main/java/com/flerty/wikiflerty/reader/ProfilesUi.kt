package com.flerty.wikiflerty.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.tr
import com.flerty.wikiflerty.ui.AppColors
import com.flerty.wikiflerty.ui.AppIcons
import com.flerty.wikiflerty.ui.FeedbackSound
import com.flerty.wikiflerty.ui.Motion
import com.flerty.wikiflerty.ui.PickerOption
import com.flerty.wikiflerty.ui.accentContent
import com.flerty.wikiflerty.ui.accentHighlight
import com.flerty.wikiflerty.ui.appCorner
import com.flerty.wikiflerty.ui.fieldSurface
import com.flerty.wikiflerty.ui.liveClick
import com.flerty.wikiflerty.ui.sheetReveal
import kotlin.math.roundToInt

internal object ProfilesNav {
    var editing by mutableStateOf<String?>(null)
}

internal fun profileIcon(id: String): ImageVector = when (id) {
    "sun" -> AppIcons.Sun
    "moon" -> AppIcons.Moon
    "phone" -> AppIcons.Phone
    "fire" -> AppIcons.Fire
    "snow" -> AppIcons.Snow
    "bulb" -> AppIcons.Bulb
    "eye" -> AppIcons.Eye
    "heart" -> AppIcons.Heart
    "ereader" -> AppIcons.Ereader
    else -> AppIcons.Book
}

private fun clock(m: Int) = "%02d:%02d".format(m / 60, m % 60)

private fun summary(p: ReadingProfile): String {
    val v = p.values
    val parts = mutableListOf<String>()
    if (v.has("fontSize")) parts += "${(v.optDouble("fontSize", 1.0) * 100).roundToInt()}%"
    if (v.has("theme")) parts += PageTheme.of(v.optString("theme")).title
    if (v.has("scroll")) parts += if (v.optBoolean("scroll")) tr("Лента") else tr("Страницы")
    if (p.scheduled) parts += "${clock(p.from)}–${clock(p.to)}"
    return parts.joinToString(" · ")
}

@Composable
private fun rememberProfiles(): Triple<App, ReadingProfiles.State, ReadingProfile?> {
    val app = LocalContext.current.applicationContext as App
    val st by app.profiles.state.collectAsStateWithLifecycle()
    return Triple(app, st, st.list.firstOrNull { it.id == st.active })
}

@Composable
private fun rememberDirty(app: App, active: ReadingProfile?): Boolean {
    val settings by app.readerSettings.settings.collectAsStateWithLifecycle()
    val style by app.style.style.collectAsStateWithLifecycle()
    if (active == null) return false
    return remember(settings, style, active) { !app.profiles.matches(active, app.readerSettings.saved) }
}

@Composable
internal fun ProfilesStrip(onOpen: (ReaderSheet) -> Unit) {
    val (app, st, active) = rememberProfiles()
    val dirty = rememberDirty(app, active)
    Column(
        Modifier.fillMaxWidth().sheetReveal().fieldSurface(appCorner(22)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Sliders, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Профили чтения"), color = AppColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
            val shape = appCorner(10)
            Row(
                Modifier.liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.92f) {
                    ProfilesNav.editing = null
                    onOpen(ReaderSheet.Profiles)
                }.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Все"), color = AppColors.Accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Icon(AppIcons.Chevron, null, tint = AppColors.Accent, modifier = Modifier.size(14.dp))
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            st.list.forEach { p ->
                ProfileChip(p, p.id == st.active, dirty && p.id == st.active, onLong = {
                    ProfilesNav.editing = p.id
                    onOpen(ReaderSheet.Profiles)
                }) { app.profiles.apply(p) }
            }
            val shape = appCorner(14)
            Box(
                Modifier.size(40.dp).liveClick(shape, sound = FeedbackSound.Add, pressedScale = 0.9f) {
                    ProfilesNav.editing = NEW
                    onOpen(ReaderSheet.Profiles)
                }.fieldSurface(shape),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Plus, tr("Новый профиль"), tint = AppColors.Accent, modifier = Modifier.size(18.dp)) }
        }
        SaveRow(active, dirty) { active?.let { app.profiles.saveCurrent(it.id) } }
    }
}

@Composable
private fun SaveRow(active: ReadingProfile?, dirty: Boolean, onSave: () -> Unit) {
    val on = dirty && active != null
    val last = remember { arrayOf(active?.name.orEmpty()) }
    if (active != null) last[0] = active.name
    val pill by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, Motion.tween(240), label = "save-pill")
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(1.dp).background(AppColors.Line.copy(alpha = 0.55f)))
        Row(Modifier.fillMaxWidth().height(44.dp).padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.animation.Crossfade(on, animationSpec = Motion.fade(200), modifier = Modifier.weight(1f), label = "save-row") { show ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (show) Box(Modifier.size(8.dp).clip(CircleShape).background(AppColors.Accent))
                    else Icon(AppIcons.Check, null, tint = AppColors.Faint, modifier = Modifier.size(14.dp))
                    Text(
                        if (show) tr("Изменено в «{0}»", last[0]) else if (active != null) tr("Профиль «{0}»", active.name) else tr("Профиль не выбран"),
                        color = if (show) AppColors.Muted else AppColors.Faint,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val shape = appCorner(12)
            Row(
                Modifier
                    .graphicsLayer {
                        alpha = pill
                        val k = 0.9f + 0.1f * pill
                        scaleX = k
                        scaleY = k
                    }
                    .liveClick(shape, sound = FeedbackSound.Check, pressedScale = 0.94f, enabled = on, onClick = onSave)
                    .background(AppColors.Accent.copy(alpha = 0.14f), shape)
                    .border(1.dp, AppColors.Accent.copy(alpha = 0.55f), shape)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(AppIcons.Check, null, tint = AppColors.Accent, modifier = Modifier.size(14.dp))
                Text(tr("Сохранить"), color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

private const val NEW = "\u0000new"

@Composable
private fun ProfileChip(p: ReadingProfile, on: Boolean, dirty: Boolean, onLong: () -> Unit, onClick: () -> Unit) {
    val shape = appCorner(14)
    val tint by animateColorAsState(if (on) accentContent else AppColors.Text, Motion.fade(200), label = "chip-${p.id}")
    Row(
        Modifier
            .heightIn(min = 40.dp)
            .liveClick(shape, sound = FeedbackSound.Segment, pressedScale = 0.95f, onLongClick = onLong, onClick = onClick)
            .then(if (on) Modifier.accentHighlight(shape) else Modifier.fieldSurface(shape))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(profileIcon(p.icon), null, tint = if (on) tint else AppColors.Accent, modifier = Modifier.size(16.dp))
        Text(p.name, color = tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        val dot by androidx.compose.animation.core.animateFloatAsState(if (dirty) 1f else 0f, Motion.tween(220), label = "dot-${p.id}")
        Box(Modifier.size(7.dp).graphicsLayer { alpha = dot; scaleX = 0.5f + 0.5f * dot; scaleY = 0.5f + 0.5f * dot }.clip(CircleShape).background(tint))
    }
}

@Composable
private fun SaveSlot(active: ReadingProfile?, dirty: Boolean, onSave: () -> Unit) {
    val shape = appCorner(14)
    val on = dirty && active != null
    val bg by animateColorAsState(if (on) AppColors.Accent.copy(alpha = 0.12f) else AppColors.Line.copy(alpha = 0.25f), Motion.fade(220), label = "save-slot-bg")
    val edge by animateColorAsState(if (on) AppColors.Accent.copy(alpha = 0.35f) else AppColors.PanelBorder, Motion.fade(220), label = "save-slot-edge")
    Box(
        Modifier.fillMaxWidth().heightIn(min = 46.dp)
            .liveClick(shape, sound = FeedbackSound.Check, pressedScale = 0.97f, enabled = on, onClick = onSave)
            .background(bg, shape)
            .border(1.dp, edge, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        androidx.compose.animation.Crossfade(on, animationSpec = Motion.fade(200), label = "save-slot") { show ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(if (show) AppIcons.Check else AppIcons.Sliders, null, tint = if (show) AppColors.Accent else AppColors.Faint, modifier = Modifier.size(16.dp))
                Text(
                    when {
                        show -> tr("Сохранить в «{0}»", active?.name.orEmpty())
                        active != null -> tr("Сейчас: «{0}»", active.name)
                        else -> tr("Выбери профиль")
                    },
                    color = if (show) AppColors.Text else AppColors.Muted,
                    fontSize = 13.sp, fontWeight = if (show) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (show) Text(tr("изменено"), color = AppColors.Faint, fontSize = 11.5.sp, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun ProfilesPage() {
    val (app, st, active) = rememberProfiles()
    val dirty = rememberDirty(app, active)
    var naming by remember { mutableStateOf(ProfilesNav.editing == NEW) }
    var renaming by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SaveSlot(active, dirty) { active?.let { app.profiles.saveCurrent(it.id) } }
        st.list.forEach { p ->
            ProfileCard(
                p = p,
                on = p.id == st.active,
                open = ProfilesNav.editing == p.id,
                onApply = { app.profiles.apply(p) },
                onToggle = { ProfilesNav.editing = if (ProfilesNav.editing == p.id) null else p.id },
                onRename = { renaming = p.id },
            )
        }
        com.flerty.wikiflerty.ui.CardButton(tr("Новый профиль из текущих настроек"), AppIcons.Plus, Modifier.fillMaxWidth()) { naming = true }
    }
    if (naming) {
        com.flerty.wikiflerty.ui.TextInputSheet(
            tr("Новый профиль"), "", tr("Например, В дороге"),
            onDismiss = {
                naming = false
                if (ProfilesNav.editing == NEW) ProfilesNav.editing = null
            },
            icon = AppIcons.Sliders, maxLength = 24,
        ) { text ->
            if (text.isNotBlank()) ProfilesNav.editing = app.profiles.create(text, "book").id
        }
    }
    renaming?.let { id ->
        val p = st.list.firstOrNull { it.id == id }
        com.flerty.wikiflerty.ui.TextInputSheet(tr("Название профиля"), p?.name.orEmpty(), tr("Название"), onDismiss = { renaming = null }, icon = AppIcons.Pencil, maxLength = 24) { text ->
            if (text.isNotBlank()) app.profiles.edit(id) { it.copy(name = text.trim()) }
        }
    }
}

@Composable
private fun ProfileCard(p: ReadingProfile, on: Boolean, open: Boolean, onApply: () -> Unit, onToggle: () -> Unit, onRename: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val shape = appCorner(18)
    Column(
        Modifier.fillMaxWidth().sheetReveal()
            .then(if (on) Modifier.accentHighlight(shape) else Modifier.fieldSurface(shape)),
    ) {
        Row(
            Modifier.fillMaxWidth().liveClick(shape, sound = FeedbackSound.Segment, pressedScale = 0.98f, onLongClick = onToggle, onClick = onApply)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(42.dp).clip(appCorner(13))
                    .background(if (on && accentContent != AppColors.Accent) Brush.linearGradient(listOf(accentContent.copy(alpha = 0.26f), accentContent.copy(alpha = 0.1f))) else Brush.linearGradient(listOf(AppColors.Accent.copy(alpha = if (on) 0.42f else 0.26f), AppColors.Accent.copy(alpha = 0.08f))))
                    .border(1.dp, (if (on) accentContent else AppColors.Accent).copy(alpha = 0.22f), appCorner(13)),
                contentAlignment = Alignment.Center,
            ) { Icon(profileIcon(p.icon), null, tint = if (on) accentContent else AppColors.Accent, modifier = Modifier.size(20.dp)) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(p.name, color = if (on) accentContent else AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(summary(p), color = if (on) accentContent.copy(alpha = 0.75f) else AppColors.Muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val rot by androidx.compose.animation.core.animateFloatAsState(if (open) 90f else 0f, Motion.tween(220), label = "profile-arrow-${p.id}")
            Box(
                Modifier.size(36.dp).liveClick(CircleShape, sound = if (open) FeedbackSound.Collapse else FeedbackSound.Expand, pressedScale = 0.88f, onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Chevron, tr("Настроить"), tint = if (on) accentContent else AppColors.Faint, modifier = Modifier.size(18.dp).rotate(rot))
            }
        }
        AnimatedVisibility(
            open,
            enter = expandVertically(Motion.tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing), expandFrom = Alignment.Top) + fadeIn(Motion.tween(220, 60)),
            exit = shrinkVertically(Motion.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing), shrinkTowards = Alignment.Top) + fadeOut(Motion.fade(150)),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp).fieldSurface(appCorner(16)).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReadingProfiles.Icons.forEach { id ->
                        val picked = id == p.icon
                        val s = appCorner(11)
                        Box(
                            Modifier.size(36.dp).liveClick(s, sound = FeedbackSound.Pick, pressedScale = 0.88f) { app.profiles.edit(p.id) { it.copy(icon = id) } }
                                .then(if (picked) Modifier.accentHighlight(s) else Modifier.fieldSurface(s)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(profileIcon(id), null, tint = if (picked) accentContent else AppColors.Muted, modifier = Modifier.size(17.dp)) }
                    }
                }
                com.flerty.wikiflerty.ui.PaperField(p.name, tr("Название"), AppIcons.Pencil) { onRename() }
                SwitchRow(tr("По расписанию"), p.scheduled, icon = AppIcons.Clock) { v ->
                    app.profiles.edit(p.id) { if (v) it.copy(from = if (it.from >= 0) it.from else 22 * 60, to = if (it.to >= 0 && it.to != it.from) it.to else 7 * 60) else it.copy(from = -1, to = -1) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeChip(tr("С"), AppIcons.Moon, if (p.from >= 0) p.from else 22 * 60, p.scheduled, Modifier.weight(1f)) { m -> app.profiles.edit(p.id) { it.copy(from = m) } }
                    TimeChip(tr("До"), AppIcons.Sun, if (p.to >= 0) p.to else 7 * 60, p.scheduled, Modifier.weight(1f)) { m -> app.profiles.edit(p.id) { it.copy(to = m) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.flerty.wikiflerty.ui.CardButton(tr("Сохранить"), AppIcons.Check, Modifier.weight(1f)) { app.profiles.saveCurrent(p.id) }
                    com.flerty.wikiflerty.ui.CardButton(tr("Удалить"), AppIcons.Trash, Modifier.weight(1f)) {
                        ProfilesNav.editing = null
                        app.profiles.delete(p.id)
                    }
                }
            }
        }
    }
}


@Composable
private fun TimeChip(label: String, icon: ImageVector, minutes: Int, enabled: Boolean, modifier: Modifier, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val shape = appCorner(14)
    val alpha by androidx.compose.animation.core.animateFloatAsState(if (enabled) 1f else 0.4f, Motion.fade(200), label = "time-chip-$label")
    Row(
        modifier
            .heightIn(min = 46.dp)
            .androidx_alpha(alpha)
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.96f, enabled = enabled) { open = true }
            .fieldSurface(shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
        Text(label, color = AppColors.Muted, fontSize = 12.5.sp, maxLines = 1)
        Text(clock(minutes), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
    if (open) {
        val times = remember { (0 until 48).map { it * 30 }.map { m -> PickerOption(m.toString(), clock(m)) } }
        com.flerty.wikiflerty.ui.PickerSheet(label, times, (minutes / 30 * 30).toString(), searchable = false, icon = icon, onDismiss = { open = false }) { id ->
            onPick(id.toInt())
            open = false
        }
    }
}

private fun Modifier.androidx_alpha(a: Float): Modifier = this.then(Modifier.graphicsLayer { alpha = a })
