package com.flerty.wikiflerty.sync

import android.content.Context
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

object Push {
    @Volatile
    private var ready = false

    fun init(app: App) {
        if (BuildConfig.FCM_APP_ID.isBlank() || app.packageName != "com.flerty.wikiflerty") return
        runCatching {
            if (FirebaseApp.getApps(app).isEmpty()) {
                FirebaseApp.initializeApp(
                    app,
                    FirebaseOptions.Builder()
                        .setApplicationId(BuildConfig.FCM_APP_ID)
                        .setApiKey(BuildConfig.FCM_API_KEY)
                        .setProjectId(BuildConfig.FCM_PROJECT)
                        .setGcmSenderId(BuildConfig.FCM_SENDER)
                        .build(),
                )
            }
            ready = true
        }
    }

    fun register(app: App) {
        if (!ready || app.account.state.value.login == null) return
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                app.appScope.launch { send(app, token, true) }
            }
        }
    }

    suspend fun send(app: App, token: String, on: Boolean) = withContext(Dispatchers.IO) {
        val login = app.account.state.value.login ?: return@withContext
        val prefs = app.getSharedPreferences("push", Context.MODE_PRIVATE)
        val mark = "$login:$token"
        if (on && prefs.getString("sent", null) == mark) return@withContext
        runCatching {
            app.account.chat("push", JSONObject().put("text", token).put("on", on))
            prefs.edit().putString("sent", if (on) mark else null).apply()
        }
    }

    suspend fun drop(app: App) {
        if (!ready) return
        val prefs = app.getSharedPreferences("push", Context.MODE_PRIVATE)
        val token = prefs.getString("sent", null)?.substringAfter(':') ?: return
        send(app, token, false)
    }
}

class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val app = application as? App ?: return
        app.appScope.launch { Push.send(app, token, true) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val app = application as? App ?: return
        if (app.account.foreground) {
            runCatching { app.community.pendingMentions() }
            return
        }
        runCatching { com.flerty.wikiflerty.system.CommunityNotify.check(this) }
    }
}
