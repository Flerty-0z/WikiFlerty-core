package com.flerty.wikiflerty.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flerty.wikiflerty.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown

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
    val shown = Animatable(0f)
    val p: Float get() = shown.value

    @Composable
    fun Drive() {
        LaunchedEffect(active) {
            val target = if (active) 1f else 0f
            if (!Motion.enabled) shown.snapTo(target) else shown.animateTo(target, tween(Motion.ms(460), easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
    }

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


fun propName(decor: Decor, kind: Int): String = when (decor) {
    Decor.Library -> listOf(tr("Свеча"), tr("Часы"), tr("Чернила"), tr("Глобус"), tr("Маятник"), tr("Свитки"), tr("Лампа"))
    Decor.Zen -> listOf(tr("Бонсай"), tr("Фонарь"), tr("Чай"), tr("Манэки-нэко"), tr("Сакура"), tr("Фурин"), tr("Сад камней"))
    Decor.Comic -> listOf(tr("Маскот"), tr("Журналы"), tr("Бомба"), tr("Ракета"), tr("Плащ"), tr("БАМ!"), tr("Робот"))
    Decor.News -> listOf(tr("Кофе"), tr("Очки"), tr("Газета"), tr("Машинка"), tr("Радио"), tr("Будильник"), tr("Круассан"))
    Decor.Sea -> listOf(tr("Ракушка"), tr("Звезда"), tr("Сундук"), tr("Коралл"), tr("Медуза"), tr("Кораблик"), tr("Удильщик"), tr("Осьминог"))
    Decor.Clay -> listOf(tr("Улитка"), tr("Грибы"), tr("Кактус"), tr("Котик"), tr("Радуга"), tr("Кекс"), tr("Лягушка"))
    Decor.Frost -> listOf(tr("Ёлка"), tr("Снеговик"), tr("Подарки"), tr("Какао"), tr("Олень"), tr("Снежный шар"), tr("Пряник"), tr("Фонарь"))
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
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().height(80.dp))
                Box(Modifier.offset(y = (-2).dp)) { Plank(label, over, null) }
            }
            PropCarousel(decor, n, stage, placed, onGrab)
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
            .onPlaced { coords[0] = it }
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
    val label = tr("Расстановка")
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
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .semantics { contentDescription = label }
            .liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.98f, onClick = onClick)
            .fieldSurface(shape)
            .padding(top = 10.dp, bottom = 8.dp),
    ) {
        val w = maxWidth.value
        val sceneH = 64f
        val bookW = 26f
        val slotW = 34f
        val gap = 6f
        val start = w * 0.24f
        val slotX = start + bookW + gap
        val scale = 0.62f
        val iw = 60f * scale
        val ih = 76f * scale
        val sx = w * 0.80f; val sy = 2f
        val ex = slotX + (slotW - iw) / 2f; val ey = sceneH - ih
        val cx = (sx + ex) / 2f; val cy = -6f
        val move = androidx.compose.animation.core.FastOutSlowInEasing.transform((t / 0.5f).coerceIn(0f, 1f))
        val fade = when {
            t < 0.06f -> t / 0.06f
            t > 0.86f -> ((1f - t) / 0.14f).coerceIn(0f, 1f)
            else -> 1f
        }
        val u = 1f - move
        val px = u * u * sx + 2 * u * move * cx + move * move * ex
        val py = u * u * sy + 2 * u * move * cy + move * move * ey
        val slot = ((t - 0.5f) / 0.08f).coerceIn(0f, 1f)
        val lift = if (t < 0.5f) 0f else ((t - 0.5f) / 0.12f).coerceIn(0f, 1f)
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(sceneH.dp)) {
                val books = listOf(
                    Triple(start, 46f, Color(0xFF2E5A46)),
                    Triple(slotX + slotW + gap, 40f, Color(0xFF5A2E4A)),
                    Triple(slotX + slotW + gap + bookW + gap, 44f, Color(0xFF7A3B2E)),
                )
                books.forEach { (x, h, c) ->
                    Box(Modifier.offset(x.dp, (sceneH - h).dp).size(bookW.dp, h.dp).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(c))
                }
                Box(
                    Modifier.offset(slotX.dp, (sceneH - 42f).dp).size(slotW.dp, 42.dp).drawBehind {
                        drawRoundRect(
                            accent.copy(alpha = 0.9f * (1f - slot)),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.4.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                        )
                    },
                )
                androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                    if (t < 0.5f) {
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo((sx + iw / 2).dp.toPx(), (sy + ih / 2).dp.toPx())
                            quadraticTo((cx + iw / 2).dp.toPx(), (cy + ih / 2).dp.toPx(), (ex + iw / 2).dp.toPx(), (ey + ih / 2).dp.toPx())
                        }
                        drawPath(path, accent.copy(alpha = 0.7f * fade), style = androidx.compose.ui.graphics.drawscope.Stroke(1.4.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
                    }
                }
                Box(
                    Modifier
                        .offset(px.dp, py.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            alpha = fade
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        },
                ) { ShelfProp(decor, kind) }
                Icon(
                    AppIcons.Gesture,
                    null,
                    tint = AppColors.Text.copy(alpha = fade * (1f - lift)),
                    modifier = Modifier.offset((px + iw * 0.6f).dp, (py + ih * 0.35f - lift * 10f).dp).size(22.dp),
                )
            }
            Plank(null, false, null)
        }
    }
}

