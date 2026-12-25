package com.flerty.wikiflerty.data.convert

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.CRC32
import java.util.zip.Inflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

internal object ZipRescue {
    private const val ENTRY_LIMIT = 96 * 1024 * 1024
    private val pageExt = setOf("xhtml", "html", "htm")
    private val textExt = pageExt + setOf("xml", "fb2", "opf", "ncx", "css", "rels")

    private fun ext(name: String) = name.substringAfterLast('/').substringAfterLast('.', "").lowercase()

    private class Piece(val name: String, val data: ByteArray, val whole: Boolean)

    fun smells(file: File): Boolean = runCatching {
        val head = ByteArray(4096)
        val n = file.inputStream().use { it.read(head) }
        (0..n - 30).any { head[it] == 0x50.toByte() && head[it + 1] == 0x4B.toByte() && head[it + 2] == 3.toByte() && head[it + 3] == 4.toByte() }
    }.getOrDefault(false)

    private class Source(private val raf: RandomAccessFile) {
        val size = raf.length()
        private val buf = ByteArray(1 shl 17)
        private var at = -1L
        private var have = 0

        fun u8(p: Long): Int {
            if (p < at || p >= at + have || at < 0) {
                at = p
                raf.seek(p)
                have = raf.read(buf).coerceAtLeast(0)
                if (have == 0) return -1
            }
            return buf[(p - at).toInt()].toInt() and 0xFF
        }

        fun u16(p: Long) = u8(p) or (u8(p + 1) shl 8)
        fun u32(p: Long): Long = (u16(p).toLong() and 0xFFFF) or ((u16(p + 2).toLong() and 0xFFFF) shl 16)

        fun read(p: Long, into: ByteArray, len: Int): Int {
            raf.seek(p)
            var got = 0
            while (got < len) {
                val n = raf.read(into, got, len - got)
                if (n < 0) break
                got += n
            }
            return got
        }

        fun mark(p: Long): Int = if (p + 4 > size || u8(p) != 0x50 || u8(p + 1) != 0x4B) 0 else u16(p + 2)

        fun next(from: Long, vararg marks: Int): Long {
            var p = from
            while (p + 4 <= size) {
                if (u8(p) == 0x50 && u8(p + 1) == 0x4B && u16(p + 2) in marks) return p
                p++
            }
            return -1
        }
    }

    private fun inflate(s: Source, from: Long): Triple<ByteArray, Long, Boolean> {
        val inf = Inflater(true)
        val out = ByteArrayOutputStream(1 shl 15)
        val inp = ByteArray(1 shl 14)
        val buf = ByteArray(1 shl 15)
        var p = from
        var fine = false
        try {
            while (true) {
                if (inf.needsInput()) {
                    val n = s.read(p, inp, inp.size)
                    if (n <= 0) break
                    inf.setInput(inp, 0, n)
                    p += n
                }
                val n = inf.inflate(buf)
                out.write(buf, 0, n)
                if (inf.finished()) {
                    fine = true
                    break
                }
                if (out.size() > ENTRY_LIMIT || inf.needsDictionary()) break
                if (n == 0 && !inf.needsInput()) break
            }
        } catch (e: java.util.zip.DataFormatException) {
            fine = false
        }
        val used = from + inf.bytesRead
        inf.end()
        return Triple(out.toByteArray(), used, fine)
    }

    private fun scan(file: File, only: String? = null, use: (Piece) -> Unit) {
        RandomAccessFile(file, "r").use { raf ->
            val s = Source(raf)
            var p = s.next(0, 0x0403)
            while (p >= 0) {
                val flags = s.u16(p + 6)
                val method = s.u16(p + 8)
                val crc = s.u32(p + 14)
                val packed = s.u32(p + 18)
                val nameLen = s.u16(p + 26)
                val extra = s.u16(p + 28)
                val data = p + 30 + nameLen + extra
                if ((method != 0 && method != 8) || nameLen !in 1..600 || data > s.size || flags and 1 != 0) {
                    p = s.next(p + 4, 0x0403)
                    continue
                }
                val nb = ByteArray(nameLen)
                s.read(p + 30, nb, nameLen)
                val name = Encodings.text(nb).replace('\\', '/')
                if (name.any { it.code < 32 }) {
                    p = s.next(p + 4, 0x0403)
                    continue
                }
                if (name.endsWith("/") || (only != null && only != name)) {
                    p = s.next(if (packed > 0 && s.mark(data + packed) != 0) data + packed else p + 4, 0x0403)
                    continue
                }
                if (method == 8) {
                    val (bytes, end, fine) = inflate(s, data)
                    use(Piece(name, bytes, fine))
                    p = s.next(if (fine) end else p + 4, 0x0403)
                } else {
                    val known = packed > 0 && flags and 8 == 0
                    var end = if (known) data + packed else s.next(data, 0x0403, 0x0201, 0x0807).let { if (it < 0) s.size else it }
                    val cut = end > s.size
                    if (cut) end = s.size
                    val len = end - data
                    if (len in 0..ENTRY_LIMIT) {
                        val bytes = ByteArray(len.toInt())
                        s.read(data, bytes, bytes.size)
                        val fine = !cut && (!known || CRC32().apply { update(bytes) }.value == crc)
                        use(Piece(name, bytes, fine))
                    }
                    p = s.next(end, 0x0403)
                }
            }
        }
    }

