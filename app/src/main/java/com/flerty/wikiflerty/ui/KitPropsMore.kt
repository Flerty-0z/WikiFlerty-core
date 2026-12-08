package com.flerty.wikiflerty.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val Deg = 180f / PI.toFloat()
private val Brass = Color(0xFFC9A24E)
private val BrassDark = Color(0xFF8E6A2A)
private val ComicInk = Color(0xFF111111)

private fun live(): Boolean = Motion.enabled

private fun DrawScope.floorShadow(cx: Float, h: Float, half: Float, d: Float, alpha: Float = 0.16f) {
    drawOval(Color.Black.copy(alpha = alpha), Offset(cx - half, h - 4 * d), Size(half * 2, 5 * d))
}

private fun DrawScope.inked(path: androidx.compose.ui.graphics.Path, fill: Color, d: Float, width: Float = 1.6f) {
    drawPath(path, fill)
    drawPath(path, ComicInk, style = Stroke(width * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.musicNote(c: Offset, d: Float, color: Color) {
    drawOval(color, Offset(c.x - 2.6f * d, c.y - 1.8f * d), Size(5.2f * d, 3.6f * d))
    drawLine(color, Offset(c.x + 2.2f * d, c.y), Offset(c.x + 2.2f * d, c.y - 8 * d), 1.1f * d, cap = StrokeCap.Round)
    drawLine(color, Offset(c.x + 2.2f * d, c.y - 8 * d), Offset(c.x + 5 * d, c.y - 6 * d), 1.1f * d, cap = StrokeCap.Round)
}

internal fun DrawScope.globe(t: Float, d: Float, w: Float, h: Float, spin: Boolean) {
    val cx = w / 2
    floorShadow(cx, h, 15 * d, d)
    drawOval(Brass, Offset(cx - 13 * d, h - 7 * d), Size(26 * d, 6 * d))
    drawOval(BrassDark, Offset(cx - 13 * d, h - 5 * d), Size(26 * d, 4 * d))
    drawRect(BrassDark, Offset(cx - 1.6f * d, h - 16 * d), Size(3.2f * d, 10 * d))
    val c = Offset(cx, h - 37 * d)
    val r = 17 * d
    val sea = Brush.radialGradient(listOf(Color(0xFF4A9BBE), Color(0xFF235673)), center = Offset(c.x - r * 0.35f, c.y - r * 0.4f), radius = r * 1.6f)
    drawCircle(sea, r, c)
    val phase = if (spin && live()) (t * 0.22f) % 1f else 0.18f
    val ball = scratchPath().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
    clipPath(ball) {
        val land = Color(0xFF8DB06A)
        val span = r * 4f
        for (copy in 0..1) {
            val ox = c.x - r * 2f + ((phase + copy) % 2f - 0.5f) * span * 0.5f
            drawOval(land, Offset(ox - 6 * d, c.y - 11 * d), Size(14 * d, 9 * d))
            drawOval(land, Offset(ox + 2 * d, c.y - 4 * d), Size(8 * d, 13 * d))
            drawOval(land, Offset(ox + 16 * d, c.y - 9 * d), Size(17 * d, 8 * d))
            drawOval(land, Offset(ox + 22 * d, c.y + 1 * d), Size(7 * d, 9 * d))
            drawOval(land, Offset(ox + 33 * d, c.y + 4 * d), Size(9 * d, 5 * d))
        }
        for (k in 1..2) drawLine(Color.White.copy(alpha = 0.18f), Offset(c.x - r, c.y - r + k * r * 0.66f), Offset(c.x + r, c.y - r + k * r * 0.66f), 0.7f * d)
        drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f)), center = c, radius = r), r, c)
    }
    drawOval(Color.White.copy(alpha = 0.28f), Offset(c.x - r * 0.62f, c.y - r * 0.7f), Size(r * 0.55f, r * 0.32f))
    rotate(-22f, c) {
        drawArc(Brass, 200f, 320f, false, Offset(c.x - r - 3 * d, c.y - r - 3 * d), Size((r + 3 * d) * 2, (r + 3 * d) * 2), style = Stroke(2 * d, cap = StrokeCap.Round))
        drawCircle(Brass, 1.8f * d, Offset(c.x, c.y - r - 3 * d))
    }
    if (spin && live()) {
        val g = ((t * 0.5f) % 1f)
        if (g < 0.25f) propSparkle(Offset(c.x + r * 0.45f, c.y - r * 0.55f), 3.2f * d * sin(g / 0.25f * PI.toFloat()), Color.White)
    }
}

internal fun DrawScope.pendulumClock(t: Float, d: Float, w: Float, h: Float, stage: Int) {
    val cx = w / 2
    floorShadow(cx, h, 14 * d, d)
    val wood = Color(0xFF6E4424)
    val woodDark = Color(0xFF4A2B14)
    val top = h - 70 * d
    val case = scratchPath().apply {
        moveTo(cx - 12 * d, h - 2 * d)
        lineTo(cx - 12 * d, top + 12 * d)
        quadraticTo(cx - 12 * d, top, cx, top)
        quadraticTo(cx + 12 * d, top, cx + 12 * d, top + 12 * d)
        lineTo(cx + 12 * d, h - 2 * d)
        close()
    }
    drawPath(case, Brush.horizontalGradient(listOf(woodDark, wood, woodDark), startX = cx - 12 * d, endX = cx + 12 * d))
    drawRect(woodDark, Offset(cx - 14 * d, h - 5 * d), Size(28 * d, 4 * d))
    val trim = if (stage >= 4) Color(0xFFE8C15A) else Brass
    if (stage >= 2) drawCircle(trim, 2.4f * d, Offset(cx, top - 1.5f * d))
    if (stage >= 4) {
        drawLine(trim, Offset(cx - 10.5f * d, top + 14 * d), Offset(cx - 10.5f * d, h - 6 * d), 1 * d)
        drawLine(trim, Offset(cx + 10.5f * d, top + 14 * d), Offset(cx + 10.5f * d, h - 6 * d), 1 * d)
    }
    val face = Offset(cx, top + 13 * d)
    drawCircle(trim, 9.5f * d, face)
    drawCircle(Color(0xFFF4EAD3), 8 * d, face)
    for (k in 0 until 12) {
        val a = k * PI.toFloat() / 6f
        drawCircle(Color(0xFF5A4A36), (if (k % 3 == 0) 0.8f else 0.45f) * d, Offset(face.x + cos(a) * 6.4f * d, face.y + sin(a) * 6.4f * d))
    }
    val running = stage > 0 && live()
    val minute = if (running) t * 0.35f else 1.1f
    val hour = minute / 12f + 0.6f
    drawLine(Color(0xFF2B2118), face, Offset(face.x + sin(hour) * 4 * d, face.y - cos(hour) * 4 * d), 1.3f * d, cap = StrokeCap.Round)
    drawLine(Color(0xFF2B2118), face, Offset(face.x + sin(minute) * 6 * d, face.y - cos(minute) * 6 * d), 0.9f * d, cap = StrokeCap.Round)
    drawCircle(Color(0xFF2B2118), 0.9f * d, face)
    val win = Offset(cx - 7 * d, top + 25 * d)
    drawRoundRect(Color(0xFF2A190C), win, Size(14 * d, h - 9 * d - win.y), CornerRadius(2 * d))
    val pivot = Offset(cx, win.y + 1 * d)
    val swing = if (running) sin(t * 3.4f) * 0.34f else 0f
    val len = (h - 13 * d) - pivot.y
    val bob = Offset(pivot.x + sin(swing) * len, pivot.y + cos(swing) * len)
    drawLine(trim, pivot, bob, 0.9f * d)
    if (stage >= 5) glowAt(Color(0xFFFFD27A), 0.35f, bob, 8 * d)
    drawCircle(trim, 3.4f * d, bob)
    drawCircle(Color.White.copy(alpha = 0.45f), 1.1f * d, Offset(bob.x - 1 * d, bob.y - 1 * d))
    drawRoundRect(Color.White.copy(alpha = 0.08f), win, Size(4 * d, h - 9 * d - win.y), CornerRadius(2 * d))
}

internal fun DrawScope.scrolls(t: Float, d: Float, w: Float, h: Float, stage: Int) {
    val cx = w / 2
    floorShadow(cx, h, 18 * d, d)
    val n = 1 + stage.coerceIn(0, 5)
    val paper = Color(0xFFEBDCB4)
    val edge = Color(0xFFC6A974)
    val ribbon = Color(0xFFB0413E)
    for (i in 0 until n) {
        val y = h - 9 * d - i * 8.5f * d
        val x = cx + (if (i % 2 == 0) -3 * d else 3 * d) + (if (i == n - 1 && live()) sin(t * 1.3f) * 0.6f * d else 0f)
        val len = 30 * d - (i % 3) * 2 * d
        drawRoundRect(paper, Offset(x - len / 2, y - 4.5f * d), Size(len, 9 * d), CornerRadius(4.5f * d))
        drawRect(Color.Black.copy(alpha = 0.08f), Offset(x - len / 2 + 2 * d, y + 1.5f * d), Size(len - 4 * d, 2.5f * d))
        drawOval(edge, Offset(x - len / 2 - 1 * d, y - 4.5f * d), Size(5 * d, 9 * d))
        drawOval(edge, Offset(x + len / 2 - 4 * d, y - 4.5f * d), Size(5 * d, 9 * d))
        drawCircle(Color(0xFF9C8256), 1 * d, Offset(x - len / 2 + 1.5f * d, y))
        drawCircle(Color(0xFF9C8256), 1 * d, Offset(x + len / 2 - 1.5f * d, y))
        drawRect(ribbon, Offset(x - 1.5f * d, y - 4.6f * d), Size(3 * d, 9.2f * d))
    }
    if (stage >= 3) {
        val y = h - 9 * d - (n - 1) * 8.5f * d
        val sway = if (live()) sin(t * 1.6f) * 2 * d else 0f
        val sheet = scratchPath().apply {
            moveTo(cx + 10 * d, y + 3 * d)
            lineTo(cx + 22 * d, y + 3 * d)
            quadraticTo(cx + 23 * d + sway, y + 12 * d, cx + 22 * d + sway, y + 20 * d)
            lineTo(cx + 11 * d + sway, y + 20 * d)
            quadraticTo(cx + 12 * d + sway, y + 12 * d, cx + 10 * d, y + 3 * d)
            close()
        }
        drawPath(sheet, paper)
        drawPath(sheet, edge, style = Stroke(0.7f * d))
        for (k in 0..3) drawLine(Color(0xFF7A6040).copy(alpha = 0.6f), Offset(cx + 13 * d + sway * k / 4f, y + 7 * d + k * 3 * d), Offset(cx + 20 * d + sway * k / 4f, y + 7 * d + k * 3 * d), 0.7f * d)
    }
    if (stage >= 5) propSparkle(Offset(cx - 14 * d, h - 9 * d - (n - 1) * 8.5f * d - 6 * d), 3 * d * (0.6f + 0.4f * sin(t * 2.3f)), Color(0xFFFFE6A0))
}

