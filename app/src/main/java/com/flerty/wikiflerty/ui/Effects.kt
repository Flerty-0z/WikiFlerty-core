package com.flerty.wikiflerty.ui

import androidx.compose.foundation.layout.height
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.composed
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class Piece(
    val angle: Float,
    val speed: Float,
    val size: Float,
    val color: Int,
    val delay: Float,
    val spin: Float,
    val sway: Float,
    val x: Float,
)

private fun pieces(seed: Int, count: Int, colors: Int): List<Piece> {
    val r = Random(seed)
    return List(count) {
        Piece(
            angle = r.nextFloat() * 2f * PI.toFloat(),
            speed = 0.55f + r.nextFloat() * 0.6f,
            size = 0.6f + r.nextFloat() * 0.8f,
            color = r.nextInt(colors),
            delay = r.nextFloat() * 0.2f,
            spin = (r.nextFloat() - 0.5f) * 900f,
            sway = r.nextFloat() * 2f * PI.toFloat(),
            x = r.nextFloat(),
        )
    }
}

private fun DrawScope.sparkle(center: Offset, radius: Float, color: Color) {
    val p = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(p, color)
}

@Composable
private fun rememberRun(trigger: Int, durationMs: Int, linear: Boolean = false): Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val progress = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (trigger <= 0 || !Motion.enabled) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMs, easing = if (linear) LinearEasing else LinearOutSlowInEasing))
    }
    return progress
}

