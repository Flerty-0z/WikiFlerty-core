package com.flerty.wikiflerty.ui

import android.content.Context
import com.flerty.wikiflerty.tr
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas as DrawCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

object Spines : FaceStore("spines")
object Backs : FaceStore("backs")

open class FaceStore(private val folder: String) {
    private val versions = mutableStateMapOf<String, Int>()
    private val budget = (Runtime.getRuntime().maxMemory() / 16).coerceIn(8L * 1024 * 1024, 24L * 1024 * 1024).toInt()
    private val cache = object : android.util.LruCache<String, Bitmap>(budget) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    fun trim(share: Float) = cache.trimToSize((budget * share).toInt())

    private fun dir(context: Context): File = File(context.filesDir, folder).apply { mkdirs() }

    fun file(context: Context, id: String): File = File(dir(context), "$id.jpg")

    fun version(id: String): Int = versions[id] ?: 0

    private fun key(id: String, small: Boolean) = if (small) "$id~" else id

    fun peek(id: String, small: Boolean = false): Bitmap? = cache.get(key(id, small))

    fun has(context: Context, id: String): Boolean = file(context, id).exists()

    fun load(context: Context, id: String, small: Boolean = false): Bitmap? {
        cache.get(key(id, small))?.let { return it }
        val f = file(context, id)
        if (!f.exists()) return null
        val options = BitmapFactory.Options()
        if (small) {
            options.inJustDecodeBounds = true
            BitmapFactory.decodeFile(f.path, options)
            options.inJustDecodeBounds = false
            var sample = 1
            while (max(options.outWidth, options.outHeight) / (sample * 2) >= SMALL) sample *= 2
            options.inSampleSize = sample
        }
        val bmp = runCatching { BitmapFactory.decodeFile(f.path, options) }.getOrNull() ?: return null
        cache.put(key(id, small), bmp)
        return bmp
    }

    suspend fun save(context: Context, id: String, bmp: Bitmap) {
        withContext(Dispatchers.IO) {
            file(context, id).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            cache.remove(key(id, true))
            cache.put(id, bmp)
        }
        withContext(Dispatchers.Main) { versions[id] = version(id) + 1 }
    }

    suspend fun remove(context: Context, id: String) {
        withContext(Dispatchers.IO) {
            file(context, id).delete()
            cache.remove(id)
            cache.remove(key(id, true))
        }
        withContext(Dispatchers.Main) { versions[id] = version(id) + 1 }
    }

    private companion object {
        const val SMALL = 520
    }
}

@Composable
fun rememberSpine(id: String?, small: Boolean = false): Bitmap? = rememberFace(Spines, id, small)

@Composable
fun rememberBack(id: String?): Bitmap? = rememberFace(Backs, id)

@Composable
private fun rememberFace(store: FaceStore, id: String?, small: Boolean = false): Bitmap? {
    val context = LocalContext.current
    if (id == null) return null
    val v = store.version(id)
    val bmp by produceState(store.peek(id, small), id, v, small) {
        value = store.peek(id, small) ?: withContext(Dispatchers.IO) { store.load(context, id, small) }
    }
    return bmp
}

internal fun decodeOriented(context: Context, uri: Uri, maxSide: Int = 2200): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    val orientation = runCatching {
        context.contentResolver.openInputStream(uri)?.use { android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL) }
    }.getOrNull() ?: android.media.ExifInterface.ORIENTATION_NORMAL
    val degrees = when (orientation) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees == 0f) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(degrees) }, true)
}.getOrNull()

private fun rotated(bmp: Bitmap): Bitmap = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(90f) }, true)

