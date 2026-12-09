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
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.R
import com.flerty.wikiflerty.ui.MainActivity

object TariffNotify {
    const val ACTION_CHECK = "com.flerty.wikiflerty.TARIFF_CHECK"
    const val ACTION_OPEN = "com.flerty.wikiflerty.TARIFF_OPEN"
    private const val CHANNEL = "tariff"
    private const val REQUEST = 4301
    private const val DAY = 24 * 60 * 60 * 1000L

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST,
        Intent(context, CommunityReceiver::class.java).setAction(ACTION_CHECK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(context: Context) {
        val app = context.applicationContext as? App ?: return
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = pending(context)
        alarms.cancel(intent)
        val state = app.account.state.value
        if (!app.account.available || state.login == null || state.plan == "free" || state.until <= System.currentTimeMillis()) return
        alarms.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_HOUR, 3 * AlarmManager.INTERVAL_HOUR, intent)
    }

    fun title(plan: String) = when (plan) {
        "plus" -> tr("Облако+")
        "plus2" -> tr("Облако++")
        "family" -> tr("Семья")
        else -> tr("Тариф")
    }

    fun left(until: Long, now: Long = System.currentTimeMillis()): Int = kotlin.math.ceil((until - now).toDouble() / DAY).toInt()

    fun check(context: Context) {
        val app = context.applicationContext as? App ?: return
        val state = app.account.state.value
        if (state.login == null || state.plan == "free" || state.until <= 0) return
        val now = System.currentTimeMillis()
        val days = left(state.until, now)
        if (days !in 1..3) return
        val stage = if (days <= 1) "last" else "soon"
        val prefs = context.getSharedPreferences("tariff_notify", Context.MODE_PRIVATE)
        val key = "${state.until}:$stage"
        if (prefs.getBoolean(key, false)) return
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Тариф облака"), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val name = title(state.plan)
        val head = if (stage == "last") tr("{0} заканчивается завтра", name) else tr("{0} закончится через {1} дн.", name, days)
        val text = tr("Книги в облаке останутся, но загружать новые сверх {0} не получится. Когда срок закончится, тариф можно будет оформить снова", com.flerty.wikiflerty.ui.cloudSize(state.base))
        val tap = PendingIntent.getActivity(
            context,
            REQUEST + 1,
            Intent(context, MainActivity::class.java).setAction(ACTION_OPEN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify_book)
            .setContentTitle(head)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(REQUEST + 2, notification) }
        prefs.edit().putBoolean(key, true).apply()
    }
}
