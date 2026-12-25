package com.flerty.wikiflerty.ui

import com.flerty.wikiflerty.tr
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val ExpandEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
fun ExpandingText(
    text: String,
    expanded: Boolean,
    lines: Int,
    color: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    onOverflow: (Boolean) -> Unit = {},
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null,
) = ExpandingText(AnnotatedString(text), expanded, lines, color, fontSize, lineHeight, modifier, fontWeight, onOverflow, fontFamily)

@Composable
fun FoldToggle(open: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) -90f else 90f, tween(Motion.ms(300)), label = "fold-turn")
    androidx.compose.foundation.layout.Row(
        modifier
            .liveClick(appCorner(10), sound = if (open) FeedbackSound.Collapse else FeedbackSound.Expand, pressedScale = 0.95f, onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(5.dp),
    ) {
        androidx.compose.animation.AnimatedContent(
            open,
            transitionSpec = { androidx.compose.animation.fadeIn(tween(Motion.ms(220))) togetherWith androidx.compose.animation.fadeOut(tween(Motion.ms(160))) },
            label = "fold-label",
        ) { o -> androidx.compose.material3.Text(if (o) tr("Свернуть") else tr("Развернуть"), color = AppColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        androidx.compose.material3.Icon(AppIcons.Chevron, null, tint = AppColors.Accent, modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = turn })
    }
}

@Composable
fun FoldText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    modifier: Modifier = Modifier,
    lines: Int = 3,
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null,
) {
    var open by remember(text) { androidx.compose.runtime.mutableStateOf(false) }
    var long by remember(text) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.foundation.layout.Column(modifier) {
        ExpandingText(text, open, lines, color, fontSize, lineHeight, Modifier.fillMaxWidth(), onOverflow = { if (it) long = true }, fontFamily = fontFamily)
        androidx.compose.animation.AnimatedVisibility(
            long,
            enter = androidx.compose.animation.fadeIn(tween(Motion.ms(200))) + androidx.compose.animation.expandVertically(tween(Motion.ms(300), easing = ExpandEase)),
            exit = androidx.compose.animation.fadeOut(tween(Motion.ms(140))) + androidx.compose.animation.shrinkVertically(tween(Motion.ms(260), easing = ExpandEase)),
        ) { FoldToggle(open, Modifier.padding(top = 2.dp)) { open = !open } }
    }
}

