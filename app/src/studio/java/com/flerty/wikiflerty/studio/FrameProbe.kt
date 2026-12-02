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
            .put("p99", "%.1f".format(pct(0.99)))
            .put("max", "%.1f".format(list.last() / 1_000_000.0))
            .put("deadline", "%.1f".format(dl / 1_000_000.0))
    }
}
