package com.flerty.wikiflerty.reader

import kotlinx.coroutines.flow.first
import com.flerty.wikiflerty.tr
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.composed
import kotlinx.coroutines.launch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flerty.wikiflerty.ui.AppColors
import com.flerty.wikiflerty.ui.AppIcons
import com.flerty.wikiflerty.ui.FeedbackSound
import com.flerty.wikiflerty.ui.Motion
import com.flerty.wikiflerty.ui.accentContent
import com.flerty.wikiflerty.ui.accentHighlight
import com.flerty.wikiflerty.ui.appCorner
import com.flerty.wikiflerty.ui.fieldSurface
import com.flerty.wikiflerty.ui.liveClick
import com.flerty.wikiflerty.ui.markdown
import com.flerty.wikiflerty.ui.panelSurface
import com.flerty.wikiflerty.ui.revealScroll

data class TranslateInfo(
    val text: String,
    val target: String,
    val word: Boolean,
    val loading: Boolean = true,
    val result: TranslationResult? = null,
    val error: String? = null,
    val saved: Boolean = false,
)

class TranslateActions(
    val onTarget: (String) -> Unit,
    val onSave: () -> Unit,
    val onRetry: () -> Unit,
    val onCopy: () -> Unit,
    val onClose: () -> Unit,
)

internal object TranslatePicker {
    var scroll = 0
}

private val GrowEase = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
private fun <T> grow() = androidx.compose.animation.core.tween<T>(Motion.ms(340), easing = GrowEase)