private fun warpSpine(src: Bitmap, q: FloatArray, back: Boolean = false): Bitmap {
    fun d(a: Int, b: Int) = hypot(q[a * 2] - q[b * 2], q[a * 2 + 1] - q[b * 2 + 1])
    var w = (d(0, 1) + d(3, 2)) / 2f
    var h = (d(0, 3) + d(1, 2)) / 2f
    val k = (1400f / max(w, h)).coerceAtMost(1f)
    w = (w * k).coerceAtLeast(8f)
    h = (h * k).coerceAtLeast(8f)
    val out = Bitmap.createBitmap(w.roundToInt(), h.roundToInt(), Bitmap.Config.ARGB_8888)
    val m = Matrix()
    m.setPolyToPoly(q, 0, floatArrayOf(0f, 0f, out.width.toFloat(), 0f, out.width.toFloat(), out.height.toFloat(), 0f, out.height.toFloat()), 0, 4)
    Canvas(out).apply {
        concat(m)
        drawBitmap(src, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }
    return if (!back && out.width > out.height) Bitmap.createBitmap(out, 0, 0, out.width, out.height, Matrix().apply { postRotate(-90f) }, true) else out
}

private fun startQuad(w: Float, h: Float, back: Boolean = false): FloatArray {
    if (back) {
        var bw = w * 0.7f
        var bh = bw * 1.5f
        if (bh > h * 0.86f) { bh = h * 0.86f; bw = bh / 1.5f }
        val l = (w - bw) / 2f
        val t = (h - bh) / 2f
        return floatArrayOf(l, t, l + bw, t, l + bw, t + bh, l, t + bh)
    }
    return if (h >= w) {
        val sw = w * 0.2f
        val sh = h * 0.76f
        val l = (w - sw) / 2f
        val t = (h - sh) / 2f
        floatArrayOf(l, t, l + sw, t, l + sw, t + sh, l, t + sh)
    } else {
        val sw = w * 0.76f
        val sh = h * 0.2f
        val l = (w - sw) / 2f
        val t = (h - sh) / 2f
        floatArrayOf(l, t, l + sw, t, l + sw, t + sh, l, t + sh)
    }
}

@Composable
fun SpineCropDialog(uri: Uri, onRepick: () -> Unit, onDismiss: () -> Unit, back: Boolean = false, onDone: (Bitmap) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var turn by remember(uri) { mutableStateOf(0) }
    val decoded by produceState<Bitmap?>(null, uri) { value = withContext(Dispatchers.IO) { decodeOriented(context, uri) } }
    val source by produceState<Bitmap?>(null, decoded, turn) {
        val b = decoded
        value = if (b == null) null else withContext(Dispatchers.Default) {
            var r: Bitmap = b
            repeat(turn % 4) { r = rotated(r) }
            r
        }
    }
    var quad by remember(source) { mutableStateOf(source?.let { startQuad(it.width.toFloat(), it.height.toFloat(), back) }) }
    var busy by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF0E0D0B))) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).liveClick(CircleShape, sound = FeedbackSound.Close, onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Close, tr("Закрыть"), tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Text(if (back) tr("Задняя обложка") else tr("Корешок"), color = Color.White, fontSize = 17.sp, modifier = Modifier.weight(1f).padding(start = 6.dp))
                Box(Modifier.size(44.dp).liveClick(CircleShape, sound = FeedbackSound.Toggle) { turn++ }, contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Rotate, tr("Повернуть"), tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
                val img = source
                val q = quad
                if (img == null || q == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { KitSpinner(Modifier.size(28.dp), AppColors.Accent) }
                } else {
                    val density = LocalDensity.current
                    val cw = with(density) { maxWidth.toPx() }
                    val ch = with(density) { maxHeight.toPx() }
                    val scale = minOf(cw / img.width, ch / img.height)
                    val ox = (cw - img.width * scale) / 2f
                    val oy = (ch - img.height * scale) / 2f
                    val image = remember(img) { img.asImageBitmap() }
                    var active by remember { mutableStateOf(-1) }
                    var finger by remember { mutableStateOf(Offset.Zero) }
                    val grab = with(density) { 44.dp.toPx() }
                    val accent = AppColors.Accent
                    DrawCanvas(
                        Modifier.fillMaxSize().pointerInput(img, scale, ox, oy) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    val cur = quad ?: return@detectDragGestures
                                    var best = -1
                                    var bestD = grab
                                    for (i in 0 until 4) {
                                        val dx = ox + cur[i * 2] * scale - pos.x
                                        val dy = oy + cur[i * 2 + 1] * scale - pos.y
                                        val dist = hypot(dx, dy)
                                        if (dist < bestD) { bestD = dist; best = i }
                                    }
                                    if (best < 0) {
                                        val xs = (0 until 4).map { ox + cur[it * 2] * scale }
                                        val ys = (0 until 4).map { oy + cur[it * 2 + 1] * scale }
                                        if (pos.x in xs.min()..xs.max() && pos.y in ys.min()..ys.max()) best = 4
                                    }
                                    active = best
                                    finger = pos
                                },
                                onDragEnd = { active = -1 },
                                onDragCancel = { active = -1 },
                            ) { change, delta ->
                                val cur = quad ?: return@detectDragGestures
                                if (active < 0) return@detectDragGestures
                                change.consume()
                                finger = change.position
                                val dx = delta.x / scale
                                val dy = delta.y / scale
                                val next = cur.copyOf()
                                if (active == 4) {
                                    val minX = (0 until 4).minOf { cur[it * 2] }
                                    val maxX = (0 until 4).maxOf { cur[it * 2] }
                                    val minY = (0 until 4).minOf { cur[it * 2 + 1] }
                                    val maxY = (0 until 4).maxOf { cur[it * 2 + 1] }
                                    val mx = dx.coerceIn(-minX, img.width - maxX)
                                    val my = dy.coerceIn(-minY, img.height - maxY)
                                    for (i in 0 until 4) {
                                        next[i * 2] += mx
                                        next[i * 2 + 1] += my
                                    }
                                } else {
                                    next[active * 2] = (cur[active * 2] + dx).coerceIn(0f, img.width.toFloat())
                                    next[active * 2 + 1] = (cur[active * 2 + 1] + dy).coerceIn(0f, img.height.toFloat())
                                }
                                quad = next
                            }
                        },
                    ) {
                        drawImage(image, dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()), dstSize = IntSize((img.width * scale).roundToInt(), (img.height * scale).roundToInt()))
                        val pts = (0 until 4).map { Offset(ox + q[it * 2] * scale, oy + q[it * 2 + 1] * scale) }
                        val shape = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            for (i in 1 until 4) lineTo(pts[i].x, pts[i].y)
                            close()
                        }
                        val veil = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                            addPath(shape)
                        }
                        drawPath(veil, Color.Black.copy(alpha = 0.58f))
                        drawPath(shape, accent, style = Stroke(2.dp.toPx()))
                        pts.forEachIndexed { i, p ->
                            val on = i == active
                            drawCircle(Color.Black.copy(alpha = 0.35f), (if (on) 14.dp else 11.dp).toPx() + 2.dp.toPx(), p)
                            drawCircle(Color.White, (if (on) 14.dp else 11.dp).toPx(), p)
                            drawCircle(accent, (if (on) 6.dp else 5.dp).toPx(), p)
                        }
                        if (active in 0..3) {
                            val p = pts[active]
                            val r = 58.dp.toPx()
                            val zoom = 2.6f
                            val center = if (p.y < size.height * 0.4f) Offset(r + 8.dp.toPx(), size.height - r - 8.dp.toPx()) else Offset(r + 8.dp.toPx(), r + 8.dp.toPx())
                            val loupe = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }
                            drawCircle(Color.Black, r + 2.dp.toPx(), center)
                            clipPath(loupe) {
                                val sx = q[active * 2]
                                val sy = q[active * 2 + 1]
                                val k = scale * zoom
                                drawImage(
                                    image,
                                    dstOffset = IntOffset((center.x - sx * k).roundToInt(), (center.y - sy * k).roundToInt()),
                                    dstSize = IntSize((img.width * k).roundToInt(), (img.height * k).roundToInt()),
                                )
                                val zp = pts.map { Offset(center.x + (it.x - p.x) * zoom, center.y + (it.y - p.y) * zoom) }
                                val zs = Path().apply {
                                    moveTo(zp[0].x, zp[0].y)
                                    for (i in 1 until 4) lineTo(zp[i].x, zp[i].y)
                                    close()
                                }
                                drawPath(zs, accent, style = Stroke(2.dp.toPx()))
                            }
                            drawCircle(Color.White, r, center, style = Stroke(2.dp.toPx()))
                            drawCircle(accent, 3.dp.toPx(), center)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val shape = appCorner(16)
                Row(
                    Modifier.weight(1f).height(52.dp).liveClick(shape, sound = FeedbackSound.Open, onClick = onRepick).border(1.dp, Color.White.copy(alpha = 0.3f), shape),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(AppIcons.Image, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text(tr("Другое фото"), color = Color.White, fontSize = 14.sp, maxLines = 1)
                }
                Row(
                    Modifier.weight(1f).height(52.dp)
                        .liveClick(shape, sound = FeedbackSound.Confirm, enabled = !busy && source != null) {
                            val img = source ?: return@liveClick
                            val q = quad ?: return@liveClick
                            busy = true
                            scope.launch {
                                val out = withContext(Dispatchers.Default) { warpSpine(img, q, back) }
                                busy = false
                                onDone(out)
                            }
                        }
                        .background(AppColors.Accent, shape),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    if (busy) KitSpinner(Modifier.size(18.dp), AppColors.OnAccent) else Icon(AppIcons.Check, null, tint = AppColors.OnAccent, modifier = Modifier.size(18.dp))
                    Text(tr("Готово"), color = AppColors.OnAccent, fontSize = 15.sp, maxLines = 1)
                }
            }
        }
    }
}

