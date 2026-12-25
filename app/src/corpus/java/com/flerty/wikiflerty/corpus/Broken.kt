package com.flerty.wikiflerty.corpus

import java.io.File
import java.util.zip.ZipFile
import kotlin.random.Random

object Broken {
    class Case(val name: String, val keeps: Boolean = false)

    private fun mutate(kind: Int, src: ByteArray, r: Random): Pair<String, ByteArray> = when (kind) {
        0 -> "empty" to ByteArray(0)
        1 -> "onebyte" to byteArrayOf(r.nextInt().toByte())
        2 -> "cut-tiny" to src.copyOf(minOf(src.size, 8 + r.nextInt(200)))
        3 -> "cut-half" to src.copyOf((src.size * (0.3 + r.nextDouble() * 0.4)).toInt())
        4 -> "cut-tail" to src.copyOf((src.size - 1 - r.nextInt(minOf(400, src.size / 2).coerceAtLeast(1))).coerceAtLeast(1))
        5 -> "bitflips" to src.copyOf().also { b -> repeat(1 + b.size / 3000) { val k = r.nextInt(b.size); b[k] = (b[k].toInt() xor (1 shl r.nextInt(8))).toByte() } }
        6 -> "zeroblock" to src.copyOf().also { b -> val a = r.nextInt(b.size); for (k in a until minOf(b.size, a + 64 + r.nextInt(3000))) b[k] = 0 }
        7 -> "noiseblock" to src.copyOf().also { b -> val a = r.nextInt(b.size); for (k in a until minOf(b.size, a + 64 + r.nextInt(3000))) b[k] = r.nextInt().toByte() }
        8 -> "junkhead" to ByteArray(1 + r.nextInt(600)).also { r.nextBytes(it) } + src
        9 -> "junktail" to src + ByteArray(1 + r.nextInt(3000)).also { r.nextBytes(it) }
        10 -> "random" to ByteArray(200 + r.nextInt(40_000)).also { r.nextBytes(it) }
        11 -> "zeros" to ByteArray(500 + r.nextInt(9000))
        12 -> "headonly" to src.copyOf(minOf(src.size, 64)) + ByteArray(r.nextInt(2000)).also { r.nextBytes(it) }
        13 -> "missing-middle" to (src.copyOf(src.size / 3) + src.copyOfRange(src.size * 2 / 3, src.size))
        14 -> "swapped" to (src.copyOfRange(src.size / 2, src.size) + src.copyOf(src.size / 2))
        15 -> "bytegap" to src.copyOf().let { b -> val k = r.nextInt(b.size); b.copyOf(k) + b.copyOfRange(minOf(b.size, k + 1 + r.nextInt(5)), b.size) }
        else -> "doubled" to src + src
    }

    const val GENERIC = 17

    fun generic(kind: Int, src: File, out: File, r: Random): String {
        val (n, b) = mutate(kind, src.readBytes(), r)
        out.writeBytes(b)
        return n
    }

    val zipped = setOf(Fmt.Epub, Fmt.Docx, Fmt.Odt, Fmt.Cbz, Fmt.Fb2Zip)

    val zipKinds = listOf("drop-one", "drop-xml", "empty-entries", "cut-entry", "traversal", "upper-names", "extra-junk", "bad-xml-entry", "no-text")

    fun rezip(kind: Int, src: File, out: File, r: Random): String {
        ZipFile(src).use { z ->
            val all = z.entries().asSequence().filter { !it.isDirectory }.map { it.name to z.getInputStream(it).use { s -> s.readBytes() } }.toList()
            ZipBox(out).use { o ->
                when (kind) {
                    0 -> { val k = r.nextInt(all.size); all.forEachIndexed { i, (n, b) -> if (i != k) o.put(n, b) } }
                    1 -> { val x = all.filter { it.first.endsWith("ml") || it.first.endsWith("opf") }; val k = if (x.isEmpty()) "" else x[r.nextInt(x.size)].first; all.forEach { (n, b) -> if (n != k) o.put(n, b) } }
                    2 -> all.forEach { (n, b) -> o.put(n, if (n != "mimetype" && r.nextInt(3) == 0) ByteArray(0) else b) }
                    3 -> { val k = r.nextInt(all.size); all.forEachIndexed { i, (n, b) -> o.put(n, if (i == k) b.copyOf(b.size / 2) else b) } }
                    4 -> { o.put("../../evil.txt", "x"); o.put("/abs/evil.xhtml", "<html/>"); all.forEach { (n, b) -> o.put(n, b) } }
                    5 -> all.forEach { (n, b) -> o.put(if (n == "mimetype" || n.startsWith("META-INF")) n else n.uppercase(), b) }
                    6 -> { all.forEach { (n, b) -> o.put(n, b) }; repeat(300) { o.put("junk/$it.bin", ByteArray(it)) } }
                    7 -> { val x = all.filter { it.first.endsWith("ml") && !it.first.startsWith("META") }; val k = if (x.isEmpty()) "" else x[r.nextInt(x.size)].first; all.forEach { (n, b) -> o.put(n, if (n == k) b.copyOf(b.size * 2 / 3) + "<<&&bad".toByteArray() else b) } }
                    else -> all.forEach { (n, b) -> if (!n.endsWith("html") && !n.endsWith("htm")) o.put(n, b) }
                }
            }
        }
        return "zip-" + zipKinds[kind]
    }