internal fun DrawScope.bankerLamp(t: Float, d: Float, w: Float, h: Float, lit: Boolean, evening: Boolean) {
    val cx = w / 2
    floorShadow(cx, h, 15 * d, d)
    val shadeY = h - 44 * d
    if (lit) {
        val k = 0.92f + 0.08f * sin(t * 2.1f)
        val cone = scratchPath().apply {
            moveTo(cx - 15 * d, shadeY + 9 * d); lineTo(cx + 15 * d, shadeY + 9 * d); lineTo(cx + 26 * d, h - 3 * d); lineTo(cx - 26 * d, h - 3 * d); close()
        }
        drawPath(cone, Brush.verticalGradient(listOf(Color(0xFFFFE3A0).copy(alpha = if (evening) 0.34f else 0.22f), Color.Transparent), startY = shadeY + 9 * d, endY = h))
        glowAt(Color(0xFFFFD27A), (if (evening) 0.55f else 0.4f) * k, Offset(cx, shadeY + 10 * d), 26 * d)
    }
    drawOval(Brass, Offset(cx - 14 * d, h - 8 * d), Size(28 * d, 7 * d))
    drawOval(BrassDark, Offset(cx - 14 * d, h - 5.5f * d), Size(28 * d, 4.5f * d))
    drawRect(Brush.horizontalGradient(listOf(BrassDark, Brass, BrassDark), startX = cx - 2 * d, endX = cx + 2 * d), Offset(cx - 2 * d, shadeY + 8 * d), Size(4 * d, h - 7 * d - shadeY - 8 * d))
    val green = if (lit) Color(0xFF2F8A5C) else Color(0xFF235C40)
    val shade = scratchPath().apply {
        moveTo(cx - 17 * d, shadeY + 10 * d)
        lineTo(cx - 13 * d, shadeY)
        quadraticTo(cx, shadeY - 3 * d, cx + 13 * d, shadeY)
        lineTo(cx + 17 * d, shadeY + 10 * d)
        close()
    }
    drawPath(shade, Brush.verticalGradient(listOf(green.copy(alpha = 1f), Color(0xFF173D2B)), startY = shadeY - 3 * d, endY = shadeY + 10 * d))
    drawLine(Color.White.copy(alpha = 0.3f), Offset(cx - 11 * d, shadeY + 1.5f * d), Offset(cx + 4 * d, shadeY - 0.5f * d), 1.2f * d, cap = StrokeCap.Round)
    drawRect(if (lit) Color(0xFFFFE9A8) else Color(0xFFB9A06A), Offset(cx - 17 * d, shadeY + 9 * d), Size(34 * d, 1.6f * d))
    val sway = if (live()) sin(t * 2.4f) * 1.2f * d else 0f
    drawLine(Brass, Offset(cx + 9 * d, shadeY + 10 * d), Offset(cx + 9 * d + sway, shadeY + 19 * d), 0.7f * d)
    drawCircle(Brass, 1.4f * d, Offset(cx + 9 * d + sway, shadeY + 20 * d))
}

internal fun DrawScope.manekiNeko(t: Float, d: Float, w: Float, h: Float, awake: Boolean) {
    val cx = w / 2
    floorShadow(cx, h, 15 * d, d)
    val white = Color(0xFFFBF7EF)
    val line = Color(0xFF6B5B4B)
    val red = Color(0xFFD8413A)
    val gold = Color(0xFFE8B83A)
    drawOval(white, Offset(cx - 14 * d, h - 30 * d), Size(28 * d, 28 * d))
    drawOval(line.copy(alpha = 0.35f), Offset(cx - 14 * d, h - 30 * d), Size(28 * d, 28 * d), style = Stroke(0.8f * d))
    drawOval(gold, Offset(cx - 6 * d, h - 16 * d), Size(12 * d, 9 * d))
    drawOval(BrassDark, Offset(cx - 6 * d, h - 16 * d), Size(12 * d, 9 * d), style = Stroke(0.7f * d))
    drawLine(BrassDark, Offset(cx - 2 * d, h - 11.5f * d), Offset(cx + 2 * d, h - 11.5f * d), 0.8f * d)
    drawOval(white, Offset(cx - 11 * d, h - 7 * d), Size(9 * d, 6 * d))
    val head = Offset(cx, h - 38 * d)
    for (s in listOf(-1f, 1f)) {
        val ear = scratchPath().apply {
            moveTo(head.x + s * 4 * d, head.y - 9 * d); lineTo(head.x + s * 11 * d, head.y - 15 * d); lineTo(head.x + s * 11 * d, head.y - 4 * d); close()
        }
        drawPath(ear, white)
        val inner = scratchPath().apply {
            moveTo(head.x + s * 6 * d, head.y - 9 * d); lineTo(head.x + s * 10 * d, head.y - 12.5f * d); lineTo(head.x + s * 10 * d, head.y - 6 * d); close()
        }
        drawPath(inner, Color(0xFFF4A6B4))
    }
    drawOval(white, Offset(head.x - 12 * d, head.y - 10 * d), Size(24 * d, 20 * d))
    drawOval(line.copy(alpha = 0.3f), Offset(head.x - 12 * d, head.y - 10 * d), Size(24 * d, 20 * d), style = Stroke(0.8f * d))
    drawOval(Color(0xFFE0A050), Offset(head.x + 2 * d, head.y - 10 * d), Size(8 * d, 6 * d))
    drawRoundRect(red, Offset(cx - 11 * d, head.y + 8 * d), Size(22 * d, 3.4f * d), CornerRadius(1.7f * d))
    drawCircle(gold, 2.6f * d, Offset(cx, head.y + 12.5f * d))
    drawLine(BrassDark, Offset(cx - 1.6f * d, head.y + 12.5f * d), Offset(cx + 1.6f * d, head.y + 12.5f * d), 0.6f * d)
    val ink = Color(0xFF3A2E26)
    if (awake) {
        for (s in listOf(-1f, 1f)) {
            val eye = scratchPath().apply { moveTo(head.x + s * 5 * d - 2.2f * d, head.y); quadraticTo(head.x + s * 5 * d, head.y - 2.4f * d, head.x + s * 5 * d + 2.2f * d, head.y) }
            drawPath(eye, ink, style = Stroke(1.1f * d, cap = StrokeCap.Round))
        }
    } else {
        for (s in listOf(-1f, 1f)) drawLine(ink, Offset(head.x + s * 5 * d - 2 * d, head.y), Offset(head.x + s * 5 * d + 2 * d, head.y), 1.1f * d, cap = StrokeCap.Round)
    }
    drawCircle(Color(0xFFF08A9A), 1.1f * d, Offset(head.x, head.y + 3 * d))
    for (s in listOf(-1f, 1f)) for (k in 0..1) drawLine(line.copy(alpha = 0.6f), Offset(head.x + s * 6 * d, head.y + 3.5f * d + k * 1.6f * d), Offset(head.x + s * 12.5f * d, head.y + 2.5f * d + k * 2.6f * d), 0.5f * d)
    val wave = if (awake && live()) (sin(t * 4.2f) * 0.5f + 0.5f) else 0f
    val shoulder = Offset(cx + 9 * d, h - 26 * d)
    val ang = (-PI.toFloat() / 2f - 0.25f) + wave * 0.55f
    val paw = if (awake) Offset(shoulder.x + cos(ang) * 13 * d, shoulder.y + sin(ang) * 13 * d) else Offset(shoulder.x + 1 * d, shoulder.y + 10 * d)
    drawLine(white, shoulder, paw, 7 * d, cap = StrokeCap.Round)
    drawLine(line.copy(alpha = 0.25f), shoulder, paw, 7.6f * d, cap = StrokeCap.Round)
    drawLine(white, shoulder, paw, 6.4f * d, cap = StrokeCap.Round)
    drawCircle(Color(0xFFF4A6B4), 1.2f * d, paw)
    if (!awake) sleepZ(t, d, head.x + 12 * d, head.y - 10 * d, Color(0xFF9AA7B8))
}

internal fun DrawScope.sakuraVase(t: Float, d: Float, w: Float, h: Float, stage: Int) {
    val cx = w / 2
    floorShadow(cx, h, 11 * d, d)
    val vase = scratchPath().apply {
        moveTo(cx - 4 * d, h - 26 * d)
        quadraticTo(cx - 4 * d, h - 22 * d, cx - 9 * d, h - 16 * d)
        quadraticTo(cx - 12 * d, h - 6 * d, cx - 6 * d, h - 2 * d)
        lineTo(cx + 6 * d, h - 2 * d)
        quadraticTo(cx + 12 * d, h - 6 * d, cx + 9 * d, h - 16 * d)
        quadraticTo(cx + 4 * d, h - 22 * d, cx + 4 * d, h - 26 * d)
        close()
    }
    drawPath(vase, Brush.horizontalGradient(listOf(Color(0xFF1E3D6B), Color(0xFF3E6AA8), Color(0xFF1E3D6B)), startX = cx - 12 * d, endX = cx + 12 * d))
    drawCircle(Color.White.copy(alpha = 0.85f), 2.2f * d, Offset(cx - 2 * d, h - 11 * d), style = Stroke(0.8f * d))
    drawCircle(Color.White.copy(alpha = 0.85f), 1.4f * d, Offset(cx + 4 * d, h - 7 * d), style = Stroke(0.7f * d))
    val bark = Color(0xFF5A3A2A)
    val sway = if (live()) sin(t * 0.9f) * 1.2f * d else 0f
    val b1 = scratchPath().apply { moveTo(cx, h - 25 * d); cubicTo(cx - 2 * d, h - 40 * d, cx - 14 * d + sway, h - 48 * d, cx - 20 * d + sway, h - 62 * d) }
    val b2 = scratchPath().apply { moveTo(cx, h - 25 * d); cubicTo(cx + 3 * d, h - 38 * d, cx + 12 * d + sway, h - 44 * d, cx + 18 * d + sway, h - 54 * d) }
    drawPath(b1, bark, style = Stroke(2 * d, cap = StrokeCap.Round))
    drawPath(b2, bark, style = Stroke(1.6f * d, cap = StrokeCap.Round))
    drawLine(bark, Offset(cx - 6 * d + sway * 0.5f, h - 42 * d), Offset(cx - 1 * d + sway, h - 54 * d), 1.1f * d, cap = StrokeCap.Round)
    val spots = listOf(Offset(-20f, -62f), Offset(18f, -54f), Offset(-11f, -50f), Offset(9f, -44f), Offset(-1f, -55f), Offset(-16f, -56f), Offset(14f, -49f), Offset(-5f, -44f))
    val count = when (stage) { 0 -> 1; 1 -> 3; 2 -> 4; 3 -> 5; 4 -> 7; else -> 8 }
    val pink = Color(0xFFF7B3C6)
    spots.take(count).forEachIndexed { i, s ->
        val breathe = if (live()) 1f + 0.06f * sin(t * 1.4f + i) else 1f
        flower(Offset(cx + s.x * d + sway, h + s.y * d), 2.6f * d * breathe, if (i % 3 == 0) Color(0xFFFCD3DE) else pink)
    }
    if (stage >= 1 && live()) {
        for (k in 0 until (1 + stage / 2)) {
            val p = (t * 0.16f + k * 0.37f) % 1f
            val x = cx - 14 * d + k * 10 * d + sin(t * 1.8f + k * 2f) * 4 * d
            val y = h - 58 * d + p * 54 * d
            rotate(p * 360f, Offset(x, y)) { drawOval(pink.copy(alpha = 1f - p * 0.7f), Offset(x - 1.8f * d, y - 1.1f * d), Size(3.6f * d, 2.2f * d)) }
        }
    }
}

internal fun DrawScope.windChime(t: Float, d: Float, w: Float, h: Float, stage: Int) {
    val cx = w / 2
    floorShadow(cx, h, 16 * d, d)
    val wood = Color(0xFF7A5232)
    drawRoundRect(wood, Offset(cx - 18 * d, h - 6 * d), Size(14 * d, 4 * d), CornerRadius(1.5f * d))
    drawRect(wood, Offset(cx - 13 * d, h - 68 * d), Size(3 * d, 63 * d))
    drawRoundRect(Color(0xFF5A3A22), Offset(cx - 15 * d, h - 70 * d), Size(31 * d, 3.2f * d), CornerRadius(1.6f * d))
    val n = 1 + (stage + 1) / 2
    val power = 0.12f + stage * 0.04f
    for (i in 0 until n) {
        val ax = cx - 4 * d + i * (18f / n.coerceAtLeast(1)) * d + (if (n == 1) 6 * d else 0f)
        val top = Offset(ax, h - 67 * d)
        val ang = if (live()) sin(t * 1.7f + i * 1.3f) * power else 0f
        val len = 9 * d + (i % 2) * 3 * d
        val bell = Offset(top.x + sin(ang) * len, top.y + cos(ang) * len)
        drawLine(Color(0xFF8A7A6A), top, bell, 0.6f * d)
        rotate(-ang * Deg, bell) {
            val dome = scratchPath().apply {
                moveTo(bell.x - 5 * d, bell.y + 7 * d)
                quadraticTo(bell.x - 5.5f * d, bell.y, bell.x, bell.y)
                quadraticTo(bell.x + 5.5f * d, bell.y, bell.x + 5 * d, bell.y + 7 * d)
                close()
            }
            drawPath(dome, Color(0xFFCFEAF6).copy(alpha = 0.85f))
            drawPath(dome, Color(0xFF8FB8CC), style = Stroke(0.6f * d))
            drawCircle(Color(0xFFD8413A), 1.3f * d, Offset(bell.x - 1.5f * d, bell.y + 3.5f * d))
            drawCircle(Color(0xFF3E7D4E), 0.9f * d, Offset(bell.x + 2 * d, bell.y + 4.5f * d))
            val tail = Offset(bell.x + sin(ang * 1.8f) * 3 * d, bell.y + 13 * d)
            drawLine(Color(0xFF8A7A6A), Offset(bell.x, bell.y + 6 * d), tail, 0.5f * d)
            drawRoundRect(if (i % 2 == 0) Color(0xFFF4E3A8) else Color(0xFFF4B8C4), Offset(tail.x - 2 * d, tail.y), Size(4 * d, 11 * d), CornerRadius(0.6f * d))
        }
    }
}