@Composable
fun ExpandingText(
    text: AnnotatedString,
    expanded: Boolean,
    lines: Int,
    color: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    onOverflow: (Boolean) -> Unit = {},
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null,
) {
    val anim = remember { Animatable(if (expanded) 1f else 0f) }
    val cut = remember { mutableIntStateOf(0) }
    val full = remember { mutableIntStateOf(0) }
    val viewport = LocalRevealViewport.current
    val self = remember { arrayOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    LaunchedEffect(expanded) {
        val target = if (expanded) 1f else 0f
        if (anim.value == target) return@LaunchedEffect
        if (!Motion.enabled) {
            anim.snapTo(target)
            return@LaunchedEffect
        }
        var prev = anim.value
        LiveResize.active++
        try {
        anim.animateTo(target, tween(Motion.ms(420), easing = ExpandEase)) {
            val v = value
            if (!expanded && v < prev) {
                val span = (full.intValue - cut.intValue).coerceAtLeast(0)
                val shrink = span * (prev - v)
                val scroll = viewport?.scroll
                val box = viewport?.coords
                val me = self[0]
                if (scroll != null && box != null && me != null && box.isAttached && me.isAttached && scroll.value > 0) {
                    val top = box.localPositionOf(me, Offset.Zero).y
                    if (top < 0f) {
                        val move = minOf(shrink, -top, scroll.value.toFloat())
                        if (move > 0f) scroll.dispatchRawDelta(-move)
                    }
                }
            }
            prev = v
        }
        repeat(2) { androidx.compose.runtime.withFrameNanos { } }
        } finally {
            LiveResize.active--
        }
    }
    val fadePx = with(androidx.compose.ui.platform.LocalDensity.current) { 28.dp.toPx() }
    Text(
        text,
        color = color,
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        onTextLayout = { r ->
            val over = r.lineCount > lines
            cut.intValue = if (over) r.getLineBottom(lines - 1).roundToInt() else r.size.height
            full.intValue = r.size.height
            onOverflow(over)
        },
        modifier = modifier
            .onPlaced { self[0] = it }
            .clipToBounds()
            .layout { m, c ->
                val p = m.measure(c.copy(maxHeight = Constraints.Infinity))
                val low = cut.intValue.takeIf { it in 1 until p.height } ?: p.height
                val h = (low + (p.height - low) * anim.value).roundToInt().coerceIn(c.minHeight, if (c.hasBoundedHeight) c.maxHeight else Int.MAX_VALUE)
                layout(p.width, h) { p.place(0, 0) }
            }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val v = anim.value
                if (v < 1f && cut.intValue in 1 until full.intValue) {
                    val bottom = size.height
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Black,
                            1f to Color.Black.copy(alpha = v),
                            startY = bottom - fadePx,
                            endY = bottom,
                        ),
                        topLeft = Offset(0f, bottom - fadePx),
                        size = androidx.compose.ui.geometry.Size(size.width, fadePx),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ChipsFold(
    modifier: Modifier = Modifier,
    spacing: androidx.compose.ui.unit.Dp = 6.dp,
    rowPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val scroll = androidx.compose.foundation.rememberScrollState()
    var overflow by remember { androidx.compose.runtime.mutableStateOf(open) }
    val born = remember { android.os.SystemClock.uptimeMillis() }
    LaunchedEffect(scroll.maxValue, open) {
        if (!open && scroll.maxValue != Int.MAX_VALUE) overflow = scroll.maxValue > 0
    }
    androidx.compose.foundation.layout.Column(modifier) {
        androidx.compose.animation.AnimatedContent(
            open,
            transitionSpec = {
                (androidx.compose.animation.fadeIn(tween(Motion.ms(260), delayMillis = Motion.ms(80))) togetherWith androidx.compose.animation.fadeOut(tween(Motion.ms(140)))) using
                    androidx.compose.animation.SizeTransform(clip = true) { _, _ -> tween(Motion.ms(380), easing = ExpandEase) }
            },
            label = "chips-fold",
        ) { expanded ->
            if (expanded) {
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.fillMaxWidth().padding(rowPadding).then(if (Motion.enabled) Modifier.animateContentSize(tween(Motion.ms(300), easing = ExpandEase)) else Modifier),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(spacing, androidx.compose.ui.Alignment.CenterHorizontally),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(spacing),
                ) { content() }
            } else {
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth().horizontalScroll(scroll).padding(rowPadding),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(spacing),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) { content() }
            }
        }
        val early = android.os.SystemClock.uptimeMillis() - born < 500
        androidx.compose.animation.AnimatedVisibility(
            overflow,
            enter = if (early) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(tween(Motion.ms(300), easing = ExpandEase)) + androidx.compose.animation.fadeIn(tween(Motion.ms(200))),
            exit = androidx.compose.animation.shrinkVertically(tween(Motion.ms(300), easing = ExpandEase)) + androidx.compose.animation.fadeOut(tween(Motion.ms(140))),
        ) {
            val turn by androidx.compose.animation.core.animateFloatAsState(if (open) -90f else 90f, tween(Motion.ms(320)), label = "chips-turn")
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .padding(top = 6.dp)
                        .size(width = 56.dp, height = 28.dp)
                        .liveClick(appCorner(14), sound = if (open) FeedbackSound.Collapse else FeedbackSound.Expand, pressedScale = 0.9f) { open = !open },
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(
                        AppIcons.Chevron,
                        if (open) tr("Свернуть") else tr("Развернуть"),
                        tint = AppColors.Accent,
                        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = turn },
                    )
                }
            }
        }
    }
}