@Composable
fun Modifier.sparkBurst(trigger: Int, colors: List<Color>, count: Int = 12, reach: Float = 1.1f, durationMs: Int = 650): Modifier {
    val progress = rememberRun(trigger, (durationMs * 1.35f).toInt())
    val list = remember(trigger, count) { pieces(trigger * 31 + 7, count, colors.size) }
    val unit = LocalDensity.current.density
    return drawWithContent {
        drawContent()
        val p = progress.value
        if (p >= 1f) return@drawWithContent
        val base = size.minDimension
        val c = center
        val lead = colors.first()
        val flash = ((p) / 0.3f).coerceIn(0f, 1f)
        if (flash < 1f) {
            val hr = base * (0.55f + 0.5f * flash)
            drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color.White.copy(alpha = 0.35f * (1f - flash)), lead.copy(alpha = 0.22f * (1f - flash)), Color.Transparent), c, hr), hr, c)
        }
        val wave = (p / 0.55f).coerceIn(0f, 1f)
        if (wave < 1f) {
            val e = 1f - (1f - wave) * (1f - wave)
            drawCircle(lead.copy(alpha = 0.55f * (1f - wave)), base * (0.35f + reach * 0.75f * e), c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = (2.4f * (1f - wave) + 0.5f) * unit))
        }
        val rays = 6
        val rayT = (p / 0.45f).coerceIn(0f, 1f)
        if (rayT < 1f) {
            for (k in 0 until rays) {
                val ang = k * 2f * PI.toFloat() / rays + trigger * 0.7f
                val from = base * (0.32f + 0.45f * rayT)
                val to = from + base * 0.42f * (1f - rayT) * reach
                drawLine(
                    Color.White.copy(alpha = 0.6f * (1f - rayT)),
                    Offset(c.x + cos(ang) * from, c.y + sin(ang) * from),
                    Offset(c.x + cos(ang) * to, c.y + sin(ang) * to),
                    strokeWidth = 1.6f * unit * (1f - rayT * 0.5f),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
        }
        list.forEach { s ->
            val t = ((p - s.delay) / (1f - s.delay)).coerceIn(0f, 1f)
            if (t <= 0f || t >= 1f) return@forEach
            val travel = 1f - (1f - t) * (1f - t) * (1f - t)
            val d = base * (0.3f + reach * s.speed * travel)
            val o = Offset(c.x + cos(s.angle) * d, c.y + sin(s.angle) * d + t * t * base * 0.25f)
            val a = (1f - t) * (if (t < 0.08f) t / 0.08f else 1f)
            val twinkle = 0.75f + 0.25f * sin(t * 22f + s.sway)
            val r = base * 0.06f * s.size * (1f - t * 0.45f) * twinkle
            val color = colors[s.color]
            val back = Offset(c.x + cos(s.angle) * (d - base * 0.18f * (1f - t)), c.y + sin(s.angle) * (d - base * 0.18f * (1f - t)) + t * t * base * 0.25f)
            drawLine(color.copy(alpha = a * 0.35f), back, o, strokeWidth = r * 0.8f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawCircle(color.copy(alpha = a * 0.3f), r * 2.1f, o)
            if (s.size > 0.95f) {
                sparkle(o, r * 1.9f, color.copy(alpha = a))
                sparkle(o, r * 0.8f, Color.White.copy(alpha = a * 0.9f))
            } else {
                drawCircle(color.copy(alpha = a), r, o)
                drawCircle(Color.White.copy(alpha = a * 0.8f), r * 0.45f, o)
            }
        }
    }
}

@Composable
fun Modifier.confetti(trigger: Int, colors: List<Color>, count: Int = 70, durationMs: Int = 2600): Modifier {
    val progress = rememberRun(trigger, durationMs, linear = true)
    val list = remember(trigger) { pieces(trigger * 17 + 3, count, colors.size) }
    val unit = LocalDensity.current.density
    return drawWithContent {
        drawContent()
        val p = progress.value
        if (p >= 1f) return@drawWithContent
        val origin = Offset(size.width / 2f, size.height / 2f)
        val flash = (p / 0.12f).coerceIn(0f, 1f)
        if (flash < 1f) {
            val hr = 90f * unit * (0.5f + flash)
            drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color.White.copy(alpha = 0.4f * (1f - flash)), Color.Transparent), origin, hr), hr, origin)
        }
        list.forEachIndexed { i, s ->
            val t = ((p - s.delay * 0.5f) / (1f - s.delay * 0.5f)).coerceIn(0f, 1f)
            if (t <= 0f) return@forEachIndexed
            val time = t * 2.4f
            val vx = cos(s.angle) * 260f * s.speed * unit
            val vy = -(220f + 260f * s.speed) * unit * (0.6f + 0.4f * kotlin.math.abs(sin(s.angle)))
            val g = 420f * unit
            val drag = 1f / (1f + time * 0.9f)
            val x = origin.x + vx * time * drag + sin(time * 5f + s.sway) * 10f * unit
            val y = origin.y + vy * time * drag + 0.5f * g * time * time
            val a = if (t > 0.75f) (1f - t) / 0.25f else 1f
            val color = colors[s.color]
            val flip = cos(time * (4f + s.speed * 6f) + s.sway)
            val shade = 0.55f + 0.45f * kotlin.math.abs(flip)
            val tone = Color(color.red * shade, color.green * shade, color.blue * shade, color.alpha)
            when (i % 4) {
                0, 1 -> {
                    val w = 7f * unit * s.size
                    val h = 4f * unit * s.size * (0.2f + 0.8f * kotlin.math.abs(flip))
                    rotate(s.spin * t + s.sway * 57f, Offset(x, y)) {
                        drawRect(tone.copy(alpha = a), Offset(x - w / 2f, y - h / 2f), Size(w, h))
                        if (flip > 0.6f) drawRect(Color.White.copy(alpha = a * 0.35f * flip), Offset(x - w / 2f, y - h / 2f), Size(w, h * 0.35f))
                    }
                }
                2 -> {
                    val len = 14f * unit * s.size
                    val path = Path().apply {
                        moveTo(x - len / 2f, y)
                        cubicTo(x - len / 6f, y - 5f * unit * flip, x + len / 6f, y + 5f * unit * flip, x + len / 2f, y)
                    }
                    rotate(s.spin * t * 0.5f + s.sway * 57f, Offset(x, y)) {
                        drawPath(path, tone.copy(alpha = a), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f * unit, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    }
                }
                else -> {
                    val r = 3.2f * unit * s.size
                    val tw = 0.6f + 0.4f * sin(time * 14f + s.sway)
                    drawCircle(color.copy(alpha = a * 0.3f), r * 2f * tw, Offset(x, y))
                    sparkle(Offset(x, y), r * 1.6f * tw, color.copy(alpha = a))
                    sparkle(Offset(x, y), r * 0.6f * tw, Color.White.copy(alpha = a))
                }
            }
        }
    }
}