internal fun DrawScope.rockGarden(t: Float, d: Float, w: Float, h: Float, raking: Boolean) {
    val cx = w / 2
    floorShadow(cx, h, 27 * d, d)
    val frame = Color(0xFF6E4A2E)
    drawRoundRect(frame, Offset(cx - 27 * d, h - 15 * d), Size(54 * d, 13 * d), CornerRadius(2 * d))
    val sandTop = h - 13 * d
    drawRect(Color(0xFFEDE4CC), Offset(cx - 25 * d, sandTop), Size(50 * d, 9 * d))
    val groove = Color(0xFFC9BC98)
    for (k in 0..2) drawLine(groove, Offset(cx - 25 * d, sandTop + 2 * d + k * 2.6f * d), Offset(cx + 25 * d, sandTop + 2 * d + k * 2.6f * d), 0.6f * d)
    val stones = listOf(Triple(-12f, 9f, 7f), Triple(9f, 7f, 5.5f), Triple(17f, 4f, 3.5f))
    stones.forEach { (x, rw, rh) ->
        val c = Offset(cx + x * d, sandTop + 3 * d)
        for (k in 1..2) drawOval(Color(0xFFEDE4CC), Offset(c.x - (rw + k * 2.6f) * d, c.y - (rh * 0.55f + k * 1.4f) * d + rh * 0.3f * d), Size((rw + k * 2.6f) * 2 * d, (rh * 0.55f + k * 1.4f) * 2 * d))
        for (k in 1..2) drawOval(groove, Offset(c.x - (rw + k * 2.6f) * d, c.y - (rh * 0.55f + k * 1.4f) * d + rh * 0.3f * d), Size((rw + k * 2.6f) * 2 * d, (rh * 0.55f + k * 1.4f) * 2 * d), style = Stroke(0.6f * d))
        drawOval(Color(0xFF7D7A74), Offset(c.x - rw * d, c.y - rh * d), Size(rw * 2 * d, rh * 1.4f * d))
        drawOval(Color(0xFF9C9992), Offset(c.x - rw * 0.7f * d, c.y - rh * 0.9f * d), Size(rw * 0.9f * d, rh * 0.5f * d))
    }
    drawRect(Color(0xFF5A3A22), Offset(cx - 27 * d, h - 4 * d), Size(54 * d, 2 * d))
    if (raking) {
        val x = cx + (if (live()) sin(t * 0.7f) * 15 * d else 6 * d)
        val tilt = if (live()) cos(t * 0.7f) * 8f else 0f
        rotate(tilt, Offset(x, sandTop)) {
            drawLine(Color(0xFF8A6A44), Offset(x, sandTop + 1 * d), Offset(x + 10 * d, sandTop - 26 * d), 1.4f * d, cap = StrokeCap.Round)
            drawRoundRect(Color(0xFF8A6A44), Offset(x - 5 * d, sandTop), Size(10 * d, 2.2f * d), CornerRadius(1 * d))
            for (k in 0..4) drawLine(Color(0xFF8A6A44), Offset(x - 4 * d + k * 2 * d, sandTop + 2 * d), Offset(x - 4 * d + k * 2 * d, sandTop + 4 * d), 0.7f * d)
        }
    } else {
        val leaf = Offset(cx + 2 * d, sandTop + 4 * d)
        rotate(-25f, leaf) {
            for (k in 0 until 5) {
                val a = -PI.toFloat() / 2f + (k - 2) * 0.55f
                drawOval(Color(0xFFD8562E), Offset(leaf.x + cos(a) * 2.2f * d - 1.6f * d, leaf.y + sin(a) * 2.2f * d - 1.1f * d), Size(3.2f * d, 2.2f * d))
            }
        }
    }
}

internal fun DrawScope.rocket(t: Float, d: Float, w: Float, h: Float, flying: Boolean) {
    val cx = w / 2
    val hover = if (flying && live()) -5 * d - sin(t * 3.1f) * 2 * d else 0f
    floorShadow(cx, h, (if (flying) 10 else 14) * d, d, if (flying) 0.1f else 0.16f)
    if (!flying) drawRoundRect(Color(0xFF555555), Offset(cx - 13 * d, h - 5 * d), Size(26 * d, 3.4f * d), CornerRadius(1 * d))
    val base = h - 8 * d + hover
    if (flying) {
        val f = if (live()) 0.8f + 0.2f * sin(t * 18f) + 0.1f * sin(t * 31f) else 0.9f
        val flame = scratchPath().apply {
            moveTo(cx - 5 * d, base); quadraticTo(cx - 4 * d, base + 9 * d * f, cx, base + 15 * d * f); quadraticTo(cx + 4 * d, base + 9 * d * f, cx + 5 * d, base); close()
        }
        drawPath(flame, Color(0xFFFF8A1E))
        val core = scratchPath().apply {
            moveTo(cx - 2.6f * d, base); quadraticTo(cx - 2 * d, base + 5 * d * f, cx, base + 9 * d * f); quadraticTo(cx + 2 * d, base + 5 * d * f, cx + 2.6f * d, base); close()
        }
        drawPath(core, Color(0xFFFFE04A))
        if (live()) for (k in 0..2) {
            val p = (t * 1.2f + k / 3f) % 1f
            drawCircle(Color.White.copy(alpha = 0.55f * (1f - p)), (2 + p * 4) * d, Offset(cx + (k - 1) * 6 * d * p, h - 4 * d))
        }
    }
    for (s in listOf(-1f, 1f)) {
        val fin = scratchPath().apply {
            moveTo(cx + s * 6 * d, base - 14 * d); lineTo(cx + s * 13 * d, base - 2 * d); lineTo(cx + s * 13 * d, base + 2 * d); lineTo(cx + s * 6 * d, base - 2 * d); close()
        }
        inked(fin, Color(0xFFE8322E), d, 1.4f)
    }
    val body = scratchPath().apply {
        moveTo(cx - 6.5f * d, base)
        lineTo(cx - 7 * d, base - 30 * d)
        quadraticTo(cx - 6 * d, base - 46 * d, cx, base - 54 * d)
        quadraticTo(cx + 6 * d, base - 46 * d, cx + 7 * d, base - 30 * d)
        lineTo(cx + 6.5f * d, base)
        close()
    }
    inked(body, Color(0xFFF5F2EA), d)
    val nose = scratchPath().apply {
        moveTo(cx - 6.4f * d, base - 40 * d); quadraticTo(cx - 5 * d, base - 48 * d, cx, base - 54 * d); quadraticTo(cx + 5 * d, base - 48 * d, cx + 6.4f * d, base - 40 * d); close()
    }
    inked(nose, Color(0xFFE8322E), d, 1.4f)
    drawCircle(Color(0xFF4EA8E8), 3.4f * d, Offset(cx, base - 28 * d))
    drawCircle(ComicInk, 3.4f * d, Offset(cx, base - 28 * d), style = Stroke(1.4f * d))
    drawCircle(Color.White.copy(alpha = 0.8f), 1 * d, Offset(cx - 1.2f * d, base - 29.2f * d))
    drawLine(ComicInk, Offset(cx - 6.6f * d, base - 8 * d), Offset(cx + 6.6f * d, base - 8 * d), 1.2f * d)
    drawRect(ComicInk, Offset(cx - 4 * d, base), Size(8 * d, 2.4f * d))
    if (flying && live()) for (k in 0..1) {
        val y = base - 46 * d + k * 12 * d
        drawLine(ComicInk.copy(alpha = 0.7f), Offset(cx - 14 * d - k * 2 * d, y), Offset(cx - 11 * d - k * 2 * d, y + 6 * d), 1.2f * d, cap = StrokeCap.Round)
        drawLine(ComicInk.copy(alpha = 0.7f), Offset(cx + 14 * d + k * 2 * d, y), Offset(cx + 11 * d + k * 2 * d, y + 6 * d), 1.2f * d, cap = StrokeCap.Round)
    }
}

internal fun DrawScope.capeHanger(t: Float, d: Float, w: Float, h: Float, stage: Int) {
    val cx = w / 2
    floorShadow(cx, h, 14 * d, d)
    drawRoundRect(ComicInk, Offset(cx - 12 * d, h - 5 * d), Size(24 * d, 3.4f * d), CornerRadius(1.6f * d))
    drawRect(Color(0xFF6B4A2E), Offset(cx - 1.4f * d, h - 66 * d), Size(2.8f * d, 62 * d))
    drawRect(ComicInk, Offset(cx - 1.4f * d, h - 66 * d), Size(2.8f * d, 62 * d), style = Stroke(1 * d))
    val hook = scratchPath().apply { moveTo(cx, h - 66 * d); quadraticTo(cx + 6 * d, h - 70 * d, cx + 4 * d, h - 63 * d) }
    drawPath(hook, ComicInk, style = Stroke(1.4f * d, cap = StrokeCap.Round))
    val flutter = if (stage > 0 && live()) 1f else 0f
    val top = h - 60 * d
    val cape = scratchPath().apply {
        moveTo(cx - 8 * d, top)
        lineTo(cx + 8 * d, top)
        val bx = 16 * d
        val tip1 = sin(t * 3.2f) * 4 * d * flutter
        val tip2 = sin(t * 3.2f + 1.4f) * 4 * d * flutter
        quadraticTo(cx + 13 * d + tip1 * 0.5f, top + 22 * d, cx + bx + tip1, top + 46 * d)
        quadraticTo(cx + 8 * d, top + 43 * d + tip2 * 0.5f, cx + tip2, top + 47 * d)
        quadraticTo(cx - 8 * d, top + 43 * d - tip1 * 0.5f, cx - bx + tip2, top + 46 * d)
        quadraticTo(cx - 13 * d + tip2 * 0.5f, top + 22 * d, cx - 8 * d, top)
        close()
    }
    inked(cape, Color(0xFFE8322E), d)
    drawLine(Color(0xFFB01E1E), Offset(cx - 3 * d, top + 5 * d), Offset(cx - 6 * d, top + 40 * d), 1 * d)
    drawLine(Color(0xFFB01E1E), Offset(cx + 3 * d, top + 5 * d), Offset(cx + 6 * d, top + 40 * d), 1 * d)
    drawRoundRect(Color(0xFFFFCC00), Offset(cx - 9 * d, top - 2 * d), Size(18 * d, 4 * d), CornerRadius(2 * d))
    drawRoundRect(ComicInk, Offset(cx - 9 * d, top - 2 * d), Size(18 * d, 4 * d), CornerRadius(2 * d), style = Stroke(1.2f * d))
    val emblem = Offset(cx, top + 20 * d)
    drawCircle(Color(0xFFFFCC00), 6.5f * d, emblem)
    drawCircle(ComicInk, 6.5f * d, emblem, style = Stroke(1.3f * d))
    val bolt = scratchPath().apply {
        moveTo(emblem.x + 1.5f * d, emblem.y - 4.5f * d); lineTo(emblem.x - 2.5f * d, emblem.y + 0.5f * d); lineTo(emblem.x, emblem.y + 0.5f * d)
        lineTo(emblem.x - 1.5f * d, emblem.y + 4.5f * d); lineTo(emblem.x + 2.5f * d, emblem.y - 0.8f * d); lineTo(emblem.x, emblem.y - 0.8f * d); close()
    }
    drawPath(bolt, ComicInk)
    for (k in 0 until stage.coerceAtMost(5)) {
        val a = -PI.toFloat() / 2f + (k - (stage - 1) / 2f) * 0.55f
        val p = Offset(emblem.x + cos(a) * 26 * d, emblem.y - 6 * d + sin(a) * 20 * d)
        val tw = if (live()) 0.8f + 0.2f * sin(t * 3f + k) else 1f
        propSparkle(p, 3.2f * d * tw, Color(0xFFFFCC00))
    }
}

