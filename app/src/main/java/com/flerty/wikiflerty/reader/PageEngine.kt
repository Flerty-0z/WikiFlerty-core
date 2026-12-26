package com.flerty.wikiflerty.reader

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.os.Build
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object PageEngine {
    const val VEIL = 0.004f

    @Volatile var keep = true
    @Volatile var early = true

    @SuppressLint("StaticFieldLeak")
    private var holder: WebView? = null

    fun hold(context: Context) {
        if (!keep || holder != null) return
        holder = runCatching {
            WebView(MutableContextWrapper(context.applicationContext)).apply {
                settings.blockNetworkLoads = true
                if (Build.VERSION.SDK_INT >= 26) webViewClient = object : WebViewClient() {
                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        drop()
                        return true
                    }
                }
                loadUrl("about:blank")
            }
        }.getOrNull()
    }

    fun drop() {
        val web = holder ?: return
        holder = null
        runCatching { web.destroy() }
    }

    fun showEarly(fragment: Fragment, web: WebView) {
        if (!early || web.visibility != View.INVISIBLE) return
        val loaded = loadedOf(fragment) ?: return
        web.alpha = 0.02f
        web.visibility = View.VISIBLE
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            loaded.first { it }
            web.postOnAnimation { web.alpha = 1f }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadedOf(fragment: Fragment): StateFlow<Boolean>? = runCatching {
        fragment.javaClass.getMethod("isLoaded").invoke(fragment) as? StateFlow<Boolean>
    }.getOrNull()
}
