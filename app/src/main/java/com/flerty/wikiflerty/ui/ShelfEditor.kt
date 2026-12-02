package com.flerty.wikiflerty.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flerty.wikiflerty.tr
import kotlinx.coroutines.delay

object ShelfEditor {
    const val LIMIT = 6
    var active by mutableStateOf(false)
    var tray: Rect? = null
    var overTray by mutableStateOf(false)
    var notice by mutableStateOf<String?>(null)
    var noticeAt by mutableIntStateOf(0)
    var resetTick by mutableIntStateOf(0)
    var steps by mutableStateOf<List<Map<String, List<PropPin>>>>(emptyList())
    var step by mutableIntStateOf(0)
    val wiggle = Animatable(0f)

    val canUndo get() = step > 0
    val canRedo get() = step < steps.lastIndex

    fun open() {
        steps = emptyList()
        step = 0
        notice = null
        active = true
    }

    fun close() {
        active = false
        overTray = false
        tray = null
        steps = emptyList()
        step = 0
    }

    fun push(pins: Map<String, List<PropPin>>) {
        if (steps.getOrNull(step) == pins) return
        steps = if (steps.isEmpty()) listOf(pins) else steps.take(step + 1) + listOf(pins)
        step = steps.lastIndex
    }

    fun say(text: String) {
        notice = text
        noticeAt++
    }
}

private val streakSteps = listOf(3, 7, 14, 30, 100)
private val bookSteps = listOf(1, 5, 10, 25, 50)

fun propName(decor: Decor, kind: Int): String = when (decor) {
    Decor.Library -> listOf(tr("Свеча"), tr("Часы"), tr("Чернила"))
    Decor.Zen -> listOf(tr("Бонсай"), tr("Фонарь"), tr("Чай"))
    Decor.Comic -> listOf(tr("Маскот"), tr("Журналы"), tr("Бомба"))
    Decor.News -> listOf(tr("Кофе"), tr("Очки"), tr("Газета"))
    Decor.Sea -> listOf(tr("Ракушка"), tr("Звезда"), tr("Сундук"), tr("Коралл"))
    Decor.Clay -> listOf(tr("Улитка"), tr("Грибы"), tr("Кактус"))
    Decor.Frost -> listOf(tr("Ёлка"), tr("Снеговик"), tr("Подарки"), tr("Какао"))
    Decor.None -> emptyList()
}.getOrElse(kind) { "" }

private fun previewLife(stage: Int) = ShelfLife(
    today = stage % 2 == 1 || stage >= 4,
    streak = listOf(0, 3, 7, 14, 30, 100)[stage],
    frozen = false,
    books = listOf(0, 1, 5, 10, 25, 50)[stage],
    sad = false,
    evening = false,
)

private fun growth(role: PropRole, life: ShelfLife): Triple<String, String, Float> = when (role) {
    PropRole.Today -> if (life.today) Triple(tr("сегодня"), tr("горит"), 1f) else Triple(tr("сегодня"), tr("почитай"), 0f)
    PropRole.Streak -> {
        val s = life.streakStage
        val next = streakSteps.getOrNull(s)
        Triple("$s/5", if (next == null) tr("максимум") else tr("ещё {0} дн.", next - life.streak), s / 5f)
    }
    PropRole.Books -> {
        val s = life.bookStage
        val next = bookSteps.getOrNull(s)
        Triple("$s/5", if (next == null) tr("максимум") else tr("ещё {0} кн.", next - life.books), s / 5f)
    }
}

@Composable
fun ShelfEditBar(modifier: Modifier = Modifier, onUndo: () -> Unit, onRedo: () -> Unit, onReset: () -> Unit, onDone: () -> Unit) {
    val shape = appCorner(20)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .panelSurface(shape)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EditTile(AppIcons.Undo, tr("Назад"), ShelfEditor.canUndo, mirror = false, onClick = onUndo)
        EditTile(AppIcons.Undo, tr("Вперёд"), ShelfEditor.canRedo, mirror = true, onClick = onRedo)
        Spacer(Modifier.weight(1f))
        EditChip(null, tr("Сбросить"), primary = false, sound = FeedbackSound.Wipe, onClick = onReset)
        EditChip(AppIcons.Check, tr("Готово"), primary = true, sound = FeedbackSound.Confirm, onClick = onDone)
    }
}

@Composable
private fun EditTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, mirror: Boolean, onClick: () -> Unit) {
    val shape = appCorner(13)
    val alpha by animateFloatAsState(if (enabled) 1f else 0.35f, Motion.tween(200), label = "edit-tile")
    Box(
        Modifier
            .size(42.dp)
            .graphicsLayer { this.alpha = alpha }
            .liveClick(shape, sound = if (mirror) FeedbackSound.SkipNext else FeedbackSound.Undo, enabled = enabled, onClick = onClick)
            .fieldSurface(shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = AppColors.Accent, modifier = Modifier.size(19.dp).graphicsLayer { if (mirror) scaleX = -1f })
    }
}