@Composable
fun Modifier.snowfall(trigger: Int, color: Color, count: Int = 34, durationMs: Int = 2400): Modifier {
    val progress = rememberRun(trigger, durationMs, linear = true)
    val list = remember(trigger) { pieces(trigger * 13 + 5, count, 1) }
    val unit = LocalDensity.current.density
    return drawWithContent {
        drawContent()
        val p = progress.value
        if (p >= 1f) return@drawWithContent
        list.forEach { s ->
            val t = ((p - s.delay) / (1f - s.delay)).coerceIn(0f, 1f)
            if (t <= 0f) return@forEach
            val x = s.x * size.width + sin(t * 6f + s.sway) * 9f * unit
            val y = -10f * unit + (size.height + 20f * unit) * t * (0.75f + s.speed * 0.35f)
            val a = (if (t < 0.15f) t / 0.15f else if (t > 0.8f) (1f - t) / 0.2f else 1f) * 0.9f
            val r = 2.2f * unit * s.size
            if (s.size > 1.1f) {
                rotate(t * 120f + s.spin * 0.1f, Offset(x, y)) {
                    for (k in 0 until 3) {
                        val ang = k * PI.toFloat() / 3f
                        val dx = cos(ang) * r * 1.8f
                        val dy = sin(ang) * r * 1.8f
                        drawLine(color.copy(alpha = a), Offset(x - dx, y - dy), Offset(x + dx, y + dy), strokeWidth = 1.2f * unit)
                    }
                }
            } else {
                drawCircle(color.copy(alpha = a), r, Offset(x, y))
            }
        }
    }
}

@Composable
fun Modifier.thawDrops(trigger: Int, color: Color, count: Int = 18, durationMs: Int = 1800): Modifier {
    val progress = rememberRun(trigger, durationMs, linear = true)
    val list = remember(trigger) { pieces(trigger * 19 + 11, count, 1) }
    val unit = LocalDensity.current.density
    return drawWithContent {
        drawContent()
        val p = progress.value
        if (p >= 1f) return@drawWithContent
        drawRect(color.copy(alpha = (1f - p) * 0.12f))
        list.forEach { s ->
            val t = ((p - s.delay * 1.5f) / (1f - s.delay * 1.5f)).coerceIn(0f, 1f)
            if (t <= 0f) return@forEach
            val x = s.x * size.width
            val y = size.height * 0.1f + size.height * 0.9f * t * t * (0.7f + s.speed * 0.3f)
            val a = (1f - t) * 0.85f
            val r = 2.4f * unit * s.size
            drawCircle(color.copy(alpha = a), r, Offset(x, y))
            drawOval(color.copy(alpha = a * 0.6f), Offset(x - r * 0.6f, y - r * 3.2f), Size(r * 1.2f, r * 3f))
        }
    }
}

@Composable
fun Modifier.riseIn(key: Any?, index: Int = 0): Modifier {
    val tag = key.toString()
    var played by remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val p = remember { Animatable(if (Motion.enabled && played != tag) 0f else 1f) }
    LaunchedEffect(tag) {
        if (!Motion.enabled || played == tag) {
            p.snapTo(1f)
            return@LaunchedEffect
        }
        played = tag
        p.snapTo(0f)
        if (index in 1..9) kotlinx.coroutines.delay(index * 35L)
        p.animateTo(1f, Motion.tween(380))
    }
    return graphicsLayer {
        val v = p.value
        alpha = v
        translationY = (1f - v) * 18f * density
        scaleX = 0.96f + 0.04f * v
        scaleY = 0.96f + 0.04f * v
    }
}



