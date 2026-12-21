package com.flerty.wikiflerty.ui

import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val REST_X = 8f
private const val REST_Y = 26f

private fun faceBitmap(w: Int, h: Int, draw: (android.graphics.Canvas, Int, Int) -> Unit): Bitmap =
    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { draw(android.graphics.Canvas(it), w, h) }

private fun fallbackCover(title: String, author: String, tint: Int): Bitmap = faceBitmap(300, 450) { c, w, h ->
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), tint, android.graphics.Color.rgb(28, 26, 22), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 30f; isFakeBoldText = true }
    val layout = StaticLayout.Builder.obtain(title, 0, title.length, tp, w - 48).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(5).build()
    c.save()
    c.translate(24f, h * 0.3f)
    layout.draw(c)
    c.restore()
    if (author.isNotBlank()) {
        val ap = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(200, 255, 255, 255); textSize = 20f }
        val al = StaticLayout.Builder.obtain(author, 0, author.length, ap, w - 48).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(2).build()
        c.save()
        c.translate(24f, h * 0.78f)
        al.draw(c)
        c.restore()
    }
}

private fun spineBitmap(tint: Int): Bitmap = faceBitmap(40, 450) { c, w, h ->
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val dark = androidx.compose.ui.graphics.lerp(Color(tint), Color.Black, 0.45f).toArgb()
    val light = androidx.compose.ui.graphics.lerp(Color(tint), Color.White, 0.15f).toArgb()
    p.shader = LinearGradient(0f, 0f, w.toFloat(), 0f, intArrayOf(dark, light, tint, dark), floatArrayOf(0f, 0.35f, 0.7f, 1f), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(70, 255, 255, 255); strokeWidth = 2f }
    c.drawLine(0f, h * 0.08f, w.toFloat(), h * 0.08f, line)
    c.drawLine(0f, h * 0.92f, w.toFloat(), h * 0.92f, line)
}

private fun soft(b: Bitmap): Bitmap =
    if (android.os.Build.VERSION.SDK_INT >= 26 && b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b

private fun backBitmap(tint: Int, spine: Bitmap? = null, cover: Bitmap? = null): Bitmap = faceBitmap(300, 450) { c, w, h ->
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val source = spine ?: cover
    if (source != null && source.width > 1 && source.height > 1) {
        val small = runCatching {
            val soft = soft(source)
            if (spine != null) Bitmap.createScaledBitmap(soft, 3, 18, true)
            else {
                val m = android.graphics.Matrix().apply { preScale(-1f, 1f) }
                Bitmap.createBitmap(Bitmap.createScaledBitmap(soft, 8, 12, true), 0, 0, 8, 12, m, true)
            }
        }.getOrNull()?.let { soft(it) }
        if (small != null) {
            c.drawBitmap(small, null, android.graphics.Rect(0, 0, w, h), p)
            val shade = Paint(Paint.ANTI_ALIAS_FLAG)
            shade.shader = LinearGradient(0f, 0f, w.toFloat(), 0f, android.graphics.Color.argb(70, 0, 0, 0), android.graphics.Color.argb(20, 0, 0, 0), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), shade)
        } else {
            p.color = tint
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        }
    } else {
        val dark = androidx.compose.ui.graphics.lerp(Color(tint), Color.Black, 0.55f).toArgb()
        p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), dark, tint, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    }
    val l = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(55, 255, 255, 255); strokeWidth = 4f }
    for (i in 0 until 6) c.drawLine(40f, h * 0.55f + i * 22f, w - 40f - (i % 3) * 30f, h * 0.55f + i * 22f, l)
}

private fun pagesBitmap(vertical: Boolean): Bitmap = faceBitmap(if (vertical) 40 else 300, if (vertical) 450 else 40) { c, w, h ->
    c.drawColor(android.graphics.Color.rgb(238, 230, 212))
    val p = Paint().apply { color = android.graphics.Color.rgb(212, 202, 180); strokeWidth = 1f }
    if (vertical) {
        var x = 2f
        while (x < w) { c.drawLine(x, 0f, x, h.toFloat(), p); x += 3f }
    } else {
        var y = 2f
        while (y < h) { c.drawLine(0f, y, w.toFloat(), y, p); y += 3f }
    }
}

private class Vec(val x: Float, val y: Float, val z: Float)

