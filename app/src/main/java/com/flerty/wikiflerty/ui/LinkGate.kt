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
import androidx.compose.ui.layout.layout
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

private class LiveGaps(private val space: androidx.compose.ui.unit.Dp) : androidx.compose.foundation.layout.Arrangement.Vertical {
    override val spacing = space
    var spare = 0

    override fun androidx.compose.ui.unit.Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        val gap = space.roundToPx()
        var used = 0
        var y = 0
        for (i in sizes.indices) {
            used += minOf(gap, sizes[i])
            outPositions[i] = y + (used - gap).coerceAtLeast(0)
            y += sizes[i]
        }
        spare = (sizes.size - 1).coerceAtLeast(0) * gap - (used - gap).coerceAtLeast(0)
    }
}

@Composable
fun LiveColumn(
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    spacing: androidx.compose.ui.unit.Dp,
    horizontalAlignment: androidx.compose.ui.Alignment.Horizontal = androidx.compose.ui.Alignment.Start,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val gaps = androidx.compose.runtime.remember(spacing) { LiveGaps(spacing) }
    Column(
        modifier.layout { m, c ->
            gaps.spare = 0
            val p = m.measure(c)
            val h = (p.height - gaps.spare).coerceIn(c.minHeight, c.maxHeight)
            layout(p.width, h) { p.place(0, 0) }
        },
        gaps,
        horizontalAlignment,
        content,
    )
}