@Composable
fun FitText(
    text: String,
    color: Color,
    maxSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
    weight: androidx.compose.ui.text.font.FontWeight? = null,
    minSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit(maxSize.value * 0.72f, androidx.compose.ui.unit.TextUnitType.Sp),
) {
    androidx.compose.material3.Text(
        text,
        color = color,
        fontWeight = weight,
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
        autoSize = fitSize(minFontSize = minSize, maxFontSize = maxSize, stepSize = 0.25.sp2()),
    )
}

private fun Double.sp2(): androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)

fun Modifier.scrollReveal(delayMs: Int = 0): Modifier = composed {
    if (!Motion.enabled) return@composed this
    revealCore(96f, 28f, delayMs)
}

@Composable
private fun Modifier.revealCore(edgeDp: Float, liftDp: Float, delayMs: Int = 0, scaleFrom: Float = 0.95f, calmFirst: Boolean = false): Modifier {
    val density = LocalDensity.current
    val edge = with(density) { edgeDp.dp.toPx() }
    val lift = with(density) { liftDp.dp.toPx() }
    val calm = remember { calmFirst || android.os.SystemClock.uptimeMillis() < RevealClock.calmUntil }
    val placed = remember { booleanArrayOf(false) }
    val enter = remember { Animatable(if (calm) 1f else 0f) }
    val shown = remember { androidx.compose.runtime.mutableStateOf(calm) }
    val fromAbove = remember { androidx.compose.runtime.mutableStateOf(false) }
    val exit = remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    val away = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val ride = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val origin = remember { floatArrayOf(Float.NaN) }
    val reach = with(density) { 150.dp.toPx() }
    LaunchedEffect(shown.value) {
        if (shown.value) enter.animateTo(1f, tween(Motion.ms(540), delayMillis = Motion.ms(delayMs), easing = androidx.compose.animation.core.FastOutSlowInEasing)) else enter.snapTo(0f)
    }
    LaunchedEffect(away.longValue) {
        val since = away.longValue
        if (since == 0L) return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        if (away.longValue == since) shown.value = false
    }
    return this
        .onGloballyPositioned { c ->
            if (!c.isAttached) return@onGloballyPositioned
            val bounds = c.boundsInWindow()
            val top = c.positionInWindow().y
            val h = c.size.height.toFloat()
            val visible = bounds.height > 0.5f && bounds.width > 0.5f
            val hiddenTop = (bounds.top - top).coerceAtLeast(0f)
            if (!placed[0]) {
                placed[0] = true
                if (calmFirst && !visible) shown.value = false
            }
            if (!shown.value && visible) {
                fromAbove.value = hiddenTop > 1f
                origin[0] = top
                ride.floatValue = 0f
                shown.value = true
            } else if (shown.value && !visible) {
                if (away.longValue == 0L) away.longValue = android.os.SystemClock.uptimeMillis()
            }
            if (visible && away.longValue != 0L) away.longValue = 0L
            if (!RevealClock.scrolling) {
                if (ride.floatValue == 0f) origin[0] = top
            } else if (visible && ride.floatValue < 1f && !origin[0].isNaN()) {
                val gone = (kotlin.math.abs(top - origin[0]) / reach).coerceIn(0f, 1f)
                if (gone > ride.floatValue) ride.floatValue = gone
            }
            exit.floatValue = if (hiddenTop <= 0f) 1f else ((h - hiddenTop) / minOf(edge, h)).coerceIn(0f, 1f)
        }
        .graphicsLayer {
            val v = maxOf(enter.value, ride.floatValue)
            alpha = v * exit.floatValue
            translationY = (1f - v) * lift * (if (fromAbove.value) -1f else 1f)
            if (scaleFrom < 1f) {
                val sc = scaleFrom + (1f - scaleFrom) * v
                scaleX = sc
                scaleY = sc
            }
        }
}

