package com.flerty.wikiflerty.reader

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.tr

enum class ReadingMode {
    Audio, Listen, Auto, Speed;

    val title: String
        get() = when (this) {
            Audio -> tr("Аудиофайл")
            Listen -> tr("Чтение вслух")
            Auto -> tr("Автопрокрутка")
            Speed -> tr("Скорочтение")
        }
}

object ReadingModes {
    private var owner: Any? = null
    private var probe: (() -> ReadingMode?)? = null
    private var shownAt = 0L

    fun attach(who: Any, onScreen: () -> ReadingMode?) {
        owner = who
        probe = onScreen
    }

    fun detach(who: Any) {
        if (owner !== who) return
        owner = null
        probe = null
    }

    fun busy(app: App, want: ReadingMode, bookId: String? = null): ReadingMode? {
        val screen = probe?.invoke()
        if (screen != null && screen != want) return screen
        if (want != ReadingMode.Listen) {
            val session = app.readAloud.session.value
            if (session != null && (session.bookId == bookId || session.navigator.playback.value.playWhenReady)) return ReadingMode.Listen
        }
        if (want != ReadingMode.Audio) {
            val state = app.audio.state.value
            val linked = bookId != null && app.audiobooks.find(state.bookId)?.let { it.bookId == bookId && app.audioSync.has(it.id) } == true
            if (state.playing || linked) return ReadingMode.Audio
        }
        return null
    }

    fun allow(app: App, want: ReadingMode, bookId: String? = null): Boolean {
        val current = busy(app, want, bookId) ?: return true
        val now = android.os.SystemClock.uptimeMillis()
        if (now - shownAt > 1200) {
            shownAt = now
            val text = tr("В режиме «{0}» нельзя включить «{1}»", current.title, want.title)
            Handler(Looper.getMainLooper()).post { Toast.makeText(app, text, Toast.LENGTH_LONG).show() }
        }
        return false
    }
}
