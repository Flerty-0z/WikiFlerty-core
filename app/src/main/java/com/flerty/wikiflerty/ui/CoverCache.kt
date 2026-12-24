package com.flerty.wikiflerty.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import java.io.File

object CoverCache {
    private val budget = (Runtime.getRuntime().maxMemory() / 6).coerceIn(24L * 1024 * 1024, 96L * 1024 * 1024).toInt()

    private class Source(val stamp: Long, val width: Int)

    private val sources = java.util.concurrent.ConcurrentHashMap<String, Source>()
    private val locks = Array(16) { Any() }

    private val cache = object : LruCache<String, ImageBitmap>(budget) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    private fun sampleFor(width: Int, maxWidth: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= maxWidth) sample *= 2
        return sample
    }

    private fun key(path: String, sample: Int) = "$path:$sample"

    fun load(file: File, maxWidth: Int = 420): ImageBitmap? {
        val stamp = file.lastModified()
        if (stamp == 0L) return null
        return synchronized(locks[(file.path.hashCode() and 0x7FFFFFFF) % locks.size]) {
            var source = sources[file.path]
            if (source == null || source.stamp != stamp) {
                forget(file)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                if (bounds.outWidth <= 0) return@synchronized null
                source = Source(stamp, bounds.outWidth)
                sources[file.path] = source
            }
            val sample = sampleFor(source.width, maxWidth)
            cache.get(key(file.path, sample)) ?: BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?.asImageBitmap()
                ?.also {
                    it.prepareToDraw()
                    cache.put(key(file.path, sample), it)
                }
        }
    }

    private fun forget(file: File) {
        if (sources.remove(file.path) == null) return
        var sample = 1
        while (sample <= 64) {
            cache.remove(key(file.path, sample))
            sample *= 2
        }
    }

    fun peek(file: File?, maxWidth: Int = 420): ImageBitmap? {
        file ?: return null
        val source = sources[file.path] ?: return null
        return cache.get(key(file.path, sampleFor(source.width, maxWidth)))
    }

    fun peekNear(file: File?, maxWidth: Int = 420): ImageBitmap? {
        file ?: return null
        val source = sources[file.path] ?: return null
        peek(file, maxWidth)?.let { return it }
        var sample = 1
        while (source.width / sample >= 150) {
            cache.get(key(file.path, sample))?.let { return it }
            sample *= 2
        }
        return null
    }

    fun trim(share: Float) = cache.trimToSize((budget * share).toInt())

    private val tones = LruCache<String, List<androidx.compose.ui.graphics.Color>>(600)
    @Volatile private var tonesFile: File? = null
    @Volatile private var tonesDirty = false

    fun peekTones(file: File?): List<androidx.compose.ui.graphics.Color>? = file?.let { tones.get(it.name) }

    fun putTones(file: File, value: List<androidx.compose.ui.graphics.Color>) {
        tones.put(file.name, value)
        tonesDirty = true
    }

    fun restoreTones(from: File) {
        tonesFile = from
        runCatching {
            if (from.exists()) from.forEachLine { line ->
                val parts = line.split('|')
                if (parts.size > 1 && tones.get(parts[0]) == null) tones.put(parts[0], parts.drop(1).map { androidx.compose.ui.graphics.Color(it.toInt()) })
            }
        }
    }

    @Synchronized
    fun saveTones() {
        val to = tonesFile ?: return
        if (!tonesDirty) return
        tonesDirty = false
        runCatching {
            val tmp = File(to.path + ".tmp")
            tmp.bufferedWriter().use { w ->
                tones.snapshot().forEach { (name, list) -> w.append(name).append(list.joinToString("") { "|" + it.toArgb() }).append('\n') }
            }
            if (!tmp.renameTo(to)) tmp.delete()
        }
    }
}

@androidx.compose.runtime.Composable
fun rememberCover(file: File?, maxWidth: Int = 420): ImageBitmap? {
    val first = androidx.compose.runtime.remember(file, maxWidth) { CoverCache.peekNear(file, maxWidth) }
    val cover = androidx.compose.runtime.remember(file, maxWidth) { androidx.compose.runtime.mutableStateOf(first) }
    val exactNow = androidx.compose.runtime.remember(file, maxWidth) { first != null && first === CoverCache.peek(file, maxWidth) }
    if (file != null && !exactNow) {
        androidx.compose.runtime.LaunchedEffect(file, maxWidth) {
            val exact = CoverCache.peek(file, maxWidth) ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CoverCache.load(file, maxWidth) }
            if (exact != null) cover.value = exact
        }
    }
    return cover.value
}

@androidx.compose.runtime.Composable
fun rememberCoverFade(ready: Boolean): androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val a = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (ready) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(ready) {
        if (ready) a.animateTo(1f, androidx.compose.animation.core.tween(Motion.ms(200)))
    }
    return a
}
