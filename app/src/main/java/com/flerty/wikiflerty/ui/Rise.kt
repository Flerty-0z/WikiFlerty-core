package com.flerty.wikiflerty.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

object Rise {
    const val DELAY = 40
    const val FADE = 200
    const val MOVE = 300
    const val OUT = 110
    val QUART = Easing { t -> val k = 1f - t; 1f - k * k * k * k }

    fun swap(snapSize: Boolean = false, clip: Boolean = false): ContentTransform {
        val exit = fadeOut(tween(Motion.ms(OUT), easing = LinearEasing))
        return if (snapSize) ContentTransform(EnterTransition.None, exit, 0f, SizeTransform(clip = clip) { _, _ -> snap() }) else EnterTransition.None togetherWith exit
    }

    fun full(density: Density): ContentTransform {
        val lift = with(density) { 30.dp.roundToPx() }
        val enter = fadeIn(tween(Motion.ms(FADE), delayMillis = Motion.ms(DELAY), easing = LinearEasing)) +
            slideInVertically(tween(Motion.ms(MOVE), delayMillis = Motion.ms(DELAY), easing = QUART)) { lift }
        return ContentTransform(enter, fadeOut(tween(Motion.ms(OUT), easing = LinearEasing)), 0f, SizeTransform(clip = false) { _, _ -> snap() })
    }

    fun axis(direction: Int, density: Density): ContentTransform {
        val shift = with(density) { 32.dp.roundToPx() }
        val d = if (direction < 0) -1 else 1
        val enter = fadeIn(tween(Motion.ms(220), delayMillis = Motion.ms(50), easing = LinearEasing)) +
            slideInHorizontally(tween(Motion.ms(320), easing = QUART)) { d * shift }
        val exit = fadeOut(tween(Motion.ms(140), easing = LinearEasing)) +
            slideOutHorizontally(tween(Motion.ms(320), easing = QUART)) { -d * shift }
        return ContentTransform(enter, exit, 0f, SizeTransform(clip = false) { _, _ -> snap() })
    }
}

fun Modifier.riseEnter(key: Any? = Unit, initial: Boolean = true): Modifier = composed {
    if (!Motion.enabled || Motion.ms(Rise.MOVE) == 0) return@composed Modifier
    val total = (Rise.DELAY + Rise.MOVE).toFloat()
    remember { if (initial) RevealClock.calm() }
    val progress = remember { Animatable(if (initial) 0f else 1f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(key) {
        val skip = first[0] && !initial
        first[0] = false
        if (skip) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(Motion.ms(total.toInt()), easing = LinearEasing))
    }
    graphicsLayer {
        val elapsed = progress.value * total
        if (progress.value >= 1f) {
            alpha = 1f
            translationY = 0f
        } else {
            alpha = ((elapsed - Rise.DELAY) / Rise.FADE).coerceIn(0f, 1f)
            translationY = 30.dp.toPx() * (1f - Rise.QUART.transform(((elapsed - Rise.DELAY) / Rise.MOVE).coerceIn(0f, 1f)))
        }
    }
}

@Composable
fun AnimatedVisibilityScope.riseIn(): Modifier {
    val run = remember { transition.currentState != EnterExitState.Visible }
    return Modifier.riseEnter(initial = run)
}