class Replay {
    var turn by androidx.compose.runtime.mutableIntStateOf(0)
    internal var away = false
}

@Composable
fun rememberReplay(): Replay = remember { Replay() }

fun Modifier.replays(replay: Replay): Modifier = this.onGloballyPositioned { c ->
    if (!c.isAttached || !Motion.enabled) return@onGloballyPositioned
    val b = c.boundsInWindow()
    if (b.height <= 0.5f || b.width <= 0.5f) replay.away = true
    else if (replay.away) {
        replay.away = false
        replay.turn++
    }
}

@Composable
fun rememberGrow(target: Float, replay: Replay, spec: androidx.compose.animation.core.AnimationSpec<Float>): Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val value = remember { Animatable(if (Motion.enabled) 0f else target) }
    val played = remember { intArrayOf(replay.turn) }
    LaunchedEffect(target, replay.turn) {
        if (played[0] != replay.turn) {
            played[0] = replay.turn
            value.snapTo(0f)
        }
        value.animateTo(target, spec)
    }
    return value
}

fun Modifier.popIn(delayMs: Int = 260): Modifier = composed {
    if (!Motion.enabled) return@composed this
    val replay = rememberReplay()
    val pop = remember { Animatable(0f) }
    LaunchedEffect(replay.turn) {
        pop.snapTo(0f)
        kotlinx.coroutines.delay(Motion.ms(delayMs).toLong())
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 380f, visibilityThreshold = FINE))
    }
    this.replays(replay).graphicsLayer {
        val v = pop.value
        scaleX = v
        scaleY = v
        alpha = v.coerceIn(0f, 1f)
    }
}

val LocalInReveal = androidx.compose.runtime.staticCompositionLocalOf { false }

fun Modifier.scrollPulse(): Modifier = nestedScroll(RevealClock.pulse)

object RevealClock {
    @Volatile var calmUntil = 0L
    @Volatile var scrolledAt = 0L

    val pulse = object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
            if (available.y != 0f) scrolledAt = android.os.SystemClock.uptimeMillis()
            return Offset.Zero
        }
    }

    val scrolling: Boolean get() = android.os.SystemClock.uptimeMillis() - scrolledAt < 70
    fun calm(ms: Long = 520) {
        val t = android.os.SystemClock.uptimeMillis() + ms
        if (t > calmUntil) calmUntil = t
    }
}

fun androidx.compose.foundation.lazy.LazyListScope.revealItem(key: Any, content: @Composable () -> Unit) {
    item(key = key) { Reveal(content) }
}

@Composable
fun RevealOnView(content: @Composable () -> Unit) {
    var seen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(!Motion.enabled) }
    var gen by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var lock by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val away = remember { booleanArrayOf(false) }
    val last = remember { intArrayOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    if (seen) {
        androidx.compose.runtime.LaunchedEffect(gen) {
            if (gen == 0) return@LaunchedEffect
            kotlinx.coroutines.delay(1400)
            lock = 0
        }
        androidx.compose.foundation.layout.Box(
            Modifier
                .then(if (lock > 0) Modifier.height(with(density) { lock.toDp() }) else Modifier)
                .onGloballyPositioned { c ->
                    if (!c.isAttached || !Motion.enabled) return@onGloballyPositioned
                    if (lock == 0) last[0] = c.size.height
                    val b = c.boundsInWindow()
                    val visible = b.height > 0.5f && b.width > 0.5f
                    if (!visible) away[0] = true
                    else if (away[0]) {
                        away[0] = false
                        lock = last[0]
                        gen++
                    }
                },
        ) {
            androidx.compose.runtime.key(gen) { Reveal(content) }
        }
    } else {
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .onGloballyPositioned { c ->
                    if (!c.isAttached) return@onGloballyPositioned
                    val b = c.boundsInWindow()
                    if (b.height > 0.5f && b.width > 0.5f) seen = true
                },
        )
    }
}

