package com.flerty.wikiflerty.corpus

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import kotlin.random.Random

enum class Fmt(val ext: String) {
    Epub("epub"), Fb2("fb2"), Fb2Zip("fb2.zip"), Txt("txt"), Html("html"), Mht("mht"), Md("md"),
    Docx("docx"), Odt("odt"), Rtf("rtf"), Mobi("mobi"), Azw3("azw3"), Cbz("cbz"), Cbr("cbr"), Pdf("pdf")
}

class Span(val text: String, val style: Char = ' ')

sealed class Piece {
    class Para(val spans: List<Span>, val kind: Char = 'p', val note: Int = 0) : Piece() {
        val text: String get() = spans.joinToString("") { it.text }
    }
    class Sub(val text: String) : Piece()
    class Table(val rows: List<List<String>>) : Piece()
    class Pic(val index: Int) : Piece()
}

class Chapter(val title: String, val pieces: List<Piece>)

class Pic(val name: String, val mime: String, private val make: () -> ByteArray) {
    constructor(name: String, mime: String, data: ByteArray) : this(name, mime, { data })

    val bytes: ByteArray get() = make()
}

class Plan(
    val title: String,
    val authors: List<String>,
    val lang: String,
    val chapters: List<Chapter>,
    val notes: List<String>,
    val pics: List<Pic>,
    val cover: Pic?,
    val series: String?,
    val seriesNo: Int,
    val about: String?,
    val traits: Set<String>,
    val seed: Int,
) {
    var simple = false

    val rnd: Random get() = Random(seed * 7919 + 17)

    fun probes(): List<String> {
        val out = ArrayList<String>()
        chapters.forEach { c ->
            if (c.title.isNotEmpty()) out += c.title
            c.pieces.forEach { p ->
                when (p) {
                    is Piece.Para -> out += p.text
                    is Piece.Sub -> out += p.text
                    is Piece.Table -> p.rows.forEach { r -> out += r }
                    is Piece.Pic -> Unit
                }
            }
        }
        return out
    }
}

object Words {
    val sets = linkedMapOf(
        "ru" to "дом ветер книга снег дорога утро вечер голос окно река город письмо человек время память тишина свет поезд старый долгий медленно никогда однажды вспомнил сказала вошёл ёлка объём подъезд съёмка мышь",
        "en" to "house wind book snow road morning evening voice window river city letter people time memory silence light train ancient slowly never once remembered said entered through although beautiful",
        "uk" to "будинок вітер книга сніг дорога ранок вечір голос вікно річка місто лист людина час пам'ять тиша світло потяг старий довгий повільно ніколи якось згадав їжак ґанок щастя",
        "be" to "дом вецер кніга снег дарога раніца вечар голас акно рака горад ліст чалавек час памяць цішыня святло цягнік стары доўгі ўчора",
        "de" to "Haus Wind Buch Schnee Straße Morgen Abend Stimme Fenster Fluss Stadt Brief Mensch Zeit Gedächtnis Stille Licht Zug größer schön fühlen Mädchen",
        "fr" to "maison vent livre neige route matin soir voix fenêtre rivière ville lettre homme temps mémoire silence lumière cœur élève où ça garçon naïve",
        "es" to "casa viento libro nieve camino mañana tarde voz ventana río ciudad carta hombre tiempo memoria silencio luz corazón niño año también",
        "pl" to "dom wiatr książka śnieg droga poranek wieczór głos okno rzeka miasto list człowiek czas pamięć cisza światło żółty źródło łąka ćma",
        "cs" to "dům vítr kniha sníh cesta ráno večer hlas okno řeka město dopis člověk čas paměť ticho světlo kůň žluťoučký příliš",
        "tr" to "ev rüzgar kitap kar yol sabah akşam ses pencere nehir şehir mektup insan zaman hafıza sessizlik ışık ağaç çiçek İstanbul",
        "el" to "σπίτι άνεμος βιβλίο χιόνι δρόμος πρωί βράδυ φωνή παράθυρο ποτάμι πόλη γράμμα άνθρωπος χρόνος μνήμη σιωπή φως",
        "ka" to "სახლი ქარი წიგნი თოვლი გზა დილა საღამო ხმა ფანჯარა მდინარე ქალაქი წერილი ადამიანი დრო",
        "hy" to "տուն քամի գիրք ձյուն ճանապարհ առավոտ երեկո ձայն պատուհան գետ քաղաք նամակ մարդ ժամանակ",
        "kk" to "үй жел кітап қар жол таң кеш дауыс терезе өзен қала хат адам уақыт жады тыныштық жарық ғасыр әлем",
        "zh" to "房子 风 书 雪 道路 早晨 晚上 声音 窗户 河流 城市 信件 人们 时间 记忆 沉默 光明 火车",
        "ja" to "家 風 本 雪 道 朝 夕方 声 窓 川 街 手紙 人間 時間 記憶 静けさ 光 列車 ゆっくり カタカナ",
        "ko" to "집 바람 책 눈 길 아침 저녁 목소리 창문 강 도시 편지 사람 시간 기억 침묵 빛 기차",
        "ar" to "بيت ريح كتاب ثلج طريق صباح مساء صوت نافذة نهر مدينة رسالة إنسان وقت ذاكرة صمت ضوء",
        "he" to "בית רוח ספר שלג דרך בוקר ערב קול חלון נהר עיר מכתב אדם זמן זיכרון שקט אור",
        "hi" to "घर हवा किताब बर्फ रास्ता सुबह शाम आवाज़ खिड़की नदी शहर पत्र मनुष्य समय स्मृति",
        "vi" to "nhà gió sách tuyết đường buổi sáng tối giọng cửa sổ sông thành phố thư người thời gian ký ức",
        "th" to "บ้าน ลม หนังสือ หิมะ ถนน เช้า เย็น เสียง หน้าต่าง แม่น้ำ เมือง จดหมาย",
    ).mapValues { it.value.split(' ') }

