package com.flerty.wikiflerty.studio

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.corpus.Compare
import com.flerty.wikiflerty.corpus.Expect
import com.flerty.wikiflerty.corpus.Fmt
import com.flerty.wikiflerty.corpus.Lab
import com.flerty.wikiflerty.corpus.Piece
import com.flerty.wikiflerty.corpus.Sample
import com.flerty.wikiflerty.corpus.Ttf
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.reader.BookSearch
import com.flerty.wikiflerty.reader.ReaderActivity
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.locateProgression
import org.readium.r2.shared.util.getOrElse

class LabActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FileLab.start(application as App, intent)
    }
}

@OptIn(ExperimentalReadiumApi::class)
object FileLab {
    private const val TAG = "WFLab"
    @Volatile private var reader: ReaderActivity? = null
    @Volatile private var hooked = false
    @Volatile private var stall = 0L
    @Volatile private var beat = 0L
    private lateinit var out: File

    private fun say(s: String) {
        android.util.Log.i(TAG, s.take(3500))
        out.appendText(s + "\n")
    }

    private var quick = false

    @Volatile private var working = false

    fun start(app: App, intent: Intent) {
        if (working) return
        working = true
        val dir = File(app.getExternalFilesDir(null), "lab").apply { mkdirs() }
        out = File(dir, "lab.txt")
        hook(app)
        val mode = intent.getStringExtra("mode") ?: "read"
        val fmts = (intent.getStringExtra("fmt") ?: "epub").split(',').map { n -> Fmt.entries.first { it.name.equals(n, true) } }
        val from = intent.getIntExtra("from", 0)
        val to = intent.getIntExtra("to", 10)
        val every = intent.getIntExtra("every", 1)
        val kind = intent.getStringExtra("kind") ?: "valid"
        val count = intent.getIntExtra("count", 100)
        quick = intent.getBooleanExtra("quick", false)
        val limit = SystemClock.uptimeMillis() + intent.getIntExtra("minutes", 300) * 60_000L
        app.appScope.launch(Dispatchers.Default) {
            withContext(Dispatchers.Main) { app.libraryPrefs.update { it.copy(autoInfo = false) } }
            runCatching {
                when (mode) {
                    "stress" -> stress(app, intent.getStringExtra("what") ?: "turns", count, limit, intent.getIntExtra("pace", 60).toLong())
                    else -> files(app, fmts, kind, from, to, every, mode == "read", limit)
                }
            }.onFailure { say("LABFAIL ${it::class.simpleName}: ${it.message}") }
            working = false
            say("LABDONE")
        }
    }

