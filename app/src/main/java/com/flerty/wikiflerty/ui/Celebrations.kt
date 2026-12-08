package com.flerty.wikiflerty.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val CelebrateGold = Color(0xFFF2C14E)
val CelebrateFire = Color(0xFFFF8A4C)
val CelebrateSky = Color(0xFF9FD6FF)

object Celebrations {
    private var store: SharedPreferences? = null
    private fun prefs(context: Context) = store ?: context.applicationContext.getSharedPreferences("celebrations", Context.MODE_PRIVATE).also { store = it }

    fun claim(context: Context, key: String): Boolean {
        val p = prefs(context)
        if (p.getBoolean(key, false)) return false
        p.edit().putBoolean(key, true).apply()
        return true
    }

    fun grew(context: Context, key: String, value: Long): Long {
        val p = prefs(context)
        val old = p.getLong(key, -1L)
        if (old != value) p.edit().putLong(key, value).apply()
        return if (old >= 0 && value > old) value - old else 0L
    }

    fun fresh(context: Context, key: String, items: Set<String>): Set<String> {
        val p = prefs(context)
        val old = p.getStringSet(key, null)?.toSet()
        if (old != items) p.edit().putStringSet(key, items).apply()
        return if (old == null) emptySet() else items - old
    }
}

@Composable
fun rememberCelebration(key: Any?, enabled: Boolean = true, should: (Context) -> Boolean): Int {
    val context = LocalContext.current
    var trigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(key, enabled) {
        if (!enabled) return@LaunchedEffect
        if (should(context) && Motion.enabled) trigger++
    }
    return trigger
}

@Composable
fun celebrationRun(trigger: Int, durationMs: Int, delayMs: Int = 0, sound: FeedbackSound? = null, soundAt: Int = 0): Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val progress = remember { Animatable(1f) }
    val feedback = LocalFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(trigger) {
        if (trigger <= 0) return@LaunchedEffect
        progress.snapTo(0f)
        if (sound != null) scope.launch {
            kotlinx.coroutines.delay((delayMs + soundAt).toLong())
            feedback?.play(sound, view)
        }
        if (delayMs > 0) kotlinx.coroutines.delay(delayMs.toLong())
        progress.animateTo(1f, tween(durationMs, easing = LinearEasing))
    }
    return progress
}

fun phase(p: Float, from: Float, to: Float): Float = ((p - from) / (to - from)).coerceIn(0f, 1f)

private fun easeOut(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x)
private fun easeInOut(x: Float) = if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).let { it * it * it } / 2f

private fun hash(i: Int, salt: Int): Float {
    var x = i * 374761393 + salt * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    return ((x xor (x ushr 16)) and 0xFFFFFF) / 16777215f
}

fun DrawScope.drawStar(center: Offset, radius: Float, color: Color, turn: Float = 0f) {
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) radius else radius * 0.45f
        val a = i * PI.toFloat() / 5f - PI.toFloat() / 2f + turn
        val x = center.x + cos(a) * r
        val y = center.y + sin(a) * r
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}

fun Modifier.glowFrame(alpha: () -> Float, color: Color, corner: Dp): Modifier = drawWithContent {
    drawContent()
    val a = alpha()
    if (a <= 0f) return@drawWithContent
    val r = corner.toPx()
    for (i in 1..4) {
        val grow = i * 2.5.dp.toPx()
        drawRoundRect(
            color.copy(alpha = (a * 0.55f / i).coerceIn(0f, 1f)),
            topLeft = Offset(-grow / 2, -grow / 2),
            size = Size(size.width + grow, size.height + grow),
            cornerRadius = CornerRadius(r + grow / 2),
            style = Stroke(grow),
        )
    }
    drawRoundRect(color.copy(alpha = a.coerceIn(0f, 1f)), cornerRadius = CornerRadius(r), style = Stroke(1.5.dp.toPx()))
}