    private val chapterWord = mapOf("ru" to "Глава", "en" to "Chapter", "uk" to "Розділ", "be" to "Раздзел", "de" to "Kapitel", "fr" to "Chapitre", "es" to "Capítulo", "pl" to "Rozdział", "cs" to "Kapitola", "tr" to "Bölüm", "el" to "Κεφάλαιο", "zh" to "章节", "ja" to "章", "ko" to "장", "ar" to "فصل", "he" to "פרק")

    fun chapter(lang: String) = chapterWord[lang] ?: "Chapter"

    fun phrase(r: Random, lang: String, n: Int): String {
        val w = sets.getValue(lang)
        val sb = StringBuilder()
        repeat(n) { i ->
            if (i > 0) sb.append(' ')
            sb.append(w[r.nextInt(w.size)])
        }
        return sb.toString()
    }

    fun sentence(r: Random, lang: String, n: Int): String {
        val s = phrase(r, lang, n)
        val end = when (r.nextInt(12)) { 0 -> "!"; 1 -> "?"; 2 -> "…"; else -> "." }
        return s.replaceFirstChar { it.uppercaseChar() }.let { if (n > 6) it.replaceFirst(' ', ',').replaceFirst(",", ", ") else it } + end
    }
}

object Images {
    private fun chunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val n = data.size
        out.write(byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte()))
        val t = type.toByteArray(Charsets.US_ASCII)
        out.write(t)
        out.write(data)
        val c = CRC32().apply { update(t); update(data) }.value.toInt()
        out.write(byteArrayOf((c ushr 24).toByte(), (c ushr 16).toByte(), (c ushr 8).toByte(), c.toByte()))
    }

    fun png(r: Random, w: Int, h: Int, noise: Boolean): ByteArray {
        val raw = ByteArray((w * 3 + 1) * h)
        val a = r.nextInt()
        val b = r.nextInt()
        var p = 0
        for (y in 0 until h) {
            raw[p++] = 0
            for (x in 0 until w) {
                if (noise) {
                    val v = r.nextInt()
                    raw[p++] = v.toByte()
                    raw[p++] = (v ushr 8).toByte()
                    raw[p++] = (v ushr 16).toByte()
                } else {
                    raw[p++] = (a + x * 255 / w).toByte()
                    raw[p++] = (b + y * 255 / h).toByte()
                    raw[p++] = (a ushr 8).toByte()
                }
            }
        }
        val def = Deflater(if (noise) 0 else 6)
        def.setInput(raw)
        def.finish()
        val z = ByteArrayOutputStream()
        val buf = ByteArray(65536)
        while (!def.finished()) z.write(buf, 0, def.deflate(buf))
        def.end()
        val out = ByteArrayOutputStream(z.size() + 100)
        out.write(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10))
        val ihdr = byteArrayOf((w ushr 24).toByte(), (w ushr 16).toByte(), (w ushr 8).toByte(), w.toByte(), (h ushr 24).toByte(), (h ushr 16).toByte(), (h ushr 8).toByte(), h.toByte(), 8, 2, 0, 0, 0)
        chunk(out, "IHDR", ihdr)
        chunk(out, "IDAT", z.toByteArray())
        chunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    fun gif(r: Random): ByteArray = byteArrayOf(
        71, 73, 70, 56, 57, 97, 1, 0, 1, 0, -128, 0, 0, r.nextInt().toByte(), r.nextInt().toByte(), r.nextInt().toByte(), 0, 0, 0,
        44, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 68, 1, 0, 59,
    )

    fun side(bytes: Int): Int = Math.sqrt(bytes / 3.0).toInt().coerceAtLeast(2)
}

