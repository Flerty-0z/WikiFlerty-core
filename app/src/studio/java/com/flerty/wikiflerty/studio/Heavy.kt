package com.flerty.wikiflerty.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.SystemClock
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Note
import com.flerty.wikiflerty.data.NoteColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import java.io.File
import java.time.LocalDate

object Heavy {
    private val words = "метель дорога старый капитан письмо вечер окно свеча сосед лошадь снег деревня голос память утро крепость хозяин комната тишина огонь ветер сердце слово дом книга река лес разговор город друг".split(' ')

    suspend fun library(app: App) = withContext(Dispatchers.IO) {
        val dir = File(app.cacheDir, "heavy").apply { mkdirs() }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val covers = (0 until 40).map { i ->
            val f = File(dir, "$i.jpg")
            val b = Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.drawColor(android.graphics.Color.HSVToColor(floatArrayOf(i * 9f, 0.5f, 0.45f)))
            repeat(60) { k ->
                paint.color = android.graphics.Color.HSVToColor(120, floatArrayOf((i * 9f + k * 5f) % 360f, 0.6f, 0.9f))
                c.drawCircle((k * 97 % 600).toFloat(), (k * 173 % 900).toFloat(), 20f + k, paint)
            }
            paint.color = -1
            paint.textSize = 64f
            c.drawText("Том ${i + 1}", 60f, 160f, paint)
            f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            b.recycle()
            Uri.fromFile(f)
        }
        val ids = (0 until 300).map { i -> app.library.addPaper("${words[i % words.size].replaceFirstChar { it.uppercase() }} и ${words[(i * 7 + 3) % words.size]} ${i + 1}", "Автор ${i % 45}", 200 + i, covers[i % covers.size]) }
        ids.forEachIndexed { i, b ->
            if (i % 3 == 0) app.library.setTags(b.id, listOf("тег ${i % 12}"))
            if (i % 4 == 0) app.library.addToSeries(b.id, "Серия ${i % 20}", (i / 20 + 1).toDouble())
            if (i % 5 == 0) app.library.setPaperPage(b.id, 40 + i % 100)
        }
        val now = System.currentTimeMillis()
        val books = app.library.books.value
        val locator = JSONObject("""{"href":"c1.xhtml","type":"application/xhtml+xml","locations":{"totalProgression":0.3}}""").toString()
        val notes = (0 until 400).map { i ->
            Note("heavy$i", books[i % books.size].id, locator, (0 until 24).joinToString(" ") { k -> words[(i * 3 + k * 5) % words.size] }, if (i % 2 == 0) "мысль $i" else "", NoteColors.presets[i % 8].second, "Глава ${i % 20}", (i % 100) / 100.0, now - i * 3_600_000L, now - i * 3_600_000L)
        }
        app.notes.replaceAll(app.notes.notes.value + notes)
        val today = LocalDate.now()
        (0 until 380).forEach { d -> books.drop(d % 60).take(3).forEach { b -> app.stats.addManual(today.minusDays(d.toLong()), b.statsKey, 600_000L + d * 1000L, 8 + d % 20) } }
        repeat(150) { i -> app.dictionary.add("${words[i % words.size]}$i", "Значение слова номер $i, подробное пояснение для словаря.", "Пример со словом.", books[i % books.size].id, books[i % books.size].title, null) }
    }

    suspend fun book(app: App): String = withContext(Dispatchers.IO) {
        val f = File(app.cacheDir, "Огромная книга.fb2")
        f.bufferedWriter().use { w ->
            w.write("<?xml version=\"1.0\" encoding=\"utf-8\"?><FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\"><description><title-info><genre>prose</genre><author><first-name>Проба</first-name><last-name>Большая</last-name></author><book-title>Огромная книга</book-title><lang>ru</lang></title-info></description><body>")
            var n = 0
            repeat(240) { ch ->
                w.write("<section><title><p>Глава ${ch + 1}</p></title>")
                repeat(70) {
                    w.write("<p>")
                    repeat(60) { w.write(words[(n * 7 + n / 31) % words.size]); w.write(" "); n++ }
                    w.write(".</p>")
                }
                w.write("</section>")
            }
            w.write("</body></FictionBook>")
        }
        val size = f.length() / 1_048_576
        val t = SystemClock.uptimeMillis()
        val c = android.os.Process.getElapsedCpuTime()
        val ok = app.library.import(Uri.fromFile(f)).isSuccess
        f.delete()
        "BIGBOOK ${size}MB import=${SystemClock.uptimeMillis() - t}ms cpu=${android.os.Process.getElapsedCpuTime() - c}ms ok=$ok"
    }
}