@Composable
fun <T : Any> AnimatedItems(items: List<T>, key: (T) -> Any, gap: androidx.compose.ui.unit.Dp = 8.dp, content: @Composable (T) -> Unit) {
    val exiting = remember { LinkedHashMap<Any, Pair<Int, T>>() }
    val previous = remember { arrayOfNulls<List<T>>(1) }
    val first = remember { booleanArrayOf(true) }
    var tick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    tick
    val order = items.map(key)
    val keys = order.toSet()
    val turn = remember { arrayOf<Any>(order, 0) }
    if (turn[0] != order) {
        if ((turn[0] as List<*>).toSet() == keys) turn[1] = (turn[1] as Int) + 1
        turn[0] = order
    }
    previous[0]?.let { old ->
        if (old !== items) old.forEachIndexed { i, o -> val k = key(o); if (k !in keys && k !in exiting) exiting[k] = i to o }
    }
    exiting.keys.removeAll { it in keys }
    previous[0] = items
    val render = items.toMutableList()
    exiting.values.sortedBy { it.first }.forEach { (i, o) -> render.add(i.coerceAtMost(render.size), o) }
    val initial = first[0]
    androidx.compose.runtime.SideEffect { first[0] = false }
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth().layout { m, c ->
            val lead = gap.roundToPx()
            val p = m.measure(c.copy(minHeight = 0, maxHeight = if (c.hasBoundedHeight) c.maxHeight + lead else c.maxHeight))
            val h = (p.height - lead).coerceAtLeast(0)
            layout(p.width, h.coerceIn(c.minHeight, if (c.hasBoundedHeight) c.maxHeight else Int.MAX_VALUE)) { p.place(0, -lead) }
        },
    ) {
        render.forEachIndexed { index, item ->
            val k = key(item)
            androidx.compose.runtime.key(k) {
                val state = remember { androidx.compose.animation.core.MutableTransitionState(initial) }
                state.targetState = k in keys
                if (!state.targetState && state.isIdle && !state.currentState) {
                    androidx.compose.runtime.SideEffect {
                        if (exiting.remove(k) != null) tick++
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visibleState = state,
                    enter = androidx.compose.animation.expandVertically(tween(Motion.ms(300), easing = ExpandEase)) + androidx.compose.animation.fadeIn(tween(Motion.ms(240), delayMillis = Motion.ms(60))),
                    exit = androidx.compose.animation.shrinkVertically(tween(Motion.ms(260), easing = ExpandEase)) + androidx.compose.animation.fadeOut(tween(Motion.ms(160))),
                ) {
                    androidx.compose.foundation.layout.Box(Modifier.glide(turn[1]).padding(top = gap)) { content(item) }
                }
            }
        }
    }
}

fun stableSize(ms: Int = 320): androidx.compose.animation.SizeTransform {
    val start = android.os.SystemClock.uptimeMillis()
    return androidx.compose.animation.SizeTransform(clip = true) { _, _ ->
        if (Motion.enabled && android.os.SystemClock.uptimeMillis() - start < ms) tween(Motion.ms(ms), easing = androidx.compose.animation.core.FastOutSlowInEasing)
        else androidx.compose.animation.core.snap()
    }
}

@Composable
fun Fold(fraction: () -> Float, modifier: Modifier = Modifier, fromBottom: Boolean = false, keepAlive: Boolean = false, content: @Composable () -> Unit) {
    val visible by remember { androidx.compose.runtime.derivedStateOf { fraction() > 0f } }
    if (!visible && !keepAlive) return
    androidx.compose.foundation.layout.Box(
        modifier
            .fillMaxWidth()
            .clipToBounds()
            .layout { m, c ->
                val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                val f = fraction().coerceIn(0f, 1f)
                val h = (p.height * f).roundToInt()
                layout(p.width, h) { if (h > 0) p.place(0, if (fromBottom) h - p.height else 0) }
            }
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = (fraction() * 1.6f - 0.3f).coerceIn(0f, 1f)
            },
    ) { content() }
}