internal fun DrawScope.bamSign(t: Float, d: Float, w: Float, h: Float, stage: Int, text: TextMeasurer) {
    val cx = w / 2
    floorShadow(cx, h, 9 * d, d)
    drawRect(Color(0xFF6B4A2E), Offset(cx - 1.4f * d, h - 24 * d), Size(2.8f * d, 21 * d))
    drawRoundRect(ComicInk, Offset(cx - 8 * d, h - 5 * d), Size(16 * d, 3.4f * d), CornerRadius(1.6f * d))
    val c = Offset(cx, h - 44 * d)
    val pulse = if (live()) 1f + 0.05f * sin(t * 5.4f) else 1f
    val spikes = 10 + stage.coerceIn(0, 5)
    val outer = (19 + stage * 1.2f) * d * pulse
    val inner = outer * 0.68f
    val burst = scratchPath().apply {
        for (k in 0 until spikes * 2) {
            val a = k * PI.toFloat() / spikes - PI.toFloat() / 2f
            val r = if (k % 2 == 0) outer * (if (k % 4 == 0) 1f else 0.9f) else inner
            val p = Offset(c.x + cos(a) * r * 1.12f, c.y + sin(a) * r * 0.86f)
            if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
        }
        close()
    }
    drawPath(burst, Color(0xFFE8322E))
    drawPath(burst, ComicInk, style = Stroke(1.4f * d, join = StrokeJoin.Miter))
    val core = scratchPath().apply {
        for (k in 0 until spikes * 2) {
            val a = k * PI.toFloat() / spikes - PI.toFloat() / 2f + 0.1f
            val r = if (k % 2 == 0) inner * 0.98f else inner * 0.72f
            val p = Offset(c.x + cos(a) * r * 1.12f, c.y + sin(a) * r * 0.86f)
            if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
        }
        close()
    }
    drawPath(core, Color(0xFFFFCC00))
    val word = "БАМ" + "!".repeat(1 + stage / 2)
    val style = TextStyle(color = ComicInk, fontSize = (10 + stage * 0.6f).sp, fontWeight = FontWeight.Black)
    val laid = text.measure(word, style)
    rotate(-8f, c) {
        drawText(laid, topLeft = Offset(c.x - laid.size.width / 2f, c.y - laid.size.height / 2f))
    }
    if (stage >= 3 && live()) for (k in 0..2) {
        val a = -2.4f + k * 0.5f
        val p = (t * 1.5f + k * 0.33f) % 1f
        drawLine(ComicInk.copy(alpha = 1f - p), Offset(c.x + cos(a) * (outer + 2 * d + p * 4 * d), c.y + sin(a) * (outer * 0.8f + p * 4 * d)), Offset(c.x + cos(a) * (outer + 6 * d + p * 4 * d), c.y + sin(a) * (outer * 0.8f + 4 * d + p * 4 * d)), 1.3f * d, cap = StrokeCap.Round)
    }
}

internal fun DrawScope.robot(t: Float, d: Float, w: Float, h: Float, awake: Boolean) {
    val cx = w / 2
    floorShadow(cx, h, 14 * d, d)
    val teal = Color(0xFF55B9CC)
    val tealDark = Color(0xFF2F8297)
    val bob = if (awake && live()) abs(sin(t * 2.6f)) * -1.5f * d else 0f
    for (s in listOf(-1f, 1f)) {
        drawRoundRect(ComicInk, Offset(cx + s * 7 * d - 4 * d, h - 7 * d), Size(8 * d, 5 * d), CornerRadius(1.5f * d))
        drawRect(tealDark, Offset(cx + s * 7 * d - 1.5f * d, h - 12 * d), Size(3 * d, 6 * d))
    }
    val bodyTop = h - 32 * d + bob
    drawRoundRect(teal, Offset(cx - 12 * d, bodyTop), Size(24 * d, 21 * d), CornerRadius(3 * d))
    drawRoundRect(ComicInk, Offset(cx - 12 * d, bodyTop), Size(24 * d, 21 * d), CornerRadius(3 * d), style = Stroke(1.5f * d))
    drawRoundRect(Color(0xFF1C3A44), Offset(cx - 8 * d, bodyTop + 4 * d), Size(16 * d, 9 * d), CornerRadius(1.5f * d))
    val lights = listOf(Color(0xFFFF5A5A), Color(0xFFFFCC00), Color(0xFF6BE38A))
    for (k in 0..2) {
        val on = if (awake && live()) ((t * 3f).toInt() % 3 == k) else false
        drawCircle(if (on) lights[k] else lights[k].copy(alpha = 0.35f), 1.8f * d, Offset(cx - 5 * d + k * 5 * d, bodyTop + 8.5f * d))
    }
    val armSwing = if (awake && live()) sin(t * 2.6f) * 10f else 0f
    for (s in listOf(-1f, 1f)) {
        val sh = Offset(cx + s * 12 * d, bodyTop + 5 * d)
        rotate(armSwing * s, sh) {
            drawRoundRect(tealDark, Offset(sh.x + (if (s < 0) -3.5f * d else 0f), sh.y), Size(3.5f * d, 12 * d), CornerRadius(1.7f * d))
            drawCircle(ComicInk, 2.2f * d, Offset(sh.x + s * 1.7f * d, sh.y + 13 * d), style = Stroke(1.2f * d))
        }
    }
    val headTop = bodyTop - 19 * d
    drawRect(tealDark, Offset(cx - 2.5f * d, bodyTop - 3 * d), Size(5 * d, 4 * d))
    drawRoundRect(teal, Offset(cx - 13 * d, headTop), Size(26 * d, 17 * d), CornerRadius(4 * d))
    drawRoundRect(ComicInk, Offset(cx - 13 * d, headTop), Size(26 * d, 17 * d), CornerRadius(4 * d), style = Stroke(1.5f * d))
    drawLine(ComicInk, Offset(cx, headTop), Offset(cx, headTop - 7 * d), 1.3f * d)
    val blinkOn = awake && live() && (t % 1.2f) < 0.6f
    if (blinkOn) glowAt(Color(0xFFFF5A5A), 0.5f, Offset(cx, headTop - 8 * d), 6 * d)
    drawCircle(if (awake) Color(0xFFFF5A5A) else Color(0xFF8A5A5A), 2.4f * d, Offset(cx, headTop - 8 * d))
    drawCircle(ComicInk, 2.4f * d, Offset(cx, headTop - 8 * d), style = Stroke(1 * d))
    val ey = headTop + 8 * d
    if (awake) {
        val blink = live() && (t % 4f) > 3.85f
        val look = if (live()) sin(t * 0.8f) * 1.4f * d else 0f
        for (s in listOf(-1f, 1f)) {
            val e = Offset(cx + s * 5.5f * d, ey)
            if (blink) drawLine(ComicInk, Offset(e.x - 3 * d, e.y), Offset(e.x + 3 * d, e.y), 1.4f * d, cap = StrokeCap.Round)
            else {
                drawCircle(Color.White, 3.6f * d, e)
                drawCircle(ComicInk, 3.6f * d, e, style = Stroke(1.1f * d))
                drawCircle(ComicInk, 1.6f * d, Offset(e.x + look, e.y))
            }
        }
    } else {
        for (s in listOf(-1f, 1f)) drawLine(ComicInk, Offset(cx + s * 5.5f * d - 3 * d, ey), Offset(cx + s * 5.5f * d + 3 * d, ey), 1.4f * d, cap = StrokeCap.Round)
        sleepZ(t, d, cx + 14 * d, headTop, ComicInk.copy(alpha = 0.7f))
    }
    drawLine(ComicInk, Offset(cx - 3 * d, ey + 5 * d), Offset(cx + 3 * d, ey + 5 * d), 1.1f * d, cap = StrokeCap.Round)
}

internal fun DrawScope.typewriter(t: Float, d: Float, w: Float, h: Float, light: Boolean, stage: Int) {
    val cx = w / 2
    floorShadow(cx, h, 22 * d, d)
    val body = if (light) Color(0xFF2E2E2E) else Color(0xFF1E1E1E)
    val metal = Color(0xFF8C8C8C)
    val carriage = if (live()) sin(t * 0.9f) * 2 * d else 0f
    val paperH = (12 + stage.coerceIn(0, 5) * 5) * d
    val rollY = h - 28 * d
    drawRect(Color(0xFFF8F6F0), Offset(cx - 10 * d + carriage, rollY - paperH), Size(20 * d, paperH + 2 * d))
    drawRect(Color.Black.copy(alpha = 0.12f), Offset(cx - 10 * d + carriage, rollY - paperH), Size(20 * d, paperH + 2 * d), style = Stroke(0.5f * d))
    val lines = stage.coerceIn(0, 5) + 1
    for (k in 0 until lines) {
        val y = rollY - paperH + 4 * d + k * 3.2f * d
        if (y > rollY - 2 * d) break
        val len = if (k == lines - 1) 8 * d else 14 * d - (k % 2) * 3 * d
        drawLine(Color(0xFF3A3A3A), Offset(cx - 7 * d + carriage, y), Offset(cx - 7 * d + carriage + len, y), 0.8f * d)
    }
    drawRoundRect(metal, Offset(cx - 18 * d + carriage, rollY - 2 * d), Size(36 * d, 5 * d), CornerRadius(2.5f * d))
    drawCircle(Color(0xFFBBBBBB), 2.2f * d, Offset(cx - 19 * d + carriage, rollY + 0.5f * d))
    drawLine(Color(0xFFBBBBBB), Offset(cx + 18 * d + carriage, rollY), Offset(cx + 23 * d + carriage, rollY - 4 * d), 1.2f * d, cap = StrokeCap.Round)
    val shell = scratchPath().apply {
        moveTo(cx - 19 * d, rollY + 3 * d); lineTo(cx + 19 * d, rollY + 3 * d); lineTo(cx + 24 * d, h - 3 * d); lineTo(cx - 24 * d, h - 3 * d); close()
    }
    drawPath(shell, body)
    drawLine(Color.White.copy(alpha = 0.15f), Offset(cx - 18 * d, rollY + 4 * d), Offset(cx + 18 * d, rollY + 4 * d), 0.8f * d)
    val pressed = if (live()) ((t * 6f).toInt() * 7) % 21 else -1
    var i = 0
    for (row in 0..2) {
        val n = 7 - row
        val y = rollY + 7 * d + row * 4.5f * d
        for (k in 0 until n) {
            val x = cx - (n - 1) * 2.8f * d + k * 5.6f * d + row * 0.8f * d
            val down = i == pressed
            drawCircle(Color(0xFFDADADA), 1.8f * d, Offset(x, y + if (down) 0.6f * d else 0f))
            drawCircle(Color(0xFF555555), 1.8f * d, Offset(x, y + if (down) 0.6f * d else 0f), style = Stroke(0.5f * d))
            i++
        }
    }
    drawRoundRect(Color(0xFFDADADA), Offset(cx - 9 * d, h - 7 * d), Size(18 * d, 2.4f * d), CornerRadius(1.2f * d))
}