@Composable
fun Reveal(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.scrollReveal()) {
        androidx.compose.runtime.CompositionLocalProvider(LocalInReveal provides true) { content() }
    }
}

fun Modifier.revealScroll(viewport: RevealViewport? = null, keep: androidx.compose.foundation.ScrollState? = null): Modifier = composed {
    val state = keep ?: androidx.compose.foundation.rememberScrollState()
    if (viewport != null) viewport.scroll = state
    this.fadeEdges({ state.canScrollBackward }, { state.canScrollForward }).verticalScroll(state)
}

fun Modifier.fadeEdges(canUp: () -> Boolean, canDown: () -> Boolean, top: androidx.compose.ui.unit.Dp = 26.dp, bottom: androidx.compose.ui.unit.Dp = 44.dp): Modifier = composed {
    val up by androidx.compose.animation.core.animateFloatAsState(if (canUp()) 1f else 0f, tween(220), label = "fade-up")
    val down by androidx.compose.animation.core.animateFloatAsState(if (canDown()) 1f else 0f, tween(220), label = "fade-down")
    this
        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val t = top.toPx()
            val b = bottom.toPx()
            if (up > 0f) {
                drawRect(
                    androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black.copy(alpha = 1f - up), 1f to Color.Black, startY = 0f, endY = t),
                    size = Size(size.width, t),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                )
            }
            if (down > 0f) {
                drawRect(
                    androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black, 1f to Color.Black.copy(alpha = 1f - down), startY = size.height - b, endY = size.height),
                    topLeft = Offset(0f, size.height - b),
                    size = Size(size.width, b),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                )
            }
        }
}

class RevealViewport {
    var coords: androidx.compose.ui.layout.LayoutCoordinates? = null
    var scroll: androidx.compose.foundation.ScrollState? = null
    val since: Long = android.os.SystemClock.uptimeMillis()
}

val LocalRevealViewport = androidx.compose.runtime.staticCompositionLocalOf<RevealViewport?> { null }

fun Modifier.revealViewport(viewport: RevealViewport): Modifier = this.onPlaced { viewport.coords = it }

fun Modifier.sheetReveal(): Modifier = composed {
    val viewport = LocalRevealViewport.current
    if (!Motion.enabled) return@composed this
    if (viewport == null) {
        if (LocalInReveal.current) return@composed this
        return@composed revealCore(96f, 22f)
    }
    if (LocalInReveal.current) return@composed this
    val age = remember { android.os.SystemClock.uptimeMillis() - viewport.since }
    revealCore(96f, 22f, calmFirst = age < 700)
}

@Composable
fun Appear(
    visible: Boolean,
    modifier: Modifier = Modifier,
    spacing: androidx.compose.ui.unit.Dp = 0.dp,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = androidx.compose.animation.expandVertically(Motion.tween(320), expandFrom = androidx.compose.ui.Alignment.Top) +
            androidx.compose.animation.fadeIn(Motion.tween(260, 80)),
        exit = androidx.compose.animation.fadeOut(Motion.tween(160)) +
            androidx.compose.animation.shrinkVertically(Motion.tween(280), shrinkTowards = androidx.compose.ui.Alignment.Top),
    ) {
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(spacing),
        ) { content() }
    }
}

@Composable
fun <T : Any> AppearValue(value: T?, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val last = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(value, androidx.compose.runtime.neverEqualPolicy()) }
    if (value != null && last.value != value) last.value = value
    Appear(value != null, modifier) { (value ?: last.value)?.let { content(it) } }
}

