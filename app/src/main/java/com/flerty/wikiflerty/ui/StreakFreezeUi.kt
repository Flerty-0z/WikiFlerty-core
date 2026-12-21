package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.DayEntry
import com.flerty.wikiflerty.data.Freeze
import com.flerty.wikiflerty.data.StreakFreezeStore
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

val IceColor = Color(0xFF7CC6F2)
private val IceDeep = Color(0xFF06202E)

private val MonthGenitive = listOf(tr("января"), tr("февраля"), tr("марта"), tr("апреля"), tr("мая"), tr("июня"), tr("июля"), tr("августа"), tr("сентября"), tr("октября"), tr("ноября"), tr("декабря"))
private val WeekShort = listOf(tr("Пн"), tr("Вт"), tr("Ср"), tr("Чт"), tr("Пт"), tr("Сб"), tr("Вс"))

fun freezeRange(f: Freeze): String {
    val s = f.start
    val e = f.end
    return when {
        f.days == 1 -> "${s.dayOfMonth} ${MonthGenitive[s.monthValue - 1]}"
        s.month == e.month -> "${s.dayOfMonth}–${e.dayOfMonth} ${MonthGenitive[e.monthValue - 1]}"
        else -> "${s.dayOfMonth} ${MonthGenitive[s.monthValue - 1]} – ${e.dayOfMonth} ${MonthGenitive[e.monthValue - 1]}"
    }
}