fun Modifier.goldSweep(progress: () -> Float): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val p = progress()
    if (p <= 0f || p >= 1f) return@drawWithContent
    val w = size.width
    val band = w * 0.45f
    val head = -band + (w + band * 2f) * easeInOut(phase(p, 0f, 0.55f))
    val stay = phase(p, 0.15f, 0.4f) * (1f - phase(p, 0.7f, 1f))
    drawRect(CelebrateGold.copy(alpha = 0.55f * stay), size = Size((head - band * 0.3f).coerceIn(0f, w), size.height), blendMode = BlendMode.SrcAtop)
    drawRect(
        Brush.horizontalGradient(listOf(Color.Transparent, CelebrateGold.copy(alpha = 0.95f), Color.White.copy(alpha = 0.7f), Color.Transparent), startX = head - band, endX = head + band * 0.4f),
        blendMode = BlendMode.SrcAtop,
    )
}

fun Modifier.fireRing(progress: () -> Float): Modifier = drawWithContent {
    drawContent()
    val p = progress()
    if (p <= 0f || p >= 1f) return@drawWithContent
    val c = Offset(size.width / 2f, size.height / 2f)
    val radius = size.minDimension / 2f + 5.dp.toPx()
    val run = phase(p, 0f, 0.78f)
    val fade = 1f - phase(p, 0.7f, 0.82f)
    if (fade > 0f) {
        val head = -PI.toFloat() / 2f + easeOut(run) * PI.toFloat() * 4.4f
        for (i in 0 until 36) {
            val a = head - i * 0.07f
            val wobble = sin(i * 1.7f + p * 40f) * 1.2.dp.toPx()
            val color = when {
                i < 6 -> CelebrateGold
                i < 18 -> CelebrateFire
                else -> AppColors.Accent
            }
            drawCircle(color.copy(alpha = (1f - i / 36f) * fade), (4.5f - i * 0.09f).coerceAtLeast(1f) * density, Offset(c.x + cos(a) * (radius + wobble), c.y + sin(a) * (radius + wobble)))
        }
    }
    val burst = phase(p, 0.78f, 1f)
    if (burst > 0f && burst < 1f) {
        drawCircle(CelebrateFire.copy(alpha = (1f - burst) * 0.9f), radius + radius * 1.4f * easeOut(burst), c, style = Stroke((1f - burst) * 5.dp.toPx() + 1f))
    }
}

fun Modifier.warmBloom(progress: () -> Float, color: Color = CelebrateGold): Modifier = drawBehind {
    val p = progress()
    if (p <= 0f || p >= 1f) return@drawBehind
    val a = sin(PI.toFloat() * p).coerceIn(0f, 1f)
    val r = size.maxDimension * 1.1f
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.8f * a), Color.Transparent), Offset(size.width / 2f, size.height / 2f), r), r, Offset(size.width / 2f, size.height / 2f))
}

fun Modifier.starTwinkle(progress: () -> Float, color: Color = CelebrateGold, count: Int = 7, reach: Float = 1.2f): Modifier = drawWithContent {
    drawContent()
    val p = progress()
    if (p <= 0f || p >= 1f) return@drawWithContent
    val c = Offset(size.width / 2f, size.height / 2f)
    for (i in 0 until count) {
        val start = hash(i, 3) * 0.35f
        val q = phase(p, start, start + 0.55f)
        if (q <= 0f || q >= 1f) continue
        val a = hash(i, 7) * PI.toFloat() * 2f
        val d = size.minDimension * reach * (0.45f + 0.5f * easeOut(q))
        val pos = Offset(c.x + cos(a) * d, c.y + sin(a) * d - q * 14.dp.toPx())
        drawStar(pos, (5f + hash(i, 11) * 5f) * density * (1f - q * 0.4f), (if (i % 3 == 0) Color.White else color).copy(alpha = 1f - q), q * 3f)
    }
}

