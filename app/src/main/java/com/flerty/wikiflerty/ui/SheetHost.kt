package com.flerty.wikiflerty.ui

import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlinx.coroutines.launch

object SheetMotion {
    val Enter = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    val Exit = androidx.compose.animation.core.CubicBezierEasing(0.4f, 0f, 0.9f, 0.6f)
    const val ENTER_MS = 400
    const val EXIT_MS = 250
    fun <T> enter() = tween<T>(Motion.ms(ENTER_MS).coerceAtLeast(1), easing = Enter)
    fun <T> exit() = tween<T>(Motion.ms(EXIT_MS).coerceAtLeast(1), easing = Exit)
}

class SheetControl internal constructor(val close: () -> Unit, private val shown: () -> Float) {
    val progress: Float get() = shown()
}

@Composable
internal fun DialogWindowSetup(holder: Array<android.view.Window?>? = null) {
    val view = LocalView.current
    val light = AppStyle.light
    DisposableEffect(view, light) {
        var parent: android.view.ViewParent? = view.parent
        var window: android.view.Window? = null
        while (parent != null) {
            if (parent is DialogWindowProvider) {
                window = parent.window
                break
            }
            parent = parent.parent
        }
        if (holder != null) holder[0] = window
        window?.let { w ->
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            w.setDimAmount(0f)
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            @Suppress("DEPRECATION")
            w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            HighRefresh.apply(w)
            w.setWindowAnimations(0)
            @Suppress("DEPRECATION")
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            WindowCompat.setDecorFitsSystemWindows(w, false)
            @Suppress("DEPRECATION")
            w.statusBarColor = android.graphics.Color.TRANSPARENT
            @Suppress("DEPRECATION")
            w.navigationBarColor = android.graphics.Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                w.isNavigationBarContrastEnforced = false
                w.isStatusBarContrastEnforced = false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                w.attributes = w.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
            }
            WindowCompat.getInsetsController(w, w.decorView).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
        onDispose { }
    }
}

@Composable
fun SheetWindow(
    onDismiss: () -> Unit,
    onClosing: () -> Unit = {},
    onBack: (() -> Boolean)? = null,
    content: @Composable BoxScope.(SheetControl) -> Unit,
) {
    val backHook by rememberUpdatedState(onBack)
    val latest by rememberUpdatedState(onDismiss)
    val closingHook by rememberUpdatedState(onClosing)
    val shown = remember { Animatable(if (Motion.enabled) 0f else 1f) }
    val scope = rememberCoroutineScope()
    val closing = remember { booleanArrayOf(false) }
    val windowRef = remember { arrayOfNulls<android.view.Window>(1) }
    val panelH = remember { intArrayOf(0) }
    val edge = remember { floatArrayOf(0f) }
    val distance = remember { floatArrayOf(-1f) }
    val warm = remember { androidx.compose.runtime.mutableStateOf(Motion.enabled) }
    val studio = androidx.compose.ui.platform.LocalContext.current.packageName.endsWith(".studio")
    val close: () -> Unit = remember {
        {
            if (!closing[0]) {
                closing[0] = true
                runCatching { windowRef[0]?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) }
                closingHook()
                scope.launch {
                    if (Motion.enabled) {
                        distance[0] = panelH[0] + edge[0]
                        runCatching { shown.animateTo(0f, SheetMotion.exit()) }
                    }
                    latest()
                }
            }
        }
    }
    val control = remember { SheetControl(close) { shown.value } }
    val back: () -> Unit = remember { { if (backHook?.invoke() != true) close() } }
    DisposableEffect(Unit) {
        SharedClock.cover()
        onDispose { SharedClock.uncover() }
    }
    Dialog(
        onDismissRequest = back,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        DialogWindowSetup(windowRef)
        KeepHostBars()
        val host = LocalView.current
        LaunchedEffect(Unit) {
            if (Motion.enabled) {
                val begin = android.os.SystemClock.uptimeMillis() * 1_000_000L
                var last = -1
                var steady = 0
                while (steady < 2 && android.os.SystemClock.uptimeMillis() * 1_000_000L - begin < 240_000_000L) {
                    androidx.compose.runtime.withFrameNanos { }
                    val h = panelH[0]
                    if (h > 0 && h == last) steady++ else steady = 0
                    last = h
                }
                while (!host.hasWindowFocus() && android.os.SystemClock.uptimeMillis() * 1_000_000L - begin < 420_000_000L) androidx.compose.runtime.withFrameNanos { }
                repeat(2) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        kotlinx.coroutines.withTimeoutOrNull(120) {
                            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                                host.viewTreeObserver.registerFrameCommitCallback { if (cont.isActive) cont.resumeWith(Result.success(Unit)) }
                                host.invalidate()
                            }
                        }
                    } else {
                        androidx.compose.runtime.withFrameNanos { }
                    }
                }
                warm.value = false
                androidx.compose.runtime.withFrameNanos { }
                distance[0] = panelH[0] + edge[0]
                if (studio) launch {
                    val t0 = System.nanoTime()
                    var prev = t0
                    while (shown.value < 0.999f && System.nanoTime() - t0 < 1_500_000_000L) {
                        androidx.compose.runtime.withFrameNanos { }
                        val now = System.nanoTime()
                        android.util.Log.i("WFStudio", "sheet in t=${(now - t0) / 1_000_000} dt=${(now - prev) / 100_000 / 10f} v=${"%.3f".format(shown.value)} h=${panelH[0]}")
                        prev = now
                    }
                    android.util.Log.i("WFStudio", "sheet ready wait=${(t0 - begin) / 1_000_000} h=${panelH[0]}")
                }
                shown.animateTo(1f, SheetMotion.enter())
            }
        }
        Box(Modifier.fillMaxSize().scrollPulse()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = shown.value }
                    .background(Color.Black.copy(alpha = if (AppStyle.light) 0.32f else 0.48f))
                    .pointerInput(Unit) { detectTapGestures { back() } },
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .imePadding()
                    .onSizeChanged { panelH[0] = it.height }
                    .graphicsLayer {
                        edge[0] = 24f * density
                        if (warm.value) {
                            translationY = 0f
                            alpha = 0.004f
                        } else {
                            val far = distance[0].takeIf { it > 0f } ?: (size.height + 24f * density)
                            translationY = (1f - shown.value) * far
                            alpha = 1f
                        }
                    }
                    .pointerInput(Unit) { detectTapGestures { } },
            ) { content(control) }
        }
    }
}