@Composable
fun StreakCard(perDay: Map<LocalDate, DayEntry>, today: LocalDate) {
    val app = LocalContext.current.applicationContext as App
    val peer = LocalStatsView.current
    val ownFreezes by app.streakFreeze.freezes.collectAsStateWithLifecycle()
    val freezes = peer?.freezes ?: ownFreezes
    val (current, best) = StatsCalc.streaks(perDay, today, frozen = StreakFreezeStore.days(freezes))
    val cooldown = if (peer != null) 0 else app.streakFreeze.cooldownLeft(today)
    val active = freezes.lastOrNull { !it.end.isBefore(today) }
    var sheet by remember { mutableStateOf(false) }
    val shape = appCorner(20)
    val feedback = LocalFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current
    var snow by remember { mutableIntStateOf(0) }
    var thaw by remember { mutableIntStateOf(0) }
    var hadActive by remember { mutableStateOf(active != null) }
    LaunchedEffect(active != null) {
        val now = active != null
        if (now != hadActive) {
            if (now) {
                snow++
                feedback?.play(FeedbackSound.Freeze, view)
            } else {
                thaw++
                feedback?.play(FeedbackSound.Thaw, view)
            }
        }
        hadActive = now
    }
    val milestone = current in StreakMilestones
    val fireTrigger = rememberCelebration("streak-$current", enabled = peer == null && milestone && active == null) { Celebrations.claim(it, "streak-$current-$today") }
    val fire = celebrationRun(fireTrigger, 2600, 400, FeedbackSound.FxStreak)
    val flame = rememberInfiniteTransition(label = "flame")
    val flicker by flame.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "flicker")
    val lit = current > 0 && Motion.enabled

    Column(
        Modifier.fillMaxWidth().glowFrame({ val f = fire.value; if (f >= 1f) 0f else (phase(f, 0.45f, 0.75f) - phase(f, 0.85f, 1f)).coerceAtLeast(0f) * 0.9f }, CelebrateFire, 20.dp * AppStyle.corners).frostBloom(snow, IceColor, 20f * AppStyle.corners).snowfall(snow, IceColor, count = 12, durationMs = 2800).thawMelt(thaw, IceColor, AppColors.Accent, 20f * AppStyle.corners).fieldSurface(shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val pop = rememberPop(snow + thaw)
            Box(
                Modifier
                    .size(50.dp)
                    .graphicsLayer {
                        val k = pop.value
                        scaleX = k
                        scaleY = k
                        rotationZ = (1f - k) * -70f
                    }
                    .fireRing { fire.value }
                    .drawBehind {
                        if (lit) {
                            val w = (kotlin.math.sin(flicker * 2f * Math.PI.toFloat()) + 1f) / 2f
                            drawCircle(Color(0xFFFF9A3C).copy(alpha = 0.10f + 0.12f * w), size.minDimension * (0.56f + 0.06f * w))
                        }
                    }
                    .clip(CircleShape)
                    .background(if (active != null) IceColor.copy(alpha = 0.16f) else AppColors.AccentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (active != null) AppIcons.Snow else AppIcons.Fire,
                    null,
                    tint = if (active != null) IceColor else AppColors.Accent,
                    modifier = Modifier.size(26.dp).graphicsLayer {
                        if (lit && active == null) {
                            val t = flicker * 2f * Math.PI.toFloat()
                            scaleX = 1f + 0.05f * kotlin.math.sin(t * 2f)
                            scaleY = 1f + 0.08f * kotlin.math.sin(t * 3f + 1f)
                            rotationZ = 4f * kotlin.math.sin(t)
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.9f)
                        }
                    },
                )
            }
            Column(Modifier.weight(1f)) {
                val f = fire.value
                RollingText(StatsCalc.days(if (f > 0f && f < 0.78f) (current - 1).coerceAtLeast(0) else current)) {
                    Text(
                        it,
                        color = AppColors.Text,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        softWrap = false,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 24.sp, stepSize = 0.5.sp),
                    )
                }
                Text(tr("Серия · лучшая {0}", StatsCalc.days(best)), color = AppColors.Muted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val iceShape = appCorner(16)
            if (peer == null) Box(
                Modifier
                    .size(48.dp)
                    .liveClick(iceShape, sound = FeedbackSound.Open, pressedScale = 0.9f) { sheet = true }
                    .background(IceColor.copy(alpha = if (cooldown == 0) 0.16f else 0.07f), iceShape)
                    .border(1.dp, IceColor.copy(alpha = if (cooldown == 0) 0.55f else 0.22f), iceShape),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Snow, tr("Заморозка серии"), tint = IceColor.copy(alpha = if (cooldown == 0) 1f else 0.5f), modifier = Modifier.size(22.dp)) }
        }
        val line = when {
            active != null && active.start.isAfter(today) -> tr("Заморозка: {0}", freezeRange(active))
            active != null -> tr("Заморожено: {0}", freezeRange(active))
            cooldown > 0 -> tr("Заморозка через {0}", StatsCalc.days(cooldown))
            else -> null
        }
        if (line != null) {
            Row(
                Modifier.fillMaxWidth().clip(appCorner(12)).background(IceColor.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(AppIcons.Snow, null, tint = IceColor, modifier = Modifier.size(14.dp))
                Text(line, color = IceColor, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (active != null && cooldown > 0) Text(tr("{0} дн.", cooldown), color = IceColor.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1)
            }
        }
    }

    if (sheet) FreezeSheet { sheet = false }
}

@Composable
fun FreezeSheet(onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val freezes by app.streakFreeze.freezes.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val cooldown = app.streakFreeze.cooldownLeft(today)
    AppSheet(onDismiss, title = tr("Заморозка серии")) {
        val close = sheetClose(onDismiss)
        val active = freezes.lastOrNull { !it.end.isBefore(today) }
        if (cooldown > 0) {
            val last = app.streakFreeze.last()
            CooldownView(cooldown, last, onUnfreeze = if (active != null) ({
                app.streakFreeze.unfreeze(today)
                close()
            }) else null)
        } else {
            FreezePicker(today, onFreeze = { start, days ->
                app.streakFreeze.add(start, days)
                close()
            })
        }
    }
}