    private fun hook(app: App) {
        if (hooked) return
        hooked = true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, b: Bundle?) { if (a is ReaderActivity) reader = a }
            override fun onActivityStarted(a: Activity) = Unit
            override fun onActivityResumed(a: Activity) { if (a is ReaderActivity) reader = a }
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivityStopped(a: Activity) = Unit
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) { if (reader === a) reader = null }
        })
        val h = Handler(Looper.getMainLooper())
        beat = SystemClock.uptimeMillis()
        h.post(object : Runnable {
            override fun run() {
                val now = SystemClock.uptimeMillis()
                stall = maxOf(stall, now - beat - 200)
                beat = now
                h.postDelayed(this, 200)
            }
        })
    }

    private val font: Ttf by lazy {
        val app = StudioDriverApp.app
        Ttf(app.assets.open("com/tom_roush/pdfbox/resources/ttf/LiberationSans-Regular.ttf").use { it.readBytes() })
    }

    object StudioDriverApp { lateinit var app: App }

    private fun state(): String {
        val mi = Debug.MemoryInfo()
        Debug.getMemoryInfo(mi)
        val rt = Runtime.getRuntime()
        val fds = File("/proc/self/fd").list()?.size ?: -1
        val threads = File("/proc/self/task").list()?.size ?: -1
        return "pss=${mi.totalPss / 1024} java=${(rt.totalMemory() - rt.freeMemory()) / 1_048_576} native=${Debug.getNativeHeapAllocatedSize() / 1_048_576} threads=$threads fds=$fds"
    }

    private suspend fun files(app: App, fmts: List<Fmt>, kind: String, from: Int, to: Int, every: Int, screen: Boolean, limit: Long) {
        StudioDriverApp.app = app
        val dir = File(app.cacheDir, "lab").apply { mkdirs() }
        var n = 0
        var bad = 0
        for (i in from until to step every) for (fmt in fmts) {
            if (SystemClock.uptimeMillis() > limit) { say("LABTIME at $i"); return }
            say("BEGIN $i ${fmt.name}")
            val f = if (fmt == Fmt.Pdf) font else null
            val s = if (kind == "valid") Lab.valid(fmt, i, dir, f) else Lab.broken(fmt, i, dir, f)
            stall = 0
            val ms = LinkedHashMap<String, Long>()
            val issues = ArrayList<String>()
            var info = ""
            val size = s.file.length()
            try {
                withTimeout(240_000) { info = one(app, s, screen, ms, issues) }
            } catch (e: Throwable) {
                issues += "crash ${e::class.simpleName}: ${e.message?.take(160)} @ ${e.stackTrace.firstOrNull { it.className.contains("flerty") && !it.className.contains("studio") }}"
                withContext(Dispatchers.Main) { reader?.finish() }
                delay(500)
            }
            if (stall > 4000) issues += "freeze ${stall}ms"
            n++
            if (issues.isNotEmpty()) bad++
            say("LAB\t${s.id}\t$size\t${s.traits}\t$info\t${ms.entries.joinToString(" ") { "${it.key}=${it.value}" }}\tstall=$stall\t${if (issues.isEmpty()) "ok" else "BAD"}\t${issues.take(5).joinToString(" || ").replace('\n', ' ').take(700)}")
            s.file.delete()
            if (n % 25 == 0) { Runtime.getRuntime().gc(); delay(300); say("STATE n=$n ${state()}") }
        }
        Runtime.getRuntime().gc()
        delay(1500)
        say("LABSUM ${fmts.joinToString("+")} $kind checked=$n bad=$bad ${state()} left=${File(app.filesDir, "books").list()?.size}")
    }

    private suspend fun one(app: App, s: Sample, screen: Boolean, ms: MutableMap<String, Long>, issues: MutableList<String>): String {
        var t = SystemClock.elapsedRealtime()
        fun lap(k: String) { val now = SystemClock.elapsedRealtime(); ms[k] = now - t; t = now }
        val got = app.library.import(Uri.fromFile(s.file))
        lap("import")
        val book = got.getOrElse { e ->
            val m = e.message.orEmpty()
            if (s.expect != Expect.Graceful) issues += "import failed: $m" else if (m.length < 12 || m.contains("Exception") || m.contains("java.")) issues += "raw error $m"
            return "refused"
        }
        try {
            if (s.fmt == Fmt.Pdf && s.expect == Expect.Opens) pdf(app, s, book, issues)
            if (s.fmt == Fmt.Pdf && !app.library.bookFile(book).name.endsWith(".epub")) { lap("pdf"); return "pages only" }
            val pub = app.readium.open(app.library.bookFile(book), split = true).getOrElse { issues += "open failed ${it.message}"; return "" }
            val text = StringBuilder()
            pub.readingOrder.forEach { l ->
                if (l.mediaType?.type == "image") return@forEach
                val b = pub.get(l)?.read()?.getOrElse { null } ?: return@forEach
                BookSearchText.blocks(b).forEach { text.append(it).append('\n') }
            }
            lap("parse")
            s.plan?.let { p ->
                val d = withContext(Dispatchers.Default) { Compare.run(if (s.fmt == Fmt.Pdf) p.probes().map { font.keep(it).replace(Regex("\\s*z$"), "") } else p.probes(), text.toString(), loose = true) }
                if (d.missing > 0) issues += "text missing ${d.missing}/${d.total}: ${d.first}"
                if (s.expect == Expect.Opens && d.moved > 0) issues += "text moved ${d.moved}/${d.total}: ${d.first}"
                if (d.doubled > 0) issues += "text doubled ${d.doubled}"
            }
            pub.close()
            com.flerty.wikiflerty.reader.ChapterSplit.clear()
            t = SystemClock.elapsedRealtime()
            if (screen) onScreen(app, s, book, ms, issues)
        } finally {
            withContext(Dispatchers.Main) { reader?.finish() }
            val end = SystemClock.uptimeMillis() + 4000
            while (reader != null && SystemClock.uptimeMillis() < end) delay(20)
            app.library.find(book.id)?.let { app.library.delete(it) }
        }
        return "opened"
    }

    private suspend fun pdf(app: App, s: Sample, book: Book, issues: MutableList<String>) = withContext(Dispatchers.IO) {
        val file = app.library.pdfFile(book)
        val e = com.flerty.wikiflerty.reader.PdfEngine.open(file)
        try {
            if (e.count <= 0) issues += "pdf no pages"
            for (k in setOf(0, e.count / 2, e.count - 1)) {
                val p = e.page(k)
                val b = Bitmap.createBitmap(300, 420, Bitmap.Config.ARGB_8888)
                b.eraseColor(-1)
                p.render(b)
                if (inked(b) < 4) issues += "pdf page $k blank"
                b.recycle()
                p.close()
            }
        } finally {
            e.close()
        }
    }

    private object BookSearchText {
        fun blocks(b: ByteArray) = com.flerty.wikiflerty.reader.HtmlText.blocks(b)
    }

    private fun spread(b: Bitmap): Int {
        var lo = 255
        var hi = 0
        val x0 = b.width / 12
        val y0 = b.height / 10
        for (y in y0 until b.height * 8 / 10 step 3) for (x in x0 until b.width - x0 step 3) {
            val c = b.getPixel(x, y)
            val l = (android.graphics.Color.red(c) * 3 + android.graphics.Color.green(c) * 6 + android.graphics.Color.blue(c)) / 10
            if (l < lo) lo = l
            if (l > hi) hi = l
        }
        return hi - lo
    }

    private fun inked(b: Bitmap): Int {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return px.count { android.graphics.Color.green(it) < 200 }
    }

    private suspend fun shot(): Int = withContext(Dispatchers.Main) {
        val a = reader ?: return@withContext -1
        val v = a.window.decorView
        if (v.width <= 0) return@withContext -1
        val b = Bitmap.createBitmap(v.width / 4, v.height / 4, Bitmap.Config.ARGB_8888)
        val ok = suspendCancellableCoroutine<Boolean> { c ->
            runCatching { PixelCopy.request(a.window, Rect(0, 0, v.width, v.height), b, { r -> if (c.isActive) c.resume(r == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper())) }.onFailure { c.resume(false) }
        }
        val r = if (ok) withContext(Dispatchers.Default) { spread(b) } else -1
        b.recycle()
        r
    }

    private val navField by lazy { ReaderActivity::class.java.getDeclaredField("navigator").apply { isAccessible = true } }

    private fun nav(): EpubNavigatorFragment? = reader?.let { navField.get(it) as? EpubNavigatorFragment }

    private val aimer by lazy { ReaderActivity::class.java.getDeclaredMethod("aim", Locator::class.java).apply { isAccessible = true } }

    private fun jump(loc: Locator) {
        val r = reader ?: return
        aimer.invoke(r, loc)
        nav()?.go(loc, animated = false)
    }

    private suspend fun js(code: String): String? = withContext(Dispatchers.Main) {
        val n = nav() ?: return@withContext null
        val answer = StudioDriverApp.app.appScope.async(Dispatchers.Main.immediate, kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { runCatching { n.evaluateJavascript(code) }.getOrNull() }
        withTimeoutOrNull(4000) { answer.await() }
    }

    private const val PROBE = "(function(){var b=document.body;var s=document.scrollingElement;return (b?b.innerText.replace(/\\s+/g,'').length:-1)+'|'+(b?b.querySelectorAll('img,svg').length:0)+'|'+(document.querySelector('parsererror')?1:0)+'|'+(document.getElementById('wf-boot')?1:0)+'|'+(s?s.scrollLeft:0)+'|'+(s?s.scrollWidth:0)+'|'+[].filter.call(document.images,function(i){return i.complete&&i.naturalWidth===0&&i.getAttribute('loading')!=='lazy'}).length})()"

    private suspend fun probe(): List<Double>? = js(PROBE)?.trim('"')?.split('|')?.mapNotNull { it.toDoubleOrNull() }?.takeIf { it.size == 7 }

    private suspend fun ready(max: Long): List<Double>? {
        val end = SystemClock.uptimeMillis() + max
        while (SystemClock.uptimeMillis() < end) {
            val p = probe()
            if (p != null && p[3] == 0.0 && (p[0] > 0 || p[1] > 0)) return p
            delay(25)
        }
        return null
    }

    private suspend fun open(app: App, book: Book): Long {
        val t = SystemClock.elapsedRealtime()
        if (withContext(Dispatchers.Main) { app.prepareReader(app.library.find(book.id) ?: book) }.isFailure) return -1
        app.startActivity(Intent(app, ReaderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return if (ready(15_000) == null) -1 else SystemClock.elapsedRealtime() - t
    }

    private suspend fun close(): Boolean {
        withContext(Dispatchers.Main) { reader?.finish() }
        return withTimeoutOrNull(8000) { while (reader != null) delay(10); true } == true
    }

    private suspend fun here(): Locator? = withContext(Dispatchers.Main) { nav()?.currentLocator?.value }

    private suspend fun seen(): Boolean {
        repeat(12) {
            if (shot() >= 25) return true
            delay(120)
        }
        return false
    }

    private suspend fun onScreen(app: App, s: Sample, book: Book, ms: MutableMap<String, Long>, issues: MutableList<String>) {
        val full = s.expect == Expect.Opens
        var t = SystemClock.elapsedRealtime()
        fun lap(k: String) { val now = SystemClock.elapsedRealtime(); ms[k] = now - t; t = now }
        val first = open(app, book)
        ms["first"] = first
        if (first < 0) { issues += "no first page"; return }
        probe()?.let { if (it[2] > 0) issues += "page error"; if (full && it[6] > 0) issues += "broken images ${it[6].toInt()}" }
        if (full && !seen()) issues += "blank first page"
        lap("open")
        val pub = app.readerSession?.publication ?: run { issues += "no session"; return }
        repeat(6) { withContext(Dispatchers.Main) { nav()?.goForward(animated = false) }; delay(60) }
        repeat(4) { withContext(Dispatchers.Main) { nav()?.goBackward(animated = false) }; delay(60) }
        if (!quick) repeat(12) { withContext(Dispatchers.Main) { nav()?.goForward(animated = false) }; delay(8) }
        if (!quick) say("TURNS ${s.id} at=${here()?.href?.toString()?.takeLast(12)} webs=${webs()}")
        lap("turns")
        val order = pub.readingOrder.map { it.url().toString() }
        for (p in if (quick) listOf(0.55) else listOf(0.1, 0.25, 0.5, 0.75, 0.9, 1.0, 0.0)) {
            val loc = pub.locateProgression(p) ?: run { issues += "no place for $p"; null } ?: continue
            withContext(Dispatchers.Main) { jump(loc) }
            val want = order.indexOf(loc.href.toString().substringBefore('#'))
            val ok = withTimeoutOrNull(40_000) { while (here()?.href?.toString()?.substringBefore('#')?.let { order.indexOf(it) } != want) delay(20); true }
            if (ok == null) { issues += "jump $p stuck"; say("JUMP ${s.id} $p want=$want have=${here()?.href?.toString()?.substringBefore('#')?.let { order.indexOf(it) }} of=${order.size} webs=${webs()}") }
            val st = ready(20_000)
            if (st == null) { if (full) issues += "jump $p no text" } else {
                if (st[2] > 0) issues += "jump $p page error"
                if (full && !seen()) issues += "jump $p blank"
            }
        }
        lap("jumps")
        if (quick) return leave(app, book, ms, issues)
        val base = app.readerSettings.saved
        val looks = listOf<(com.flerty.wikiflerty.reader.ReaderSettings) -> com.flerty.wikiflerty.reader.ReaderSettings>(
            { it.copy(fontSize = 1.8) }, { it.copy(font = "pt_serif", lineHeight = 2.0) }, { it.copy(margins = 2.0, theme = "sepia") }, { it.copy(scroll = true) }, { it.copy(scroll = false, theme = "light") },
        )
        looks.forEach { f -> withContext(Dispatchers.Main) { app.readerSettings.update(f) }; delay(150); if (ready(25_000) == null) issues += "settings lost page" }
        withContext(Dispatchers.Main) { app.readerSettings.update { base } }
        delay(100)
        lap("settings")
        if (full && s.plan != null) {
            val paras = s.plan.chapters.flatMap { it.pieces }.filterIsInstance<Piece.Para>()
            if (paras.isNotEmpty()) {
                val mark = paras[paras.size / 2].text.substringBefore(' ')
                var hit: Locator? = null
                BookSearch.find(pub, mark, { _, _ -> null to null }) { h -> hit = h.first().locator; false }
                if (hit == null) issues += "search '$mark'" else {
                    withContext(Dispatchers.Main) { jump(hit!!) }
                    delay(200)
                    ready(6000)
                    var found: String? = null
                    val till = SystemClock.uptimeMillis() + 15_000
                    while (found?.contains("true") != true && SystemClock.uptimeMillis() < till) { found = js("(document.body.innerText.indexOf('$mark')>=0)+''"); delay(60) }
                    if (found?.contains("true") != true) issues += "search leads elsewhere"
                    val sel = js("(function(){var w=document.createTreeWalker(document.body,4);var n;while(n=w.nextNode()){if(n.data.indexOf('$mark')>=0){var r=document.createRange();r.selectNodeContents(n);var g=getSelection();g.removeAllRanges();g.addRange(r);var o=g.toString().indexOf('$mark')>=0;g.removeAllRanges();return o+''}}return 'none'})()")
                    if (sel?.contains("true") != true) issues += "selection $sel"
                }
                var none = 0
                BookSearch.find(pub, "qqzzyyxx77", { _, _ -> null to null }) { h -> none += h.size; true }
                if (none > 0) issues += "absent text found"
            }
        }
        lap("search")
        val mid = pub.locateProgression(0.5)
        if (mid != null) withContext(Dispatchers.Main) { jump(mid) }
        delay(300)
        ready(6000)
        here()?.let { loc ->
            val m = app.bookmarks.create(book.id, loc, "x", "y")
            val back = app.bookmarks.bookmarks.value.firstOrNull { it.id == m.id }?.locator
            if (back == null || back.href != loc.href) issues += "bookmark broken" else withContext(Dispatchers.Main) { jump(back) }
            app.bookmarks.delete(listOf(m.id))
            if (app.bookmarks.bookmarks.value.any { it.id == m.id }) issues += "bookmark stays"
            val n = app.notes.create(book.id, loc, "text", "note", 0xFFAA0000, null)
            if (app.notes.notes.value.none { it.id == n.id && it.locator?.href == loc.href }) issues += "note broken"
            app.notes.delete(n.id)
        }
        lap("marks")
        if (s.id.takeLast(1).toIntOrNull()?.rem(5) == 0) {
            withContext(Dispatchers.Main) { reader?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            delay(900)
            if (ready(8000) == null || (full && !seen())) issues += "landscape blank"
            withContext(Dispatchers.Main) { reader?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            delay(900)
            if (ready(8000) == null) issues += "portrait lost"
            lap("rotate")
        }
        if (android.os.Build.VERSION.SDK_INT !in 29..30) {
            withContext(Dispatchers.Main) { reader?.moveTaskToBack(true) }
            delay(250)
            app.startActivity(Intent(app, ReaderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            delay(250)
            if (ready(8000) == null) issues += "lost after background"
        }
        lap("back")
        if (mid != null) withContext(Dispatchers.Main) { jump(mid) }
        leave(app, book, ms, issues)
    }

    private suspend fun leave(app: App, book: Book, ms: MutableMap<String, Long>, issues: MutableList<String>) {
        var t = SystemClock.elapsedRealtime()
        fun lap(k: String) { val now = SystemClock.elapsedRealtime(); ms[k] = now - t; t = now }
        delay(450)
        ready(6000)
        val left = here()
        if (!close()) issues += "close stuck"
        lap("close")
        delay(150)
        val again = open(app, book)
        ms["again"] = again
        if (again < 0) issues += "no second open" else {
            delay(350)
            val now = here()
            if (left != null && now != null) {
                val a = left.locations.totalProgression ?: 0.0
                val b = now.locations.totalProgression ?: 0.0
                if (left.href.toString() != now.href.toString() && kotlin.math.abs(a - b) > 0.02 || kotlin.math.abs(a - b) > 0.05) issues += "place lost %.3f -> %.3f".format(a, b)
            }
        }
        t = SystemClock.elapsedRealtime()
        if (!close()) issues += "close stuck"
        lap("close2")
    }

    private suspend fun shelf(app: App, count: Int): List<Pair<Sample, Book>> {
        StudioDriverApp.app = app
        val dir = File(app.cacheDir, "lab").apply { mkdirs() }
        val fmts = Fmt.entries.filter { it != Fmt.Pdf }
        val list = ArrayList<Pair<Sample, Book>>()
        for (k in 0 until count) {
            val s = Lab.valid(fmts[k % fmts.size], 2 + k * 7 % 45, dir, null)
            app.library.import(Uri.fromFile(s.file)).getOrNull()?.let { list += s to it }
            s.file.delete()
        }
        return list
    }

    private suspend fun webs(): String = withContext(Dispatchers.Main) {
        val out = StringBuilder()
        fun walk(v: android.view.View) {
            if (v is android.webkit.WebView) {
                val r = android.graphics.Rect()
                out.append("[${v.url?.takeLast(12)} ${v.progress}% vis=${v.visibility} on=${v.getGlobalVisibleRect(r)} h=${v.contentHeight}]")
            }
            if (v is android.view.ViewGroup) for (k in 0 until v.childCount) walk(v.getChildAt(k))
        }
        reader?.window?.decorView?.let { walk(it) }
        out.toString()
    }

    private fun busy(): String = Thread.getAllStackTraces().entries
        .filter { (t, st) -> st.any { it.className.contains("wikiflerty") || it.className.contains("readium") } && t != Thread.currentThread() }
        .joinToString(" || ") { (t, st) -> t.name + ":" + st.take(14).joinToString("<") { it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber } }

    private suspend fun stress(app: App, what: String, count: Int, limit: Long, pace: Long) {
        app.library.books.value.forEach { app.library.delete(it) }
        val books = shelf(app, if (what == "opens" || what == "switch" || what == "ab") 28 else 3)
        if (what == "big") return bulk(app, count)
        say("STRESS $what start ${state()}")
        val step = (count / 10).coerceIn(1, 25)
        var fails = 0
        var done = 0
        val t0 = SystemClock.elapsedRealtime()
        stall = 0
        suspend fun mark(i: Int) {
            done = i + 1
            if (done % step == 0) { Runtime.getRuntime().gc(); delay(200); say("STRESS $what n=$done fails=$fails stall=$stall sec=${(SystemClock.elapsedRealtime() - t0) / 1000} ${state()}") }
        }
        val book = books[0].second
        if (what != "opens" && what != "switch" && what != "ab" && what != "early" && open(app, book) < 0) { say("STRESS $what cannot open"); return }
        for (i in 0 until count) {
            if (SystemClock.uptimeMillis() > limit) { say("LABTIME"); break }
            when (what) {
                "turns" -> {
                    val forward = (i / 400) % 2 == 0
                    withContext(Dispatchers.Main) { if (forward) nav()?.goForward(animated = false) else nav()?.goBackward(animated = false) }
                    delay(20)
                    if (i % 100 == 99 && ready(8000) == null) { fails++; say("turn $i lost page") }
                }
                "ab" -> {
                    val b = books[i / 6 % books.size].second
                    val mask = intArrayOf(0, 1, 2, 31, 12, 16)[i % 6]
                    com.flerty.wikiflerty.reader.Probe.mask = mask
                    val t = open(app, b)
                    val at = SystemClock.elapsedRealtime()
                    val pub = app.readerSession?.publication
                    val loc = pub?.readingOrder?.let { it[(i / 6 * 5 + 3) % it.size] }?.let { pub.locatorFromLink(it) }
                    if (loc != null) withContext(Dispatchers.Main) { jump(loc) }
                    withTimeoutOrNull(9000) { while (here()?.href != loc?.href) delay(5) }
                    say("AB $mask $t ${SystemClock.elapsedRealtime() - at} ${books[i / 6 % books.size].first.id}")
                    close()
                }
                "opens" -> {
                    val b = books[i % books.size].second
                    if (open(app, b) < 0) { fails++; say("open $i ${books[i % books.size].first.id} failed") }
                    if (!close()) { fails++; say("close $i stuck") }
                }
                "switch" -> {
                    val b = books[(i * 11) % books.size].second
                    withContext(Dispatchers.Main) { app.prepareReader(b) }
                    app.startActivity(Intent(app, ReaderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    delay(longArrayOf(30, 120, 300, 60)[i % 4])
                    if (i % 20 == 19 && ready(12_000) == null) { fails++; say("switch $i no page") }
                    withContext(Dispatchers.Main) { reader?.finish() }
                    if (i % 20 == 19) close()
                    delay(420)
                }
                "settings" -> {
                    val sizes = doubleArrayOf(0.7, 1.0, 1.4, 2.0)
                    withContext(Dispatchers.Main) { app.readerSettings.update { it.copy(fontSize = sizes[i % 4], lineHeight = 1.2 + i % 5 * 0.2, margins = 0.5 + i % 4 * 0.5, theme = listOf("dark", "light", "sepia")[i % 3], scroll = i % 25 == 24, bold = i % 7 == 0) } }
                    delay(40)
                    if (i % 25 == 23 && ready(8000) == null) { fails++; say("settings $i lost page") }
                }
                "search" -> {
                    val (s, b) = books[i % books.size]
                    val pub = app.readium.open(app.library.bookFile(b), split = false).getOrNull()
                    if (pub == null) fails++ else {
                        val paras = s.plan!!.chapters.flatMap { it.pieces }.filterIsInstance<Piece.Para>()
                        if (paras.isNotEmpty()) {
                            var n = 0
                            BookSearch.find(pub, paras[i * 31 % paras.size].text.substringBefore(' '), { _, _ -> null to null }) { h -> n += h.size; false }
                            if (n == 0) { fails++; say("search $i nothing") }
                        }
                        pub.close()
                    }
                }
                "pairs" -> {
                    val pub = app.readerSession?.publication
                    val order = pub?.readingOrder.orEmpty()
                    val path = listOf(3, 0, 8, 3, 8, 0, 14, 0, 1, 0, 8, 9, 8, 0, 7, 0)
                    val k = path[i % path.size] % order.size.coerceAtLeast(1)
                    val loc = order.getOrNull(k)?.let { pub?.locatorFromLink(it) }
                    val at = SystemClock.elapsedRealtime()
                    if (loc != null) withContext(Dispatchers.Main) { jump(loc) }
                    delay(120)
                    val ok = withTimeoutOrNull(25_000) { while (here()?.href != loc?.href) delay(30); true } == true
                    if (!ok) fails++
                    say("pair to $k ${if (ok) "in" else "stuck"} ${SystemClock.elapsedRealtime() - at} bytes=${order.getOrNull(k)?.let { pub?.get(it)?.read()?.getOrNull()?.size }} ${if (ok) "" else webs()}")
                    if (!ok) withTimeoutOrNull(60_000) { while (here()?.href != loc?.href) delay(30) }
                    delay(700)
                }
                "chapters" -> {
                    val pub = app.readerSession?.publication
                    val link = pub?.readingOrder?.let { it[(i * 7) % it.size] }
                    val loc = link?.let { pub.locatorFromLink(it) }
                    if (loc != null) withContext(Dispatchers.Main) { jump(loc) }
                    delay(pace)
                    if (i % 20 == 19) {
                        val at = SystemClock.elapsedRealtime()
                        suspend fun arrived(ms: Long) = withTimeoutOrNull(ms) { while (here()?.href != loc?.href) delay(30); true } == true
                        if (!arrived(45_000)) {
                            fails++
                            say("chapter $i stuck want=${loc?.href?.toString()?.takeLast(10)} have=${here()?.href?.toString()?.takeLast(10)} webs=${webs()}")
                            say("threads ${busy()}")
                            val late = arrived(45_000)
                            say("chapter $i late=$late after ${SystemClock.elapsedRealtime() - at} webs=${webs()}")
                        } else say("chapter $i in ${SystemClock.elapsedRealtime() - at}")
                    }
                }
                "marks" -> {
                    val loc = here()
                    if (loc == null) fails++ else {
                        val m = app.bookmarks.create(book.id, loc, "глава", "текст $i")
                        if (app.bookmarks.bookmarks.value.firstOrNull { it.id == m.id }?.locator?.href != loc.href) fails++
                        if (i % 3 != 0) app.bookmarks.delete(listOf(m.id))
                    }
                    if (i % 10 == 0) withContext(Dispatchers.Main) { nav()?.goForward(animated = false) }
                }
                "early" -> {
                    val b = books[i % books.size].second
                    withContext(Dispatchers.Main) { app.prepareReader(app.library.find(b.id) ?: b) }
                    app.startActivity(Intent(app, ReaderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    val until = SystemClock.uptimeMillis() + 8000
                    while (nav()?.view == null && SystemClock.uptimeMillis() < until) delay(4)
                    delay((i * 37 % 400).toLong())
                    val pub = app.readerSession?.publication
                    val loc = pub?.readingOrder?.let { it[(i * 7 + 3) % it.size] }?.let { pub.locatorFromLink(it) }
                    if (loc != null) withContext(Dispatchers.Main) { runCatching { nav()?.go(loc, animated = false) } }
                    val ok = withTimeoutOrNull(20_000) { while (here()?.href != loc?.href) delay(20); true } == true
                    if (!ok) { fails++; say("early $i stuck want=${loc?.href?.toString()?.takeLast(10)} have=${here()?.href?.toString()?.takeLast(10)} webs=${webs()}") }
                    if (!close()) { fails++; say("early close $i stuck") }
                }
                "hide" -> {
                    withContext(Dispatchers.Main) { reader?.moveTaskToBack(true) }
                    delay(250)
                    app.startActivity(Intent(app, ReaderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    delay(250)
                    if (ready(8000) == null) { fails++; say("hide $i lost page") }
                }
            }
            mark(i)
        }
        if (what == "marks") {
            val kept = app.bookmarks.bookmarks.value.count { it.bookId == book.id }
            say("STRESS marks kept=$kept want=${(done + 2) / 3}")
            app.bookmarks.deleteForBook(book.id)
        }
        close()
        books.forEach { (_, b) -> app.library.find(b.id)?.let { app.library.delete(it) } }
        Runtime.getRuntime().gc()
        delay(4000)
        Runtime.getRuntime().gc()
        delay(1000)
        say("STRESS $what TOTAL n=$done fails=$fails stall=$stall sec=${(SystemClock.elapsedRealtime() - t0) / 1000} ${state()}")
    }

    private suspend fun bulk(app: App, count: Int) {
        val dir = File(app.cacheDir, "lab").apply { mkdirs() }
        val fmts = Fmt.entries.filter { it != Fmt.Pdf }
        val t0 = SystemClock.elapsedRealtime()
        var ok = 0
        var fails = 0
        for (k in 0 until count) {
            val s = Lab.valid(fmts[k % fmts.size], k / fmts.size, dir, null)
            if (app.library.import(Uri.fromFile(s.file)).isSuccess) ok++ else { fails++; say("bulk ${s.id} failed") }
            s.file.delete()
            if (k % 100 == 99) say("STRESS bulk n=${k + 1} fails=$fails sec=${(SystemClock.elapsedRealtime() - t0) / 1000} ${state()}")
        }
        val t1 = SystemClock.elapsedRealtime()
        app.startActivity(Intent().setClassName(app, "com.flerty.wikiflerty.ui.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        delay(8000)
        say("STRESS bulk TOTAL added=$ok fails=$fails books=${app.library.books.value.size} stall=$stall sec=${(t1 - t0) / 1000} ${state()}")
    }
}
