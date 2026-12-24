package com.flerty.wikiflerty.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object BookOpening {
    private val sources = HashMap<String, LinkedHashMap<Any, androidx.compose.ui.layout.LayoutCoordinates>>()

    class Opening(val book: Book, val from: Rect?, val cover: File?) {
        var launch by mutableStateOf<(() -> Unit)?>(null)
        var failed by mutableStateOf(false)
    }

    var active by mutableStateOf<Opening?>(null)
        private set

    var recede by androidx.compose.runtime.mutableFloatStateOf(0f)
        internal set

    internal fun place(id: String, token: Any, coords: androidx.compose.ui.layout.LayoutCoordinates) {
        val map = sources.getOrPut(id) { LinkedHashMap() }
        map.remove(token)
        map[token] = coords
    }

    internal fun forget(id: String, token: Any) {
        val map = sources[id] ?: return
        map.remove(token)
        if (map.isEmpty()) sources.remove(id)
    }

    fun begin(app: App, book: Book) {
        if (!Motion.enabled || EInk.on) {
            active = null
            return
        }
        val from = sources[book.id]?.values?.lastOrNull { it.isAttached }?.let { Rect(it.positionOnScreen(), Size(it.size.width.toFloat(), it.size.height.toFloat())) }?.takeIf { it.width > 4f && it.height > 4f }
        val cover = app.library.coverFile(book)?.takeIf { it.exists() }
        active = Opening(book, from, cover)
    }

    fun deliver(start: () -> Unit) {
        val o = active
        if (o == null || o.failed) start() else o.launch = start
    }

    fun fail() {
        active?.failed = true
    }

    internal fun clear(o: Opening) {
        if (active === o) {
            active = null
            recede = 0f
        }
    }
}

fun Modifier.openSource(bookId: String): Modifier = composed {
    val token = remember { Any() }
    DisposableEffect(bookId) { onDispose { BookOpening.forget(bookId, token) } }
    this.onPlaced { c -> BookOpening.place(bookId, token, c) }
}

private val Lift = CubicBezierEasing(0.3f, 0f, 0.15f, 1f)
private val Swing = CubicBezierEasing(0.45f, 0f, 0.2f, 1f)

@Composable
fun BookOpeningLayer() {
    val opening = BookOpening.active ?: return
    androidx.compose.runtime.key(opening) { OpeningDialog(opening) }
}

@Composable
private fun OpeningDialog(o: BookOpening.Opening) {
    val app = LocalContext.current.applicationContext as App
    val pageColor = remember { Color(app.readerSettings.settings.value.pageTheme.background) }
    val photoDim = remember { app.readerSettings.settings.value.photoDim }
    val photo by produceState<ImageBitmap?>(null) {
        val st = app.readerSettings.settings.value
        val file = java.io.File(app.filesDir, "page_photo.jpg")
        if (st.photoBg != 0L && st.pageTheme != com.flerty.wikiflerty.reader.PageTheme.Ink && file.exists()) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { android.graphics.BitmapFactory.decodeFile(file.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap() }.getOrNull()
            }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var launched by remember { mutableStateOf(false) }
    DisposableEffect(lifecycle, launched) {
        val obs = LifecycleEventObserver { _, e -> if (launched && e == Lifecycle.Event.ON_STOP) BookOpening.clear(o) }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val rise = remember { Animatable(0f) }
    val gone = remember { Animatable(0f) }
    var waiting by remember { mutableStateOf(false) }
    val window = remember { arrayOfNulls<android.view.Window>(1) }
    LaunchedEffect(o) {
        repeat(2) { androidx.compose.runtime.withFrameNanos { } }
        launch {
            rise.animateTo(1f, tween(520, easing = Lift)) {
                BookOpening.recede = value
            }
        }
        delay(300)
        val waitStart = System.currentTimeMillis()
        while (o.launch == null && !o.failed) {
            val waited = System.currentTimeMillis() - waitStart
            if (waited > 300) waiting = true
            if (waited > 12_000) o.failed = true
            delay(16)
        }
        if (o.failed) {
            launch { rise.animateTo(0f, tween(260, easing = Swing)) { BookOpening.recede = value } }
            gone.animateTo(1f, tween(260))
            BookOpening.clear(o)
            return@LaunchedEffect
        }
        while (rise.isRunning) delay(16)
        o.launch?.invoke()
        launched = true
        delay(1600)
        BookOpening.clear(o)
    }
    LaunchedEffect(o.failed) {
        if (o.failed) {
            launch { rise.animateTo(0f, tween(260, easing = Swing)) { BookOpening.recede = value } }
            gone.animateTo(1f, tween(260))
            BookOpening.clear(o)
        }
    }
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        DialogWindowSetup(window)
        androidx.compose.runtime.SideEffect { window[0]?.setWindowAnimations(0) }
        val density = LocalDensity.current
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 1f - gone.value }
                .drawBehind {
                    val k = rise.value
                    drawRect(Color.Black.copy(alpha = 0.6f * k))
                },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val k = rise.value
                        translationY = size.height * 0.09f * (1f - k)
                        alpha = (k / 0.65f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                        shape = androidx.compose.foundation.shape.RoundedCornerShape((28f * (1f - k)).coerceAtLeast(0f).dp)
                        clip = true
                        shadowElevation = 18f * (1f - k) * density.density
                    }
                    .background(pageColor),
            ) {
                photo?.let { pic ->
                    Image(pic, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(pageColor.copy(alpha = photoDim)))
                }
            }
            if (waiting) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    KitSpinner(Modifier.size(26.dp), color = if (Color(app.readerSettings.settings.value.pageTheme.text).luminance() > 0.5f) Color.White.copy(alpha = 0.6f) else Color.Black.copy(alpha = 0.5f))
                }
            }
        }
    }
}

private fun Color.luminance(): Float = 0.299f * red + 0.587f * green + 0.114f * blue
