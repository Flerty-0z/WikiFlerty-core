package com.flerty.wikiflerty.smooth

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Note
import com.flerty.wikiflerty.data.NoteColors
import com.flerty.wikiflerty.ui.MainActivity
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = App::class, qualifiers = "ru-w411dp-h891dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class SmoothTest {
    private val out = File(System.getProperty("lab.out") ?: "/tmp/smooth").apply { mkdirs() }
    private val scene = System.getProperty("lab.scene") ?: "library"
    private val sceneName = mapOf("library" to "Полка", "notes" to "Заметки", "dict" to "Словарь", "stats" to "Итоги", "settings" to "<Настройки>")[scene] ?: scene
    private val depthMax = (System.getProperty("lab.depth") ?: "3").toInt()
    private val clicksMax = (System.getProperty("lab.max") ?: "400").toInt()
    private lateinit var stage: Stage
    private lateinit var app: App
    private lateinit var log: File
    private var clicks = 0
    private val seen = HashSet<String>()
    private val avoid = listOf("Удалить", "Стереть", "Очистить", "Сбросить", "Поделиться", "Отправить", "Сменить иконку", "English", "Выключить автоимпорт", "Анимации", "Режим E-Ink", "Aa", "Включить", "Убрать", "Политика", "Поддержать", "Оценить WikiFlerty")

    private val nav = setOf("Полка", "Заметки", "Словарь", "Итоги", "<Полка>", "<Заметки>", "<Словарь>", "<Итоги>", "<Настройки>")

    private fun note(o: JSONObject) = log.appendText(o.toString() + "\n")

    private fun wait(done: () -> Boolean, ms: Long = 20_000) {
        val end = System.currentTimeMillis() + ms
        while (!done() && System.currentTimeMillis() < end) stage.real(20)
    }

    private fun launch(block: suspend () -> Unit) {
        val job = CoroutineScope(Dispatchers.IO).launch { block() }
        wait({ job.isCompleted }, 60_000)
    }

    private fun boot() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16))
        app = RuntimeEnvironment.getApplication() as App
        Class.forName("com.flerty.wikiflerty.system.WebWarm").getDeclaredField("done").apply { isAccessible = true }.set(null, true)
        app.getSharedPreferences("tips", 0).edit().putBoolean("tour", true).putBoolean("reader_coach", true).putInt("seen_version", 1).putInt("seen_release", 999999).commit()
        com.flerty.wikiflerty.studio.Gallery.watch(app)
        val c = Robolectric.buildActivity(MainActivity::class.java).setup()
        stage = Stage(c.get())
        stage.real(600)
        launch { seed() }
        stage.real(1500)
        com.flerty.wikiflerty.ui.Staged.ready = true
    }

    private suspend fun seed() {
        val words = "метель дорога капитан письмо вечер окно свеча сосед лошадь снег деревня голос память утро крепость".split(' ')
        val dir = File(app.cacheDir, "seed").apply { mkdirs() }
        repeat(14) { i ->
            val b = Bitmap.createBitmap(240, 360, Bitmap.Config.ARGB_8888)
            Canvas(b).drawColor(android.graphics.Color.HSVToColor(floatArrayOf(i * 25f, 0.5f, 0.5f)))
            val f = File(dir, "$i.jpg")
            f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            val book = app.library.addPaper("${words[i].replaceFirstChar { it.uppercase() }} и ${words[(i * 7 + 3) % 15]}", "Автор ${i % 5}", 200 + i * 10, Uri.fromFile(f))
            if (i % 2 == 0) app.library.setTags(book.id, listOf("тег ${i % 4}", "классика"))
            if (i % 3 == 0) app.library.addToSeries(book.id, "Серия ${i % 2}", (i / 3 + 1).toDouble())
            if (i % 4 == 1) app.library.setPaperPage(book.id, 40 + i)
        }
        val fb = File(dir, "Книга.fb2")
        fb.writeText("<?xml version=\"1.0\" encoding=\"utf-8\"?><FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\"><description><title-info><genre>prose</genre><author><first-name>Иван</first-name><last-name>Проба</last-name></author><book-title>Электронная</book-title><annotation><p>${words.joinToString(" ").repeat(6)}</p></annotation><lang>ru</lang></title-info></description><body>" + (1..6).joinToString("") { "<section><title><p>Глава $it</p></title>" + "<p>${words.joinToString(" ").repeat(20)}</p>".repeat(10) + "</section>" } + "</body></FictionBook>")
        app.library.import(Uri.fromFile(fb))
        val books = app.library.books.value
        val now = System.currentTimeMillis()
        val locator = """{"href":"c1.xhtml","type":"application/xhtml+xml","locations":{"totalProgression":0.3}}"""
        app.notes.replaceAll((0 until 16).map { i -> Note("n$i", books[i % books.size].id, locator, (0 until 30).joinToString(" ") { k -> words[(i + k) % 15] }, if (i % 2 == 0) "мысль $i ${words.joinToString(" ")}" else "", NoteColors.presets[i % 6].second, "Глава $i", i / 20.0, now - i * 3_600_000L, now - i * 3_600_000L) })
        val today = LocalDate.now()
        repeat(60) { d -> books.drop(d % 9).take(2).forEach { b -> app.stats.addManual(today.minusDays(d.toLong()), b.statsKey, 900_000L + d * 1000L, 12) } }
        repeat(14) { i -> app.dictionary.add("${words[i]}$i", "Значение **слова** номер $i, подробное пояснение для словаря.", "Пример со словом.", books[i % books.size].id, books[i % books.size].title, null) }
    }

    private class Target(val key: String, val label: String, val root: Int, val node: SemanticsNode, val view: View)

    private fun targets(): List<Target> {
        val top = stage.roots().lastOrNull() ?: return emptyList()
        val res = ArrayList<Target>()
        val count = HashMap<String, Int>()
        fun walk(n: SemanticsNode) {
            if (n.config.contains(SemanticsActions.OnClick) && n.config.getOrNull(SemanticsProperties.Disabled) == null) {
                val l = stage.deepLabel(n).ifEmpty { "·" }.replace(Regex("\\d+"), "#")
                val i = count.merge(l, 1, Int::plus)!!
                res += Target("$l@$i", stage.deepLabel(n), System.identityHashCode(top), n, top.view)
            }
            n.children.forEach(::walk)
        }
        walk(top.semanticsOwner.unmergedRootSemanticsNode)
        return res
    }

    private fun bring(t: Target): Boolean {
        var p: SemanticsNode? = t.node.parent
        val b0 = t.node.layoutInfo.coordinates.positionInRoot()
        val h = t.node.size.height
        while (p != null) {
            val action = p.config.getOrNull(SemanticsActions.ScrollBy)?.action
            if (action != null) {
                val view = p.boundsInRoot
                val vertical = p.config.contains(SemanticsProperties.VerticalScrollAxisRange)
                if (vertical) {
                    val cy = b0.y + h / 2f
                    if (cy < view.top + 80 || cy > view.bottom - 160) {
                        action(0f, cy - view.center.y)
                        stage.run(700)
                    }
                } else {
                    val cx = b0.x + t.node.size.width / 2f
                    if (cx < view.left + 20 || cx > view.right - 20) {
                        action(cx - view.center.x, 0f)
                        stage.run(700)
                    }
                }
            }
            p = p.parent
        }
        val r = t.node.boundsInRoot
        return r.width > 8 && r.height > 8
    }

    private fun press(t: Target, hold: Int = 3): Trace {
        val tr = Trace(stage)
        stage.touchMode()
        tr.snap()
        stage.frame(); tr.snap()
        val r = t.node.boundsInRoot
        val loc = IntArray(2).also { t.view.getLocationInWindow(it) }
        val root = t.view.rootView
        val x = loc[0] + r.center.x
        val y = loc[1] + r.center.y
        val d = stage.down(root, x, y)
        repeat(hold) { stage.frame(); tr.snap() }
        stage.up(root, d, x, y)
        return tr
    }

    private fun report(path: List<String>, what: String, kind: String, tr: Trace) {
        val j = tr.jolts()
        note(JSONObject().put("path", path.joinToString(" > ")).put("on", what).put("kind", kind).put("frames", tr.shots.size).put("jolts", JSONArray(j.take(12).map { JSONObject().put("kind", it.kind).put("frame", it.frame).put("px", Math.round(it.px * 10) / 10.0).put("n", it.count).put("label", it.label).put("d", it.detail) })))
    }

    private fun goto(path: List<String>): Boolean {
        repeat(8) {
            if (stage.roots().size <= 1 && targets().none { it.label == "<Назад>" }) return@repeat
            stage.back()
            stage.run(700)
        }
        if (path.isEmpty()) targets().firstOrNull { it.label == "Полка" }?.let { press(it); stage.run(900) }
        for (k in path) {
            if (k.startsWith("#")) { restore?.invoke(); continue }
            val t = targets().firstOrNull { it.key == k } ?: run {
                scrollFind(k) ?: return false
            }
            bring(t)
            press(targets().firstOrNull { it.key == k } ?: t)
            stage.real(120)
            stage.run(1100)
        }
        return true
    }

    private fun scrollFind(k: String): Target? {
        repeat(12) {
            if (!page(0.6f)) return null
            targets().firstOrNull { it.key == k }?.let { return it }
        }
        return null
    }

    private fun home() = targets().any { it.label == "Библиотека" }

    private fun page(part: Float): Boolean {
        val top = stage.roots().lastOrNull() ?: return false
        var best: SemanticsNode? = null
        fun walk(n: SemanticsNode) {
            val r = n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
            if (r != null && n.config.contains(SemanticsActions.ScrollBy) && n.boundsInRoot.height > (best?.boundsInRoot?.height ?: 0f)) best = n
            n.children.forEach(::walk)
        }
        walk(top.semanticsOwner.unmergedRootSemanticsNode)
        val s = best ?: return false
        val range = s.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) ?: return false
        if (range.value() >= range.maxValue() - 1f) return false
        s.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, s.boundsInRoot.height * part)
        stage.run(700)
        return true
    }

    private fun words(): Set<String> {
        val top = stage.roots().lastOrNull() ?: return emptySet()
        val res = LinkedHashSet<String>()
        fun walk(n: SemanticsNode) {
            stage.label(n).let { if (it.isNotEmpty()) res += it }
            n.children.forEach(::walk)
        }
        walk(top.semanticsOwner.unmergedRootSemanticsNode)
        return res
    }

    private fun title(w: Set<String>, old: Set<String> = emptySet()) = stage.roots().size.toString() + ":" + (w.firstOrNull { it !in old && it.any { c -> c.isLetter() } && !it.startsWith("<") && it !in nav } ?: w.firstOrNull().orEmpty())

    private class Place(val roots: Int, val words: Set<String>)

    private fun place() = Place(stage.roots().size, words().filter { w -> w !in nav && w.any { it.isLetter() } }.toSet())

    private fun same(a: Place, b: Place): Boolean {
        if (a.roots != b.roots) return false
        val more = b.words.count { it !in a.words }
        val less = a.words.count { it !in b.words }
        return more < maxOf(4f, b.words.size * 0.3f) && less < maxOf(4f, a.words.size * 0.3f)
    }

    private fun covered(t: Target): Boolean {
        val c = t.node.boundsInRoot.center
        val top = stage.roots().lastOrNull() ?: return true
        var last: SemanticsNode? = null
        fun walk(n: SemanticsNode) {
            if (n.config.contains(SemanticsActions.OnClick) && n.boundsInRoot.contains(c)) last = n
            n.children.forEach(::walk)
        }
        walk(top.semanticsOwner.unmergedRootSemanticsNode)
        return last?.id != t.node.id
    }

    private fun settle() {
        stage.real(50)
        stage.run(720)
    }

    private fun explore(path: List<String>, depth: Int, id: String = "") {
        val name = id.ifEmpty { title(words()) }
        val done = HashSet<String>()
        note(JSONObject().put("screen", path.joinToString(" > ")).put("sign", name).put("targets", targets().size))
        var pages = 0
        while (clicks < clicksMax) {
            val next = targets().firstOrNull { t -> t.key !in done && "$name#${t.key}" !in seen }
            if (next == null) {
                if (pages++ > 14 || !page(0.6f)) break
                continue
            }
            done += next.key
            seen += "$name#${next.key}"
            if (avoid.any { next.label.contains(it) } || next.label in nav) continue
            if (done.count { it.substringBefore('@') == next.key.substringBefore('@') } > 3) continue
            if (!bring(next)) continue
            settle()
            val live = targets().firstOrNull { it.key == next.key } ?: continue
            if (covered(live)) continue
            clicks++
            val before = place()
            val size = stage.shot().size
            val tr = try { press(live).also { it.record(110) } } catch (e: Throwable) {
                note(JSONObject().put("path", path.joinToString(" > ")).put("on", next.label).put("crash", e.toString() + " " + e.stackTrace.take(6).joinToString(" < ")))
                throw e
            }
            settle()
            report(path, next.label, "tap", tr)
            val now = place()
            if (!same(before, now)) {
                val id = title(words(), before.words)
                if (now.roots >= before.roots && depth < depthMax && "@$id" !in seen) {
                    seen += "@$id"
                    explore(path + next.key, depth + 1, id)
                    settle()
                }
                if (!same(before, place())) {
                    if (stage.roots().size >= before.roots) {
                        val b = Trace(stage)
                        b.snap(); stage.frame(); b.snap()
                        stage.back()
                        b.record(110)
                        report(path + next.key, "Назад", "back", b)
                        settle()
                    }
                    if (!same(before, place()) && !goto(path)) {
                        note(JSONObject().put("lost", path.joinToString(" > ")).put("now", title(words())))
                        return
                    }
                }
            } else {
                val again = targets().firstOrNull { it.key == next.key }
                if (again != null && size != stage.shot().size && bring(again)) {
                    settle()
                    val t2 = press(targets().firstOrNull { it.key == next.key } ?: again).also { it.record(110) }
                    report(path, next.label, "tap-again", t2)
                    settle()
                    if (!same(before, place()) && !goto(path)) return
                }
            }
        }
    }

    private fun walkNav() {
        val names = nav.filter { n -> targets().any { it.label == n } }
        println("NAV $names")
        var last = ""
        for (a in names) for (b in names) if (a != b) {
            targets().firstOrNull { it.label == a }?.let { press(it).record(110) }
            settle()
            targets().firstOrNull { it.label == b }?.let { t -> report(listOf(a), b, "section", press(t).also { it.record(110) }) }
            settle()
            for (cut in listOf(3, 6, 10, 15, 20)) {
                targets().firstOrNull { it.label == a }?.let { press(it).record(110) }
                settle()
                val t = targets().firstOrNull { it.label == b } ?: continue
                val tr = press(t)
                tr.record(cut, cut, 999)
                targets().firstOrNull { it.label == a }?.let { u ->
                    val r = u.node.boundsInRoot
                    val loc = IntArray(2).also { u.view.getLocationInWindow(it) }
                    val d = stage.down(u.view.rootView, loc[0] + r.center.x, loc[1] + r.center.y)
                    stage.frame(); tr.snap()
                    stage.up(u.view.rootView, d, loc[0] + r.center.x, loc[1] + r.center.y)
                }
                tr.record(110)
                report(listOf(a), "$b/$cut", "cut", tr)
                settle()
            }
            last = b
        }
        println("DONE $last frames=${stage.frames}")
    }

    private fun film(n: Int): Bitmap {
        val decor = stage.activity.window.decorView
        val b = Bitmap.createBitmap(decor.width / 3, decor.height / 3, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.scale(1 / 3f, 1 / 3f)
        stage.roots().map { it.view.rootView }.distinct().forEach { it.draw(c) }
        return b
    }

    @Test
    fun probe() {
        val file = File("../tools/smooth/probe.txt")
        org.junit.Assume.assumeTrue(System.getProperty("lab.mode") == "probe" && file.exists())
        boot()
        if (file.readText().contains("#r-")) enterReader()
        file.readText().trim().split("\n\n").forEach { block ->
            val lines = block.trim().split("\n")
            if (!lines[0].startsWith("#")) goto(emptyList())
            settle()
            println("PROBE " + lines.joinToString(" > "))
            for (k in lines.dropLast(1)) {
                if (k.startsWith("#")) { com.flerty.wikiflerty.studio.Gallery.clear(); stage.run(600); com.flerty.wikiflerty.studio.Gallery.show(k.drop(1)); stage.run(1200); settle(); continue }
                if (k == "~back") { stage.back(); stage.run(900); settle(); continue }
                val t = find(k)
                if (t == null) { println("  нет: $k; есть: " + targets().joinToString(" ; ") { it.key }); return@forEach }
                bring(t); settle()
                press(find(k) ?: t); stage.real(100); stage.run(1100)
            }
            val shoot = lines.last().startsWith("!")
            val key = lines.last().removePrefix("!")
            val shots = ArrayList<Bitmap>()
            val tr: Trace
            if (key == "~back") {
                settle()
                tr = Trace(stage); tr.snap(); stage.frame(); tr.snap()
                stage.back()
            } else {
                val t = find(key)
                if (t == null) { println("  нет: $key; есть: " + targets().joinToString(" ; ") { it.key }); return@forEach }
                bring(t); settle()
                tr = press(find(key) ?: t)
            }
            tr.record(110) { if (shoot) shots += film(it) }
            tr.jolts().take(6).forEach { j ->
                println("  ${j.kind} f${j.frame} ${j.px} n=${j.count} ${j.label} [${j.detail}]")
                val at = j.key
                println("    " + (maxOf(0, j.frame - 5)..minOf(tr.shots.size - 1, j.frame + 8)).joinToString(" ") { i ->
                    tr.shots[i].firstOrNull { it.root * 1_000_003L + it.id == at }?.let { "%.0f,%.0f,%d".format(it.x, it.y, it.h) } ?: "-"
                })
            }
            if (shoot && shots.isNotEmpty()) {
                val w = shots[0].width
                val h = shots[0].height
                val cols = 10
                val sheet = Bitmap.createBitmap(w * cols, h * ((shots.size + cols - 1) / cols), Bitmap.Config.ARGB_8888)
                val c = Canvas(sheet)
                shots.forEachIndexed { i, b -> c.drawBitmap(b, (i % cols * w).toFloat(), (i / cols * h).toFloat(), null) }
                File(out, "probe.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 90, it) }
            }
        }
    }

    private val windows = "eink focus remove news player audiobusy freeze duplicates rating year month yearempty lookup coversearch covernone tagactions tagcloud series ownword cards number export crop cropback spine back otherreaders support privacy achshare session manual day catalog emptylibrary emptydict deckdone welcome0 welcome1 welcome2 welcome3 welcome4 welcome5 watch dupcard nextseries snackbar toast crash".split(' ')

    @Test
    fun gallery() {
        org.junit.Assume.assumeTrue(System.getProperty("lab.mode") == "gallery")
        log = File(out, "gallery.jsonl").apply { delete() }
        boot()
        val only = System.getProperty("lab.only")?.split(',')
        for (w in windows) {
            if (only != null && w !in only) continue
            clicks = 0
            val tr = Trace(stage)
            tr.snap(); stage.frame(); tr.snap()
            val base = stage.roots().size
            com.flerty.wikiflerty.studio.Gallery.show(w)
            tr.record(140)
            report(listOf("#$w"), "open", "window", tr)
            settle()
            restore = { com.flerty.wikiflerty.studio.Gallery.clear(); stage.run(300); com.flerty.wikiflerty.studio.Gallery.show(w); stage.run(1200); settle() }
            runCatching { explore(listOf("#$w"), 1, "#$w") }.onFailure { println("WINDOW $w $it"); it.stackTrace.take(5).forEach { l -> println("   $l") } }
            com.flerty.wikiflerty.studio.Gallery.clear()
            repeat(6) { if (stage.roots().size > base) { stage.back(); stage.run(500) } }
            stage.run(300)
            println("WINDOW $w clicks=$clicks roots=${stage.roots().size}")
        }
        println("DONE frames=${stage.frames}")
    }

    private fun enterReader() {
        val book = app.library.books.value.first { !it.paper }
        launch { println("OPEN " + app.prepareReader(book)) }
        val c = Robolectric.buildActivity(com.flerty.wikiflerty.reader.ReaderActivity::class.java).setup()
        stage = Stage(c.get())
        stage.real(1500)
    }

    private val overlays = "finished next previously problem problem2 footnote person persondraft profile word translate translating return auto automini tts ttsmini audio brightness coach markname flag quote options toc text scroll theme panel gestures screen sound atmosphere selection dual listen profiles fonts notes bookmarks people gallery aimenu aichat aisetup search jump aichapter heroes aihistory".split(' ')

    @Test
    fun reader() {
        org.junit.Assume.assumeTrue(System.getProperty("lab.mode") == "reader")
        log = File(out, "reader.jsonl").apply { delete() }
        boot()
        enterReader()
        val only = System.getProperty("lab.only")?.split(',')
        for (w in overlays) {
            if (only != null && w !in only) continue
            clicks = 0
            val tr = Trace(stage)
            tr.snap(); stage.frame(); tr.snap()
            val ok = com.flerty.wikiflerty.studio.Gallery.show("r-$w")
            tr.record(140)
            report(listOf("#r-$w"), "open", "window", tr)
            settle()
            restore = { com.flerty.wikiflerty.studio.Gallery.clear(); stage.run(600); com.flerty.wikiflerty.studio.Gallery.show("r-$w"); stage.run(1200); settle() }
            runCatching { explore(listOf("#r-$w"), 1, "#r-$w") }.onFailure { println("WINDOW $w $it"); it.stackTrace.take(5).forEach { l -> println("   $l") } }
            val cl = Trace(stage)
            cl.snap(); stage.frame(); cl.snap()
            com.flerty.wikiflerty.studio.Gallery.clear()
            cl.record(110)
            report(listOf("#r-$w"), "clear", "back", cl)
            println("OVERLAY $w ok=$ok clicks=$clicks")
        }
        println("DONE frames=${stage.frames}")
    }

    private var restore: (() -> Unit)? = null

    private fun used(): Long { repeat(3) { System.gc(); Thread.sleep(60) }; return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } / 1_048_576 }

    @Test
    fun soak() {
        org.junit.Assume.assumeTrue(System.getProperty("lab.mode") == "soak")
        boot()
        val part = System.getProperty("lab.only") ?: "sections"
        val kinds = java.util.TreeMap<String, Int>()
        var bad = 0
        val m0 = used()
        fun mark(tr: Trace, name: String) {
            val j = tr.jolts().filter { it.kind != "size-h" }
            if (j.isNotEmpty()) { bad++; j.take(2).forEach { kinds.merge("$name ${it.kind} ${Math.round(it.px)} ${it.label.take(28)} ${it.detail}", 1, Int::plus) } }
        }
        if (part == "sections") {
            val names = listOf("Полка", "Заметки", "Словарь", "Итоги")
            repeat(1000) { i ->
                val n = names[(i * 7 + 1 + i / 4) % 4]
                val t = targets().firstOrNull { it.label == n } ?: error("нет $n на $i")
                val tr = press(t); tr.record(if (i % 3 == 0) 8 else 40, if (i % 3 == 0) 8 else 26, 8)
                mark(tr, n)
            }
        } else {
            val list = "freeze duplicates rating lookup tagactions tagcloud series ownword cards number export spine back otherreaders support privacy session manual day catalog remove focus".split(' ')
            var opened = 0
            repeat(50) { round ->
              org.robolectric.shadows.ShadowDialog.reset()
              if (round % 10 == 9) println("SOAK круг ${round + 1}, память ${used()} МБ")
              for (w in list) {
                val tr = Trace(stage); tr.snap(); stage.frame(); tr.snap()
                com.flerty.wikiflerty.studio.Gallery.show(w)
                tr.record(62, 56, 6)
                if (stage.roots().size > 1) opened++
                mark(tr, w)
                stage.back(); stage.run(420)
                com.flerty.wikiflerty.studio.Gallery.clear(); stage.run(32)
            } }
            println("SOAK открыто $opened из ${50 * list.size}")
        }
        stage.run(1500)
        println("SOAK $part: с рывком $bad, корней ${stage.roots().size}, память $m0→${used()} МБ")
        kinds.entries.sortedByDescending { it.value }.take(20).forEach { println("   ${it.value} × ${it.key}") }
    }

    @Test
    fun soakreader() {
        org.junit.Assume.assumeTrue(System.getProperty("lab.mode") == "soakreader")
        boot(); enterReader()
        val f = com.flerty.wikiflerty.reader.ReaderActivity::class.java.getDeclaredField("ui").apply { isAccessible = true }
        val ui = f.get(stage.activity) as com.flerty.wikiflerty.reader.ReaderUiState
        val m0 = used()
        val sheets = listOf("Options", "Text", "Theme", "Scroll", "Panel", "Flag", "Selection", "Listen", "Toc", "Notes", "Bookmarks", "People", "Search", "Jump").map { com.flerty.wikiflerty.reader.ReaderSheet.valueOf(it) }
        var bad = 0
        repeat(600) { i ->
            val tr = Trace(stage); tr.snap(); stage.frame(); tr.snap()
            ui.panelsVisible = i % 2 == 0
            tr.record(26, 22, 6)
            ui.sheet = sheets[i % sheets.size]
            tr.record(if (i % 3 == 0) 7 else 50, if (i % 3 == 0) 7 else 34, 8)
            if (i % 2 == 0) { ui.sheet = sheets[(i + 5) % sheets.size]; tr.record(40, 30, 6) }
            ui.sheet = null
            tr.record(if (i % 5 == 0) 5 else 40, if (i % 5 == 0) 5 else 26, 6)
            if (tr.jolts().any { it.kind != "size-h" }) bad++
        }
        stage.run(1000)
        println("SOAK панели читалки 600, с рывком $bad, память $m0→${used()} МБ")
    }

    @Test
    fun kits() {
        org.junit.Assume.assumeTrue(System.getProperty("lab.mode") == "kits")
        log = File(out, "kits.jsonl").apply { delete() }
        boot()
        val list = "freeze rating tagcloud cards export session remove number".split(' ')
        for (kit in com.flerty.wikiflerty.ui.Kit.entries) for (light in listOf(false, true)) {
            app.style.update { kit.applyTo(it.copy(mode = (if (light) com.flerty.wikiflerty.ui.ThemeMode.Light else com.flerty.wikiflerty.ui.ThemeMode.Dark).id), light) }
            stage.real(200); stage.run(1500)
            var bad = 0
            var acts = 0
            val kinds = java.util.TreeMap<String, Int>()
            fun mark(tr: Trace, name: String) {
                acts++
                val j = tr.jolts().filter { it.kind != "size-h" }
                if (j.isNotEmpty()) { bad++; j.take(1).forEach { kinds.merge("$name ${it.kind} ${Math.round(it.px)} ${it.label.take(24)}", 1, Int::plus) } }
            }
            for (n in listOf("Заметки", "Словарь", "Итоги", "Полка", "<Настройки>")) targets().firstOrNull { it.label.equals(n, true) }?.let { t -> mark(press(t).also { it.record(90) }, n); settle() }
            stage.back(); stage.run(700)
            for (w in list) {
                val tr = Trace(stage); tr.snap(); stage.frame(); tr.snap()
                com.flerty.wikiflerty.studio.Gallery.show(w)
                tr.record(90); mark(tr, w)
                stage.back(); stage.run(420)
                com.flerty.wikiflerty.studio.Gallery.clear(); stage.run(32)
            }
            println("KIT ${kit.id} ${if (light) "светлая" else "тёмная"}: действий $acts, с рывком $bad $kinds")
        }
    }

    @Suppress("UNCHECKED_CAST")
    @Test
    fun huge() {
        org.junit.Assume.assumeTrue(System.getProperty("lab.mode") == "huge")
        boot()
        val f = com.flerty.wikiflerty.data.LibraryRepository::class.java.getDeclaredField("_books").apply { isAccessible = true }
        val flow = f.get(app.library) as kotlinx.coroutines.flow.MutableStateFlow<List<com.flerty.wikiflerty.data.Book>>
        val base = flow.value
        for (n in listOf(10, 100, 1000, 5000, 10000)) {
            flow.value = (0 until n).map { i -> base[i % base.size].let { it.copy(id = "h$i", title = "${it.title} $i") } }
            stage.real(1500); stage.run(1500)
            for (view in com.flerty.wikiflerty.data.LibraryView.entries) {
                app.libraryPrefs.update { it.copy(view = view) }
                stage.real(800); stage.run(1200)
                val root = stage.roots().last().view.rootView
                val w = root.width.toFloat(); val h = root.height.toFloat()
                val tr = Trace(stage); tr.snap()
                val ms = ArrayList<Double>()
                var last = System.nanoTime()
                val step: (Int) -> Unit = { val now = System.nanoTime(); ms += (now - last) / 1e6; tr.snap(); last = System.nanoTime() }
                repeat(4) { swipe(root, w * 0.5f, h * 0.75f, h * 0.3f, 90, step, 45) }
                repeat(4) { swipe(root, w * 0.5f, h * 0.35f, h * 0.8f, 90, step, 45) }
                ms.sort()
                val j = tr.jolts().filter { it.kind != "size-h" }
                println("HUGE $n ${view.name}: кадров ${ms.size}, расчёт кадра мс p50 %.1f p95 %.1f max %.1f, рывков ${j.size} ${j.take(2).map { it.kind + " " + Math.round(it.px) + " " + it.label.take(20) + " " + it.detail }}, память ${used()} МБ".format(ms[ms.size / 2], ms[(ms.size * 0.95).toInt()], ms.last()))
            }
        }
    }

    @Test
    fun pills() {
        org.junit.Assume.assumeTrue(System.getProperty("lab.mode") == "pills")
        boot(); enterReader()
        val f = com.flerty.wikiflerty.reader.ReaderActivity::class.java.getDeclaredField("ui").apply { isAccessible = true }
        val ui = f.get(stage.activity) as com.flerty.wikiflerty.reader.ReaderUiState
        for (w in listOf("audio", "tts", "ttsmini", "auto", "automini", "return", "previously", "next", "finished", "problem")) {
            com.flerty.wikiflerty.studio.Gallery.show("r-$w")
            fun run(ms: Long) = if (w == "audio") repeat((ms / 16).toInt()) { ui.audioLinked = true; stage.frame() } else stage.run(ms)
            run(1500)
            val a = words().size
            ui.selectionMoves = true; run(1200)
            val b = words().size
            ui.selectionMoves = false; run(1200)
            println("PILL $w: $a → $b → ${words().size}")
            com.flerty.wikiflerty.studio.Gallery.clear(); stage.run(600)
        }
    }

    @Test
    fun cut() {
        org.junit.Assume.assumeTrue(System.getProperty("lab.mode") == "cut")
        log = File(out, "cut.jsonl").apply { delete() }
        boot()
        val blocks = File("../tools/smooth/" + (System.getProperty("lab.only") ?: "cut") + ".txt").readText().trim().split("\n\n")
        if (blocks.any { it.contains("#r-") }) enterReader()
        var tests = 0
        for (block in blocks) {
            val lines = block.trim().split("\n").filter { it != "-" }
            fun base(): Boolean {
                if (!lines[0].startsWith("#")) goto(emptyList())
                settle()
                for (k in lines.dropLast(1)) {
                    if (k.startsWith("#")) { com.flerty.wikiflerty.studio.Gallery.clear(); stage.run(700); com.flerty.wikiflerty.studio.Gallery.show(k.drop(1)); stage.run(1200); settle(); continue }
                    val t = find(k) ?: return false
                    bring(t); settle(); press(find(k) ?: t); stage.real(100); stage.run(1200)
                }
                settle()
                return true
            }
            if (!base()) { println("CUT нет пути $lines"); continue }
            val home = place()
            for (cut in listOf(1, 3, 6, 10, 16, 24, 34, 44, 54, -1, -2)) {
                val t = find(lines.last())
                if (t == null) { println("CUT нет ${lines.last()} на $cut; ${targets().take(12).joinToString(" ; ") { it.key }}"); base(); continue }
                bring(t); settle()
                val live = find(lines.last()) ?: t
                val r = live.node.boundsInRoot
                val loc = IntArray(2).also { live.view.getLocationInWindow(it) }
                val dec = live.view.rootView
                val tr = press(live)
                tests++
                if (cut > 0) {
                    tr.record(cut, cut, 999)
                    stage.back()
                } else {
                    tr.record(if (cut == -1) 2 else 9, if (cut == -1) 2 else 9, 999)
                    val d = stage.down(dec, loc[0] + r.center.x, loc[1] + r.center.y)
                    stage.frame(); tr.snap()
                    stage.up(dec, d, loc[0] + r.center.x, loc[1] + r.center.y)
                }
                tr.record(130)
                report(lines, "cut$cut", "cut", tr)
                settle()
                if (cut < 0) { if (stage.roots().size > home.roots + 1) println("CUT двойное окно $lines $cut roots=${stage.roots().size}"); if (!same(home, place())) { stage.back(); stage.run(900); settle() } }
                if (!same(home, place())) {
                    val now = place()
                    println("CUT не вернулось $lines $cut roots ${home.roots}->${now.roots} +${(now.words - home.words).take(4)} -${(home.words - now.words).take(4)}")
                    if (!base()) break
                }
            }
        }
        println("CUT DONE tests=$tests frames=${stage.frames}")
    }

    private fun emptiest(b: Bitmap, top: Int, bottom: Int): Int {
        var run = 0
        var best = 0
        val row = IntArray(b.width)
        for (y in top until bottom) {
            b.getPixels(row, 0, b.width, 0, y, b.width, 1)
            var lo = 255; var hi = 0
            for (x in 12 until b.width - 12) { val g = (row[x] shr 8) and 255; if (g < lo) lo = g; if (g > hi) hi = g }
            if (hi - lo < 14) { run++; if (run > best) best = run } else run = 0
        }
        return best
    }

    private fun swipe(root: View, x: Float, from: Float, to: Float, ms: Int, after: (Int) -> Unit, tail: Int) {
        val n = maxOf(2, (ms / stage.step).toInt())
        val d = stage.down(root, x, from)
        for (i in 1..n) {
            stage.looper.idleFor(java.time.Duration.ofMillis(stage.step / 2))
            stage.move(root, d, x, from + (to - from) * i / n)
            stage.looper.idleFor(java.time.Duration.ofMillis(stage.step / 2))
            stage.settleLayout()
            after(i)
        }
        stage.up(root, d, x, to)
        for (i in 0 until tail) { stage.frame(); after(n + 1 + i) }
    }

    @Test
    fun scroll() {
        org.junit.Assume.assumeTrue(System.getProperty("lab.mode") == "scroll")
        boot()
        if (System.getProperty("lab.only")?.contains("heavy") == true) { launch { com.flerty.wikiflerty.studio.Heavy.library(app) }; stage.real(2500) }
        val places = File("../tools/smooth/scroll.txt").readText().trim().split("\n\n")
        for (block in places) {
            goto(emptyList()); settle()
            val lines = block.trim().split("\n")
            var ok = true
            for (k in lines.filter { it.isNotBlank() && it != "-" }) {
                val t = find(k)
                if (t == null) { println("  нет $k"); ok = false; break }
                bring(t); settle(); press(find(k) ?: t); stage.real(150); stage.run(1200)
            }
            if (!ok) continue
            settle()
            val root = stage.roots().last().view.rootView
            val w = root.width.toFloat(); val h = root.height.toFloat()
            val tr = Trace(stage)
            tr.snap()
            var empty = 0
            var worst: Bitmap? = null
            var slow = 0L
            val rest = film(0).let { emptiest(it, (it.height * 0.16f).toInt(), (it.height * 0.86f).toInt()) }
            val times = ArrayList<Long>()
            val step: (Int) -> Unit = { i ->
                tr.snap()
                if (i % 2 == 0) { val b = film(i); val e = emptiest(b, (b.height * 0.16f).toInt(), (b.height * 0.86f).toInt()); if (e > empty) { empty = e; worst = b } }
            }
            repeat(3) { swipe(root, w * 0.5f, h * 0.75f, h * 0.3f, 90, step, 40) }
            repeat(3) { swipe(root, w * 0.5f, h * 0.35f, h * 0.8f, 90, step, 40) }
            swipe(root, w * 0.5f, h * 0.75f, h * 0.45f, 700, step, 30)
            swipe(root, w * 0.5f, h * 0.45f, h * 0.75f, 700, step, 30)
            val j = drift(tr)
            println("SCROLL ${lines.joinToString(" > ")}: кадров ${tr.shots.size}, пусто ${empty * 3} px (в покое ${rest * 3}), сдвигов ${j.size} ${j.take(4)}")
            worst?.let { b -> File(out, "scroll-${places.indexOf(block)}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
        }
    }

    private fun drift(tr: Trace): List<String> {
        val res = LinkedHashMap<String, String>()
        for (i in 2 until tr.shots.size - 1) {
            val a = tr.shots[i - 1].associateBy { it.id }
            val b = tr.shots[i].associateBy { it.id }
            val c = tr.shots[i + 1].associateBy { it.id }
            val moves = b.values.mapNotNull { n -> a[n.id]?.let { n.y - it.y } }.filter { it != 0f }.sorted()
            if (moves.size < 6) continue
            val mid = moves[moves.size / 2]
            for (n in b.values) {
                val p = a[n.id] ?: continue
                val q = c[n.id] ?: continue
                if (n.vh <= 1 || n.label.isEmpty() || p.w != n.w) continue
                val off = (n.y - p.y) - mid
                if (n.y != p.y && kotlin.math.abs(off) > 6f && kotlin.math.abs(off) > kotlin.math.abs(mid) * 0.35f + 6f && kotlin.math.abs(q.y - n.y - (n.y - p.y)) > 6f) res.putIfAbsent(n.label, "${n.label} f$i ${Math.round(off)}/${Math.round(mid)}")
            }
        }
        return res.values.toList()
    }

    private fun find(k: String): Target? {
        val q = if (k.contains('@')) k else "$k@1"
        return targets().firstOrNull { it.key == q } ?: scrollFind(q)
    }

    @Test
    fun walk() {
        org.junit.Assume.assumeTrue(System.getProperty("lab.mode") == null)
        log = File(out, "$scene.jsonl").apply { delete() }
        boot()
        println("NODES " + stage.nodes().size + " SIGN " + stage.signature())
        println(targets().joinToString(" ; ") { it.key })
        val start = System.nanoTime()
        if (scene == "nav") return walkNav()
        val nav = targets().firstOrNull { it.label == sceneName }
        if (nav != null && scene != "library") {
            val tr = press(nav).also { it.record(110) }
            report(emptyList(), sceneName, "section", tr)
        }
        explore(if (scene == "library") emptyList() else listOf(nav!!.key), 0)
        println("DONE clicks=$clicks frames=${stage.frames} sec=${(System.nanoTime() - start) / 1_000_000_000}")
    }
}