internal fun DrawScope.radio(t: Float, d: Float, w: Float, h: Float, light: Boolean, on: Boolean, accent: Color) {
    val cx = w / 2
    floorShadow(cx, h, 18 * d, d)
    val wood = Color(0xFF7A4A28)
    val top = h - 40 * d
    val box = scratchPath().apply {
        moveTo(cx - 19 * d, h - 3 * d); lineTo(cx - 19 * d, top + 14 * d)
        quadraticTo(cx - 19 * d, top, cx, top)
        quadraticTo(cx + 19 * d, top, cx + 19 * d, top + 14 * d)
        lineTo(cx + 19 * d, h - 3 * d); close()
    }
    drawPath(box, Brush.verticalGradient(listOf(Color(0xFF9A6236), wood, Color(0xFF5A341A)), startY = top, endY = h))
    drawPath(box, Color(0xFF3A2010), style = Stroke(0.8f * d))
    val grille = Offset(cx - 6 * d, h - 20 * d)
    val beat = if (on && live()) 1f + 0.06f * abs(sin(t * 7f)) else 1f
    drawCircle(Color(0xFFE6D7B8), 9.5f * d * beat, grille)
    for (k in -3..3) drawLine(Color(0xFF8A6A44), Offset(grille.x - 8 * d, grille.y + k * 2.4f * d), Offset(grille.x + 8 * d, grille.y + k * 2.4f * d), 0.6f * d)
    drawCircle(Color(0xFF5A341A), 9.5f * d * beat, grille, style = Stroke(1 * d))
    val dial = Offset(cx + 11 * d, h - 26 * d)
    drawRoundRect(if (on) Color(0xFFFFD98A) else Color(0xFFBFAF8E), Offset(dial.x - 5 * d, dial.y - 3.5f * d), Size(10 * d, 7 * d), CornerRadius(1.5f * d))
    if (on) glowAt(Color(0xFFFFC46B), 0.35f, dial, 9 * d)
    val needle = dial.x - 3 * d + (if (on && live()) (sin(t * 0.4f) * 0.5f + 0.5f) * 6 * d else 2 * d)
    drawLine(Color(0xFFB0413E), Offset(needle, dial.y - 3 * d), Offset(needle, dial.y + 3 * d), 0.8f * d)
    for (k in 0..1) {
        val c = Offset(cx + 8 * d + k * 6.5f * d, h - 12 * d)
        drawCircle(Color(0xFFD9C9A8), 2.6f * d, c)
        drawLine(Color(0xFF5A341A), c, Offset(c.x + cos(t * (if (on && live()) 0.6f else 0f) + k) * 2 * d, c.y + sin(k.toFloat()) * 2 * d), 0.7f * d)
    }
    drawLine(Color(0xFF3A2010), Offset(cx + 12 * d, top + 3 * d), Offset(cx + 20 * d, top - 12 * d), 1 * d, cap = StrokeCap.Round)
    drawCircle(Color(0xFF3A2010), 1.4f * d, Offset(cx + 20 * d, top - 12 * d))
    if (on && live()) {
        for (k in 0..1) {
            val p = (t * 0.45f + k * 0.5f) % 1f
            val x = cx - 10 * d + k * 12 * d + sin(t * 2f + k) * 3 * d
            musicNote(Offset(x, top - 2 * d - p * 22 * d), d, (if (light) Color(0xFF2E2E2E) else accent).copy(alpha = 1f - p))
        }
    }
}

internal fun DrawScope.alarmClock(t: Float, d: Float, w: Float, h: Float, light: Boolean, stage: Int, accent: Color) {
    val cx = w / 2
    floorShadow(cx, h, 14 * d, d)
    val cycle = t % 7f
    val ringing = stage > 0 && live() && cycle > 5.6f
    val shake = if (ringing) sin(t * 60f) * 7f else 0f
    val c = Offset(cx, h - 24 * d)
    val bells = if (stage >= 3) Color(0xFFE8C15A) else Color(0xFFB8B8B8)
    rotate(shake, Offset(cx, h - 6 * d)) {
        for (s in listOf(-1f, 1f)) {
            drawLine(Color(0xFF3A3A3A), Offset(c.x + s * 9 * d, c.y + 11 * d), Offset(c.x + s * 13 * d, h - 3 * d), 1.6f * d, cap = StrokeCap.Round)
            val b = Offset(c.x + s * 10 * d, c.y - 15 * d)
            drawArc(bells, 180f, 180f, true, Offset(b.x - 6 * d, b.y - 5 * d), Size(12 * d, 10 * d))
            drawArc(Color.Black.copy(alpha = 0.3f), 180f, 180f, true, Offset(b.x - 6 * d, b.y - 5 * d), Size(12 * d, 10 * d), style = Stroke(0.6f * d))
        }
        drawLine(Color(0xFF3A3A3A), Offset(c.x, c.y - 15 * d), Offset(c.x, c.y - 19 * d), 1.3f * d)
        drawLine(Color(0xFF3A3A3A), Offset(c.x - 3 * d + (if (ringing) sin(t * 70f) * 3 * d else 0f), c.y - 19 * d), Offset(c.x + 3 * d, c.y - 19 * d), 1.3f * d, cap = StrokeCap.Round)
        drawCircle(accent, 14 * d, c)
        drawCircle(Color.Black.copy(alpha = 0.2f), 14 * d, c, style = Stroke(0.8f * d))
        drawCircle(Color(0xFFFBF8F0), 11 * d, c)
        for (k in 0 until 12) {
            val a = k * PI.toFloat() / 6f
            drawLine(Color(0xFF3A3A3A), Offset(c.x + cos(a) * 9 * d, c.y + sin(a) * 9 * d), Offset(c.x + cos(a) * (if (k % 3 == 0) 7 else 8) * d, c.y + sin(a) * (if (k % 3 == 0) 7 else 8) * d), 0.7f * d)
        }
        for (k in 0 until stage.coerceAtMost(5)) {
            val a = -PI.toFloat() / 2f + k * 2 * PI.toFloat() / 5f
            drawCircle(accent.copy(alpha = 0.55f), 0.9f * d, Offset(c.x + cos(a) * 5.5f * d, c.y + sin(a) * 5.5f * d))
        }
        val m = if (live()) t * 0.2f else 0.8f
        drawLine(Color(0xFF2E2E2E), c, Offset(c.x + sin(m / 12f + 2.1f) * 5 * d, c.y - cos(m / 12f + 2.1f) * 5 * d), 1.4f * d, cap = StrokeCap.Round)
        drawLine(Color(0xFF2E2E2E), c, Offset(c.x + sin(m) * 7.5f * d, c.y - cos(m) * 7.5f * d), 0.9f * d, cap = StrokeCap.Round)
        drawCircle(accent, 1.1f * d, c)
    }
    if (ringing) for (s in listOf(-1f, 1f)) for (k in 0..1) {
        val r = (17 + k * 4) * d
        drawArc(Color(0xFF3A3A3A).copy(alpha = if (light) 0.6f else 0.4f).let { if (!light) Color.White.copy(alpha = 0.5f) else it }, if (s < 0) 200f else -20f, 40f, false, Offset(c.x - r, c.y - 6 * d - r), Size(r * 2, r * 2), style = Stroke(1.1f * d, cap = StrokeCap.Round))
    }
    if (stage >= 5) propSparkle(Offset(c.x + 15 * d, c.y - 20 * d), 3 * d * (0.6f + 0.4f * sin(t * 2.2f)), Color(0xFFFFE6A0))
}

internal fun DrawScope.croissant(t: Float, d: Float, w: Float, h: Float, light: Boolean, fresh: Boolean) {
    val cx = w / 2
    floorShadow(cx, h, 20 * d, d)
    drawOval(if (light) Color(0xFFFFFFFF) else Color(0xFFE9E6E0), Offset(cx - 22 * d, h - 10 * d), Size(44 * d, 8 * d))
    drawOval(Color.Black.copy(alpha = 0.1f), Offset(cx - 15 * d, h - 8.5f * d), Size(30 * d, 5 * d))
    drawOval(Color.Black.copy(alpha = 0.18f), Offset(cx - 22 * d, h - 10 * d), Size(44 * d, 8 * d), style = Stroke(0.6f * d))
    val golden = Color(0xFFDB9441)
    val deep = Color(0xFFA9622A)
    val base = h - 10 * d
    val lobes = listOf(Triple(-15f, 4.5f, 0.0f), Triple(-8f, 6.2f, -1.6f), Triple(0f, 7.4f, -2.4f), Triple(8f, 6.2f, -1.6f), Triple(15f, 4.5f, 0f))
    lobes.forEachIndexed { i, (x, r, lift) ->
        val c = Offset(cx + x * d, base - r * d * 0.8f + lift * d)
        drawOval(Brush.verticalGradient(listOf(Color(0xFFF0B868), golden, deep), startY = c.y - r * d, endY = c.y + r * d), Offset(c.x - r * 1.05f * d, c.y - r * d), Size(r * 2.1f * d, r * 1.8f * d))
        if (i in 1..3) drawArc(deep, 200f, 140f, false, Offset(c.x - r * 0.8f * d, c.y - r * 0.7f * d), Size(r * 1.6f * d, r * 1.4f * d), style = Stroke(0.7f * d))
    }
    drawOval(Color.White.copy(alpha = 0.25f), Offset(cx - 4 * d, base - 12.5f * d), Size(7 * d, 2.4f * d))
    if (fresh) {
        glowAt(Color(0xFFFFC46B), 0.25f, Offset(cx, base - 6 * d), 22 * d)
        steam(t, d, cx - 5 * d, base - 13 * d, if (light) Color(0xFF9A9384) else Color(0xFFE8E0D0))
    } else {
        for (k in 0..3) drawCircle(golden.copy(alpha = 0.8f), 0.8f * d, Offset(cx + 18 * d - k * 4 * d, h - 7 * d + (k % 2) * 1.2f * d))
    }
}

internal fun DrawScope.jellyfish(t: Float, d: Float, w: Float, h: Float, stage: Int) {
    val n = 1 + (if (stage >= 3) 1 else 0) + (if (stage >= 5) 1 else 0)
    val spots = listOf(Triple(0f, 0f, 1f), Triple(-15f, 12f, 0.6f), Triple(15f, 6f, 0.5f))
    for (i in n - 1 downTo 0) {
        val (ox, oy, s) = spots[i]
        val bob = if (live()) sin(t * 1.3f + i * 1.7f) * 4 * d else 0f
        val pulse = if (live()) 1f + 0.08f * sin(t * 2.6f + i) else 1f
        val c = Offset(w / 2 + ox * d, h - 46 * d + oy * d + bob)
        val r = 13 * d * s
        val color = if (i == 0) Color(0xFFE58BD6) else if (i == 1) Color(0xFF8BC6E5) else Color(0xFFB59BF0)
        glowAt(color, 0.3f + 0.04f * stage, c, r * 2.2f)
        for (k in 0..4) {
            val x0 = c.x - r * 0.7f + k * r * 0.35f
            val p = scratchPath().apply {
                moveTo(x0, c.y)
                val phase = t * 2.2f + k * 0.9f + i
                cubicTo(x0 + sin(phase) * 3 * d * s, c.y + 8 * d * s, x0 - sin(phase + 1f) * 3 * d * s, c.y + 16 * d * s, x0 + sin(phase + 2f) * 2 * d * s, c.y + 24 * d * s * pulse)
            }
            drawPath(p, color.copy(alpha = 0.7f), style = Stroke(1.1f * d * s.coerceAtLeast(0.7f), cap = StrokeCap.Round))
        }
        val bell = scratchPath().apply {
            moveTo(c.x - r * pulse, c.y)
            cubicTo(c.x - r * pulse, c.y - r * 1.25f / pulse, c.x + r * pulse, c.y - r * 1.25f / pulse, c.x + r * pulse, c.y)
            quadraticTo(c.x + r * 0.5f, c.y + 2.5f * d * s, c.x, c.y + 1 * d)
            quadraticTo(c.x - r * 0.5f, c.y + 2.5f * d * s, c.x - r * pulse, c.y)
            close()
        }
        drawPath(bell, color.copy(alpha = 0.78f))
        drawPath(bell, Color.White.copy(alpha = 0.35f), style = Stroke(0.7f * d))
        drawOval(Color.White.copy(alpha = 0.45f), Offset(c.x - r * 0.55f, c.y - r * 0.85f), Size(r * 0.5f, r * 0.3f))
        if (i == 0) {
            drawCircle(Color(0xFF3B2F5C), 1.1f * d, Offset(c.x - 3.5f * d, c.y - 4 * d))
            drawCircle(Color(0xFF3B2F5C), 1.1f * d, Offset(c.x + 3.5f * d, c.y - 4 * d))
        }
    }
}