suspend fun runWiggle() {
    while (true) {
        ShelfEditor.wiggle.snapTo(0f)
        ShelfEditor.wiggle.animateTo((2 * Math.PI).toFloat(), tween(1400, easing = LinearEasing))
    }
}

@Composable
private fun PropCarousel(decor: Decor, n: Int, stage: Int, placed: Map<Int, Int>, onGrab: (Int, Offset, Offset) -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val feedback = LocalFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current
    val accent = AppColors.Accent
    val pos = remember(decor) { androidx.compose.animation.core.Animatable(0f) }
    val step = with(density) { 96.dp.toPx() }
    val itemW = 86.dp
    var lastTick by remember(decor) { mutableIntStateOf(0) }
    val loop = n >= 5
    fun wrap(i: Int): Int = if (n <= 0) 0 else ((i % n) + n) % n
    val tick = if (loop) wrap(kotlin.math.round(pos.value).toInt()) else kotlin.math.round(pos.value).toInt().coerceIn(0, (n - 1).coerceAtLeast(0))
    if (tick != lastTick) {
        lastTick = tick
        androidx.compose.runtime.SideEffect {
            feedback?.prop(decor, tick, place = false)
            view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        }
    }
    fun settle(target: Float) {
        scope.launch { pos.animateTo(if (loop) target else target.coerceIn(0f, (n - 1).coerceAtLeast(0).toFloat()), androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 300f, visibilityThreshold = FINE)) }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(130.dp)
            .pointerInput(n) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    scope.launch { pos.stop() }
                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    val mid = size.width / 2f
                    var dragging = false
                    var travel = 0f
                    var cur = pos.value
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!dragging && change.isConsumed) break
                        if (!change.pressed) {
                            if (dragging) {
                                val v = tracker.calculateVelocity().x
                                settle(kotlin.math.round(cur - v / step * 0.18f))
                            } else {
                                val dx = down.position.x - mid
                                if (kotlin.math.abs(dx) > itemW.toPx() / 2f) settle(kotlin.math.round(pos.value) + kotlin.math.sign(dx) * kotlin.math.max(1f, kotlin.math.round(kotlin.math.abs(dx) / step)))
                            }
                            break
                        }
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val delta = change.position.x - change.previousPosition.x
                        travel += delta
                        if (!dragging && kotlin.math.abs(travel) > slop) {
                            dragging = true
                            cur = pos.value
                        }
                        if (dragging) {
                            change.consume()
                            cur = if (loop) cur - delta / step else (cur - delta / step).coerceIn(-0.35f, (n - 1) + 0.35f)
                            scope.launch { pos.snapTo(cur) }
                        }
                    }
                }
            },
    ) {
        val centre = kotlin.math.round(pos.value).toInt()
        val slots = if (loop) ((centre - 3)..(centre + 3)).toList() else (0 until n).toList()
        slots.sortedByDescending { kotlin.math.abs(it - pos.value) }.forEach { slot ->
            val kind = if (loop) wrap(slot) else slot
            androidx.compose.runtime.key(slot) {
                val count = placed[kind] ?: 0
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .width(itemW)
                        .graphicsLayer {
                            val d = slot - pos.value
                            val k = kotlin.math.min(1f, kotlin.math.abs(d))
                            translationX = d * step
                            alpha = (1f - 0.45f * k) * (1f - (kotlin.math.abs(d) - 2.2f).coerceIn(0f, 1f))
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TrayItem(
                        decor,
                        kind,
                        stage,
                        Modifier.fillMaxWidth().height(80.dp).graphicsLayer {
                            val k = kotlin.math.min(1f, kotlin.math.abs(slot - pos.value))
                            val sc = 1f - 0.22f * k
                            scaleX = sc
                            scaleY = sc
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                        },
                        onGrab,
                    )
                    Box(Modifier.height(24.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text(propName(decor, kind), color = AppColors.Text, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (count > 0) Text(" ×$count", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