@Composable
fun Unfold(visible: Boolean, modifier: Modifier = Modifier, fromBottom: Boolean = false, follow: Boolean = false, content: @Composable () -> Unit) {
    val anim = remember { Animatable(if (visible) 1f else 0f) }
    var keep by remember { androidx.compose.runtime.mutableStateOf(visible) }
    val viewport = LocalRevealViewport.current
    val self = remember { arrayOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val shown = remember { booleanArrayOf(visible) }
    val (margin, head) = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.toPx() to 72.dp.toPx() }
    fun chase() {
        val box = viewport?.coords ?: return
        val me = self[0] ?: return
        val scroll = viewport.scroll ?: return
        if (!box.isAttached || !me.isAttached) return
        val top = box.localPositionOf(me, Offset.Zero).y
        val move = minOf(top + me.size.height + margin - box.size.height, top - head)
        if (move > 0f) scroll.dispatchRawDelta(move)
    }
    LaunchedEffect(visible) {
        if (shown[0] == visible) return@LaunchedEffect
        shown[0] = visible
        if (visible) keep = true
        val target = if (visible) 1f else 0f
        if (!Motion.enabled) anim.snapTo(target) else anim.animateTo(target, tween(Motion.ms(460), easing = androidx.compose.animation.core.FastOutSlowInEasing)) {
            if (follow && visible) chase()
        }
        if (follow && visible) {
            androidx.compose.runtime.withFrameNanos { }
            chase()
        }
        if (!visible) keep = false
    }
    if (!keep) return
    val fadePx = with(androidx.compose.ui.platform.LocalDensity.current) { 28.dp.toPx() }
    androidx.compose.foundation.layout.Box(
        modifier
            .fillMaxWidth()
            .onPlaced { self[0] = it }
            .clipToBounds()
            .layout { m, c ->
                val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                val h = (p.height * anim.value).roundToInt()
                layout(p.width, h) { p.place(0, if (fromBottom) h - p.height else 0) }
            }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val v = anim.value
                if (v < 1f) {
                    val bottom = size.height
                    val span = minOf(fadePx, bottom)
                    if (fromBottom) {
                        drawRect(
                            Brush.verticalGradient(0f to Color.Black.copy(alpha = v * v), 1f to Color.Black, startY = 0f, endY = span),
                            topLeft = Offset.Zero,
                            size = androidx.compose.ui.geometry.Size(size.width, span),
                            blendMode = BlendMode.DstIn,
                        )
                    } else {
                        drawRect(
                            Brush.verticalGradient(0f to Color.Black, 1f to Color.Black.copy(alpha = v * v), startY = bottom - span, endY = bottom),
                            topLeft = Offset(0f, bottom - span),
                            size = androidx.compose.ui.geometry.Size(size.width, span),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                }
            },
    ) { content() }
}

fun Modifier.resizeOn(key: Any?, ms: Int = 320): Modifier = composed {
    val moment = remember { object {
        var seen = key
        var from = -1
        var last = -1
        var pending = false
    } }
    val t = remember { Animatable(1f) }
    if (moment.seen != key) {
        moment.seen = key
        if (Motion.enabled && moment.last >= 0) {
            moment.from = moment.last
            moment.pending = true
        }
    }
    LaunchedEffect(key) {
        if (!moment.pending) return@LaunchedEffect
        t.snapTo(0f)
        moment.pending = false
        t.animateTo(1f, tween(Motion.ms(ms), easing = androidx.compose.animation.core.FastOutSlowInEasing))
        moment.from = -1
    }
    this.clipToBounds().layout { m, c ->
        val p = m.measure(c)
        val v = t.value
        val k = if (moment.pending) 0f else v
        val h = if (moment.from < 0) p.height else (moment.from + (p.height - moment.from) * k).roundToInt()
        moment.last = h
        layout(p.width, h.coerceIn(c.minHeight, c.maxHeight)) { p.place(0, 0) }
    }
}

fun Modifier.glide(version: Any?): Modifier = composed {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val shift = remember { Animatable(0f) }
    val state = remember { object {
        var seen = version
        var last = Float.NaN
        var turned = false
        var pending = Float.NaN
    } }
    if (state.seen != version) {
        state.seen = version
        state.turned = true
    }
    this.layout { m, c ->
        val p = m.measure(c)
        layout(p.width, p.height) {
            val here = coordinates
            var up = here?.parentLayoutCoordinates
            var hops = 0
            while (up != null && hops < 1) {
                up = up.parentLayoutCoordinates ?: break
                hops++
            }
            val y = if (here != null && up != null) up.localPositionOf(here, Offset.Zero).y else Float.NaN
            if (!y.isNaN()) {
                if (state.turned && !state.last.isNaN() && Motion.enabled && kotlin.math.abs(y - state.last) > 0.5f) {
                    val from = state.last + (if (state.pending.isNaN()) shift.value else state.pending) - y
                    state.pending = from
                    scope.launch {
                        shift.snapTo(from)
                        state.pending = Float.NaN
                        shift.animateTo(0f, tween(Motion.ms(320), easing = androidx.compose.animation.core.FastOutSlowInEasing))
                    }
                }
                state.turned = false
                state.last = y
            }
            p.placeWithLayer(0, 0) { translationY = if (state.pending.isNaN()) shift.value else state.pending }
        }
    }
}

@Composable
fun WeightText(
    text: String,
    selected: Boolean,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    on: FontWeight = FontWeight.SemiBold,
    off: FontWeight = FontWeight.Normal,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: androidx.compose.ui.text.style.TextOverflow = androidx.compose.ui.text.style.TextOverflow.Clip,
) {
    val k by androidx.compose.animation.core.animateFloatAsState(if (selected) 1f else 0f, Motion.tween(180), label = "weight")
    androidx.compose.foundation.layout.Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        Text(text, color = color, fontSize = fontSize, lineHeight = lineHeight, fontWeight = off, maxLines = 1, overflow = overflow, modifier = Modifier.graphicsLayer { alpha = 1f - k })
        Text(text, color = color, fontSize = fontSize, lineHeight = lineHeight, fontWeight = on, maxLines = 1, overflow = overflow, modifier = Modifier.graphicsLayer { alpha = k }.clearAndSetSemantics { })
    }
}