@Composable
private fun EditChip(icon: androidx.compose.ui.graphics.vector.ImageVector?, label: String, primary: Boolean, sound: FeedbackSound, onClick: () -> Unit) {
    val shape = appCorner(13)
    Row(
        Modifier
            .height(42.dp)
            .liveClick(shape, sound = sound, onClick = onClick)
            .then(if (primary) Modifier.clip(shape).background(AppColors.Accent) else Modifier.fieldSurface(shape))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = if (primary) AppColors.OnAccent else AppColors.Accent, modifier = Modifier.size(16.dp))
        Text(label, color = if (primary) AppColors.OnAccent else AppColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

@Composable
fun ShelfTray(decor: Decor, life: ShelfLife, placed: Map<Int, Int>, modifier: Modifier = Modifier, onGrab: (kind: Int, pointer: Offset, grab: Offset) -> Unit) {
    val n = propCount(decor)
    val over = ShelfEditor.overTray
    val edge by animateColorAsState(if (over) AppColors.Accent else AppColors.Accent.copy(alpha = 0f), Motion.tween(180), label = "tray-edge")
    var stage by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            stage = (stage + 1) % 6
        }
    }
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(ShelfEditor.noticeAt) {
        val text = ShelfEditor.notice ?: return@LaunchedEffect
        shown = text
        delay(1800)
        shown = null
    }
    val shape = appCorner(20)
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .onGloballyPositioned { ShelfEditor.tray = it.boundsInWindow() }
            .panelSurface(shape)
            .border(2.dp, edge, shape)
            .padding(top = 10.dp, bottom = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(if (over) AppIcons.Trash else AppIcons.Gesture, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
            androidx.compose.animation.AnimatedContent(
                when {
                    over -> tr("Отпусти, чтобы убрать")
                    shown != null -> shown!!
                    else -> tr("Зажми и перетащи на полку")
                },
                transitionSpec = { androidx.compose.animation.fadeIn(Motion.tween(180)) togetherWith androidx.compose.animation.fadeOut(Motion.tween(120)) },
                modifier = Modifier.weight(1f),
                label = "tray-hint",
            ) { text ->
                Text(text, color = if (over) AppColors.Accent else AppColors.Muted, fontSize = 12.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(List(n) { it }) { _, kind ->
                TrayTile(decor, kind, stage, life, placed[kind] ?: 0, onGrab)
            }
        }
    }
}

@Composable
private fun TrayTile(decor: Decor, kind: Int, stage: Int, life: ShelfLife, count: Int, onGrab: (Int, Offset, Offset) -> Unit) {
    val shape = appCorner(16)
    val role = propRoleOf(decor, kind)
    val (level, hint, share) = growth(role, life)
    val coords = remember { arrayOf<LayoutCoordinates?>(null) }
    val press = remember { Animatable(1f) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val feedback = LocalFeedback.current
    val fill by animateFloatAsState(share, tween(Motion.ms(600)), label = "tray-grow")
    Column(
        Modifier
            .width(100.dp)
            .onGloballyPositioned { coords[0] = it }
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            }
            .fieldSurface(shape)
            .pointerInput(kind) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        val c = coords[0] ?: return@detectDragGesturesAfterLongPress
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        feedback?.prop(decor, kind, place = false)
                        val at = c.positionInWindow() + offset
                        onGrab(kind, at, Offset(PropWidth.toPx() / 2f, 60.dp.toPx()))
                    },
                    onDragEnd = {},
                    onDragCancel = {},
                ) { change, _ -> change.consume() }
            }
            .padding(top = 8.dp, bottom = 8.dp, start = 6.dp, end = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            androidx.compose.animation.Crossfade(stage, animationSpec = Motion.tween(420), label = "tray-stage") { s ->
                androidx.compose.runtime.CompositionLocalProvider(LocalShelfState provides remember(s) { ShelfState(previewLife(s), null) }) {
                    ShelfProp(decor, kind)
                }
            }
            if (count > 0) Box(
                Modifier
                    .padding(top = 2.dp)
                    .clip(appCorner(8))
                    .background(AppColors.Accent)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) { Text("×$count", color = AppColors.OnAccent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1) }
        }
        Spacer(Modifier.height(4.dp))
        Text(propName(decor, kind), color = AppColors.Text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(level, color = AppColors.Accent, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
            Box(Modifier.weight(1f).height(4.dp).clip(appCorner(2)).background(AppColors.Accent.copy(alpha = 0.15f))) {
                Box(Modifier.fillMaxWidth(fill.coerceIn(0.02f, 1f)).height(4.dp).clip(appCorner(2)).background(AppColors.Accent))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(hint, color = AppColors.Muted, fontSize = 10.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

suspend fun runWiggle() {
    while (true) {
        ShelfEditor.wiggle.snapTo(0f)
        ShelfEditor.wiggle.animateTo((2 * Math.PI).toFloat(), tween(1400, easing = LinearEasing))
    }
}
