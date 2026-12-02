package com.flerty.wikiflerty.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.offset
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
    val accent = AppColors.Accent
    val edge by animateColorAsState(if (over) accent else accent.copy(alpha = 0.7f), Motion.tween(180), label = "tray-edge")
    val fill by animateColorAsState(accent.copy(alpha = if (over) 0.14f else 0.05f), Motion.tween(180), label = "tray-fill")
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
    val label = when {
        over -> tr("Отпусти, чтобы убрать")
        shown != null -> shown!!
        else -> tr("запасная полка")
    }
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .onGloballyPositioned { ShelfEditor.tray = it.boundsInWindow() }
            .drawBehind {
                val r = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx())
                drawRoundRect(fill, cornerRadius = r)
                drawRoundRect(
                    edge,
                    cornerRadius = r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        1.5.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                    ),
                )
            }
            .padding(top = 8.dp, bottom = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.Bottom) {
            repeat(n) { kind -> TrayItem(decor, kind, stage, Modifier.weight(1f), onGrab) }
        }
        Box(Modifier.offset(y = (-2).dp)) { Plank(label, over, null) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)) {
            repeat(n) { kind ->
                val (_, hint, _) = growth(propRoleOf(decor, kind), life)
                val count = placed[kind] ?: 0
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(propName(decor, kind), color = AppColors.Text, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (count > 0) Text(" ×$count", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    Text(hint, color = AppColors.Muted, fontSize = 10.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun TrayItem(decor: Decor, kind: Int, stage: Int, modifier: Modifier, onGrab: (Int, Offset, Offset) -> Unit) {
    val coords = remember { arrayOf<LayoutCoordinates?>(null) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val feedback = LocalFeedback.current
    Box(
        modifier
            .onGloballyPositioned { coords[0] = it }
            .pointerInput(kind) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        val c = coords[0] ?: return@detectDragGesturesAfterLongPress
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        feedback?.prop(decor, kind, place = false)
                        onGrab(kind, c.positionInWindow() + offset, Offset(PropWidth.toPx() / 2f, 60.dp.toPx()))
                    },
                    onDragEnd = {},
                    onDragCancel = {},
                ) { change, _ -> change.consume() }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        androidx.compose.animation.Crossfade(stage, animationSpec = Motion.tween(420), label = "tray-stage") { s ->
            androidx.compose.runtime.CompositionLocalProvider(LocalShelfState provides remember(s) { ShelfState(previewLife(s), null) }) {
                ShelfProp(decor, kind)
            }
        }
    }
}

@Composable
fun ArrangeTile(onClick: () -> Unit) {
    val shape = appCorner(18)
    val decor = AppStyle.kit.decor
    val kind = (propCount(decor) - 1).coerceAtLeast(0)
    val loop = androidx.compose.animation.core.rememberInfiniteTransition(label = "arrange")
    val t by loop.animateFloat(
        0f,
        1f,
        androidx.compose.animation.core.infiniteRepeatable(tween(3200, easing = LinearEasing)),
        label = "arrange-t",
    )
    val accent = AppColors.Accent
    Row(
        Modifier
            .fillMaxWidth()
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .fieldSurface(shape)
            .padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(width = 132.dp, height = 62.dp)) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer { scaleY = 0.5f; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) }) { Plank(null, false, null) }
            Row(
                Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 9.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(Modifier.size(20.dp, 34.dp).clip(appCorner(3)).background(Color(0xFF2E5A46)))
                val slot = ((t - 0.5f) / 0.08f).coerceIn(0f, 1f)
                Box(
                    Modifier.size(26.dp, 32.dp).drawBehind {
                        drawRoundRect(
                            accent.copy(alpha = 0.9f * (1f - slot)),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.3.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                        )
                    },
                )
                Box(Modifier.size(20.dp, 30.dp).clip(appCorner(3)).background(Color(0xFF5A2E4A)))
            }
            val move = androidx.compose.animation.core.FastOutSlowInEasing.transform((t / 0.5f).coerceIn(0f, 1f))
            val fade = when {
                t < 0.06f -> t / 0.06f
                t > 0.86f -> ((1f - t) / 0.14f).coerceIn(0f, 1f)
                else -> 1f
            }
            val sx = 98f; val sy = -4f; val cx = 70f; val cy = -18f; val ex = 37f; val ey = 15f
            val u = 1f - move
            val px = u * u * sx + 2 * u * move * cx + move * move * ex
            val py = u * u * sy + 2 * u * move * cy + move * move * ey
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                if (t < 0.5f) {
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo((sx + 14f).dp.toPx(), (sy + 18f).dp.toPx())
                        quadraticTo((cx + 14f).dp.toPx(), (cy + 18f).dp.toPx(), (ex + 14f).dp.toPx(), (ey + 18f).dp.toPx())
                    }
                    drawPath(path, accent.copy(alpha = 0.7f * fade), style = androidx.compose.ui.graphics.drawscope.Stroke(1.3.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
                }
            }
            Box(
                Modifier
                    .offset(px.dp, py.dp)
                    .graphicsLayer {
                        scaleX = 0.5f
                        scaleY = 0.5f
                        alpha = fade
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    },
            ) { ShelfProp(decor, kind) }
            val lift = if (t < 0.5f) 0f else ((t - 0.5f) / 0.12f).coerceIn(0f, 1f)
            Icon(
                AppIcons.Gesture,
                null,
                tint = AppColors.Text.copy(alpha = fade * (1f - lift)),
                modifier = Modifier.offset((px + 18f).dp, (py + 22f + lift * 8f).dp).size(20.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(tr("Расстановка"), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            Text(tr("зажми · перетащи"), color = AppColors.Muted, fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
        Icon(AppIcons.Chevron, null, tint = AppColors.Muted, modifier = Modifier.size(18.dp))
    }
}

suspend fun runWiggle() {
    while (true) {
        ShelfEditor.wiggle.snapTo(0f)
        ShelfEditor.wiggle.animateTo((2 * Math.PI).toFloat(), tween(1400, easing = LinearEasing))
    }
}
