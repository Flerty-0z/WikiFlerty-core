package com.flerty.wikiflerty.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Paper = Color(0xFFEFE6D3)
private val PaperShade = Color(0xFFE2D6BF)
private val Ink = Color(0xFF2A2520)

@Composable
private fun Arrive(delayMs: Int, lift: Int = 18, content: @Composable () -> Unit) {
    val a = remember { Animatable(if (Motion.enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (a.value >= 1f) return@LaunchedEffect
        delay(Motion.ms(delayMs).toLong())
        a.animateTo(1f, tween(Motion.ms(560).coerceAtLeast(1), easing = FastOutSlowInEasing))
    }
    Box(
        Modifier.graphicsLayer {
            alpha = a.value
            translationY = (1f - a.value) * lift.dp.toPx()
            compositingStrategy = CompositingStrategy.ModulateAlpha
        },
    ) { content() }
}

@Composable
fun EmptyState(
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
    extra: @Composable ColumnScope.() -> Unit = {},
    scene: @Composable () -> Unit,
) {
    Column(
        modifier.padding(32.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Arrive(0, 30) { scene() }
        Spacer(Modifier.height(26.dp))
        Arrive(300) { Text(title, color = AppColors.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
        Spacer(Modifier.height(10.dp))
        Arrive(480) { Text(hint, color = AppColors.Muted, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center) }
        Arrive(660) { Column(horizontalAlignment = Alignment.CenterHorizontally) { extra() } }
    }
}

@Composable
fun QuillScene() {
    val accent = AppColors.Accent
    val loop = rememberInfiniteTransition(label = "quill")
    val t by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(2800, easing = LinearEasing), RepeatMode.Restart), label = "quill-t")
    val p = if (Motion.enabled) t else 0.72f
    Canvas(Modifier.size(width = 150.dp, height = 120.dp)) {
        val w = size.width
        val h = size.height
        rotate(-3f) {
            drawRoundRect(Color.Black.copy(alpha = 0.25f), Offset(10.dp.toPx(), 18.dp.toPx()), Size(w - 16.dp.toPx(), h - 22.dp.toPx()), CornerRadius(12.dp.toPx()))
            drawRoundRect(Paper, Offset(6.dp.toPx(), 12.dp.toPx()), Size(w - 16.dp.toPx(), h - 22.dp.toPx()), CornerRadius(12.dp.toPx()))
        }
        val path = Path()
        val x0 = 24.dp.toPx()
        val y0 = h * 0.6f
        val seg = 18.dp.toPx()
        path.moveTo(x0, y0)
        for (i in 0 until 5) {
            val sx = x0 + i * seg
            path.quadraticTo(sx + seg / 2f, y0 + (if (i % 2 == 0) -12f else 12f).dp.toPx() * 0.6f, sx + seg, y0)
        }
        val measure = PathMeasure()
        measure.setPath(path, false)
        val draw = (p / 0.75f).coerceIn(0f, 1f)
        val fade = if (p > 0.88f) 1f - (p - 0.88f) / 0.12f else 1f
        val part = Path()
        measure.getSegment(0f, measure.length * draw, part, true)
        drawPath(part, Ink.copy(alpha = fade), style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
        val tip = measure.getPosition(measure.length * draw)
        if (draw >= 1f) drawCircle(Ink.copy(alpha = fade), 3.2.dp.toPx(), Offset(tip.x + 6.dp.toPx(), tip.y + 3.dp.toPx()))
        translate(tip.x, tip.y) {
            rotate(18f + kotlin.math.sin(p * 30f) * 4f, Offset.Zero) {
                val q = Path().apply {
                    moveTo(0f, 0f)
                    cubicTo(4.dp.toPx(), -22.dp.toPx(), 18.dp.toPx(), -44.dp.toPx(), 30.dp.toPx(), -58.dp.toPx())
                    cubicTo(20.dp.toPx(), -36.dp.toPx(), 10.dp.toPx(), -16.dp.toPx(), 2.dp.toPx(), 1.dp.toPx())
                    close()
                }
                drawPath(q, accent)
                drawLine(Ink, Offset(0f, 0f), Offset(-2.dp.toPx(), 5.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

@Composable
fun MagnifierScene() {
    val accent = AppColors.Accent
    val loop = rememberInfiniteTransition(label = "lens")
    val t by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lens-t")
    val p = if (Motion.enabled) t else 0.5f
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = androidx.compose.ui.text.TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
    Canvas(Modifier.size(width = 160.dp, height = 110.dp)) {
        val cardW = 140.dp.toPx()
        val cardH = 46.dp.toPx()
        val cx = (size.width - cardW) / 2f
        val cy = size.height * 0.42f
        drawRoundRect(Paper, Offset(cx, cy), Size(cardW, cardH), CornerRadius(10.dp.toPx()))
        val letters = listOf("с", "л", "о", "?", "о")
        val step = cardW / (letters.size + 1)
        val lensX = cx + step * 0.6f + (cardW - step * 1.2f) * p
        letters.forEachIndexed { i, ch ->
            val lx = cx + step * (i + 1)
            val near = (1f - kotlin.math.abs(lensX - lx) / (step * 1.2f)).coerceIn(0f, 1f)
            val q = ch == "?"
            val zoom = 1f + near * (if (q) 0.7f else 0.25f)
            val layout = measurer.measure(ch, style.copy(color = if (q) androidx.compose.ui.graphics.lerp(Ink.copy(alpha = 0.6f), accent, near) else Ink))
            translate(lx - layout.size.width / 2f, cy + cardH / 2f - layout.size.height / 2f) {
                scale(zoom, Offset(layout.size.width / 2f, layout.size.height / 2f)) {
                    drawText(layout)
                }
            }
        }
        val r = 22.dp.toPx()
        val ly = cy + cardH / 2f - 4.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.08f), r, Offset(lensX, ly))
        drawCircle(accent, r, Offset(lensX, ly), style = Stroke(4.5.dp.toPx()))
        drawLine(accent, Offset(lensX + r * 0.72f, ly + r * 0.72f), Offset(lensX + r * 1.6f, ly + r * 1.9f), 7.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
fun StackScene() {
    val colors = listOf(AppColors.Accent, Color(0xFFE9B949), Color(0xFF7FC99A), Color(0xFF6F8FD0))
    val drops = remember { List(4) { Animatable(if (Motion.enabled) 0f else 1f) } }
    LaunchedEffect(Unit) {
        drops.forEachIndexed { i, a ->
            if (a.value < 1f) launch {
                delay(Motion.ms(150 + i * 220).toLong())
                a.animateTo(1f, keyframes {
                    durationMillis = Motion.ms(720).coerceAtLeast(1)
                    0f at 0
                    1.06f at (durationMillis * 0.6f).toInt()
                    0.98f at (durationMillis * 0.8f).toInt()
                    1f at durationMillis
                })
            }
        }
    }
    val loop = rememberInfiniteTransition(label = "stack")
    val sway by loop.animateFloat(-1f, 1f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "stack-sway")
    Canvas(Modifier.size(width = 150.dp, height = 120.dp)) {
        val bh = 20.dp.toPx()
        val gap = 3.dp.toPx()
        val base = size.height - 10.dp.toPx()
        drawOval(Color.Black.copy(alpha = 0.3f), Offset(size.width * 0.12f, base + 2.dp.toPx()), Size(size.width * 0.76f, 7.dp.toPx()))
        for (i in 0 until 4) {
            val v = drops[i].value
            val fall = (1f - v.coerceAtMost(1f)) * 140.dp.toPx()
            val bounce = if (v > 1f) -(v - 1f) * 60.dp.toPx() else 0f
            val bw = size.width * (0.8f - i * 0.05f)
            val x = (size.width - bw) / 2f + (if (i % 2 == 0) -6f else 6f).dp.toPx() + (if (i == 3 && Motion.enabled) sway * 2.dp.toPx() else 0f)
            val y = base - (i + 1) * (bh + gap) - fall + bounce
            val alpha = if (v <= 0f) 0f else 1f
            drawRoundRect(colors[i].copy(alpha = alpha), Offset(x, y), Size(bw, bh), CornerRadius(5.dp.toPx()))
            drawRoundRect(Color.Black.copy(alpha = 0.18f * alpha), Offset(x, y + bh - 5.dp.toPx()), Size(bw, 5.dp.toPx()), CornerRadius(5.dp.toPx()))
        }
    }
}

@Composable
fun Book3D(
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    spine: Color = AppColors.Accent,
    face: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val spineW = width * 0.12f
    val dark = androidx.compose.ui.graphics.lerp(spine, Color.Black, 0.45f)
    val light = androidx.compose.ui.graphics.lerp(spine, Color.White, 0.12f)
    Box(modifier.size(width + spineW, height)) {
        Canvas(Modifier.size(spineW + 1.dp, height)) {
            val w = size.width
            val h = size.height
            val tilt = 5.dp.toPx()
            val p = Path().apply {
                moveTo(0f, tilt)
                lineTo(w, 0f)
                lineTo(w, h)
                lineTo(0f, h - tilt)
                close()
            }
            drawPath(p, androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(dark, light, spine)))
            drawLine(Color.White.copy(alpha = 0.18f), Offset(w * 0.55f, tilt * 0.5f + 4.dp.toPx()), Offset(w * 0.55f, h - tilt * 0.5f - 4.dp.toPx()), 1.dp.toPx())
        }
        Box(
            Modifier
                .padding(start = spineW)
                .size(width, height)
                .graphicsLayer {
                    rotationY = 9f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    cameraDistance = 14f * density
                    shadowElevation = 10.dp.toPx()
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 8.dp, bottomEnd = 8.dp)
                    clip = true
                },
        ) {
            face()
            Canvas(Modifier.matchParentSize()) {
                drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.3f), Color.Transparent), endX = 10.dp.toPx()))
            }
        }
    }
}
