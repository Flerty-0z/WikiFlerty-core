package com.flerty.wikiflerty.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun Gate(up: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = up,
        enter = expandVertically(Motion.tween(460, easing = FastOutSlowInEasing), expandFrom = Alignment.Top) + fadeIn(Motion.tween(420, 40, easing = LinearOutSlowInEasing)),
        exit = shrinkVertically(Motion.tween(460, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top) + fadeOut(Motion.tween(320, easing = FastOutLinearInEasing)),
    ) { Column { content() } }
}

fun smoothSpacedBy(space: androidx.compose.ui.unit.Dp): androidx.compose.foundation.layout.Arrangement.Vertical =
    object : androidx.compose.foundation.layout.Arrangement.Vertical {
        override val spacing = space
        override fun androidx.compose.ui.unit.Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
            val gap = space.roundToPx()
            var y = 0
            sizes.forEachIndexed { i, size ->
                if (i > 0) y += minOf(gap, size)
                outPositions[i] = y
                y += size
            }
        }
    }
