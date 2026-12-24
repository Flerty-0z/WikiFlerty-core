package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flerty.wikiflerty.ui.AppButton
import com.flerty.wikiflerty.ui.AppColors
import com.flerty.wikiflerty.ui.AppIcons
import com.flerty.wikiflerty.ui.AppSheet
import com.flerty.wikiflerty.ui.FeedbackSound
import com.flerty.wikiflerty.ui.Motion
import com.flerty.wikiflerty.ui.appCorner
import com.flerty.wikiflerty.ui.fieldSurface
import com.flerty.wikiflerty.ui.liveClick
import com.flerty.wikiflerty.ui.sheetClose

private const val PREVIEW = "Гринёв поднял глаза: перед ним стоял Пугачёв. За его спиной Швабрин молча отвёл взгляд."
private val FlagHook: Path by lazy {
    androidx.compose.ui.graphics.vector.PathParser().parsePathString("M10.6 6.6c.3-1.5 1.6-2.4 3.2-2.4 1.9 0 3.2 1.1 3.2 2.7 0 1.2-.7 1.9-1.6 2.5-.8.5-1 .8-1 1.6").toPath()
}
private val NAMES = listOf(tr("Гринёв"), tr("Пугачёв"), tr("Швабрин"))

@Composable
fun FlagSheet(settings: ReaderSettings, onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit, onDismiss: () -> Unit) {
    FlagColorSheet(settings, tr("Флажок персонажа"), settings.heroFlag, onPick = { v -> onSettingsChange { it.copy(heroFlag = v) } }, common = true, onDismiss = onDismiss)
}

@androidx.compose.runtime.Composable
fun FlagColorSheet(settings: ReaderSettings, title: String, value: Long, onPick: (Long) -> Unit = {}, onDone: (Long) -> Unit = {}, common: Boolean = false, onDismiss: () -> Unit) {
    val accent = AppColors.Accent
    val palette = settings.noteColors
    var custom by remember { mutableStateOf(false) }
    var hue by remember { mutableFloatStateOf(30f) }
    var saturation by remember { mutableFloatStateOf(0.7f) }
    var brightness by remember { mutableFloatStateOf(0.9f) }
    var chosen by remember { mutableStateOf(value) }
    val edited = hsvColor(hue, saturation, brightness)
    val shown = if (custom) edited else chosen
    val fallback = if (settings.heroFlag == 0L) accent else Color(settings.heroFlag)
    val flagColor by animateColorAsState(if (shown == 0L) fallback else Color(shown), Motion.fade(220), label = "flag-color")
    fun pick(v: Long) {
        chosen = v
        onPick(v)
    }
    AppSheet(onDismiss, title = title) {
        val close = sheetClose(onDismiss)
        FlagPreview(settings, flagColor)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth().fieldSurface(appCorner(20)).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AccentDot(if (common) accent else fallback, selected = chosen == 0L && !custom) {
                    custom = false
                    pick(0L)
                }
                if (chosen != 0L && chosen !in palette) {
                    PaletteDot(chosen, tr("Свой цвет"), selected = !custom, showSettings = false) { custom = false }
                }
                palette.forEachIndexed { i, value ->
                    PaletteDot(value, tr("Цвет {0}", i + 1), selected = chosen == value && !custom, showSettings = false) {
                        custom = false
                        pick(value)
                    }
                }
                Box(
                    Modifier
                        .size(40.dp)
                        .liveClick(CircleShape, sound = FeedbackSound.Add) {
                            if (!custom) {
                                val base = Color(if (chosen == 0L) accent.toArgb().toLong() and 0xFFFFFFFFL else chosen)
                                val hsv = FloatArray(3)
                                android.graphics.Color.colorToHSV(base.toArgb(), hsv)
                                hue = hsv[0]
                                saturation = hsv[1].coerceIn(0.1f, 1f)
                                brightness = hsv[2].coerceIn(0.35f, 1f)
                            }
                            custom = !custom
                        }
                        .dashedCircle(if (custom) AppColors.Accent else AppColors.Faint)
                        .semantics { contentDescription = tr("Свой цвет") },
                    contentAlignment = Alignment.Center,
                ) {
                    if (custom) Box(Modifier.size(28.dp).clip(CircleShape).background(Color(edited)))
                    else Icon(AppIcons.Plus, null, tint = AppColors.Muted, modifier = Modifier.size(16.dp))
                }
            }
            AnimatedVisibility(
                visible = custom,
                enter = expandVertically(Motion.tween(260)) + fadeIn(Motion.fade(220)),
                exit = shrinkVertically(Motion.tween(220)) + fadeOut(Motion.fade(160)),
            ) {
                ColorSettings(
                    isNew = true,
                    canDelete = false,
                    hue = hue,
                    saturation = saturation,
                    brightness = brightness,
                    onHue = { hue = it },
                    onSaturation = { saturation = it },
                    onBrightness = { brightness = it },
                    onDelete = {},
                    onDone = {
                        pick(edited)
                        custom = false
                    },
                )
            }
        }
        AppButton(tr("Готово"), primary = true, modifier = Modifier.fillMaxWidth(), labeled = true, sound = FeedbackSound.Confirm) {
            if (custom) pick(edited)
            onDone(if (custom) edited else chosen)
            close()
        }
    }
}

