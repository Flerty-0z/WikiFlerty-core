package com.flerty.wikiflerty.system

import com.flerty.wikiflerty.tr
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.R
import com.flerty.wikiflerty.ai.AiPrompts
import com.flerty.wikiflerty.ai.ChatMessage
import com.flerty.wikiflerty.data.ReadStatus
import com.flerty.wikiflerty.ui.MainActivity
import com.flerty.wikiflerty.ui.ACTION_OPEN_BOOK
import com.flerty.wikiflerty.ui.EXTRA_BOOK_ID
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

object ReturnNotify {
    const val ACTION_CHECK = "com.flerty.wikiflerty.RETURN_CHECK"
    private const val CHANNEL = "return_book"
    private const val REQUEST = 4401
    private const val DAY = 24 * 60 * 60 * 1000L
    private const val WAIT = 7 * DAY

    private fun prefs(context: Context) = context.getSharedPreferences("return_notify", Context.MODE_PRIVATE)

    private fun dir(context: Context) = File(context.filesDir, "return").apply { mkdirs() }

    fun enabled(context: Context): Boolean = prefs(context).getBoolean("on", true)

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("on", on).apply()
        schedule(context)
    }

    fun saveText(context: Context, bookId: String, text: String) {
        runCatching {
            val folder = dir(context)
            folder.listFiles()?.filter { it.name != "$bookId.txt" }?.forEach { it.delete() }
            File(folder, "$bookId.txt").writeText(text)
        }
    }

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST,
        Intent(context, ReturnReceiver::class.java).setAction(ACTION_CHECK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = pending(context)
        alarms.cancel(intent)
        if (!enabled(context)) return
        val app = context.applicationContext as? App ?: return
        val book = last(app) ?: return
        val last = book.lastReadAt ?: return
        if (prefs(context).getLong("done", 0L) == last) return
        val now = System.currentTimeMillis()
        var at = java.time.Instant.ofEpochMilli(maxOf(last + WAIT, now + AlarmManager.INTERVAL_HALF_HOUR)).atZone(java.time.ZoneId.systemDefault())
        if (at.hour < 10) at = at.withHour(10).withMinute(20)
        if (at.hour > 19) at = at.plusDays(1).withHour(10).withMinute(20)
        alarms.setWindow(AlarmManager.RTC, at.toInstant().toEpochMilli(), AlarmManager.INTERVAL_HALF_HOUR, intent)
    }

    private fun last(app: App) = app.library.books.value.filter { it.lastReadAt != null }.maxByOrNull { it.lastReadAt ?: 0L }
        ?.takeIf { it.status == ReadStatus.Reading && it.progress in 0.02..0.97 }

    fun check(context: Context) {
        val app = context.applicationContext as? App ?: return
        if (!enabled(context)) return
        val hour = java.time.LocalTime.now().hour
        if (hour !in 10..20) return
        val book = last(app) ?: return
        val last = book.lastReadAt ?: return
        val now = System.currentTimeMillis()
        if (now - last < WAIT) return
        val prefs = prefs(context)
        if (prefs.getLong("done", 0L) == last) return
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Возврат к книге"), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val percent = (book.progress * 100).toInt().coerceIn(1, 99)
        val source = File(dir(context), "${book.id}.txt").takeIf { it.exists() }?.readText()
        val recap = source?.let { recap(app, book.title, it) }
        val head = tr("«{0}» ждёт тебя", book.title)
        val text = recap ?: tr("Ты остановился на {0}%. Вернёмся к чтению?", percent)
        val big = if (recap != null) tr("{0}\n\nПрочитано {1}% · продолжить с того же места", recap, percent) else text
        val tap = PendingIntent.getActivity(
            context,
            REQUEST + 1,
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_OPEN_BOOK)
                .putExtra(EXTRA_BOOK_ID, book.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify_book)
            .setContentTitle(head)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(REQUEST + 2, notification) }
        prefs.edit().putLong("done", last).apply()
    }

    private fun recap(app: App, title: String, text: String): String? = runCatching {
        val provider = app.ai.current() ?: return null
        val model = app.ai.settings.value.modelFor(provider)
        runBlocking {
            withTimeoutOrNull(35_000) {
                val out = StringBuilder()
                app.ai.chat(
                    provider,
                    model,
                    tr("Ты помогаешь читателю вернуться к книге. Пиши по-русски, коротко и живо."),
                    listOf(ChatMessage(true, AiPrompts.returnRecap(title, text))),
                ).collect { out.append(it) }
                out.toString()
            }
        }
    }.getOrNull()
        ?.replace("**", "")
        ?.replace("[[", "«")
        ?.replace("]]", "»")
        ?.trim()
        ?.takeIf { it.length >= 20 }
        ?.let { if (it.length > 420) it.take(417).substringBeforeLast(' ') + "…" else it }
}

class ReturnReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReturnNotify.ACTION_CHECK) {
            runCatching { ReturnNotify.schedule(context) }
            return
        }
        val done = goAsync()
        Thread {
            runCatching { ReturnNotify.check(context) }
            runCatching { ReturnNotify.schedule(context) }
            done.finish()
        }.start()
    }
}