class Shape(
    val name: String,
    val chapters: IntRange,
    val paras: IntRange,
    val words: IntRange,
    val pics: IntRange = 0..0,
    val picBytes: Int = 0,
    val titled: Boolean = true,
)

object Shapes {
    val all = listOf(
        Shape("tiny", 1..1, 1..2, 4..12),
        Shape("short", 1..4, 2..8, 5..40),
        Shape("plain", 4..14, 6..30, 8..70),
        Shape("novel", 12..36, 20..60, 20..90),
        Shape("chapters", 150..420, 1..3, 4..18),
        Shape("flat", 1..1, 60..500, 10..60, titled = false),
        Shape("longpara", 1..3, 1..3, 2500..14000),
        Shape("pictures", 3..10, 4..12, 8..40, pics = 4..24, picBytes = 9_000),
        Shape("rich", 4..12, 8..26, 6..50, pics = 0..4, picBytes = 5_000),
        Shape("onechapter", 1..1, 200..900, 10..50),
    )
    val heavy = listOf(
        Shape("text1m", 20..40, 90..140, 40..90),
        Shape("text5m", 40..60, 300..400, 60..90),
        Shape("many", 2500..3200, 1..2, 6..20),
        Shape("monster", 1..1, 2..2, 90_000..120_000),
    )
}

object Planner {
    private val specials = listOf(
        "A & B < C > D \"E\" 'F'", "кавычки «ёлочки» и „лапки“ — тире, минус − и дефис-слово", "№ § © ® ™ € £ ¥ ° ± × ÷ ≈ ≠ ≤ ≥ ∞ √",
        "½ ¼ ¾ x² H₂O α β γ Δ Ω", "emoji 😀 🚀 👨‍👩‍👧 🇷🇺 конец", "e\u0301 и\u0306 a\u0308 комбинированные", "{скобки} [квадратные] (круглые) \\обратная\\ /прямая/",
        "http://example.com/a?b=1&c=2#d", "50% 100$ #тег @имя ^степень^ ~волна~", "𝒜𝓁𝓅𝒽𝒶 𠀀𠀁", "a_b_c и * звёздочка", "&amp; &lt; литералами",
    )

