package com.flerty.wikiflerty.ui

import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

private val mainThread: Thread = Looper.getMainLooper().thread
private val pathRing = Array(64) { Path() }
private var pathAt = 0

fun scratchPath(): Path {
    if (Thread.currentThread() !== mainThread) return Path()
    val p = pathRing[pathAt]
    pathAt = (pathAt + 1) and 63
    p.reset()
    return p
}

private const val GlowR = 100f
private val glowBrushes = HashMap<Long, Brush>()

private fun glowBrush(color: Color, toBlack: Boolean): Brush {
    val solid = color.copy(alpha = 1f)
    val key = (solid.value shr 32).toLong() * 2 + if (toBlack) 1 else 0
    return glowBrushes.getOrPut(key) {
        androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.RadialGradientShader(Offset.Zero, GlowR, listOf(solid, if (toBlack) Color.Transparent else solid.copy(alpha = 0f))))
    }
}

fun DrawScope.softGlow(color: Color, alpha: Float, c: Offset, r: Float, toBlack: Boolean = false) {
    if (alpha <= 0f || r <= 0f) return
    if (Thread.currentThread() !== mainThread) {
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), if (toBlack) Color.Transparent else color.copy(alpha = 0f)), center = c, radius = r), r, c)
        return
    }
    val a = alpha.coerceIn(0f, 1f)
    val brush = glowBrush(color, toBlack)
    translate(c.x, c.y) {
        scale(r / GlowR, Offset.Zero) {
            drawCircle(brush, GlowR, Offset.Zero, alpha = a)
        }
    }
}