class SpinePick(val open: () -> Unit, val sheet: @Composable () -> Unit)

@Composable
fun rememberSpinePick(current: Bitmap?, onSpine: (Bitmap) -> Unit, onRemove: () -> Unit, back: Boolean = false): SpinePick {
    var menu by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var fromCamera by remember { mutableStateOf(false) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) picked = uri }
    val camera = rememberCoverShot { picked = it }
    val again = { if (fromCamera) camera() else gallery.launch("image/*") }
    return SpinePick(open = { menu = true }) {
        if (menu) {
            AppSheet({ menu = false }, title = if (back) tr("Задняя обложка") else tr("Корешок")) {
                val close = sheetClose { menu = false }
                if (back) BackPreview(current) else SpinePreview(current)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SpineAction(AppIcons.Image, tr("Галерея"), Modifier.weight(1f)) {
                        fromCamera = false
                        close()
                        gallery.launch("image/*")
                    }
                    SpineAction(AppIcons.Camera, tr("Камера"), Modifier.weight(1f)) {
                        fromCamera = true
                        close()
                        camera()
                    }
                }
                if (current != null) {
                    Row(
                        Modifier.fillMaxWidth().height(44.dp).liveClick(appCorner(14), sound = FeedbackSound.Trash, pressedScale = 0.97f) {
                            close()
                            onRemove()
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        Icon(AppIcons.Trash, null, tint = AppColors.Bad, modifier = Modifier.size(17.dp))
                        Text(if (back) tr("Убрать заднюю обложку") else tr("Убрать корешок"), color = AppColors.Bad, fontSize = 14.sp, maxLines = 1)
                    }
                }
            }
        }
        picked?.let { uri ->
            SpineCropDialog(uri, onRepick = { picked = null; again() }, onDismiss = { picked = null }, back = back) { bmp ->
                picked = null
                onSpine(bmp)
            }
        }
    }
}