fun Modifier.waveShine(progress: () -> Float, second: Color, corner: Dp): Modifier = drawWithContent {
    drawContent()
    val p = progress()
    if (p <= 0f || p >= 1f) return@drawWithContent
    clipRect {
        listOf(Triple(0f, 0.5f, Color.White.copy(alpha = 0.42f)), Triple(0.35f, 0.9f, second.copy(alpha = 0.5f))).forEach { (from, to, color) ->
            val q = phase(p, from, to)
            if (q > 0f && q < 1f) {
                val band = size.width * 0.28f
                val x = -band + (size.width + band * 2f) * easeInOut(q)
                rotate(-18f, Offset(x, size.height / 2f)) {
                    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, color, Color.Transparent), startX = x - band, endX = x + band), topLeft = Offset(x - band, -size.height), size = Size(band * 2f, size.height * 3f))
                }
            }
        }
    }
}

fun Modifier.risingDrops(progress: () -> Float, target: DrawScope.(Size) -> Offset, color: Color = CelebrateSky, count: Int = 36): Modifier = drawWithContent {
    drawContent()
    val p = progress()
    if (p <= 0f || p >= 1f) return@drawWithContent
    val t = target(this, size)
    for (i in 0 until count) {
        val start = hash(i, 5) * 0.5f
        val q = phase(p, start, start + 0.38f)
        if (q <= 0f || q >= 1f) continue
        val sx = hash(i, 9) * size.width
        val sy = size.height * (0.75f + hash(i, 13) * 0.35f)
        val k = easeInOut(q)
        val pos = Offset(sx + (t.x - sx) * k, sy + (t.y - sy) * k)
        drawCircle((if (i % 2 == 0) color else Color.White).copy(alpha = 1f - q * 0.5f), 2.6.dp.toPx(), pos)
    }
    val glow = phase(p, 0.2f, 0.55f) * (1f - phase(p, 0.75f, 1f))
    if (glow > 0f) {
        val r = 46.dp.toPx()
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.75f * glow), Color.Transparent), t, r), r, t)
    }
}

fun Modifier.penWrite(progress: () -> Float, ink: Color, nib: Color = CelebrateGold): Modifier = drawWithContent {
    val p = progress()
    if (p >= 1f) {
        drawContent()
        return@drawWithContent
    }
    val show = phase(p, 0.62f, 0.9f)
    if (show > 0f) {
        val lift = (1f - easeOut(show)) * 18.dp.toPx()
        translate(0f, lift) { this@drawWithContent.drawContent() }
    }
    val w = phase(p, 0f, 0.6f)
    val fadeLine = 1f - phase(p, 0.7f, 0.95f)
    if (w > 0f && fadeLine > 0f) {
        val y = size.height / 2f
        val x0 = size.width * 0.08f
        val x1 = x0 + (size.width * 0.84f) * w
        val path = Path()
        var x = x0
        path.moveTo(x0, y)
        while (x < x1) {
            x += 3.dp.toPx()
            path.lineTo(x, y + sin((x - x0) / (9.dp.toPx())) * 5.dp.toPx())
        }
        drawPath(path, ink.copy(alpha = fadeLine), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        if (w < 1f) {
            val tip = Offset(x1, y + sin((x1 - x0) / (9.dp.toPx())) * 5.dp.toPx())
            rotate(-35f, tip) {
                val pen = Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(tip.x + 6.dp.toPx(), tip.y - 26.dp.toPx())
                    lineTo(tip.x - 6.dp.toPx(), tip.y - 26.dp.toPx())
                    close()
                }
                drawPath(pen, nib)
            }
        }
    }
    val ring = phase(p, 0.55f, 0.9f)
    if (ring > 0f && ring < 1f) {
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(ink.copy(alpha = (1f - ring) * 0.8f), 12.dp.toPx() + size.width * 0.45f * easeOut(ring), c, style = Stroke((1f - ring) * 3.dp.toPx() + 1f))
    }
}