    class Text(val name: String, val keeps: Boolean, val edit: (String, Random) -> String)

    val markup = listOf(
        Text("entity-unknown", true) { s, _ -> after(s) { it.replaceFirst("z</", "z&nbsp;&foo;</") } },
        Text("amp-bare", true) { s, _ -> after(s) { it.replace(". ", ". R&D & co ").replace("! ", "! AT&T ") } },
        Text("lt-bare", true) { s, _ -> after(s) { it.replaceFirst(" z<", " 5 < 7 z<") } },
        Text("unclosed-p", true) { s, r -> dropSome(s, "</p>", r) },
        Text("unclosed-inline", true) { s, _ -> after(s) { it.replace("</b>", "").replace("</em>", "").replace("</strong>", "").replace("</emphasis>", "") } },
        Text("no-tail", true) { s, _ -> s.substringBeforeLast("</body>").substringBeforeLast("</html>") },
        Text("ctrl-chars", true) { s, _ -> after(s) { it.replace(". ", ".\u0001\u000b ").replaceFirst("z<", "\u0008z<") } },
        Text("crossed", true) { s, _ -> after(s) { it.replaceFirst("<p>", "<p><i><b>").replaceFirst("</p>", "</i></b></p>") } },
        Text("quote-attr", true) { s, _ -> after(s) { it.replaceFirst("<p>", "<p class=a id=b title=\"x>y\">") } },
        Text("dup-attr", true) { s, _ -> after(s) { it.replaceFirst("<p>", "<p class=\"a\" class=\"b\">") } },
        Text("space-head", true) { s, _ -> "\n\n   $s" },
        Text("deep", false) { s, _ -> after(s) { it.replaceFirst("<p>", "<div>".repeat(3000) + "<p>").replaceFirst("</p>", "</p>" + "</div>".repeat(3000)) } },
        Text("bomb", false) { s, _ -> s.replaceFirst("?>", "?><!DOCTYPE x [<!ENTITY a \"aaaaaaaaaa\">" + ('b'..'j').joinToString("") { c -> "<!ENTITY $c \"" + "&${c - 1};".repeat(10) + "\">" } + "]>").let { t -> after(t) { it.replaceFirst("<p>", "<p>&j;") } } },
        Text("wrong-encoding", false) { s, _ -> s.replaceFirst(Regex("(?i)encoding=\"[^\"]+\""), "encoding=\"x-unknown-99\"").replaceFirst(Regex("(?i)charset=[a-z0-9-]+"), "charset=x-unknown") },
    )

    private fun after(s: String, f: (String) -> String): String {
        val at = s.indexOf("<body").let { if (it < 0) 0 else it }
        return s.substring(0, at) + f(s.substring(at))
    }

    private fun dropSome(s: String, tag: String, r: Random): String {
        val parts = s.split(tag)
        val sb = StringBuilder(parts[0])
        for (i in 1 until parts.size) { if (r.nextInt(5) != 0) sb.append(tag); sb.append(parts[i]) }
        return sb.toString()
    }

    fun text(kind: Int, src: File, fmt: Fmt, out: File, r: Random): Text {
        val t = markup[kind]
        if (fmt == Fmt.Epub) ZipFile(src).use { z ->
            ZipBox(out).use { o ->
                z.entries().asSequence().filter { !it.isDirectory }.forEach { e ->
                    val b = z.getInputStream(e).use { it.readBytes() }
                    val page = Regex("(?i).*\\.(x?html?|xml)$").matches(e.name) && !e.name.startsWith("META") && !e.name.endsWith("nav.xhtml")
                    o.put(e.name, if (page) t.edit(String(b), r).toByteArray() else b)
                }
            }
        } else out.writeText(t.edit(src.readText(), r))
        return t
    }
}
