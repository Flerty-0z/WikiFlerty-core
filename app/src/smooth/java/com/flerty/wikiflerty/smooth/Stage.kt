package com.flerty.wikiflerty.smooth

import android.app.Activity
import android.app.Dialog
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import java.time.Duration
import kotlin.math.abs
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

class Box(val hint: String, val root: Int, val id: Int, val x: Float, val y: Float, val w: Int, val h: Int, val label: String, val click: Boolean, val vx: Float, val vy: Float, val vw: Float, val vh: Float)

class Jolt(val kind: String, val frame: Int, val px: Float, val label: String, val count: Int, val total: Int, val detail: String, val key: Long)

class Stage(val activity: ComponentActivity, val step: Long = 16) {
    val looper: ShadowLooper = Shadows.shadowOf(android.os.Looper.getMainLooper())
    var frames = 0L

    private fun decors(): List<View> {
        val out = ArrayList<View>()
        out += activity.window.decorView
        ShadowDialog.getShownDialogs().filter { it.isShowing }.forEach { d -> d.window?.decorView?.let { out += it } }
        return out
    }

    private fun roots(v: View, out: MutableList<ViewRootForTest>) {
        if (v is ViewRootForTest) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) roots(v.getChildAt(i), out)
    }

    fun roots(): List<ViewRootForTest> = decors().flatMap { d -> ArrayList<ViewRootForTest>().also { roots(d, it) } }.filter { it.view.isAttachedToWindow }

    private fun focus() = decors().forEach { d ->
        if (!d.hasWindowFocus()) runCatching {
            val info = View::class.java.getDeclaredField("mAttachInfo").apply { isAccessible = true }.get(d) ?: return@forEach
            info.javaClass.getDeclaredField("mHasWindowFocus").apply { isAccessible = true }.setBoolean(info, true)
            d.dispatchWindowFocusChanged(true)
        }
    }

    fun frame() {
        focus()
        looper.idleFor(Duration.ofMillis(step))
        roots().forEach { it.measureAndLayoutForTest() }
        frames++
    }

    fun settleLayout() = roots().forEach { it.measureAndLayoutForTest() }

    fun run(ms: Long) = repeat((ms / step).toInt()) { frame() }

    fun real(ms: Long) {
        val end = System.nanoTime() + ms * 1_000_000
        while (System.nanoTime() < end) {
            Thread.sleep(2)
            frame()
        }
    }

    fun label(n: SemanticsNode): String {
        val c = n.config
        c.getOrNull(SemanticsProperties.EditableText)?.let { return "[" + it.text.take(24) + "]" }
        c.getOrNull(SemanticsProperties.Text)?.let { t -> return t.joinToString(" ") { it.text }.take(40) }
        c.getOrNull(SemanticsProperties.ContentDescription)?.let { return "<" + it.joinToString(" ").take(40) + ">" }
        return ""
    }

    fun nodes(): List<Pair<ViewRootForTest, SemanticsNode>> = roots().flatMap { r ->
        val list = ArrayList<SemanticsNode>()
        fun walk(n: SemanticsNode) {
            list += n
            n.children.forEach(::walk)
        }
        walk(r.semanticsOwner.unmergedRootSemanticsNode)
        list.map { r to it }
    }

    fun deepLabel(n: SemanticsNode): String {
        val own = label(n)
        if (own.isNotEmpty()) return own
        n.children.forEach { c -> deepLabel(c).let { if (it.isNotEmpty()) return it } }
        return ""
    }

    private fun hint(n: SemanticsNode): String {
        val kids = deepLabel(n)
        if (kids.isNotEmpty()) return "{$kids}"
        var p = n.parent
        repeat(4) {
            val l = p?.let { deepLabel(it) }.orEmpty()
            if (l.isNotEmpty()) return "^$l"
            p = p?.parent
        }
        return ""
    }

    fun shot(): List<Box> = nodes().mapNotNull { (r, n) ->
        if (!n.layoutInfo.isAttached || !n.layoutInfo.isPlaced) return@mapNotNull null
        val p = n.layoutInfo.coordinates.positionInRoot()
        val b = n.boundsInRoot
        Box(if (label(n).isEmpty()) hint(n) + " ${n.size.width}x${n.size.height}" else "", System.identityHashCode(r), n.id, p.x, p.y, n.size.width, n.size.height, label(n), n.config.contains(SemanticsActions.OnClick), b.left, b.top, b.width, b.height)
    }

    fun signature(): String {
        val top = roots().lastOrNull() ?: return ""
        val list = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            val l = label(n)
            if (l.isNotEmpty() && list.size < 6) list += l
            n.children.forEach(::walk)
        }
        walk(top.semanticsOwner.unmergedRootSemanticsNode)
        return roots().size.toString() + ":" + list.joinToString("|")
    }

    private fun event(view: View, action: Int, down: Long, x: Float, y: Float) {
        val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
        e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    fun touchMode() = decors().forEach { d ->
        runCatching {
            val info = View::class.java.getDeclaredField("mAttachInfo").apply { isAccessible = true }.get(d) ?: return@forEach
            val f = info.javaClass.getDeclaredField("mInTouchMode").apply { isAccessible = true }
            if (!f.getBoolean(info)) {
                f.setBoolean(info, true)
                val o = d.viewTreeObserver
                android.view.ViewTreeObserver::class.java.getDeclaredMethod("dispatchOnTouchModeChanged", Boolean::class.javaPrimitiveType).apply { isAccessible = true }.invoke(o, true)
            }
        }.onFailure { println("TOUCH " + it) }
    }

    fun down(root: View, x: Float, y: Float): Long {
        val t = SystemClock.uptimeMillis()
        event(root, MotionEvent.ACTION_DOWN, t, x, y)
        return t
    }

    fun move(root: View, t: Long, x: Float, y: Float) = event(root, MotionEvent.ACTION_MOVE, t, x, y)

    fun up(root: View, t: Long, x: Float, y: Float) = event(root, MotionEvent.ACTION_UP, t, x, y)

    fun cancel(root: View, t: Long, x: Float, y: Float) = event(root, MotionEvent.ACTION_CANCEL, t, x, y)

    fun back() {
        val d = ShadowDialog.getShownDialogs().lastOrNull { it.isShowing }
        if (d is androidx.activity.ComponentDialog) d.onBackPressedDispatcher.onBackPressed()
        else if (d != null) (d as Dialog).onBackPressed()
        else activity.onBackPressedDispatcher.onBackPressed()
    }
}