fun Modifier.greenFill(progress: () -> Float, corner: Dp): Modifier = drawWithContent {
    drawContent()
    val p = progress()
    if (p <= 0f || p >= 1f) return@drawWithContent
    val k = easeOut(phase(p, 0f, 0.45f))
    val fade = 1f - phase(p, 0.75f, 1f)
    drawRoundRect(
        Brush.horizontalGradient(listOf(Color(0xFF7ED59A).copy(alpha = 0.05f * fade), Color(0xFF7ED59A).copy(alpha = 0.32f * fade)), endX = size.width * k),
        size = Size(size.width * k, size.height),
        cornerRadius = CornerRadius(corner.toPx()),
    )
    for (i in 0 until 10) {
        val q = phase(p, 0.05f + i * 0.04f, 0.45f + i * 0.04f)
        if (q <= 0f || q >= 1f) continue
        drawStar(Offset(size.width * (0.05f + i * 0.095f), -q * 16.dp.toPx()), 5.dp.toPx(), (if (i % 2 == 0) CelebrateGold else Color(0xFF7ED59A)).copy(alpha = 1f - q), q * 3f)
    }
}

fun Modifier.starsToCover(progress: () -> Float, from: () -> Offset, color: Color = CelebrateGold, perStar: Boolean = false): Modifier = drawWithContent {
    drawContent()
    val p = progress()
    if (p <= 0f || p >= 1f) return@drawWithContent
    val f = from()
    val end = Offset(size.width / 2f, size.height / 2f)
    if (f != Offset.Unspecified) {
        for (i in 0 until 5) {
            val q = phase(p, i * 0.05f, 0.42f + i * 0.05f)
            if (q <= 0f || q >= 1f) continue
            val k = easeInOut(q)
            val start = Offset(f.x + (i - 2) * 21.dp.toPx(), f.y)
            val target = if (perStar) Offset(size.width * (i + 0.5f) / 5f, size.height / 2f) else end
            val pos = Offset(start.x + (target.x - start.x) * k, start.y + (target.y - start.y) * k - sin(PI.toFloat() * k) * 70.dp.toPx())
            drawStar(pos, 9.dp.toPx() * (1f - (if (perStar) 0.25f else 0.35f) * k), color, k * 4f)
        }
    }
    val land = phase(p, 0.5f, 0.85f)
    if (perStar) {
        for (i in 0 until 5) {
            val l = phase(p, 0.42f + i * 0.05f, 0.75f + i * 0.05f)
            if (l <= 0f || l >= 1f) continue
            val c = Offset(size.width * (i + 0.5f) / 5f, size.height / 2f)
            for (k in 0 until 4) {
                val a = k * PI.toFloat() / 2f + i
                val d = size.height * (0.5f + 1.1f * easeOut(l))
                drawStar(Offset(c.x + cos(a) * d, c.y + sin(a) * d), 3.dp.toPx() * (1f - l * 0.6f), (if (k % 2 == 0) Color.White else color).copy(alpha = 1f - l), l * 3f)
            }
        }
        return@drawWithContent
    }
    if (land > 0f && land < 1f) {
        for (i in 0 until 10) {
            val a = i * PI.toFloat() / 5f + hash(i, 5)
            val d = size.minDimension * (0.35f + 0.55f * easeOut(land))
            drawStar(Offset(end.x + cos(a) * d, end.y + sin(a) * d), (4f + hash(i, 9) * 4f) * density * (1f - land * 0.5f), (if (i % 3 == 0) Color.White else color).copy(alpha = 1f - land), land * 3f)
        }
    }
}

fun Modifier.traceFrame(progress: () -> Float, color: Color, corner: Dp): Modifier = drawWithContent {
    drawContent()
    val p = progress()
    if (p <= 0f) return@drawWithContent
    val fade = 1f - phase(p, 0.75f, 1f)
    if (fade <= 0f) return@drawWithContent
    val path = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner.toPx()))) }
    val measure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(path, false) }
    val part = Path()
    measure.getSegment(0f, measure.length * easeInOut(phase(p, 0f, 0.45f)), part, true)
    for (i in 1..3) drawPath(part, color.copy(alpha = fade * 0.22f / i), style = Stroke(i * 4.dp.toPx(), cap = StrokeCap.Round))
    drawPath(part, color.copy(alpha = fade), style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
}