internal fun DrawScope.shipBottle(t: Float, d: Float, w: Float, h: Float, stage: Int, accent: Color) {
    val cx = w / 2
    floorShadow(cx, h, 22 * d, d)
    val wood = Color(0xFF7A5232)
    for (s in listOf(-1f, 1f)) {
        drawRoundRect(wood, Offset(cx + s * 12 * d - 4 * d, h - 9 * d), Size(8 * d, 7 * d), CornerRadius(1.5f * d))
    }
    drawRoundRect(Color(0xFF5A3A22), Offset(cx - 20 * d, h - 4 * d), Size(40 * d, 2.4f * d), CornerRadius(1.2f * d))
    val c = Offset(cx - 2 * d, h - 20 * d)
    val glass = scratchPath().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(c.x - 22 * d, c.y - 11 * d, c.x + 16 * d, c.y + 11 * d, CornerRadius(11 * d)))
    }
    drawPath(glass, Color(0xFFBFE8E2).copy(alpha = 0.28f))
    clipPath(glass) {
        val sway = if (live()) sin(t * 1.1f) * 1.2f * d else 0f
        val water = scratchPath().apply {
            moveTo(c.x - 24 * d, c.y + 4 * d)
            var x = c.x - 24 * d
            while (x < c.x + 18 * d) {
                quadraticTo(x + 2.5f * d, c.y + 2.5f * d + sway, x + 5 * d, c.y + 4 * d)
                x += 5 * d
            }
            lineTo(c.x + 18 * d, c.y + 12 * d); lineTo(c.x - 24 * d, c.y + 12 * d); close()
        }
        drawPath(water, Color(0xFF2F7FA8).copy(alpha = 0.85f))
        val rock = if (live()) sin(t * 1.1f) * 4f else 0f
        rotate(rock, Offset(c.x - 3 * d, c.y + 3 * d)) {
            val hull = scratchPath().apply {
                moveTo(c.x - 13 * d, c.y + 1 * d); lineTo(c.x + 7 * d, c.y + 1 * d); lineTo(c.x + 4 * d, c.y + 5 * d); lineTo(c.x - 10 * d, c.y + 5 * d); close()
            }
            drawPath(hull, Color(0xFF6B3E22))
            val masts = when { stage >= 4 -> 3; stage >= 2 -> 2; else -> 1 }
            for (m in 0 until masts) {
                val mx = c.x - 3 * d + (m - (masts - 1) / 2f) * 7 * d
                val mh = (13 - abs(m - (masts - 1) / 2f) * 3) * d
                drawLine(Color(0xFF4A2A14), Offset(mx, c.y + 1 * d), Offset(mx, c.y + 1 * d - mh), 0.7f * d)
                val sail = scratchPath().apply {
                    moveTo(mx + 0.6f * d, c.y - mh + 2 * d); quadraticTo(mx + 5 * d, c.y - mh / 2f, mx + 0.6f * d, c.y - 0.5f * d); close()
                }
                drawPath(sail, Color(0xFFF8F4E8))
                if (stage >= 5 && m == masts / 2) drawRect(accent, Offset(mx, c.y + 1 * d - mh - 2.5f * d), Size(3.5f * d, 2 * d))
            }
        }
        if (live()) {
            val g = (t * 0.25f) % 1f
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent), startX = c.x - 30 * d + g * 60 * d, endX = c.x - 22 * d + g * 60 * d), Offset(c.x - 30 * d + g * 60 * d, c.y - 12 * d), Size(8 * d, 24 * d))
        }
    }
    drawPath(glass, Color.White.copy(alpha = 0.55f), style = Stroke(0.9f * d))
    drawLine(Color.White.copy(alpha = 0.6f), Offset(c.x - 16 * d, c.y - 8 * d), Offset(c.x + 8 * d, c.y - 8 * d), 1.2f * d, cap = StrokeCap.Round)
    drawRoundRect(Color(0xFFBFE8E2).copy(alpha = 0.35f), Offset(c.x + 15 * d, c.y - 4.5f * d), Size(7 * d, 9 * d), CornerRadius(1.5f * d))
    drawRoundRect(Color(0xFFB07A48), Offset(c.x + 21 * d, c.y - 4 * d), Size(4.5f * d, 8 * d), CornerRadius(1.5f * d))
}

internal fun DrawScope.anglerfish(t: Float, d: Float, w: Float, h: Float, lit: Boolean) {
    val bob = if (live()) sin(t * 1.2f) * 3 * d else 0f
    val c = Offset(w / 2 - 2 * d, h - 30 * d + bob)
    val body = Color(0xFF3E4C6E)
    val tail = scratchPath().apply {
        moveTo(c.x + 13 * d, c.y); lineTo(c.x + 24 * d, c.y - 8 * d + (if (live()) sin(t * 3f) * 2 * d else 0f)); lineTo(c.x + 24 * d, c.y + 8 * d + (if (live()) sin(t * 3f) * 2 * d else 0f)); close()
    }
    drawPath(tail, Color(0xFF2E3A58))
    drawOval(Brush.radialGradient(listOf(Color(0xFF55658C), body), center = Offset(c.x - 4 * d, c.y - 5 * d), radius = 20 * d), Offset(c.x - 16 * d, c.y - 13 * d), Size(32 * d, 26 * d))
    val mouth = scratchPath().apply {
        moveTo(c.x - 16 * d, c.y + 1 * d); quadraticTo(c.x - 6 * d, c.y + 10 * d, c.x + 4 * d, c.y + 4 * d); quadraticTo(c.x - 6 * d, c.y + 5 * d, c.x - 16 * d, c.y + 1 * d); close()
    }
    drawPath(mouth, Color(0xFF1A1F30))
    for (k in 0..4) {
        val x = c.x - 13 * d + k * 3.5f * d
        val tooth = scratchPath().apply { moveTo(x, c.y + 2 * d + k * 0.4f * d); lineTo(x + 1 * d, c.y + 4.5f * d + k * 0.4f * d); lineTo(x + 2 * d, c.y + 2.3f * d + k * 0.4f * d); close() }
        drawPath(tooth, Color(0xFFF4F0E6))
    }
    drawCircle(Color(0xFFF4F0E6), 3.6f * d, Offset(c.x - 4 * d, c.y - 5 * d))
    drawCircle(Color(0xFF1A1F30), 1.8f * d, Offset(c.x - 4.6f * d, c.y - 5 * d))
    drawArc(Color(0xFF2E3A58), 200f, 120f, false, Offset(c.x + 2 * d, c.y - 6 * d), Size(8 * d, 12 * d), style = Stroke(1 * d))
    val stalkTip = Offset(c.x - 20 * d + (if (live()) sin(t * 1.7f) * 2 * d else 0f), c.y - 24 * d)
    val stalk = scratchPath().apply { moveTo(c.x - 2 * d, c.y - 12 * d); quadraticTo(c.x - 6 * d, c.y - 30 * d, stalkTip.x, stalkTip.y) }
    drawPath(stalk, Color(0xFF55658C), style = Stroke(1.3f * d, cap = StrokeCap.Round))
    val glow = if (lit) 0.7f + 0.3f * sin(t * 3.3f) else 0.15f
    if (lit) glowAt(Color(0xFF8FF5FF), 0.55f * glow, stalkTip, 14 * d)
    drawCircle(if (lit) Color(0xFFDFFFFF) else Color(0xFF7A8AA8), 3 * d, stalkTip)
    if (lit && live()) for (k in 0..1) {
        val p = (t * 0.4f + k * 0.5f) % 1f
        drawCircle(Color.White.copy(alpha = 0.5f * (1f - p)), (1 + k * 0.6f) * d, Offset(c.x - 18 * d + k * 4 * d, c.y - 2 * d - p * 30 * d))
    }
}

internal fun DrawScope.octopus(t: Float, d: Float, w: Float, h: Float, awake: Boolean) {
    val cx = w / 2
    floorShadow(cx, h, 18 * d, d)
    val skin = Color(0xFFF2876A)
    val dark = Color(0xFFD9654A)
    val head = Offset(cx, h - 34 * d)
    for (k in 0 until 6) {
        val s = if (k < 3) -1f else 1f
        val j = k % 3
        val root = Offset(cx + s * (3 + j * 3.5f) * d, h - 24 * d)
        val wave = if (awake && live()) sin(t * 2.4f + k * 1.1f) * 3 * d else 0f
        val hello = awake && k == 5 && live()
        val end = if (hello) Offset(cx + 22 * d + sin(t * 4f) * 3 * d, h - 46 * d) else Offset(cx + s * (10 + j * 6) * d + wave, h - 4 * d)
        val ctrl = if (hello) Offset(cx + 22 * d, h - 26 * d) else Offset(cx + s * (6 + j * 5) * d - wave, h - 10 * d)
        val p = scratchPath().apply { moveTo(root.x, root.y); quadraticTo(ctrl.x, ctrl.y, end.x, end.y) }
        drawPath(p, skin, style = Stroke((4.2f - j * 0.4f) * d, cap = StrokeCap.Round))
        if (!awake) drawCircle(skin, 2.4f * d, Offset(end.x - s * 1.5f * d, end.y - 1.5f * d), style = Stroke(1.6f * d))
        drawCircle(Color(0xFFFFC9B8), 0.7f * d, Offset((root.x + end.x) / 2f, (root.y + end.y) / 2f + 1.5f * d))
    }
    val breathe = if (live()) 1f + 0.04f * sin(t * 1.8f) else 1f
    drawOval(Brush.radialGradient(listOf(Color(0xFFFFA58A), skin, dark), center = Offset(head.x - 4 * d, head.y - 6 * d), radius = 20 * d), Offset(head.x - 13 * d * breathe, head.y - 16 * d * breathe), Size(26 * d * breathe, 28 * d * breathe))
    for (k in 0..2) drawCircle(dark.copy(alpha = 0.6f), (1.2f + k * 0.3f) * d, Offset(head.x + (k - 1) * 6 * d, head.y - 9 * d + (k % 2) * 2 * d))
    val ink = Color(0xFF3B2F5C)
    if (awake) {
        val blink = live() && (t % 4.5f) > 4.35f
        for (s in listOf(-1f, 1f)) {
            val e = Offset(head.x + s * 5 * d, head.y + 2 * d)
            if (blink) drawLine(ink, Offset(e.x - 2 * d, e.y), Offset(e.x + 2 * d, e.y), 1.4f * d, cap = StrokeCap.Round)
            else { drawCircle(Color.White, 3 * d, e); drawCircle(ink, 1.6f * d, Offset(e.x + 0.5f * d, e.y + 0.3f * d)) }
        }
        val smile = scratchPath().apply { moveTo(head.x - 2.5f * d, head.y + 7 * d); quadraticTo(head.x, head.y + 9 * d, head.x + 2.5f * d, head.y + 7 * d) }
        drawPath(smile, ink, style = Stroke(1 * d, cap = StrokeCap.Round))
    } else {
        for (s in listOf(-1f, 1f)) {
            val lid = scratchPath().apply { moveTo(head.x + s * 5 * d - 2.2f * d, head.y + 2 * d); quadraticTo(head.x + s * 5 * d, head.y + 3.8f * d, head.x + s * 5 * d + 2.2f * d, head.y + 2 * d) }
            drawPath(lid, ink, style = Stroke(1.2f * d, cap = StrokeCap.Round))
        }
        if (live()) for (k in 0..1) {
            val p = (t * 0.35f + k * 0.5f) % 1f
            drawCircle(Color(0xFFBFE8FF).copy(alpha = 0.8f * (1f - p)), (1.4f + k * 0.8f) * d, Offset(head.x + 12 * d + k * 3 * d, head.y - 12 * d - p * 22 * d), style = Stroke(0.7f * d))
        }
    }
}