    fun make(fmt: Fmt, i: Int, shape: Shape, seed: Int): Plan {
        val r = Random(seed)
        val langs = Words.sets.keys.toList()
        val lang = when {
            i % 3 == 0 -> "ru"
            i % 3 == 1 && i % 2 == 0 -> "en"
            else -> langs[r.nextInt(langs.size)]
        }
        val traits = linkedSetOf(shape.name, "lang-$lang")
        val id = Integer.toString(seed and 0xFFFFF, 36)
        val title = Words.phrase(r, lang, 1 + r.nextInt(5)).replaceFirstChar { it.uppercaseChar() } + " $id"
        val authors = List(if (r.nextInt(9) == 0) 0 else 1 + (if (r.nextInt(5) == 0) 1 + r.nextInt(2) else 0)) { Words.phrase(r, lang, 2).split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercaseChar() } } + if (it > 0) " ${it + 1}" else "" }.distinct()
        val rich = shape.name == "rich" || r.nextInt(4) == 0
        val noteEvery = if (rich && r.nextBoolean()) 3 + r.nextInt(6) else 0
        val tables = rich && r.nextInt(2) == 0
        val lists = rich && r.nextInt(2) == 0
        val quotes = rich && r.nextInt(2) == 0
        val subs = rich && r.nextInt(2) == 0
        val special = rich || r.nextInt(3) == 0
        if (noteEvery > 0) traits += "notes"
        if (tables) traits += "tables"
        if (lists) traits += "lists"
        if (quotes) traits += "quotes"
        if (subs) traits += "subheads"
        if (special) traits += "special"
        val nPics = r.nextInt(shape.pics.first, shape.pics.last + 1)
        val pics = List(nPics) { k ->
            if (k % 7 == 6 && shape.name != "big") Pic("pic${k + 1}.gif", "image/gif", Images.gif(r)) else {
                val side = Images.side((shape.picBytes * (0.5 + r.nextDouble())).toInt())
                val key = r.nextInt()
                if (shape.name == "big") Pic("pic${k + 1}.png", "image/png") { Images.png(Random(key), side, side, true) } else Pic("pic${k + 1}.png", "image/png", Images.png(r, side, side, k % 2 == 0))
            }
        }
        if (nPics > 0) traits += "images"
        val cover = if (r.nextInt(3) != 0) Pic("cover.png", "image/png", Images.png(r, 60, 90, false)) else null
        val notes = ArrayList<String>()
        val nCh = r.nextInt(shape.chapters.first, shape.chapters.last + 1)
        var picAt = 0
        val numbered = r.nextInt(3) != 0
        val chapters = List(nCh) { c ->
            val cm = Integer.toString(c, 36)
            val head = if (!shape.titled) "" else if (numbered) "${Words.chapter(lang)} ${c + 1}. ${Words.phrase(r, lang, 1 + r.nextInt(3))} t${cm}t" else "${Words.phrase(r, lang, 1 + r.nextInt(4)).replaceFirstChar { it.uppercaseChar() }} t${cm}t"
            val nP = r.nextInt(shape.paras.first, shape.paras.last + 1)
            val pieces = ArrayList<Piece>()
            for (p in 0 until nP) {
                val mark = "x${cm}q${Integer.toString(p, 36)}x"
                val total = r.nextInt(shape.words.first, shape.words.last + 1)
                val sb = StringBuilder()
                var left = total
                while (left > 0) {
                    val n = minOf(left, 3 + r.nextInt(14))
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(Words.sentence(r, lang, n))
                    left -= n
                }
                val body = sb.toString()
                val sp = if (special && r.nextInt(4) == 0) " " + specials[r.nextInt(specials.size)] else ""
                val kind = when {
                    lists && r.nextInt(8) == 0 -> 'l'
                    quotes && r.nextInt(9) == 0 -> 'q'
                    else -> 'p'
                }
                val spans = ArrayList<Span>()
                spans += Span("$mark ")
                if (body.length in 21..4000 && r.nextInt(3) == 0) {
                    val a = body.indexOf(' ', body.length / 3).let { if (it < 0) body.length else it }
                    val b = body.indexOf(' ', minOf(body.length - 1, a + 8)).let { if (it < 0) body.length else it }
                    spans += Span(body.substring(0, a))
                    if (b > a) {
                        val lead = body.substring(a, b)
                        spans += Span(lead.takeWhile { it == ' ' })
                        spans += Span(lead.trimStart(), "bius"[r.nextInt(4)])
                    }
                    if (b < body.length) spans += Span(body.substring(b))
                } else spans += Span(body)
                if (sp.isNotEmpty()) spans += Span(sp)
                spans += Span(" z")
                var note = 0
                if (noteEvery > 0 && kind == 'p' && p % noteEvery == noteEvery - 1 && notes.size < 300) {
                    notes += "n${Integer.toString(notes.size, 36)}n " + Words.sentence(r, lang, 4 + r.nextInt(12))
                    note = notes.size
                }
                pieces += Piece.Para(spans.filter { it.text.isNotEmpty() }, kind, note)
                if (subs && r.nextInt(12) == 0 && p < nP - 1) pieces += Piece.Sub("s${mark} " + Words.phrase(r, lang, 1 + r.nextInt(3)))
                if (tables && r.nextInt(14) == 0) {
                    val cols = 2 + r.nextInt(4)
                    pieces += Piece.Table(List(2 + r.nextInt(5)) { y -> List(cols) { x -> "c${mark}${y}_$x " + Words.phrase(r, lang, 1 + r.nextInt(3)) } })
                }
                if (picAt < nPics && (r.nextInt(3) == 0 || (c == nCh - 1 && p == nP - 1))) {
                    do pieces += Piece.Pic(picAt++) while (picAt < nPics && c == nCh - 1 && p == nP - 1)
                }
            }
            Chapter(head, pieces)
        }
        val series = if (r.nextInt(5) == 0) "Серия " + Words.phrase(r, lang, 1) else null
        val about = if (r.nextInt(2) == 0) Words.sentence(r, lang, 10) + " & <b>" + id else null
        return Plan(title, authors, lang, chapters, notes, pics, cover, series, 1 + r.nextInt(9), about, traits, seed)
    }
}
