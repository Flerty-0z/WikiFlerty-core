package com.flerty.wikiflerty.studio

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import org.json.JSONObject

object FrameProbe {
    private const val CAP = 20000
    private val at = LongArray(CAP)
    private val dur = LongArray(CAP)
    private val limit = LongArray(CAP)
    private val KEYS = arrayOf("wait", "input", "anim", "layout", "draw", "sync", "cmd", "swap", "gpu")
    private val parts = Array(KEYS.size) { LongArray(CAP) }
    private var count = 0
    private val lock = Any()
    private var started = false
    private val thread by lazy { HandlerThread("frames").apply { start() } }
    private val handler by lazy { Handler(thread.looper) }
    private val listeners = HashMap<Window, Window.OnFrameMetricsAvailableListener>()

    fun start(app: Application) {
        if (started) return
        started = true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) = attach(activity.window)
            override fun onActivityPaused(activity: Activity) = detach(activity.window)
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    private val beats = LongArray(CAP)
    private var beat = 0
    @Volatile private var pacing = false

    private val pulse = object : android.view.Choreographer.FrameCallback {
        override fun doFrame(ns: Long) {
            beats[beat % CAP] = System.nanoTime()
            beat++
            if (pacing) android.view.Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun pace(on: Boolean) {
        Handler(android.os.Looper.getMainLooper()).post {
            if (on && !pacing) { pacing = true; beat = 0; android.view.Choreographer.getInstance().postFrameCallback(pulse) }
            if (!on) pacing = false
        }
    }

    fun paceReport(): JSONObject? {
        val n = minOf(beat, CAP)
        if (n < 10) return null
        val gaps = (1 until n).map { beats[it] - beats[it - 1] }.sorted()
        val base = gaps[gaps.size / 2]
        fun pct(p: Double) = "%.1f".format(gaps[((gaps.size - 1) * p).toInt()] / 1_000_000.0)
        return JSONObject().put("n", n).put("p50", pct(0.5)).put("p95", pct(0.95)).put("p99", pct(0.99)).put("max", pct(1.0))
            .put("missed", gaps.sumOf { g -> (Math.round(g.toDouble() / base) - 1).coerceAtLeast(0) })
            .put("long", gaps.count { it > base * 2.5 })
    }

    private fun attach(window: Window) {
        if (listeners.containsKey(window)) return
        val l = Window.OnFrameMetricsAvailableListener { _, m, _ ->
            val total = m.getMetric(FrameMetrics.TOTAL_DURATION)
            val vsync = if (Build.VERSION.SDK_INT >= 26) m.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP) else System.nanoTime()
            val deadline = if (Build.VERSION.SDK_INT >= 31) m.getMetric(FrameMetrics.DEADLINE) else 16_666_667L
            if (m.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return@OnFrameMetricsAvailableListener
            synchronized(lock) {
                val i = count % CAP
                at[i] = vsync
                dur[i] = total
                limit[i] = deadline
                parts[0][i] = m.getMetric(FrameMetrics.UNKNOWN_DELAY_DURATION)
                parts[1][i] = m.getMetric(FrameMetrics.INPUT_HANDLING_DURATION)
                parts[2][i] = m.getMetric(FrameMetrics.ANIMATION_DURATION)
                parts[3][i] = m.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION)
                parts[4][i] = m.getMetric(FrameMetrics.DRAW_DURATION)
                parts[5][i] = m.getMetric(FrameMetrics.SYNC_DURATION)
                parts[6][i] = m.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION)
                parts[7][i] = m.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION)
                parts[8][i] = if (Build.VERSION.SDK_INT >= 31) m.getMetric(FrameMetrics.GPU_DURATION) else 0L
                count++
            }
        }
        listeners[window] = l
        window.addOnFrameMetricsAvailableListener(l, handler)
    }

    private fun detach(window: Window) {
        val l = listeners.remove(window) ?: return
        runCatching { window.removeOnFrameMetricsAvailableListener(l) }
    }

    fun slice(fromNs: Long, toNs: Long): JSONObject? {
        val list = ArrayList<Long>()
        val split = Array(KEYS.size) { ArrayList<Long>() }
        var slow = 0
        var jank = 0
        var frozen = 0
        var dl = 0L
        synchronized(lock) {
            val n = minOf(count, CAP)
            for (k in 0 until n) {
                val i = (count - 1 - k) % CAP
                val t = at[i]
                if (t < fromNs) continue
                if (t > toNs) continue
                val d = dur[i]
                list += d
                for (q in KEYS.indices) split[q] += parts[q][i]
                dl = limit[i]
                if (d > limit[i]) slow++
                if (d > limit[i] * 2) jank++
                if (d > 700_000_000L) frozen++
            }
        }
        if (list.isEmpty()) return null
        list.sort()
        fun pct(p: Double) = list[((list.size - 1) * p).toInt()] / 1_000_000.0
        return JSONObject()
            .put("n", list.size)
            .put("slow", slow)
            .put("jank", jank)
            .put("frozen", frozen)
            .put("p50", "%.1f".format(pct(0.5)))
            .put("p90", "%.1f".format(pct(0.9)))
            .put("p95", "%.1f".format(pct(0.95)))
            .put("p99", "%.1f".format(pct(0.99)))
            .put("max", "%.1f".format(list.last() / 1_000_000.0))
            .put("deadline", "%.1f".format(dl / 1_000_000.0))
            .put("worst", JSONObject().apply {
                var wi = -1
                var wv = -1L
                for (q in split[0].indices) {
                    val tot = (0 until KEYS.size).sumOf { k -> split[k][q] }
                    if (tot > wv) { wv = tot; wi = q }
                }
                if (wi >= 0) KEYS.forEachIndexed { k, key -> put(key, "%.1f".format(split[k][wi] / 1_000_000.0)) }
            })
            .put("parts", JSONObject().apply {
                KEYS.forEachIndexed { q, k ->
                    val v = split[q].sorted()
                    put(k, "%.1f/%.1f".format(v[(v.size - 1) / 2] / 1_000_000.0, v[((v.size - 1) * 0.9).toInt()] / 1_000_000.0))
                }
            })
    }
}