internal fun DrawScope.clayCat(t: Float, d: Float, w: Float, h: Float, awake: Boolean) {
    val cx = w / 2
    floorShadow(cx, h, 18 * d, d)
    val fur = Color(0xFFFFB066)
    val stripe = Color(0xFFE88A3A)
    if (awake) {
        val swish = if (live()) sin(t * 2.2f) * 6 * d else 0f
        val tail = scratchPath().apply { moveTo(cx + 9 * d, h - 7 * d); cubicTo(cx + 22 * d, h - 8 * d, cx + 20 * d + swish, h - 26 * d, cx + 14 * d + swish * 1.4f, h - 34 * d) }
        drawPath(tail, fur, style = Stroke(5 * d, cap = StrokeCap.Round))
        drawPath(tail, Brush.linearGradient(Shine), style = Stroke(5 * d, cap = StrokeCap.Round))
        clayBlob(fur, Offset(cx - 12 * d, h - 30 * d), Size(24 * d, 28 * d))
        for (k in 0..1) drawLine(stripe, Offset(cx - 8 * d, h - 20 * d + k * 6 * d), Offset(cx - 2 * d, h - 19 * d + k * 6 * d), 2 * d, cap = StrokeCap.Round)
        clayBlob(Color(0xFFFFF1E0), Offset(cx - 9 * d, h - 7 * d), Size(7 * d, 5 * d))
        clayBlob(Color(0xFFFFF1E0), Offset(cx + 2 * d, h - 7 * d), Size(7 * d, 5 * d))
        val head = Offset(cx, h - 36 * d)
        for (s in listOf(-1f, 1f)) {
            val ear = scratchPath().apply { moveTo(head.x + s * 4 * d, head.y - 8 * d); lineTo(head.x + s * 11 * d, head.y - 15 * d); lineTo(head.x + s * 11 * d, head.y - 3 * d); close() }
            drawPath(ear, fur)
        }
        clayBlob(fur, Offset(head.x - 12 * d, head.y - 10 * d), Size(24 * d, 20 * d))
        clayEyes(t, d, Offset(head.x - 4.5f * d, head.y - 1 * d), Offset(head.x + 4.5f * d, head.y - 1 * d))
        drawCircle(Color(0xFFFF7FA0), 1.2f * d, Offset(head.x, head.y + 3 * d))
        for (s in listOf(-1f, 1f)) drawLine(Color(0xFF8A5A3A).copy(alpha = 0.6f), Offset(head.x + s * 5 * d, head.y + 4 * d), Offset(head.x + s * 12 * d, head.y + 3 * d), 0.6f * d)
    } else {
        val breathe = if (live()) 1f + 0.04f * sin(t * 1.6f) else 1f
        val tail = scratchPath().apply { moveTo(cx + 14 * d, h - 8 * d); quadraticTo(cx + 4 * d, h - 1 * d, cx - 14 * d, h - 5 * d) }
        clayBlob(fur, Offset(cx - 18 * d, h - 22 * d * breathe), Size(36 * d, 20 * d * breathe))
        drawPath(tail, stripe, style = Stroke(4.5f * d, cap = StrokeCap.Round))
        for (k in 0..2) drawLine(stripe, Offset(cx - 2 * d + k * 5 * d, h - 20 * d * breathe), Offset(cx + k * 5 * d, h - 14 * d), 1.8f * d, cap = StrokeCap.Round)
        val head = Offset(cx - 11 * d, h - 14 * d)
        for (s in listOf(-1f, 1f)) {
            val ear = scratchPath().apply { moveTo(head.x + s * 3 * d, head.y - 7 * d); lineTo(head.x + s * 9 * d, head.y - 12 * d); lineTo(head.x + s * 9 * d, head.y - 2 * d); close() }
            drawPath(ear, fur)
        }
        clayBlob(fur, Offset(head.x - 10 * d, head.y - 8 * d), Size(20 * d, 16 * d))
        clayEyes(t, d, Offset(head.x - 4 * d, head.y), Offset(head.x + 4 * d, head.y), sleepy = true)
        sleepZ(t, d, head.x + 6 * d, head.y - 12 * d, Color(0xFF7A6AA8))
    }
}

internal fun DrawScope.clayRainbow(t: Float, d: Float, w: Float, h: Float, stage: Int) {
    val cx = w / 2
    floorShadow(cx, h, 24 * d, d)
    val colors = listOf(Color(0xFFFF6B6B), Color(0xFFFFA94D), Color(0xFFFFD43B), Color(0xFF69DB7C), Color(0xFF4DABF7), Color(0xFF9775FA))
    val n = (1 + stage).coerceIn(1, 6)
    val base = h - 10 * d
    val bob = if (live()) sin(t * 1.4f) * 0.8f * d else 0f
    for (k in 0 until n) {
        val r = (24 - k * 3.6f) * d
        drawArc(colors[k], 180f, 180f, false, Offset(cx - r, base - r + bob), Size(r * 2, r * 2), style = Stroke(3.6f * d, cap = StrokeCap.Round))
        drawArc(Color.White.copy(alpha = 0.35f), 200f, 60f, false, Offset(cx - r, base - r + bob), Size(r * 2, r * 2), style = Stroke(1 * d, cap = StrokeCap.Round))
    }
    for (s in listOf(-1f, 1f)) {
        val c = Offset(cx + s * 20 * d, base)
        clayBlob(Color.White, Offset(c.x - 9 * d, c.y - 5 * d), Size(12 * d, 9 * d))
        clayBlob(Color.White, Offset(c.x - 3 * d, c.y - 8 * d), Size(12 * d, 11 * d))
        clayBlob(Color(0xFFF2F4FA), Offset(c.x - 6 * d, c.y - 2 * d), Size(14 * d, 7 * d))
    }
    if (stage >= 5 && live()) for (k in 0..2) {
        val p = (t * 0.6f + k / 3f) % 1f
        propSparkle(Offset(cx - 18 * d + k * 18 * d, base - 28 * d - p * 6 * d), 2.6f * d * sin(p * PI.toFloat()), Color.White)
    }
}

internal fun DrawScope.cupcake(t: Float, d: Float, w: Float, h: Float, stage: Int, lit: Boolean) {
    val cx = w / 2
    floorShadow(cx, h, 15 * d, d)
    val wrap = scratchPath().apply { moveTo(cx - 13 * d, h - 20 * d); lineTo(cx + 13 * d, h - 20 * d); lineTo(cx + 10 * d, h - 3 * d); lineTo(cx - 10 * d, h - 3 * d); close() }
    drawPath(wrap, Color(0xFF7FC8F8))
    for (k in -2..2) drawLine(Color(0xFF5AA6DA), Offset(cx + k * 5 * d, h - 20 * d), Offset(cx + k * 4 * d, h - 3 * d), 1.2f * d)
    drawPath(wrap, Brush.linearGradient(Shine))
    val layers = 1 + stage.coerceIn(0, 5) / 2
    val cream = listOf(Color(0xFFFFC2D6), Color(0xFFFFE0EC), Color(0xFFFFB0C8))
    var top = h - 20 * d
    for (k in 0 until layers) {
        val wdt = (30 - k * 7) * d
        clayBlob(cream[k % 3], Offset(cx - wdt / 2, top - 9 * d), Size(wdt, 11 * d))
        top -= 7 * d
    }
    val sprinkleColors = listOf(Color(0xFFFF6B6B), Color(0xFFFFD43B), Color(0xFF69DB7C), Color(0xFF4DABF7), Color(0xFF9775FA))
    for (k in 0 until stage.coerceIn(0, 5) * 3) {
        val a = k * 2.399f
        val rr = (2 + (k * 37 % 9)) * d
        val p = Offset(cx + cos(a) * rr * 1.2f, h - 22 * d - (k % layers) * 7 * d + sin(a) * rr * 0.3f)
        rotate(k * 47f, p) { drawRoundRect(sprinkleColors[k % 5], Offset(p.x - 1.5f * d, p.y - 0.6f * d), Size(3 * d, 1.2f * d), CornerRadius(0.6f * d)) }
    }
    val tip = Offset(cx, top - 1 * d)
    if (stage >= 2) {
        clayBlob(Color(0xFFE03131), Offset(tip.x - 4 * d, tip.y - 6 * d), Size(8 * d, 8 * d))
        drawLine(Color(0xFF5A8A3A), Offset(tip.x, tip.y - 5 * d), Offset(tip.x + 3 * d, tip.y - 10 * d), 0.9f * d, cap = StrokeCap.Round)
    }
    if (stage >= 4) {
        val cnd = Offset(cx + 6 * d, tip.y + 1 * d)
        drawRoundRect(Color(0xFFFFF1A8), Offset(cnd.x - 1.6f * d, cnd.y - 12 * d), Size(3.2f * d, 12 * d), CornerRadius(1 * d))
        for (k in 0..2) drawLine(Color(0xFFFF8FB6), Offset(cnd.x - 1.6f * d, cnd.y - 3 * d - k * 3.5f * d), Offset(cnd.x + 1.6f * d, cnd.y - 5 * d - k * 3.5f * d), 0.8f * d)
        if (lit) {
            val f = if (live()) 0.85f + 0.15f * sin(t * 11f) else 1f
            glowAt(Color(0xFFFFC46B), 0.45f * f, Offset(cnd.x, cnd.y - 16 * d), 10 * d)
            val flame = scratchPath().apply { moveTo(cnd.x, cnd.y - 20 * d * f); quadraticTo(cnd.x + 2.6f * d, cnd.y - 15 * d, cnd.x, cnd.y - 12.5f * d); quadraticTo(cnd.x - 2.6f * d, cnd.y - 15 * d, cnd.x, cnd.y - 20 * d * f); close() }
            drawPath(flame, Color(0xFFFFB02E))
        }
    }
}

internal fun DrawScope.clayFrog(t: Float, d: Float, w: Float, h: Float, awake: Boolean) {
    val cx = w / 2
    val cycle = t % 3.6f
    val hop = if (awake && live() && cycle < 0.6f) sin(cycle / 0.6f * PI.toFloat()) * 12 * d else 0f
    val squash = if (awake && live() && cycle in 0.6f..0.8f) 1f - 0.12f * sin((cycle - 0.6f) / 0.2f * PI.toFloat()) else 1f
    floorShadow(cx, h, 16 * d * (1f - hop / (40 * d)), d)
    val green = Color(0xFF6BCB5B)
    val belly = Color(0xFFD9F5B0)
    val y = h - hop
    for (s in listOf(-1f, 1f)) clayBlob(green, Offset(cx + s * 12 * d - 6 * d, y - 9 * d), Size(12 * d, 8 * d))
    clayBlob(green, Offset(cx - 15 * d, y - 26 * d * squash), Size(30 * d, 24 * d * squash))
    clayBlob(belly, Offset(cx - 9 * d, y - 18 * d * squash), Size(18 * d, 14 * d * squash))
    for (s in listOf(-1f, 1f)) {
        val e = Offset(cx + s * 7 * d, y - 26 * d * squash)
        clayBlob(green, Offset(e.x - 6 * d, e.y - 6 * d), Size(12 * d, 11 * d))
        drawCircle(Color.White, 3.6f * d, Offset(e.x, e.y - 1 * d))
    }
    clayEyes(t, d, Offset(cx - 7 * d, y - 27 * d * squash), Offset(cx + 7 * d, y - 27 * d * squash), sleepy = !awake)
    val smile = scratchPath().apply { moveTo(cx - 7 * d, y - 17 * d * squash); quadraticTo(cx, y - 13 * d * squash, cx + 7 * d, y - 17 * d * squash) }
    drawPath(smile, Color(0xFF2F6B2A), style = Stroke(1.2f * d, cap = StrokeCap.Round))
    for (s in listOf(-1f, 1f)) drawCircle(Color(0xFFFF9FB2).copy(alpha = 0.7f), 2 * d, Offset(cx + s * 11 * d, y - 17 * d * squash))
    if (!awake) sleepZ(t, d, cx + 14 * d, y - 30 * d, Color(0xFF7A6AA8))
}

internal fun DrawScope.reindeer(t: Float, d: Float, w: Float, h: Float, stage: Int, accent: Color) {
    val cx = w / 2 + 2 * d
    floorShadow(cx, h, 16 * d, d)
    val fur = Color(0xFFA36A3E)
    val dark = Color(0xFF6E4424)
    val light = Color(0xFFE9D2B4)
    for (k in 0..3) {
        val x = cx - 11 * d + k * 6.5f * d
        drawLine(fur, Offset(x, h - 18 * d), Offset(x, h - 4 * d), 2.6f * d, cap = StrokeCap.Round)
        drawLine(dark, Offset(x, h - 5 * d), Offset(x, h - 3 * d), 2.8f * d)
    }
    drawOval(fur, Offset(cx - 15 * d, h - 28 * d), Size(28 * d, 15 * d))
    drawOval(light, Offset(cx - 10 * d, h - 20 * d), Size(16 * d, 6 * d))
    drawCircle(light, 2.6f * d, Offset(cx + 13 * d, h - 25 * d))
    val head = Offset(cx - 14 * d, h - 38 * d)
    val nod = if (live()) sin(t * 0.9f) * 3f else 0f
    rotate(nod, Offset(cx - 10 * d, h - 26 * d)) {
        drawLine(fur, Offset(cx - 10 * d, h - 26 * d), Offset(head.x + 2 * d, head.y + 4 * d), 6 * d, cap = StrokeCap.Round)
        val size = 3f + stage.coerceIn(0, 5) * 1.6f
        for (s in listOf(-1f, 1f)) {
            val root = Offset(head.x + s * 3 * d, head.y - 5 * d)
            val tip = Offset(root.x + s * size * 0.6f * d, root.y - size * 1.6f * d)
            drawLine(dark, root, tip, 1.4f * d, cap = StrokeCap.Round)
            val branches = 1 + stage.coerceIn(0, 5) / 2
            for (b in 1..branches) {
                val f = b / (branches + 1f)
                val p = Offset(root.x + (tip.x - root.x) * f, root.y + (tip.y - root.y) * f)
                drawLine(dark, p, Offset(p.x + s * size * 0.55f * d, p.y - size * 0.35f * d), 1.1f * d, cap = StrokeCap.Round)
            }
        }
        for (s in listOf(-1f, 1f)) drawOval(fur, Offset(head.x + s * 6 * d - 3 * d, head.y - 3 * d), Size(6 * d, 3 * d))
        drawOval(fur, Offset(head.x - 6 * d, head.y - 6 * d), Size(12 * d, 12 * d))
        drawOval(light, Offset(head.x - 5 * d, head.y + 1 * d), Size(8 * d, 6 * d))
        drawCircle(Color(0xFF2B1A10), 1 * d, Offset(head.x - 2.5f * d, head.y - 1.5f * d))
        drawCircle(Color(0xFF2B1A10), 1 * d, Offset(head.x + 2.5f * d, head.y - 1.5f * d))
        val nose = Offset(head.x - 3 * d, head.y + 4 * d)
        val glow = if (live()) 0.65f + 0.35f * sin(t * 2.6f) else 0.8f
        glowAt(Color(0xFFFF4A4A), 0.5f * glow, nose, 7 * d)
        drawCircle(Color(0xFFE53030), 2.2f * d, nose)
        drawCircle(Color.White.copy(alpha = 0.7f), 0.7f * d, Offset(nose.x - 0.7f * d, nose.y - 0.7f * d))
        if (stage >= 3) {
            drawRoundRect(accent, Offset(head.x - 4 * d, head.y + 7 * d), Size(12 * d, 3 * d), CornerRadius(1.5f * d))
            drawRect(accent, Offset(head.x + 5 * d, head.y + 8 * d), Size(2.6f * d, 6 * d))
        }
        if (stage >= 5) {
            drawCircle(Color(0xFFE8C15A), 1.6f * d, Offset(head.x + 2 * d, head.y + 12 * d))
            drawCircle(Color(0xFF8E6A2A), 0.5f * d, Offset(head.x + 2 * d, head.y + 12.6f * d))
        }
    }
}