@Composable
fun Pop(visible: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = androidx.compose.animation.scaleIn(Motion.springFine(), initialScale = 0.3f) + androidx.compose.animation.fadeIn(Motion.tween(160)),
        exit = androidx.compose.animation.scaleOut(Motion.tween(150), targetScale = 0.3f) + androidx.compose.animation.fadeOut(Motion.tween(130)),
    ) { content() }
}

@Composable
fun <T> Morph(
    target: T,
    modifier: Modifier = Modifier,
    contentAlignment: androidx.compose.ui.Alignment = androidx.compose.ui.Alignment.TopStart,
    content: @Composable androidx.compose.animation.AnimatedContentScope.(T) -> Unit,
) {
    androidx.compose.animation.AnimatedContent(
        targetState = target,
        modifier = modifier,
        contentAlignment = contentAlignment,
        transitionSpec = {
            (
                androidx.compose.animation.fadeIn(Motion.tween(260, 90)) +
                    androidx.compose.animation.slideInVertically(Motion.tween(320)) { it / 14 }
                ) togetherWith androidx.compose.animation.fadeOut(Motion.tween(140)) using
                androidx.compose.animation.SizeTransform(clip = false) { _, _ -> Motion.tween(320) }
        },
        label = "morph",
        content = content,
    )
}

@Composable
fun pulseWhile(
    active: Boolean,
    from: Float,
    to: Float,
    spec: androidx.compose.animation.core.InfiniteRepeatableSpec<Float>,
    idle: Float = to,
): androidx.compose.runtime.State<Float> {
    val still = remember(idle) { androidx.compose.runtime.mutableFloatStateOf(idle) }
    if (!active) return still
    return androidx.compose.animation.core.rememberInfiniteTransition(label = "pulse").animateFloat(from, to, spec, label = "pulse")
}

@Composable
fun throttledClock(animated: Boolean, wrapSeconds: Int, shelf: Boolean = false, every: Int = 0): androidx.compose.runtime.State<Float> {
    val wrap = wrapSeconds * 1000L
    val live = animated && Motion.enabled
    if (live) {
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        androidx.compose.runtime.DisposableEffect(scope) {
            ClockTicker.enter(scope)
            onDispose { ClockTicker.leave(scope) }
        }
    }
    return remember<androidx.compose.runtime.State<Float>>(wrap, shelf, live, every) {
        if (!live) androidx.compose.runtime.mutableFloatStateOf(if (shelf) SharedClock.shelfSeconds(wrap) else SharedClock.seconds(wrap))
        else androidx.compose.runtime.derivedStateOf {
            val now = if (shelf) ClockTicker.shelf.longValue else ClockTicker.global.longValue
            ((if (every > 0) now / every * every else now) % wrap) / 1000f
        }
    }
}

object ClockTicker {
    val global = androidx.compose.runtime.mutableLongStateOf(SharedClock.millis())
    val shelf = androidx.compose.runtime.mutableLongStateOf(SharedClock.shelfMillis())
    private val users = ArrayList<kotlinx.coroutines.CoroutineScope>()
    private var owner: kotlinx.coroutines.CoroutineScope? = null
    private var job: kotlinx.coroutines.Job? = null

    fun enter(scope: kotlinx.coroutines.CoroutineScope) {
        users += scope
        if (job == null) start(scope)
    }

    fun leave(scope: kotlinx.coroutines.CoroutineScope) {
        users -= scope
        if (owner === scope) {
            job?.cancel()
            job = null
            owner = null
            users.lastOrNull()?.let { start(it) }
        }
    }

    private fun tick() {
        if (!SharedClock.held) shelf.longValue = SharedClock.shelfMillis()
        if (!SharedClock.covered) global.longValue = SharedClock.millis()
    }

