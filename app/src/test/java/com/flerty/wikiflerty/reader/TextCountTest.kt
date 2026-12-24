package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.data.convert.BookConverter
import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TextCountTest {
    private fun old(html: String): Int {
        val start = html.indexOf("<body", ignoreCase = true)
        val body = if (start >= 0) html.substring(html.indexOf('>', start) + 1) else html
        val cleaned = body.replace(Regex("(?is)<(script|style)[^>]*>.*?</(script|style)>"), " ")
        return android.text.Html.fromHtml(cleaned, android.text.Html.FROM_HTML_MODE_COMPACT).toString().replace('\uFFFC', ' ').count { !it.isWhitespace() }
    }

    @Test
    fun sameCount() {
        val html = "<html><head><title>Название</title><style>p{a:b}</style></head><body class=\"x\"><h1>Глава&nbsp;1</h1><p>Он сказал: &laquo;да&raquo; &amp; ушёл&#8230;</p>" +
            "<!-- пропуск --><script>var a = '<p>';</script><p>Рисунок <img src=\"a.png\" alt=\"b\"/> и <b>жирный</b> текст.</p></body></html>"
        val size = TextCount.of(html)
        assertEquals(old(html), size.text)
        assertEquals(1, size.images)
    }

    @Test
    fun fb2Images() {
        val bytes = ByteArray(50_000) { (it * 31).toByte() }
        val code = java.util.Base64.getMimeEncoder().encodeToString(bytes)
        val fb2 = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><FictionBook xmlns:l=\"http://www.w3.org/1999/xlink\"><description><title-info><book-title>Проба</book-title></title-info></description>" +
            "<body><section><title><p>Глава</p></title><p>Текст <strong>жирный</strong> и рисунок</p><image l:href=\"#a.png\"/></section></body><binary id=\"a.png\" content-type=\"image/png\">$code</binary></FictionBook>"
        val dir = kotlin.io.path.createTempDirectory("fb2").toFile()
        val file = File(dir, "a.fb2").apply { writeText(fb2) }
        val out = File(dir, "a.epub")
        BookConverter.toEpub(file, BookConverter.detect(file, "a.fb2"), out, "Проба", "id")
        ZipFile(out).use { zip ->
            assertArrayEquals(bytes, zip.getInputStream(zip.getEntry("OEBPS/images/img0.png")).use { it.readBytes() })
            val page = zip.getInputStream(zip.getEntry("OEBPS/ch1.xhtml")).use { it.readBytes() }.toString(Charsets.UTF_8)
            assertTrue(page.contains("images/img0.png") && page.contains("<strong>жирный</strong>"))
        }
    }
}
