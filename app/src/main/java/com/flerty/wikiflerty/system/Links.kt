package com.flerty.wikiflerty.system

import android.net.ConnectivityManager
import android.util.Log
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
import kotlinx.coroutines.launch

object Links {
    private val _internet = MutableStateFlow(true)
    private val _server = MutableStateFlow(true)
    val internet: StateFlow<Boolean> = _internet.asStateFlow()
    val server: StateFlow<Boolean> = _server.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false
    private var verifyJob: Job? = null
    private var probeJob: Job? = null
    private var cm: ConnectivityManager? = null
    private lateinit var app: App

    fun start(app: App) {
        if (started) return
        started = true
        this.app = app
        cm = app.getSystemService(ConnectivityManager::class.java)
        _internet.value = network()
        _server.value = _internet.value && app.account.available
        runCatching {
            cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = changed()
                override fun onLost(network: Network) = changed()
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    val had = _internet.value
                    _internet.value = network()
                    if (had != _internet.value) changed()
                }
            })
        }
        scope.launch {
            app.account.reachable.collect { reach ->
                Log.i("WFLinks", "reachable=$reach")
                if (!reach) verify()
            }
        }
        if (!_server.value && app.account.available) verify()
    }

    private fun changed() {
        Log.i("WFLinks", "network changed net=${network()}")
        _internet.value = network()
        verify()
    }

    private fun verify() {
        if (verifyJob?.isActive == true) return
        verifyJob = scope.launch {
            delay(2_500)
            val up = check()
            settle(up)
            if (!up) probe()
        }
    }

    private suspend fun check(): Boolean {
        if (!app.account.available) return false
        repeat(2) { attempt ->
            val net = network()
            val ok = net && app.account.ping()
            Log.i("WFLinks", "check attempt=$attempt net=$net ping=$ok")
            if (ok) return true
            if (attempt == 0) delay(3_000)
        }
        return false
    }

    private fun settle(up: Boolean) {
        _internet.value = network()
        if (_server.value != up) {
            Log.i("WFLinks", "server ${if (up) "up" else "down"}")
            _server.value = up
        }
    }

    private fun probe() {
        if (probeJob?.isActive == true) return
        probeJob = scope.launch {
            var wait = 4_000L
            while (!_server.value) {
                delay(wait)
                if (network() && app.account.ping()) {
                    settle(true)
                    break
                }
                wait = (wait * 2).coerceAtMost(60_000L)
            }
        }
    }

    private fun network(): Boolean = runCatching {
        val m = cm ?: return true
        val caps = m.getNetworkCapabilities(m.activeNetwork ?: return false) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)
}