@Composable
fun <T : Any> AnimatedChips(items: List<T>, key: (T) -> Any, gap: androidx.compose.ui.unit.Dp = 8.dp, content: @Composable (T) -> Unit) {
    val exiting = remember { LinkedHashMap<Any, Pair<Int, T>>() }
    val previous = remember { arrayOfNulls<List<T>>(1) }
    val first = remember { booleanArrayOf(true) }
    var tick by remember { mutableIntStateOf(0) }
    tick
    val keys = items.map(key).toSet()
    previous[0]?.let { old ->
        if (old !== items) old.forEachIndexed { i, o -> val k = key(o); if (k !in keys && k !in exiting) exiting[k] = i to o }
    }
    exiting.keys.removeAll { it in keys }
    previous[0] = items
    val render = items.toMutableList()
    exiting.values.sortedBy { it.first }.forEach { (i, o) -> render.add(i.coerceAtMost(render.size), o) }
    val initial = first[0]
    androidx.compose.runtime.SideEffect { first[0] = false }
    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        render.forEach { item ->
            val k = key(item)
            androidx.compose.runtime.key(k) {
                val state = remember { androidx.compose.animation.core.MutableTransitionState(initial) }
                state.targetState = k in keys
                if (!state.targetState && state.isIdle && !state.currentState) {
                    androidx.compose.runtime.SideEffect { if (exiting.remove(k) != null) tick++ }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visibleState = state,
                    enter = androidx.compose.animation.expandHorizontally(tween(Motion.ms(300), easing = ExpandEase)) + androidx.compose.animation.fadeIn(tween(Motion.ms(240), delayMillis = Motion.ms(60))),
                    exit = androidx.compose.animation.shrinkHorizontally(tween(Motion.ms(260), easing = ExpandEase)) + androidx.compose.animation.fadeOut(tween(Motion.ms(160))),
                ) {
                    androidx.compose.foundation.layout.Box(Modifier.padding(start = gap)) { content(item) }
                }
            }
        }
    }
}