    fun partial(file: File, name: String): ByteArray? = runCatching {
        var best: ByteArray? = null
        scan(file, name) { p -> if (p.data.size > (best?.size ?: 0)) best = p.data }
        best
    }.getOrNull()

    fun run(file: File, target: File): Boolean {
        val names = LinkedHashSet<String>()
        val held = HashMap<String, ByteArray>()
        var pages = 0
        val ok = runCatching {
            ZipOutputStream(target.outputStream().buffered()).use { zip ->
                fun put(name: String, data: ByteArray) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(data)
                    zip.closeEntry()
                }
                scan(file) { p ->
                    val e = ext(p.name)
                    if (p.name in names || (!p.whole && (e !in textExt || p.data.size < 16)) || p.name.startsWith("../") || p.name.startsWith("/")) return@scan
                    names += p.name
                    if (e == "opf" || p.name == "META-INF/container.xml") {
                        if (p.whole) held[p.name] = p.data
                        return@scan
                    }
                    if (e in pageExt) pages++
                    put(p.name, p.data)
                }
                val book = pages > 0 && names.none { it == "word/document.xml" || it == "content.xml" }
                if (book) {
                    val opf = held.keys.filter { ext(it) == "opf" }.maxByOrNull { held.getValue(it).size }
                    val path = opf ?: "rescue.opf"
                    val text = opf?.let { Encodings.markup(held.getValue(it)) }?.takeIf { it.contains("<") && it.contains("spine") && it.contains("itemref") }
                    put(path, (if (text != null) trim(text, path, names) else pack(names)).toByteArray(Charsets.UTF_8))
                    put("META-INF/container.xml", "<?xml version=\"1.0\"?><container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\"><rootfiles><rootfile full-path=\"${EpubBuilder.esc(path)}\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>".toByteArray(Charsets.UTF_8))
                    if ("mimetype" !in names) put("mimetype", "application/epub+zip".toByteArray())
                } else held.forEach { (n, d) -> put(n, d) }
            }
            names.isNotEmpty()
        }.getOrDefault(false)
        if (!ok) target.delete()
        return ok
    }

    private fun attr(tag: String, name: String) = Regex("\\s$name\\s*=\\s*[\"']([^\"']*)[\"']").find(tag)?.groupValues?.get(1)

    private fun trim(opf: String, path: String, names: Set<String>): String {
        val base = path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        val lost = HashSet<String>()
        val items = Regex("<(?:[\\w-]+:)?item\\s[^>]*?/?>").replace(opf) { m ->
            val href = attr(m.value, "href") ?: return@replace m.value
            val clean = Entities.unescape(runCatching { java.net.URLDecoder.decode(href.replace("+", "%2B"), "UTF-8") }.getOrDefault(href))
            val full = java.net.URI("x", "/$base$clean", null).normalize().path.trimStart('/')
            if (full in names || clean in names) m.value else {
                attr(m.value, "id")?.let { lost += it }
                ""
            }
        }
        if (lost.isEmpty()) return items
        return Regex("<(?:[\\w-]+:)?itemref\\s[^>]*?(?:/>|>\\s*</(?:[\\w-]+:)?itemref>)").replace(items) { m -> if (attr(m.value, "idref") in lost) "" else m.value }
    }

    private fun pack(names: Set<String>): String {
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\" unique-identifier=\"u\"><metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:identifier id=\"u\">rescue</dc:identifier></metadata><manifest>")
        val spine = StringBuilder()
        names.sortedBy { ComicConverter.naturalKey(it) }.forEachIndexed { i, n ->
            val type = when (ext(n)) {
                in pageExt -> "application/xhtml+xml"
                "css" -> "text/css"
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                "gif" -> "image/gif"
                "webp" -> "image/webp"
                "svg" -> "image/svg+xml"
                else -> return@forEachIndexed
            }
            val href = n.split('/').joinToString("/") { android.net.Uri.encode(it) }
            sb.append("<item id=\"r$i\" href=\"$href\" media-type=\"$type\"/>")
            if (ext(n) in pageExt && !Regex("(^|/)(nav|toc)\\.").containsMatchIn(n.lowercase())) spine.append("<itemref idref=\"r$i\"/>")
        }
        return sb.append("</manifest><spine>").append(spine).append("</spine></package>").toString()
    }

    fun intact(file: File): Boolean = runCatching {
        ZipFile(file).use { zip -> zip.entries().asSequence().filter { !it.isDirectory && ext(it.name) in textExt }.all { e -> zip.getInputStream(e).use { s -> val b = ByteArray(1 shl 15); while (s.read(b) >= 0) Unit; true } } }
    }.getOrDefault(false)
}