@Composable
private fun FreezePicker(today: LocalDate, onFreeze: (LocalDate, Int) -> Unit) {
    var days by remember { mutableIntStateOf(1) }
    var start by remember { mutableStateOf(today) }
    val tileShape = appCorner(22)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(tileShape)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(IceColor.copy(alpha = 0.22f), IceColor.copy(alpha = 0.06f))))
            .border(1.dp, IceColor.copy(alpha = 0.45f), tileShape)
            .drawBehind { iceFrost(this) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(AppIcons.Snow, null, tint = IceColor, modifier = Modifier.size(16.dp))
            Text(tr("Дней паузы"), color = IceColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IceStep(AppIcons.Minus, tr("Меньше"), enabled = days > 1) { days-- }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedContent(
                    days,
                    transitionSpec = {
                        val up = targetState > initialState
                        (androidx.compose.animation.slideInVertically(Motion.tween(280)) { if (up) it / 2 else -it / 2 } + fadeIn(Motion.tween(220))) togetherWith
                            (androidx.compose.animation.slideOutVertically(Motion.tween(280)) { if (up) -it / 2 else it / 2 } + fadeOut(Motion.tween(160)))
                    },
                    label = "freeze-days",
                ) { n ->
                    Text("$n", color = AppColors.Text, fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                }
            }
            IceStep(AppIcons.Plus, tr("Больше"), enabled = days < StreakFreezeStore.MAX_DAYS) { days++ }
        }
        Text(freezeRange(Freeze(start, days, 0)), color = IceColor.copy(alpha = 0.8f), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
    FreezeFrame(tr("С какого дня")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (0 until 7).forEach { i ->
                val day = today.plusDays(i.toLong())
                val frozen = !day.isBefore(start) && day.isBefore(start.plusDays(days.toLong()))
                val first = day == start
                val fill by animateFloatAsState(if (frozen) 1f else 0f, Motion.tween(260), label = "freeze-fill")
                val shape = appCorner(12)
                Column(
                    Modifier
                        .weight(1f)
                        .liveClick(shape, sound = FeedbackSound.Toggle, pressedScale = 0.92f) { start = day }
                        .background(IceColor.copy(alpha = 0.06f + 0.16f * fill), shape)
                        .border(if (first) 1.5.dp else 1.dp, if (first) IceColor else lerpColor(AppColors.PanelBorder, IceColor.copy(alpha = 0.55f), fill), shape)
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(WeekShort[day.dayOfWeek.value - 1], color = if (day == today) AppColors.Accent else AppColors.Faint, fontSize = 10.5.sp, maxLines = 1)
                    Text("${day.dayOfMonth}", color = lerpColor(AppColors.Muted, IceColor, fill), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    Icon(
                        AppIcons.Snow,
                        null,
                        tint = IceColor,
                        modifier = Modifier.size(12.dp).graphicsLayer {
                            alpha = fill
                            scaleX = 0.4f + 0.6f * fill
                            scaleY = 0.4f + 0.6f * fill
                            rotationZ = (1f - fill) * -90f
                        },
                    )
                }
            }
        }
    }
    IceButton(tr("Заморозить"), Modifier.fillMaxWidth(), gradient = true) { onFreeze(start, days) }
}

private fun lerpColor(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))

private fun iceFrost(scope: androidx.compose.ui.graphics.drawscope.DrawScope) = with(scope) {
    val r = size.minDimension
    drawCircle(IceColor.copy(alpha = 0.10f), r * 0.55f, Offset(size.width * 0.92f, size.height * 0.05f))
    drawCircle(IceColor.copy(alpha = 0.06f), r * 0.35f, Offset(size.width * 0.06f, size.height * 1.0f))
}

