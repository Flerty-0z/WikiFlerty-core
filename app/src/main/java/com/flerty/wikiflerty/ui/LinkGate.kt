package com.flerty.wikiflerty.ui

import androidx.compose.animation.AnimatedVisibility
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
        enter = expandVertically(Motion.tween(380), expandFrom = Alignment.Top) + fadeIn(Motion.tween(320, 180)),
        exit = fadeOut(Motion.tween(260)) + shrinkVertically(Motion.tween(380, 180), shrinkTowards = Alignment.Top),
    ) { Column { content() } }
}

@Composable
fun GateRow(up: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = up,
        enter = expandHorizontally(Motion.tween(320)) + fadeIn(Motion.tween(260, 140)),
        exit = fadeOut(Motion.tween(220)) + shrinkHorizontally(Motion.tween(300, 160)),
    ) { Row(verticalAlignment = Alignment.CenterVertically) { content() } }
}
