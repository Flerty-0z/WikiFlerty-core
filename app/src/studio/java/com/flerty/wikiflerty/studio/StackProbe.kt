package com.flerty.wikiflerty.studio

import android.os.Handler
import android.os.Looper
import android.os.SystemClock

object StackProbe {
    private class Block(val ms: Long, val at: Long, val stacks: List<Array<StackTraceElement>>)

    @Volatile private var beat = 0L
    @Volatile private var step = ""
    @Volatile private var on = false
    private val blocks = ArrayList<Block>()
    private var out: (String) -> Unit = {}

    fun start(log: (String) -> Unit) {
        if (on) return
        on = true
        out = log
        val main = Looper.getMainLooper().thread
        val handler = Handler(Looper.getMainLooper())
        beat = SystemClock.uptimeMillis()
        val pulse = object : Runnable {
            override fun run() {
                beat = SystemClock.uptimeMillis()
                handler.postDelayed(this, 4)
            }
        }
        handler.post(pulse)
        Thread {
            var cur = ArrayList<Array<StackTraceElement>>()
            var seen = beat
            while (on) {
                Thread.sleep(3)
                val b = beat
                if (b != seen) {
                    val ms = b - seen
                    if (ms > 45 && cur.isNotEmpty()) synchronized(blocks) { blocks += Block(ms, seen, cur) }
                    if (cur.isNotEmpty()) cur = ArrayList()
                    seen = b
                    continue
                }
                if (SystemClock.uptimeMillis() - b > 14) cur += main.stackTrace
            }
        }.apply { priority = Thread.MAX_PRIORITY; isDaemon = true }.start()
    }

    fun report(name: String) {
        if (!on) return
        val log = out
        val list = synchronized(blocks) { ArrayList(blocks).also { blocks.clear() } }
        if (list.isEmpty()) return
        list.sortedByDescending { it.ms }.take(3).forEach { b ->
            log("HOT $name block=${b.ms}ms samples=${b.stacks.size}")
            fun top(title: String, n: Int, pick: (Array<StackTraceElement>) -> Collection<String>) {
                val m = HashMap<String, Int>()
                b.stacks.forEach { s -> pick(s).toSet().forEach { m[it] = (m[it] ?: 0) + 1 } }
                val t = m.entries.sortedByDescending { it.value }.take(n).joinToString(" | ") { "${it.value} ${it.key}" }
                log("HOT   $title: $t")
            }
            fun nm(e: StackTraceElement) = e.className.substringAfterLast('.') + "." + e.methodName + ":" + e.lineNumber
            top("self", 10) { s -> listOfNotNull(s.firstOrNull()?.let(::nm)) }
            top("app", 14) { s -> listOfNotNull(s.firstOrNull { it.className.startsWith("com.flerty") && !it.className.contains("studio") }?.let(::nm)) }
            top("in", 40) { s -> s.filter { it.className.startsWith("com.flerty") && !it.className.contains(".studio.") }.map { it.className.substringAfterLast('.') + "." + it.methodName } }
        }
    }
}