@Composable
private fun IceStep(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val a by animateFloatAsState(if (enabled) 1f else 0.35f, Motion.tween(200), label = "ice-step")
    Box(
        Modifier
            .size(48.dp)
            .graphicsLayer { alpha = a }
            .then(if (enabled) Modifier.liveClick(CircleShape, sound = FeedbackSound.Toggle, pressedScale = 0.86f, onClick = onClick) else Modifier)
            .background(IceColor.copy(alpha = 0.14f), CircleShape)
            .border(1.dp, IceColor.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = IceColor, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun FreezeFrame(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().fieldSurface(appCorner(18)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, color = AppColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 2.dp))
        content()
    }
}

private fun dayWord(n: Int): String {
    val m100 = n % 100
    val m10 = n % 10
    return com.flerty.wikiflerty.Lang.plural(n, "день", "дня", "дней")
}

@Composable
private fun CooldownView(left: Int, last: Freeze?, onUnfreeze: (() -> Unit)?) {
    val total = StreakFreezeStore.COOLDOWN_DAYS
    val target = (1f - left / total.toFloat()).coerceIn(0f, 1f)
    val melt = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(target) {
        melt.animateTo(target, Motion.tween(1100, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    val shown = if (Motion.enabled) kotlin.math.ceil(total * (1f - melt.value)).toInt().coerceAtLeast(left) else left
    val glow = rememberInfiniteTransition(label = "ice-glow")
    val pulse by glow.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Reverse), label = "ice-pulse")
    val opens = LocalDate.now().plusDays(left.toLong())
    val track = AppColors.Line
    val disc = AppColors.Panel
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(190.dp)
                .drawBehind {
                    val a = if (Motion.enabled) 0.10f + 0.08f * pulse else 0.12f
                    drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(IceColor.copy(alpha = a), Color.Transparent), center, size.minDimension * 0.62f), size.minDimension * 0.62f)
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 13.dp.toPx()
                val inset = stroke / 2
                val arc = Size(size.width - stroke, size.height - stroke)
                drawCircle(
                    androidx.compose.ui.graphics.Brush.radialGradient(listOf(lerpColor(disc, IceColor, 0.10f), disc), Offset(size.width * 0.4f, size.height * 0.35f), size.minDimension * 0.6f),
                    size.minDimension / 2 - stroke,
                )
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                if (melt.value > 0.001f) {
                    drawArc(
                        androidx.compose.ui.graphics.Brush.sweepGradient(listOf(Color(0xFF5BB4EC), IceColor, Color(0xFFBFE8FF), Color(0xFF5BB4EC))),
                        -90f,
                        360f * melt.value,
                        false,
                        Offset(inset, inset),
                        arc,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    AppIcons.Snow,
                    null,
                    tint = IceColor,
                    modifier = Modifier.size(34.dp).graphicsLayer { rotationZ = if (Motion.enabled) (pulse - 0.5f) * 14f else 0f },
                )
                Text("$shown", color = AppColors.Text, fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 2.dp))
                Text(dayWord(shown), color = AppColors.Faint, fontSize = 12.sp, maxLines = 1)
            }
        }
        Text(
            tr("Новая заморозка через {0}", StatsCalc.days(left)),
            color = AppColors.Text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 18.dp),
        )
        Text(tr("откроется {0} {1}", opens.dayOfMonth, MonthGenitive[opens.monthValue - 1]), color = AppColors.Faint, fontSize = 12.5.sp, modifier = Modifier.padding(top = 4.dp))
        if (last != null) {
            Row(
                Modifier.fillMaxWidth().padding(top = 20.dp).fieldSurface(appCorner(18)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val ring = appCorner(12)
                Box(
                    Modifier.size(38.dp).background(IceColor.copy(alpha = 0.12f), ring).border(1.dp, IceColor.copy(alpha = 0.35f), ring),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Undo, null, tint = IceColor, modifier = Modifier.size(18.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(tr("ПОСЛЕДНЯЯ"), color = AppColors.Faint, fontSize = 10.5.sp, letterSpacing = 1.sp, maxLines = 1)
                    Text("${freezeRange(last)} · ${StatsCalc.days(last.days)}", color = AppColors.Text, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
    }
    if (onUnfreeze != null) {
        val shape = appCorner(16)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .liveClick(shape, sound = FeedbackSound.Close, pressedScale = 0.97f, onClick = onUnfreeze)
                .border(1.dp, IceColor.copy(alpha = 0.6f), shape),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Fire, null, tint = IceColor, modifier = Modifier.size(18.dp))
            Text(tr("Разморозить"), color = IceColor, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun IceButton(label: String, modifier: Modifier, gradient: Boolean = false, onClick: () -> Unit) {
    val shape = appCorner(16)
    Row(
        modifier
            .height(52.dp)
            .liveClick(shape, sound = FeedbackSound.Toggle, onClick = onClick)
            .then(
                if (gradient) Modifier.background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFF5BB4EC), IceColor, Color(0xFFBFE8FF))), shape)
                else Modifier.background(IceColor, shape),
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Snow, null, tint = IceDeep, modifier = Modifier.size(18.dp))
        Text(label, color = IceDeep, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp), maxLines = 1)
    }
}

@Composable
fun BoxScope.StreakRescue(bottom: androidx.compose.ui.unit.Dp = 16.dp, system: Boolean = true) {
    val app = LocalContext.current.applicationContext as App
    val days by app.stats.days.collectAsStateWithLifecycle()
    val freezes by app.streakFreeze.freezes.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    var dismissed by remember { mutableStateOf(app.streakFreeze.rescueDismissed == today.toString()) }
    val streak = remember(days, freezes) { StatsCalc.rescuable(StatsCalc.perDay(days), today) }
    val show = !dismissed && streak >= 2 && app.streakFreeze.available(today)
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(show) {
        if (show) {
            kotlinx.coroutines.delay(700)
            visible = true
        } else {
            visible = false
        }
    }
    val dismiss = {
        app.streakFreeze.rescueDismissed = today.toString()
        dismissed = true
    }
    AnimatedVisibility(
        visible = visible && show,
        enter = fadeIn(Motion.fade(260)) + androidx.compose.animation.slideInVertically(Motion.tween(360)) { it / 2 + 40 },
        exit = fadeOut(Motion.fade(180)) + androidx.compose.animation.slideOutVertically(Motion.tween(240)) { it / 2 + 40 },
        modifier = Modifier.align(Alignment.BottomCenter).then(if (system) Modifier.navigationBarsPadding() else Modifier).padding(bottom = bottom, start = 12.dp, end = 12.dp),
    ) {
        val shape = appCorner(20)
        Row(
            Modifier
                .fillMaxWidth()
                .panelSurface(shape, elevation = 14.dp)
                .border(1.dp, IceColor.copy(alpha = 0.35f), shape)
                .padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val tile = appCorner(12)
            Box(
                Modifier.size(44.dp).background(IceColor.copy(alpha = 0.14f), tile).border(1.dp, IceColor.copy(alpha = 0.35f), tile),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Snow, null, tint = IceColor, modifier = Modifier.size(22.dp)) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(AppIcons.Fire, null, tint = AppColors.Accent, modifier = Modifier.size(16.dp))
                    Text(StatsCalc.days(streak), color = AppColors.Text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                }
                Text(tr("вчера без чтения"), color = AppColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val pill = appCorner(14)
            Row(
                Modifier
                    .height(42.dp)
                    .liveClick(pill, sound = FeedbackSound.Toggle) {
                        app.streakFreeze.add(today.minusDays(1), 1)
                        dismiss()
                    }
                    .background(IceColor, pill)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(AppIcons.Snow, null, tint = IceDeep, modifier = Modifier.size(16.dp))
                Text(tr("Спасти"), color = IceDeep, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
            Box(
                Modifier.size(40.dp).liveClick(CircleShape, sound = FeedbackSound.Close, pressedScale = 0.86f) { dismiss() },
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Close, tr("Не надо"), tint = AppColors.Faint, modifier = Modifier.size(16.dp)) }
        }
    }
}

val StreakMilestones = setOf(3, 7, 14, 21, 30, 50, 75, 100, 150, 200, 250, 300, 365, 500, 730, 1000)
