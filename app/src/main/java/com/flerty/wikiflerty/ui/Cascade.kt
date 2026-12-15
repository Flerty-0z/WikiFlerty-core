package com.flerty.wikiflerty.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

object Cascade {
    const val DURATION = 300
    const val SPREAD = 190
    const val OUT = 90
    private const val BANDS = 24
    private const val STOPS = 14

    fun swap(snapSize: Boolean = false, clip: Boolean = false): ContentTransform {
        val exit = fadeOut(tween(Motion.ms(OUT)))
        return if (snapSize) ContentTransform(EnterTransition.None, exit, 0f, SizeTransform(clip = clip) { _, _ -> snap() }) else EnterTransition.None togetherWith exit
    }

    internal fun local(elapsed: Float, y: Float): Float {
        val start = SPREAD * y.coerceIn(0f, 1f)
        return ((elapsed - start) / DURATION).coerceIn(0f, 1f)
    }

    internal fun alpha(u: Float): Float = 1f - (1f - u) * (1f - u) * (1f - u)

    internal fun lift(u: Float): Float {
        val k = 1f - u
        return k * k * k * k
    }

    internal val bands = BANDS
    internal val stops = STOPS
}

fun Modifier.cascadeEnter(key: Any? = Unit, initial: Boolean = true): Modifier = composed {
    if (!Motion.enabled || Motion.ms(Cascade.DURATION) == 0) return@composed Modifier
    val total = (Cascade.DURATION + Cascade.SPREAD).toFloat()
    val progress = remember { Animatable(if (initial) 0f else 1f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(key) {
        val skip = first[0] && !initial
        first[0] = false
        if (skip) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(Motion.ms(total.toInt()), easing = LinearEasing))
    }
    val layer = rememberGraphicsLayer()
    val rise = with(LocalDensity.current) { 22.dp.toPx() }
    val paint = remember { Paint() }
    drawWithContent {
        val p = progress.value
        val w = size.width
        val h = size.height
        if (p >= 1f || w <= 0f || h <= 0f) {
            drawContent()
            return@drawWithContent
        }
        val elapsed = p * total
        layer.record { this@drawWithContent.drawContent() }
        val canvas = drawContext.canvas
        canvas.saveLayer(Rect(0f, 0f, w, h), paint)
        val n = Cascade.bands
        val band = h / n
        for (i in 0 until n) {
            val top = i * band
            val u = Cascade.local(elapsed, (i + 0.5f) / n)
            val dy = rise * Cascade.lift(u)
            clipRect(0f, top, w, top + band + 1f) {
                translate(0f, dy) { drawLayer(layer) }
            }
        }
        val m = Cascade.stops
        val colors = Array(m + 1) { j ->
            val y = j / m.toFloat()
            (j / m.toFloat()) to Color.Black.copy(alpha = Cascade.alpha(Cascade.local(elapsed, y)))
        }
        drawRect(Brush.verticalGradient(*colors, startY = 0f, endY = h), blendMode = BlendMode.DstIn)
        canvas.restore()
    }
}

@Composable
fun AnimatedVisibilityScope.cascadeIn(): Modifier {
    val run = remember { transition.currentState != EnterExitState.Visible }
    return Modifier.cascadeEnter(initial = run)
}
