package com.flerty.wikiflerty.system

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.flerty.wikiflerty.App
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

object Links {
    private val _internet = MutableStateFlow(true)
    private val _server = MutableStateFlow(true)
    val internet: StateFlow<Boolean> = _internet.asStateFlow()
    val server: StateFlow<Boolean> = _server.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false
    private var lossJob: Job? = null
    private var probeJob: Job? = null

    fun start(app: App) {
        if (started) return
        started = true
        val cm = app.getSystemService(ConnectivityManager::class.java)
        _internet.value = validated(cm)
        _server.value = _internet.value && app.account.available
        runCatching {
            cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    _internet.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                }

                override fun onLost(network: Network) {
                    scope.launch {
                        delay(1_500)
                        _internet.value = validated(cm)
                    }
                }
            })
        }
        scope.launch {
            combine(_internet, app.account.reachable) { net, reach -> net to reach }.collect { (net, reach) ->
                when {
                    !app.account.available -> settle(false)
                    !net -> settle(false)
                    reach -> settle(true)
                    else -> {
                        if (lossJob?.isActive != true) lossJob = scope.launch {
                            delay(6_000)
                            if (!app.account.reachable.value) settle(false)
                        }
                    }
                }
                if (net && app.account.available && (!reach || !_server.value)) probe(app)
            }
        }
    }

    private fun settle(up: Boolean) {
        if (up) lossJob?.cancel()
        _server.value = up
    }

    private fun probe(app: App) {
        if (probeJob?.isActive == true) return
        probeJob = scope.launch {
            var wait = 4_000L
            while (_internet.value && !(_server.value && app.account.reachable.value)) {
                if (app.account.ping()) {
                    settle(true)
                    break
                }
                delay(wait)
                wait = (wait * 2).coerceAtMost(60_000L)
            }
        }
    }

    private fun validated(cm: ConnectivityManager?): Boolean = runCatching {
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return true
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(true)
}