class Trace(private val stage: Stage) {
    val shots = ArrayList<List<Box>>()

    fun snap() {
        shots += stage.shot()
    }

    fun record(max: Int, min: Int = 52, calm: Int = 10, each: (Int) -> Unit = {}): Int {
        var still = 0
        for (i in 0 until max) {
            each(i)
            stage.frame()
            snap()
            still = if (same(shots[shots.size - 1], shots[shots.size - 2])) still + 1 else 0
            if (i >= min && still >= calm) return i
        }
        return max
    }

    private fun same(a: List<Box>, b: List<Box>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) {
            val p = a[i]
            val q = b[i]
            if (p.id != q.id || abs(p.x - q.x) > 0.2f || abs(p.y - q.y) > 0.2f || p.w != q.w || p.h != q.h) return false
        }
        return true
    }

    fun jolts(limit: Float = 2.5f): List<Jolt> {
        val out = ArrayList<Jolt>()
        val n = shots.size
        if (n < 4) return out
        val maps = shots.map { s -> HashMap<Long, Box>().also { m -> s.forEach { b -> m[b.root * 1_000_003L + b.id] = b } } }
        val born = HashMap<Int, Int>()
        shots.forEachIndexed { i, l -> l.forEach { born.putIfAbsent(it.root, i) } }
        fun warming(b: Box, i: Int): Boolean = born.getValue(b.root).let { it > 0 && i - it <= 100 }
        val all = LinkedHashSet<Long>()
        maps.forEach { all += it.keys }
        class Hit(val kind: String, val frame: Int, val px: Float, val label: String, val detail: String, val key: Long)
        val hits = ArrayList<Hit>()
        fun scan(get: (Box) -> Float, kind: String, key: Long) {
            val v = arrayOfNulls<Float>(n)
            var name = ""
            for (i in 0 until n) maps[i][key]?.let { b ->
                if (b.vw > 0 && b.vh > 0 || kind.startsWith("size")) v[i] = get(b)
                if (b.label.isNotEmpty()) name = b.label else if (name.isEmpty() || name[0] in "{^") name = b.hint
            }
            for (i in 1 until n) {
                val a = v[i - 1] ?: continue
                val b = v[i] ?: continue
                val d = b - a
                if (abs(d) < limit) continue
                val before = if (i >= 2) v[i - 2]?.let { a - it } else 0f
                val after = if (i + 1 < n) v[i + 1]?.let { it - b } else 0f
                if (maps[i][key]?.label != maps[i - 1][key]?.label) continue
                if (kind == "y" && d > 300 && warming(maps[i].getValue(key), i)) continue
                val pb = before ?: continue
                val pa = after ?: continue
                val near = maxOf(if (pb * d > 0) abs(pb) else 0f, if (pa * d > 0) abs(pa) else 0f)
                if (abs(d) > near * 2.6f + limit) hits += Hit(kind, i, d, name, "%.1f %.1f %.1f".format(pb, d, pa), key)
                else if (pb * d < 0 && pa * d < 0 && abs(pb) >= limit && abs(pa) >= limit) hits += Hit("$kind-shake", i, d, name, "%.1f %.1f %.1f".format(pb, d, pa), key)
            }
        }
        all.forEach { k ->
            scan({ it.y }, "y", k)
            scan({ it.x }, "x", k)
            scan({ it.h.toFloat() }, "size-h", k)
        }
        all.forEach { k ->
            var gone = -1
            var last: Box? = null
            for (i in 0 until n) {
                val b = maps[i][k]
                if (b == null) {
                    if (last != null && gone < 0) gone = i
                } else {
                    if (gone > 0 && i - gone <= 6 && b.label.isNotEmpty()) hits += Hit("flicker", gone, (i - gone).toFloat(), b.label, "", k)
                    gone = -1
                    last = b
                }
            }
        }
        hits.groupBy { Triple(it.kind, it.frame, Math.round(it.px)) }.values.forEach { g ->
            val names = g.map { it.label }.filter { it.isNotEmpty() }.distinct()
            out += Jolt(g[0].kind, g[0].frame, g[0].px, names.take(3).joinToString(" / "), g.size, n, g[0].detail, g[0].key)
        }
        return out.sortedByDescending { it.count }
    }
}
