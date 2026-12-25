package com.flerty.wikiflerty.corpus

import java.io.File
import java.io.OutputStream
import java.util.zip.CRC32
import kotlin.random.Random

object ComicWriter {
    private fun names(plan: Plan): List<String> {
        val r = plan.rnd
        val mode = r.nextInt(5)
        return plan.pics.mapIndexed { k, p ->
            val ext = p.name.substringAfterLast('.')
            when (mode) {
                0 -> "%03d.$ext".format(k + 1)
                1 -> "page${k + 1}.$ext"
                2 -> "Comic ${plan.seed}/%04d.$ext".format(k + 1)
                3 -> "ch${k / 10 + 1}/p${k % 10 + 1}.${ext.uppercase()}"
                else -> "scan_${k + 1}_v1.$ext"
            }
        }
    }

    private fun info(plan: Plan) = "<?xml version=\"1.0\" encoding=\"utf-8\"?><ComicInfo><Title>${xml(plan.title)}</Title><Writer>${xml(plan.authors.joinToString(", "))}</Writer><LanguageISO>${plan.lang}</LanguageISO></ComicInfo>"

    fun hasInfo(plan: Plan) = plan.seed.mod(2) == 0

    fun cbz(plan: Plan, file: File) = ZipBox(file).use { z ->
        val n = names(plan)
        val order = plan.pics.indices.shuffled(plan.rnd)
        order.forEach { k -> if (k % 2 == 0) z.store(n[k], plan.pics[k].bytes) else z.put(n[k], plan.pics[k].bytes) }
        if (hasInfo(plan)) z.put("ComicInfo.xml", info(plan))
        if (plan.seed.mod(7) == 0) z.put("Thumbs.db", ByteArray(64))
    }

    private fun le(v: Long, n: Int) = ByteArray(n) { (v ushr (it * 8)).toByte() }

    private fun block(out: OutputStream, body: ByteArray) {
        val crc = CRC32().apply { update(body) }.value and 0xFFFF
        out.write(le(crc, 2))
        out.write(body)
    }

    fun rar(out: OutputStream, files: Sequence<Pair<String, ByteArray>>) {
        out.write(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 7, 0))
        block(out, byteArrayOf(0x73) + le(0, 2) + le(13, 2) + ByteArray(6))
        files.forEach { (name, data) ->
            val nb = name.replace('/', '\\').toByteArray(Charsets.US_ASCII)
            val crc = CRC32().apply { update(data) }.value
            block(out, byteArrayOf(0x74) + le(0x8000, 2) + le(32L + nb.size, 2) + le(data.size.toLong(), 4) + le(data.size.toLong(), 4) + byteArrayOf(2) + le(crc, 4) + le(0x58210000, 4) + byteArrayOf(20, 0x30) + le(nb.size.toLong(), 2) + le(0x20, 4) + nb)
            out.write(data)
        }
        block(out, byteArrayOf(0x7B) + le(0x4000, 2) + le(7, 2))
    }

    fun cbr(plan: Plan, file: File) = file.outputStream().buffered().use { o ->
        val n = names(plan)
        val files = plan.pics.indices.shuffled(plan.rnd).map { n[it] to plan.pics[it].bytes } + (if (hasInfo(plan)) listOf("ComicInfo.xml" to info(plan).toByteArray()) else emptyList())
        rar(o, files.asSequence())
    }

    fun plan(i: Int, seed: Int, pages: IntRange, bytes: Int): Plan {
        val r = Random(seed)
        val langs = Words.sets.keys.toList()
        val lang = langs[r.nextInt(langs.size)]
        val n = r.nextInt(pages.first, pages.last + 1)
        val pics = List(n) { k ->
            if (k % 17 == 16) Pic("p$k.gif", "image/gif", Images.gif(r)) else {
                val side = Images.side((bytes * (0.4 + r.nextDouble() * 1.2)).toInt())
                if (bytes > 1_000_000) { val key = r.nextInt(); Pic("p$k.png", "image/png") { Images.png(Random(key), side, side, true) } } else Pic("p$k.png", "image/png", Images.png(r, side, side + r.nextInt(side), r.nextInt(3) == 0))
            }
        }
        return Plan(Words.phrase(r, lang, 2) + " " + Integer.toString(seed and 0xFFFFF, 36), listOf(Words.phrase(r, lang, 2)), lang, emptyList(), emptyList(), pics, null, null, 0, null, setOf("comic", "pages-$n"), seed)
    }
}