    private fun start(scope: kotlinx.coroutines.CoroutineScope) {
        owner = scope
        tick()
        job = scope.launch {
            while (true) {
                if (SharedClock.held && SharedClock.covered) {
                    kotlinx.coroutines.delay(90)
                    continue
                }
                kotlinx.coroutines.delay(20)
                androidx.compose.runtime.withFrameNanos { }
                tick()
            }
        }
    }
}

private class ClockPause(start: Long) {
    private var count = 0
    private var last = start
    private var virtual = 0.0
    private var rate = 1.0

    val paused: Boolean get() = count > 0 && rate <= 0.0

    fun hold() {
        advance()
        count++
    }

    fun release() {
        advance()
        if (count > 0) count--
    }

    private fun advance() {
        val now = System.nanoTime()
        val dt = (now - last) / 1_000_000.0
        last = now
        if (dt <= 0.0) return
        val target = if (count > 0) 0.0 else 1.0
        val from = rate
        val to = if (target > from) minOf(target, from + dt / RAMP_MS) else maxOf(target, from - dt / RAMP_MS)
        virtual += dt * (from + to) / 2.0
        rate = to
    }

    fun millis(): Long {
        advance()
        return virtual.toLong()
    }

    private companion object {
        const val RAMP_MS = 280.0
    }
}

object SharedClock {
    private val start = System.nanoTime()
    private val global = ClockPause(start)
    private val shelf = ClockPause(start)

    val held: Boolean get() = shelf.paused
    val covered: Boolean get() = global.paused

    fun hold() = shelf.hold()

    fun release() = shelf.release()

    fun cover() {
        global.hold()
        shelf.hold()
    }

    fun uncover() {
        global.release()
        shelf.release()
    }

    fun millis(): Long = global.millis()

    fun seconds(wrapMs: Long): Float = (global.millis() % wrapMs) / 1000f

    fun shelfMillis(): Long = shelf.millis()

    fun shelfSeconds(wrapMs: Long): Float = (shelfMillis() % wrapMs) / 1000f
}

@Composable
fun Modifier.countPop(count: Int, colors: List<Color>, sparks: Int = 8, reach: Float = 1.5f): Modifier {
    val pop = remember { Animatable(1f) }
    var seen by remember { androidx.compose.runtime.mutableIntStateOf(count) }
    var spark by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(count) {
        if (count == seen) return@LaunchedEffect
        if (count > seen) spark++
        seen = count
        if (!Motion.enabled) return@LaunchedEffect
        pop.dip(1.28f)
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 500f, visibilityThreshold = FINE))
    }
    return graphicsLayer { scaleX = pop.value; scaleY = pop.value }.sparkBurst(spark, colors, count = sparks, reach = reach)
}

@Composable
fun animatedShare(target: Float, delayMs: Int = 0, durationMs: Int = 650): Float {
    var shown by remember { androidx.compose.runtime.mutableStateOf(!Motion.enabled) }
    LaunchedEffect(Unit) { shown = true }
    val v by androidx.compose.animation.core.animateFloatAsState(if (shown) target else 0f, Motion.tween(durationMs, delayMs), label = "share")
    return v
}

fun Modifier.fadeEdgesH(canStart: () -> Boolean, canEnd: () -> Boolean, edge: androidx.compose.ui.unit.Dp = 28.dp): Modifier = composed {
    val a by androidx.compose.animation.core.animateFloatAsState(if (canStart()) 1f else 0f, tween(220), label = "fade-start")
    val b by androidx.compose.animation.core.animateFloatAsState(if (canEnd()) 1f else 0f, tween(220), label = "fade-end")
    this
        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val e = edge.toPx()
            if (a > 0f) drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Black.copy(alpha = 1f - a), 1f to Color.Black, startX = 0f, endX = e), size = Size(e, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            if (b > 0f) drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Black, 1f to Color.Black.copy(alpha = 1f - b), startX = size.width - e, endX = size.width), topLeft = Offset(size.width - e, 0f), size = Size(e, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }
}