@Composable
private fun AccentDot(accent: Color, selected: Boolean, onClick: () -> Unit) {
    val ring by animateColorAsState(if (selected) AppColors.Text else Color.Transparent, label = "accent-ring")
    Box(
        Modifier
            .size(40.dp)
            .liveClick(CircleShape, sound = FeedbackSound.Color, pressedScale = 0.85f, onClick = onClick)
            .border(2.dp, ring, CircleShape)
            .semantics { contentDescription = tr("Акцент темы") },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
            Text(tr("А"), color = AppColors.OnAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FlagPreview(settings: ReaderSettings, flag: Color) {
    val theme = settings.pageTheme
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val starts = remember { NAMES.map { PREVIEW.indexOf(it) } }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(appCorner(16))
            .background(Color(theme.background))
            .border(1.dp, AppColors.Line, appCorner(16))
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 14.dp),
    ) {
        Text(
            PREVIEW,
            color = Color(theme.text),
            fontSize = 17.sp,
            lineHeight = 30.sp,
            fontFamily = FontFamily.Serif,
            onTextLayout = { layout = it },
            modifier = Modifier.drawWithContent {
                drawContent()
                val l = layout ?: return@drawWithContent
                val fs = 17.sp.toPx()
                val h = fs
                starts.forEach { at ->
                    if (at < 0) return@forEach
                    val box = l.getBoundingBox(at)
                    val base = l.getLineBaseline(l.getLineForOffset(at))
                    translate(box.left - fs * 0.22f, base - fs * 1.23f) {
                        val k = h / 30f
                        drawRect(flag, topLeft = Offset(1f * k, 1f * k), size = androidx.compose.ui.geometry.Size(2.6f * k, 28f * k))
                        val p = Path().apply {
                            moveTo(3.6f * k, 2.2f * k)
                            lineTo(21.8f * k, 2.2f * k)
                            lineTo(23.2f * k, 5f * k)
                            lineTo(20.3f * k, 9f * k)
                            lineTo(23.2f * k, 13f * k)
                            lineTo(21.8f * k, 15.8f * k)
                            lineTo(3.6f * k, 15.8f * k)
                            close()
                        }
                        drawPath(p, flag)
                        scale(k, k, pivot = Offset.Zero) {
                            drawPath(FlagHook, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(1.8f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                            drawCircle(Color.White, 1.05f, Offset(14.4f, 13.3f))
                        }
                    }
                }
            },
        )
    }
}
