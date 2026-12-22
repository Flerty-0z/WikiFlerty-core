package com.flerty.wikiflerty.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

object Staged {
    @Volatile var ready = false
}

@Composable
fun rememberStaged(total: Int, start: Int, step: Int = 1, enabled: Boolean = true): Int {
    val goal by rememberUpdatedState(total)
    var count by remember { mutableIntStateOf(if (enabled && Staged.ready) start.coerceAtLeast(1) else Int.MAX_VALUE) }
    LaunchedEffect(Unit) {
        while (count < goal) {
            withFrameNanos { }
            count = (count + step).coerceAtMost(goal)
        }
        count = Int.MAX_VALUE
    }
    return minOf(count, total)
}