internal fun DrawScope.snowGlobe(t: Float, d: Float, w: Float, h: Float, stage: Int) {
    val cx = w / 2
    floorShadow(cx, h, 16 * d, d)
    val base = scratchPath().apply {
        moveTo(cx - 14 * d, h - 3 * d); lineTo(cx - 11 * d, h - 13 * d); lineTo(cx + 11 * d, h - 13 * d); lineTo(cx + 14 * d, h - 3 * d); close()
    }
    drawPath(base, Brush.verticalGradient(listOf(Color(0xFF8A5A30), Color(0xFF5A341A)), startY = h - 13 * d, endY = h))
    drawRect(Color(0xFFE8C15A), Offset(cx - 12.5f * d, h - 9 * d), Size(25 * d, 1.4f * d))
    val c = Offset(cx, h - 31 * d)
    val r = 19 * d
    val ball = scratchPath().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
    drawCircle(Brush.radialGradient(listOf(Color(0xFF2B4A7A), Color(0xFF16284A)), center = Offset(c.x, c.y - r * 0.4f), radius = r * 1.4f), r, c)
    clipPath(ball) {
        drawOval(Color.White, Offset(c.x - r, c.y + r * 0.45f), Size(r * 2, r))
        val hx = c.x - 3 * d
        val hy = c.y + 9 * d
        drawRect(Color(0xFF8A4A2A), Offset(hx - 6 * d, hy - 8 * d), Size(12 * d, 9 * d))
        val roof = scratchPath().apply { moveTo(hx - 8 * d, hy - 8 * d); lineTo(hx, hy - 15 * d); lineTo(hx + 8 * d, hy - 8 * d); close() }
        drawPath(roof, Color.White)
        val lit = stage.coerceIn(0, 2)
        for (k in 0..1) {
            val on = k < lit
            if (on) glowAt(Color(0xFFFFD27A), 0.4f, Offset(hx - 2.5f * d + k * 5 * d, hy - 4 * d), 5 * d)
            drawRect(if (on) Color(0xFFFFD27A) else Color(0xFF3A2A20), Offset(hx - 4 * d + k * 5 * d, hy - 6 * d), Size(3 * d, 3 * d))
        }
        val tree = scratchPath().apply { moveTo(c.x + 10 * d, hy - 14 * d); lineTo(c.x + 15 * d, hy); lineTo(c.x + 5 * d, hy); close() }
        drawPath(tree, Color(0xFF2F7A4A))
        val flakes = 6 + stage.coerceIn(0, 5) * 4
        for (k in 0 until flakes) {
            val sp = 0.12f + (k % 5) * 0.03f
            val p = if (live()) (t * sp + k * 0.137f) % 1f else (k * 0.137f) % 1f
            val x = c.x - r + ((k * 53) % 100) / 100f * r * 2 + (if (live()) sin(t * 1.3f + k) * 2.5f * d else 0f)
            val y = c.y - r + p * r * 2
            drawCircle(Color.White.copy(alpha = 0.9f), (0.6f + (k % 3) * 0.35f) * d, Offset(x, y))
        }
    }
    drawCircle(Color.White.copy(alpha = 0.4f), r, c, style = Stroke(1 * d))
    drawArc(Color.White.copy(alpha = 0.55f), 200f, 50f, false, Offset(c.x - r + 3 * d, c.y - r + 3 * d), Size((r - 3 * d) * 2, (r - 3 * d) * 2), style = Stroke(2 * d, cap = StrokeCap.Round))
}

internal fun DrawScope.gingerbread(t: Float, d: Float, w: Float, h: Float, stage: Int) {
    val cx = w / 2
    floorShadow(cx, h, 20 * d, d)
    val dough = Color(0xFFB8733E)
    val doughDark = Color(0xFF8E5328)
    val icing = Color(0xFFFFFBF2)
    val wallTop = h - 26 * d
    if (stage >= 4) smoke(t, d, cx + 8 * d, wallTop - 17 * d, Color(0xFFDAD6CE))
    if (stage >= 4) drawRect(doughDark, Offset(cx + 6 * d, wallTop - 17 * d), Size(5 * d, 9 * d))
    drawRect(dough, Offset(cx - 15 * d, wallTop), Size(30 * d, 23 * d))
    drawRect(doughDark, Offset(cx - 15 * d, h - 5 * d), Size(30 * d, 2 * d))
    val roof = scratchPath().apply { moveTo(cx - 20 * d, wallTop + 2 * d); lineTo(cx, wallTop - 17 * d); lineTo(cx + 20 * d, wallTop + 2 * d); close() }
    drawPath(roof, doughDark)
    val scallop = scratchPath().apply {
        moveTo(cx - 20 * d, wallTop + 2 * d)
        lineTo(cx, wallTop - 17 * d)
        lineTo(cx + 20 * d, wallTop + 2 * d)
    }
    drawPath(scallop, icing, style = Stroke(2.6f * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
    for (k in 0..6) {
        val x = cx - 15 * d + k * 5 * d
        drawCircle(icing, 1.5f * d, Offset(x, wallTop + 3.5f * d))
    }
    val lit = stage.coerceIn(0, 4)
    val wins = listOf(Offset(-9f, 8f), Offset(9f, 8f), Offset(-9f, 15f), Offset(9f, 15f))
    wins.forEachIndexed { i, o ->
        val p = Offset(cx + o.x * d, wallTop + o.y * d)
        val on = i < lit
        val flick = if (on && live()) 0.85f + 0.15f * sin(t * 3f + i) else 1f
        if (on) glowAt(Color(0xFFFFC46B), 0.4f * flick, p, 7 * d)
        drawRect(if (on) Color(0xFFFFD27A) else Color(0xFF5A3418), Offset(p.x - 2.6f * d, p.y - 2.6f * d), Size(5.2f * d, 5.2f * d))
        drawRect(icing, Offset(p.x - 2.6f * d, p.y - 2.6f * d), Size(5.2f * d, 5.2f * d), style = Stroke(0.8f * d))
    }
    drawRoundRect(Color(0xFF5A3418), Offset(cx - 3 * d, h - 12 * d), Size(6 * d, 9 * d), CornerRadius(3 * d, 3 * d))
    drawRoundRect(icing, Offset(cx - 3 * d, h - 12 * d), Size(6 * d, 9 * d), CornerRadius(3 * d, 3 * d), style = Stroke(0.8f * d))
    if (stage >= 2) for (s in listOf(-1f, 1f)) {
        val x = cx + s * 18 * d
        drawLine(Color.White, Offset(x, h - 3 * d), Offset(x, h - 15 * d), 2 * d, cap = StrokeCap.Round)
        val hook = scratchPath().apply { moveTo(x, h - 15 * d); quadraticTo(x, h - 19 * d, x - s * 3 * d, h - 17 * d) }
        drawPath(hook, Color.White, style = Stroke(2 * d, cap = StrokeCap.Round))
        for (k in 0..2) drawLine(Color(0xFFE03131), Offset(x - 1 * d, h - 5 * d - k * 4 * d), Offset(x + 1 * d, h - 7 * d - k * 4 * d), 1 * d)
    }
    if (stage >= 3) {
        val gum = listOf(Color(0xFFE03131), Color(0xFF2F9E44), Color(0xFFFFD43B), Color(0xFF4DABF7))
        for (k in 0..3) drawCircle(gum[k], 1.6f * d, Offset(cx - 11 * d + k * 7.3f * d - (if (k > 1) 0f else 0f), wallTop - 3 * d - (if (k == 1 || k == 2) 6 * d else 0f)))
    }
    if (stage >= 5) glowAt(Color(0xFFFFE6A0), 0.25f, Offset(cx, wallTop), 30 * d)
}

internal fun DrawScope.candleLantern(t: Float, d: Float, w: Float, h: Float, lit: Boolean) {
    val cx = w / 2
    floorShadow(cx, h, 13 * d, d)
    val iron = Color(0xFF2E2A28)
    val top = h - 50 * d
    if (lit) {
        val f = if (live()) 0.85f + 0.1f * sin(t * 9.3f) + 0.05f * sin(t * 21f) else 0.92f
        glowAt(Color(0xFFFFC46B), 0.55f * f, Offset(cx, h - 22 * d), 30 * d * f)
    }
    drawRoundRect(iron, Offset(cx - 12 * d, h - 6 * d), Size(24 * d, 4 * d), CornerRadius(1 * d))
    val glass = Brush.verticalGradient(listOf(if (lit) Color(0xFFFFE3A8).copy(alpha = 0.35f) else Color(0xFFCFE6F2).copy(alpha = 0.3f), Color.White.copy(alpha = 0.12f)), startY = top + 8 * d, endY = h - 6 * d)
    drawRect(glass, Offset(cx - 10 * d, top + 8 * d), Size(20 * d, h - 14 * d - top))
    drawRoundRect(Color(0xFFF4EEDF), Offset(cx - 3 * d, h - 20 * d), Size(6 * d, 14 * d), CornerRadius(1 * d))
    drawLine(Color(0xFF3A2A20), Offset(cx, h - 20 * d), Offset(cx, h - 22 * d), 0.7f * d)
    if (lit) {
        val f = if (live()) 0.85f + 0.15f * sin(t * 12f) else 1f
        val flame = scratchPath().apply { moveTo(cx, h - 30 * d * (0.97f + 0.03f * f)); quadraticTo(cx + 3 * d, h - 24 * d, cx, h - 21.5f * d); quadraticTo(cx - 3 * d, h - 24 * d, cx, h - 30 * d * (0.97f + 0.03f * f)); close() }
        drawPath(flame, Color(0xFFFFB02E))
        drawOval(Color(0xFFFFF2C0), Offset(cx - 1 * d, h - 25 * d), Size(2 * d, 3 * d))
    } else {
        for (s in listOf(-1f, 1f)) snowflake(Offset(cx + s * 5 * d, top + 16 * d + (if (s > 0) 10 * d else 0f)), 2.6f * d, Color.White.copy(alpha = 0.7f))
    }
    for (x in listOf(-10f, 10f)) drawRect(iron, Offset(cx + x * d - 1 * d, top + 8 * d), Size(2 * d, h - 14 * d - top))
    drawLine(iron, Offset(cx, top + 8 * d), Offset(cx, h - 6 * d), 0.8f * d)
    val cap = scratchPath().apply { moveTo(cx - 13 * d, top + 9 * d); lineTo(cx, top); lineTo(cx + 13 * d, top + 9 * d); close() }
    drawPath(cap, iron)
    drawCircle(iron, 3 * d, Offset(cx, top - 3 * d), style = Stroke(1.4f * d))
    drawRect(Color.White.copy(alpha = 0.18f), Offset(cx - 8 * d, top + 10 * d), Size(2 * d, h - 18 * d - top))
}
