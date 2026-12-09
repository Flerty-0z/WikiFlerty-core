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
import com.flerty.wikiflerty.system.Links

@Composable
fun serverUp(): Boolean = Links.server.collectAsStateWithLifecycle().value

@Composable
fun netUp(): Boolean = Links.internet.collectAsStateWithLifecycle().value

@Composable
fun ServerGate(content: @Composable () -> Unit) = Gate(serverUp(), content)

@Composable
fun NetGate(content: @Composable () -> Unit) = Gate(netUp(), content)

@Composable
fun Gate(up: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = up,
        enter = expandVertically(Motion.tween(460, easing = FastOutSlowInEasing), expandFrom = Alignment.Top) + fadeIn(Motion.tween(420, 40, easing = LinearOutSlowInEasing)),
        exit = shrinkVertically(Motion.tween(460, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top) + fadeOut(Motion.tween(320, easing = FastOutLinearInEasing)),
    ) { Column { content() } }
}

@Composable
fun GateRow(up: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = up,
        enter = expandHorizontally(Motion.tween(400, easing = FastOutSlowInEasing)) + fadeIn(Motion.tween(360, 40)),
        exit = shrinkHorizontally(Motion.tween(400, easing = FastOutSlowInEasing)) + fadeOut(Motion.tween(280)),
    ) { Row(verticalAlignment = Alignment.CenterVertically) { content() } }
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
