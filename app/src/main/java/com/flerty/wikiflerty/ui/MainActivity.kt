package com.flerty.wikiflerty.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import com.flerty.wikiflerty.App
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun getSystemService(name: String): Any? =
        if (name == android.content.Context.UI_MODE_SERVICE) applicationContext.getSystemService(name) else super.getSystemService(name)

    private val libraryViewModel: LibraryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HighRefresh.apply(window)
        enableEdgeToEdge()
        (application as App).studioMark("activity")
        if (savedInstanceState == null) holdFirstFrame()
        if (savedInstanceState == null) runCatching { if (AppIconStyle.current(this) == AppIconStyle.Pixel) AppIconStyle.apply(this, AppIconStyle.Cream) }
        setContent {
            CompositionLocalProvider(LocalFeedback provides (application as App).feedback) {
                WikiFlertyTheme {
                    ThemeSwapHost { MainScreen(libraryViewModel) }
                }
            }
        }
        if (savedInstanceState == null) handleIncomingBook(intent)
        lifecycleScope.launch { com.flerty.wikiflerty.system.WebWarm.run(this@MainActivity) }
        window.decorView.postDelayed({ Staged.ready = true }, 1500)
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        com.flerty.wikiflerty.system.WebWarm.touchedAt = android.os.SystemClock.uptimeMillis()
        return super.dispatchTouchEvent(ev)
    }

    private fun holdFirstFrame() {
        val warm = (application as App).coversWarm
        if (warm.isCompleted) return
        val until = android.os.SystemClock.uptimeMillis() + 700
        val content = findViewById<android.view.View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val ready = warm.isCompleted || android.os.SystemClock.uptimeMillis() >= until
                if (ready) {
                    (application as App).studioMark("frame")
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                } else {
                    content.postDelayed({ content.invalidate() }, 16)
                }
                return ready
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingBook(intent)
    }

    private fun handleIncomingBook(intent: Intent?) {
        if (intent?.action == com.flerty.wikiflerty.audio.AudioService.ACTION_OPEN) {
            AudioNav.player = true
            intent.setAction(null)
            return
        }
        if (intent != null && intent.action == ACTION_OPEN_BOOK) {
            intent.getStringExtra(EXTRA_BOOK_ID)?.let { libraryViewModel.openById(it) }
            intent.setAction(null)
            return
        }
        if (intent?.action == Intent.ACTION_SEND_MULTIPLE) {
            val many: List<Uri> = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            }
            if (many.isNotEmpty()) libraryViewModel.importAll(many)
            intent.setAction(null)
            return
        }
        val uri: Uri? = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            else -> null
        }
        if (uri != null) {
            libraryViewModel.import(uri, openAfterImport = true)
            intent?.setAction(null)
        }
    }
}

const val ACTION_OPEN_BOOK = "com.flerty.wikiflerty.OPEN_BOOK"
const val EXTRA_BOOK_ID = "bookId"