private fun Modifier.bottomResize(): Modifier = composed {
    val height = remember { androidx.compose.animation.core.Animatable(-1f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val target = remember { floatArrayOf(-1f) }
    this.clipToBounds().layout { m, c ->
        val p = m.measure(c.copy(minHeight = 0))
        val want = p.height.toFloat()
        val first = height.value < 0f
        if (want != target[0]) {
            target[0] = want
            scope.launch { if (first || !Motion.enabled) height.snapTo(want) else height.animateTo(want, androidx.compose.animation.core.tween(Motion.ms(340), easing = GrowEase)) }
        }
        val shown = if (first) want else height.value
        val h = kotlin.math.round(shown).toInt().coerceAtLeast(0)
        layout(p.width, h) { p.place(0, h - p.height) }
    }
}

@Composable
internal fun TranslatePopup(live: TranslateInfo, actions: TranslateActions, modifier: Modifier) {
    var picking by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(live) }
    androidx.compose.runtime.LaunchedEffect(live) {
        val keep = live.loading && !info.loading && info.result != null && live.text == info.text
        if (keep) {
            info = info.copy(target = live.target)
            kotlinx.coroutines.delay(700)
        }
        info = live
    }
    var closing by remember { mutableStateOf(false) }
    val liveNow = androidx.compose.runtime.rememberUpdatedState(live)
    androidx.compose.runtime.LaunchedEffect(closing) {
        if (!closing) return@LaunchedEffect
        val began = kotlinx.coroutines.withTimeoutOrNull(250) { androidx.compose.runtime.snapshotFlow { liveNow.value.loading }.first { it } } != null
        if (began) kotlinx.coroutines.withTimeoutOrNull(900) { androidx.compose.runtime.snapshotFlow { liveNow.value.loading }.first { !it } }
        picking = false
        closing = false
    }
    val stale = live.loading && !info.loading
    val dim by androidx.compose.animation.core.animateFloatAsState(if (stale) 0.45f else 1f, Motion.tween(220), label = "translate-stale")
    val pickScroll = rememberScrollState(TranslatePicker.scroll)
    androidx.compose.runtime.LaunchedEffect(pickScroll) {
        androidx.compose.runtime.snapshotFlow { pickScroll.value }.collect { TranslatePicker.scroll = it }
    }
    Column(
        modifier
            .padding(horizontal = 12.dp)
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .panelSurface(appCorner(22), elevation = 18.dp)
            .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (info.word) AppIcons.TextSize else AppIcons.Translate, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
            Text(
                if (info.word) tr("Словарь") else tr("Перевод"),
                color = AppColors.Text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp),
            )
            Box(Modifier.weight(1f))
            val chip = appCorner(12)
            Row(
                Modifier
                    .height(34.dp)
                    .liveClick(chip, sound = if (picking) FeedbackSound.Collapse else FeedbackSound.Expand) { picking = !picking }
                    .fieldSurface(chip, selected = picking)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(Translator.title(info.target), color = AppColors.Text, fontSize = 13.sp, maxLines = 1)
                Icon(AppIcons.Chevron, null, tint = AppColors.Muted, modifier = Modifier.size(12.dp))
            }
            RoundIconButton(AppIcons.Close, tr("Закрыть"), sound = FeedbackSound.Close, onClick = actions.onClose)
        }
        Column(Modifier.fillMaxWidth().bottomResize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val bodyAlpha = Modifier.graphicsLayer { alpha = dim }
            AnimatedVisibility(
                visible = picking,
                enter = expandVertically(androidx.compose.animation.core.snap(), expandFrom = Alignment.Top) + fadeIn(androidx.compose.animation.core.tween(Motion.ms(220), Motion.ms(80))),
                exit = shrinkVertically(androidx.compose.animation.core.snap(Motion.ms(140)), shrinkTowards = Alignment.Top) + fadeOut(Motion.fade(140)),
            ) {
                Row(
                    Modifier.padding(end = 10.dp).horizontalScroll(pickScroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Translator.languages.forEach { lang ->
                        val selected = lang.code == info.target
                        val shape = appCorner(12)
                        Box(
                            Modifier
                                .height(36.dp)
                                .liveClick(shape, sound = FeedbackSound.Toggle) {
                                    if (selected) picking = false
                                    else {
                                        closing = true
                                        actions.onTarget(lang.code)
                                    }
                                }
                                .fieldSurface(shape, selected = selected)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(lang.title, color = if (selected) AppColors.Accent else AppColors.Text, fontSize = 13.sp, maxLines = 1) }
                    }
                }
            }
            Text(
                info.text,
                color = AppColors.Muted,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp),
            )
            AnimatedContent(
                targetState = info,
                contentKey = { i -> if (i.loading) 0 else if (i.result != null) 1 + i.target.hashCode() * 31 + i.result.text.hashCode() else 2 },
                transitionSpec = { (fadeIn(androidx.compose.animation.core.tween(Motion.ms(220), Motion.ms(60))) togetherWith fadeOut(Motion.fade(120))) using androidx.compose.animation.SizeTransform(clip = true) { _, _ -> androidx.compose.animation.core.snap() } },
                label = "translate",
            ) { shown ->
                when {
                    shown.loading -> Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                        com.flerty.wikiflerty.ui.KitSpinner(Modifier.size(24.dp), AppColors.Accent)
                    }
                    shown.result != null -> {
                        val result = shown.result
                        run {
                            Text(
                                markdown(if (shown.word) result.card().ifBlank { tr("Значение не найдено") } else result.text),
                                color = AppColors.Text,
                                fontSize = 16.sp,
                                lineHeight = 23.sp,
                                modifier = bodyAlpha.padding(end = 10.dp).heightIn(max = 280.dp).revealScroll(),
                            )
                        }
                    }
                    else -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 10.dp)) {
                        Icon(AppIcons.Alert, null, tint = AppColors.Muted, modifier = Modifier.size(18.dp))
                        Text(shown.error ?: tr("Не удалось перевести"), color = AppColors.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        RoundIconButton(AppIcons.Rotate, tr("Повторить"), sound = FeedbackSound.Go, onClick = actions.onRetry)
                    }
                }
            }
            AnimatedVisibility(
                visible = info.result?.let { !(info.word && it.empty) } == true,
                enter = expandVertically(androidx.compose.animation.core.snap(), expandFrom = Alignment.Top) + fadeIn(androidx.compose.animation.core.tween(Motion.ms(220), Motion.ms(80))),
                exit = shrinkVertically(androidx.compose.animation.core.snap(Motion.ms(140)), shrinkTowards = Alignment.Top) + fadeOut(Motion.fade(140)),
            ) {
                Row(bodyAlpha.padding(end = 10.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val shape = appCorner(16)
                    Box(
                        Modifier
                            .size(48.dp)
                            .liveClick(shape, sound = FeedbackSound.Copy, onClick = actions.onCopy)
                            .fieldSurface(shape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Copy, tr("Копировать"), tint = AppColors.Text, modifier = Modifier.size(20.dp)) }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .liveClick(shape, sound = FeedbackSound.Add, enabled = !info.saved, onClick = actions.onSave)
                            .then(if (info.saved) Modifier.fieldSurface(shape) else Modifier.accentHighlight(shape)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(info.saved, transitionSpec = { fadeIn(Motion.fade(220)) togetherWith fadeOut(Motion.fade(140)) }, label = "saved") { saved ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (saved) {
                                    Icon(AppIcons.Check, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
                                    Text(tr("В словаре"), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                } else {
                                    Icon(AppIcons.TextSize, null, tint = accentContent, modifier = Modifier.size(18.dp))
                                    Text(tr("В словарь"), color = accentContent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