@Composable
private fun SpineAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = appCorner(14)
    Row(
        modifier.height(52.dp).liveClick(shape, sound = FeedbackSound.Open, pressedScale = 0.97f, onClick = onClick).fieldSurface(shape),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
        Text(label, color = AppColors.Text, fontSize = 14.5.sp, maxLines = 1)
    }
}

@Composable
private fun BackPreview(current: Bitmap?) {
    val shape = appCorner(18)
    val image = remember(current) { current?.asImageBitmap() }
    Box(Modifier.fillMaxWidth().height(150.dp).fieldSurface(shape), contentAlignment = Alignment.Center) {
        if (image != null) {
            val ratio = (current!!.width.toFloat() / current.height).coerceIn(0.4f, 1.2f)
            androidx.compose.foundation.Image(
                image,
                null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier.height(124.dp).width((124f * ratio).dp).clip(appCorner(4)),
            )
        } else {
            Icon(AppIcons.BookBack, null, tint = AppColors.Faint, modifier = Modifier.size(54.dp))
        }
    }
}

@Composable
private fun SpinePreview(current: Bitmap?) {
    val shape = appCorner(18)
    val image = remember(current) { current?.asImageBitmap() }
    val line = AppColors.Line
    Row(
        Modifier.fillMaxWidth().height(128.dp).fieldSurface(shape),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
    ) {
        if (image != null) {
            val ratio = (current!!.width.toFloat() / current.height).coerceIn(0.06f, 0.4f)
            androidx.compose.foundation.Image(
                image,
                null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier.height(100.dp).width((100f * ratio).dp).clip(appCorner(3)),
            )
        } else {
            Box(Modifier.size(width = 18.dp, height = 100.dp).border(1.5.dp, line, appCorner(3)))
        }
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(width = 150.dp, height = 22.dp).clip(appCorner(2)).background(Color(0xFF3F5A4A)))
            if (image != null) {
                DrawCanvas(Modifier.size(width = 160.dp, height = 24.dp).clip(appCorner(2))) { drawSpineRotated(image) }
            } else {
                Box(Modifier.size(width = 160.dp, height = 24.dp).border(1.5.dp, line, appCorner(2)))
            }
            Box(Modifier.size(width = 144.dp, height = 22.dp).clip(appCorner(2)).background(Color(0xFF6A4A3A)))
        }
    }
}

@Composable
fun SpineImage(bmp: Bitmap, modifier: Modifier = Modifier) {
    val image = remember(bmp) { bmp.asImageBitmap() }
    DrawCanvas(modifier) { drawSpineRotated(image) }
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSpineRotated(image: ImageBitmap) {
    val w = size.width
    val h = size.height
    rotateCw(w, h) {
        drawImage(image, dstOffset = IntOffset.Zero, dstSize = IntSize(h.roundToInt(), w.roundToInt()))
    }
}

private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.rotateCw(w: Float, h: Float, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    drawContext.canvas.save()
    drawContext.canvas.translate(w, 0f)
    drawContext.canvas.rotate(90f)
    block()
    drawContext.canvas.restore()
}

@Suppress("unused")
private val SpineSize = Size(40f, 450f)
