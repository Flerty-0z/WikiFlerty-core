package com.flerty.wikiflerty.system

import android.content.ComponentCallbacks2
import com.flerty.wikiflerty.ui.Backs
import com.flerty.wikiflerty.ui.CoverCache
import com.flerty.wikiflerty.ui.Spines

object MemoryCare {
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(Float) -> Unit>()

    fun onTrim(action: (Float) -> Unit) {
        listeners += action
    }

    fun trim(level: Int) {
        val keep = when {
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> 0f
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> 0.25f
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> 0.5f
            level >= 15 -> 0.4f
            level >= 10 -> 0.6f
            else -> return
        }
        CoverCache.trim(keep)
        Spines.trim(keep)
        Backs.trim(keep)
        listeners.forEach { runCatching { it(keep) } }
    }
}
