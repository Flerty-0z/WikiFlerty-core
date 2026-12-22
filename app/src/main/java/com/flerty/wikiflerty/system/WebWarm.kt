package com.flerty.wikiflerty.system

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewStartUpConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay

object WebWarm {
    @Volatile var touchedAt = 0L
    private var done = false

    @androidx.annotation.OptIn(WebViewCompat.ExperimentalAsyncStartUp::class)
    suspend fun run(context: Context) {
        if (done) return
        val app = context.applicationContext
        if ((app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true) return
        delay(1_200)
        if (done) return
        start(app, false)
        delay(1_300)
        while (SystemClock.uptimeMillis() - touchedAt < 900) delay(300)
        if (done) return
        done = true
        start(app, true)
    }

    @androidx.annotation.OptIn(WebViewCompat.ExperimentalAsyncStartUp::class)
    private fun start(app: Context, full: Boolean) {
        runCatching {
            val config = WebViewStartUpConfig.Builder(Dispatchers.IO.asExecutor()).setShouldRunUiThreadStartUpTasks(full).build()
            WebViewCompat.startUpWebView(app, config) { }
        }
    }
}
