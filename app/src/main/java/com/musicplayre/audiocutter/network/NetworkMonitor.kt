package com.musicplayre.audiocutter.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper

/** Tracks whether the device has an internet connection. */
object NetworkMonitor {

    private const val OFFLINE_DELAY_MS = 600L

    private val handler = Handler(Looper.getMainLooper())
    private val listeners = mutableSetOf<(Boolean) -> Unit>()
    private lateinit var connectivity: ConnectivityManager
    private val confirmOffline = Runnable { update(check()) }

    var isOnline = true
        private set

    fun start(context: Context) {
        connectivity = context.getSystemService(ConnectivityManager::class.java)
        isOnline = check()
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val online = hasInternet(caps)
                handler.post { report(online) }
            }

            override fun onLost(network: Network) {
                handler.post { report(false) }
            }
        })
    }

    fun addListener(listener: (Boolean) -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: (Boolean) -> Unit) {
        listeners -= listener
    }

    /** Reads the current connection state right away. */
    fun refresh(): Boolean {
        handler.removeCallbacks(confirmOffline)
        update(check())
        return isOnline
    }

    private fun report(online: Boolean) {
        handler.removeCallbacks(confirmOffline)
        // Wait briefly so switching between Wi-Fi and mobile data does not flash the dialog.
        if (online) update(true) else handler.postDelayed(confirmOffline, OFFLINE_DELAY_MS)
    }

    private fun update(online: Boolean) {
        if (online == isOnline) return
        isOnline = online
        listeners.toList().forEach { it(online) }
    }

    private fun check(): Boolean {
        val network = connectivity.activeNetwork ?: return false
        return connectivity.getNetworkCapabilities(network)?.let(::hasInternet) ?: false
    }

    private fun hasInternet(caps: NetworkCapabilities) =
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
}