@Composable
fun SpinBook(
    coverFile: File?,
    title: String,
    author: String,
    tint: Color,
    modifier: Modifier = Modifier,
    bookWidth: Dp = 128.dp,
    height: Dp = 260.dp,
    halo: Color? = null,
    coverImage: Bitmap? = null,
    spineImage: Bitmap? = null,
    backImage: Bitmap? = null,
) {
    val hasFile = remember(coverFile) { coverFile?.exists() == true }
    val generated = coverImage == null && !hasFile
    val shelfTone = generatedCoverColor(title, author)
    val tintArgb = (if (generated) shelfTone else tint).toArgb()
    val made = remember(title, author) { mutableStateOf<Bitmap?>(null) }
    val cover by produceState<Bitmap?>(null, coverFile, title, author, tintArgb, coverImage, made.value) {
        value = coverImage ?: if (generated) made.value else withContext(Dispatchers.IO) {
            coverFile?.takeIf { it.exists() }?.let { CoverCache.load(it, 480)?.asAndroidBitmap() } ?: fallbackCover(title, author, tintArgb)
        }
    }
    val faces = remember(tintArgb, spineImage, backImage, cover) { listOf(spineImage ?: spineBitmap(tintArgb), backImage ?: backBitmap(tintArgb, spineImage, cover), pagesBitmap(true), pagesBitmap(false)) }
    val rx = remember { Animatable(REST_X) }
    val ry = remember { Animatable(REST_Y) }
    val drag = remember { mutableStateOf(false) }
    val time = remember { mutableStateOf(0f) }
    val scope = rememberCoroutineScope()
    val motion = Motion.enabled
    LaunchedEffect(motion) {
        if (!motion) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { time.value = (it - start) / 1_000_000_000f }
        }
    }
    LaunchedEffect(Unit) {
        if (!motion) return@LaunchedEffect
        ry.snapTo(REST_Y + 70f)
        ry.animateTo(REST_Y, spring(dampingRatio = 0.55f, stiffness = 90f))
    }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val matrix = remember { Matrix() }
    val orbit = AppColors.Accent
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(Unit) {
                val tracker = VelocityTracker()
                detectDragGestures(
                    onDragStart = {
                        drag.value = true
                        tracker.resetTracking()
                        scope.launch { rx.stop() }
                        scope.launch { ry.stop() }
                    },
                    onDragEnd = {
                        drag.value = false
                        val v = tracker.calculateVelocity()
                        val restY = REST_Y + 360f * ((ry.value - REST_Y) / 360f).roundToInt()
                        val restX = REST_X + 360f * ((rx.value - REST_X) / 360f).roundToInt()
                        scope.launch { ry.animateTo(restY, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessVeryLow), initialVelocity = -v.x * 0.35f) }
                        scope.launch { rx.animateTo(restX, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessVeryLow), initialVelocity = v.y * 0.35f) }
                    },
                    onDragCancel = {
                        drag.value = false
                        scope.launch { ry.animateTo(REST_Y + 360f * ((ry.value - REST_Y) / 360f).roundToInt(), spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow)) }
                        scope.launch { rx.animateTo(REST_X, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow)) }
                    },
                ) { change, amount ->
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    scope.launch { ry.snapTo(ry.value - amount.x * 0.45f) }
                    scope.launch { rx.snapTo(rx.value + amount.y * 0.45f) }
                }
            },
    ) {
        if (generated) CoverCapture(title, author) { made.value = it }
        Canvas(Modifier.matchParentSize()) {
            val t = time.value
            val sway = if (drag.value || !motion) 0f else 1f
            val ax = Math.toRadians((rx.value + sway * 2.5f * sin(t * 0.7f)).toDouble()).toFloat()
            val ay = Math.toRadians((ry.value + sway * 6f * sin(t * 0.5f)).toDouble()).toFloat()
            val cx = size.width / 2f
            val cy = size.height * 0.47f
            val w = bookWidth.toPx()
            val h = w * 1.5f
            val d = w * 0.17f
            val f = h * 4.2f
            val r = size.height * 0.46f

            if (halo != null) drawCircle(Brush.radialGradient(listOf(halo.copy(alpha = 0.35f), Color.Transparent), Offset(cx, cy), r * 1.1f), r * 1.1f, Offset(cx, cy))
            val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 7.dp.toPx()))
            drawCircle(orbit.copy(alpha = 0.10f), r, Offset(cx, cy), style = Stroke(1.dp.toPx()))
            val squashA = abs(sin(ax + 1.25f)).coerceIn(0.12f, 1f)
            val squashB = abs(sin(ay + 1.25f)).coerceIn(0.12f, 1f)
            drawOval(orbit.copy(alpha = 0.32f), Offset(cx - r, cy - r * squashA * 0.35f), Size(r * 2, r * squashA * 0.7f), style = Stroke(1.2.dp.toPx(), pathEffect = dash))
            drawOval(orbit.copy(alpha = 0.24f), Offset(cx - r * squashB * 0.35f, cy - r), Size(r * squashB * 0.7f, r * 2), style = Stroke(1.2.dp.toPx(), pathEffect = dash))
            val tick = 4.dp.toPx()
            drawPath(Path().apply { moveTo(cx - tick, cy - r + tick); lineTo(cx, cy - r); lineTo(cx + tick, cy - r + tick) }, orbit.copy(alpha = 0.7f), style = Stroke(1.5.dp.toPx()))
            drawPath(Path().apply { moveTo(cx + r - tick, cy - tick); lineTo(cx + r, cy); lineTo(cx + r - tick, cy + tick) }, orbit.copy(alpha = 0.7f), style = Stroke(1.5.dp.toPx()))

            val sx = sin(ax); val cxr = cos(ax); val sy = sin(ay); val cyr = cos(ay)
            fun rot(x: Float, y: Float, z: Float): Vec {
                val x1 = x * cyr + z * sy
                val z1 = -x * sy + z * cyr
                val y2 = y * cxr - z1 * sx
                val z2 = y * sx + z1 * cxr
                return Vec(x1, y2, z2)
            }
            fun proj(v: Vec): Offset {
                val k = f / (f + v.z)
                return Offset(cx + v.x * k, cy + v.y * k)
            }
            val hw = w / 2; val hh = h / 2; val hd = d / 2
            val c = listOf(
                Vec(-hw, -hh, -hd), Vec(hw, -hh, -hd), Vec(hw, hh, -hd), Vec(-hw, hh, -hd),
                Vec(-hw, -hh, hd), Vec(hw, -hh, hd), Vec(hw, hh, hd), Vec(-hw, hh, hd),
            ).map { rot(it.x, it.y, it.z) }
            val p = c.map { proj(it) }

            val floor = cy + hh + d * 0.9f
            val spread = (abs(cos(ay)) * w + abs(sin(ay)) * d) * 0.55f + 8.dp.toPx()
            drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.38f), Color.Transparent), Offset(cx, floor), spread), Offset(cx - spread, floor - spread * 0.18f), Size(spread * 2, spread * 0.36f))

            val img = cover
            data class Face(val idx: IntArray, val bmp: Bitmap?, val normal: Vec)
            val list = listOf(
                Face(intArrayOf(0, 1, 2, 3), img, rot(0f, 0f, -1f)),
                Face(intArrayOf(5, 4, 7, 6), faces[1], rot(0f, 0f, 1f)),
                Face(intArrayOf(4, 0, 3, 7), faces[0], rot(-1f, 0f, 0f)),
                Face(intArrayOf(1, 5, 6, 2), faces[2], rot(1f, 0f, 0f)),
                Face(intArrayOf(4, 5, 1, 0), faces[3], rot(0f, -1f, 0f)),
                Face(intArrayOf(3, 2, 6, 7), faces[3], rot(0f, 1f, 0f)),
            )
            val light = Vec(-0.35f, -0.55f, -0.76f)
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                for (face in list) {
                    val center = face.idx.map { c[it] }
                    val mx = center.sumOf { it.x.toDouble() }.toFloat() / 4
                    val my = center.sumOf { it.y.toDouble() }.toFloat() / 4
                    val mz = center.sumOf { it.z.toDouble() }.toFloat() / 4
                    val dot = face.normal.x * mx + face.normal.y * my + face.normal.z * (mz + f)
                    if (dot >= 0f) continue
                    val q = face.idx.map { p[it] }
                    val bmp = face.bmp
                    if (bmp != null) {
                        val src = floatArrayOf(0f, 0f, bmp.width.toFloat(), 0f, bmp.width.toFloat(), bmp.height.toFloat(), 0f, bmp.height.toFloat())
                        val dst = floatArrayOf(q[0].x, q[0].y, q[1].x, q[1].y, q[2].x, q[2].y, q[3].x, q[3].y)
                        matrix.reset()
                        if (matrix.setPolyToPoly(src, 0, dst, 0, 4)) {
                            paint.shader = null
                            paint.alpha = 255
                            nc.drawBitmap(bmp, matrix, paint)
                        }
                    }
                    val lit = (face.normal.x * light.x + face.normal.y * light.y + face.normal.z * light.z).coerceIn(-1f, 1f)
                    val shade = ((1f - lit) * 0.28f).coerceIn(0f, 0.55f)
                    val path = android.graphics.Path().apply {
                        moveTo(q[0].x, q[0].y); lineTo(q[1].x, q[1].y); lineTo(q[2].x, q[2].y); lineTo(q[3].x, q[3].y); close()
                    }
                    paint.shader = null
                    paint.color = android.graphics.Color.argb((shade * 255).toInt(), 0, 0, 0)
                    nc.drawPath(path, paint)
                    if (face.bmp === img && lit > 0.6f) {
                        paint.color = android.graphics.Color.argb(((lit - 0.6f) * 60).toInt().coerceIn(0, 40), 255, 255, 255)
                        nc.drawPath(path, paint)
                    }
                }
            }
        }
    }
}
