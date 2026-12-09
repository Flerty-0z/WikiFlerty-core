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
        enter = fadeIn(Motion.fade(420)) + expandVertically(Motion.tween(420)),
        exit = fadeOut(Motion.fade(320)) + shrinkVertically(Motion.tween(380)),
    ) { Column { content() } }
}

@Composable
fun GateRow(up: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = up,
        enter = fadeIn(Motion.fade(320)) + expandHorizontally(Motion.tween(320)),
        exit = fadeOut(Motion.fade(240)) + shrinkHorizontally(Motion.tween(280)),
    ) { Row(verticalAlignment = Alignment.CenterVertically) { content() } }
}
