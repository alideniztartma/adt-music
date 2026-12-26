package com.alideniz.adtmusic.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network as AndroidNetwork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** İnternet bağlantısının anlık durumu. Ağ değişirken (Wi-Fi → mobil) kısa kopmalar yok sayılır. */
class NetworkMonitor(context: Context, private val scope: CoroutineScope) {

    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val _online = MutableStateFlow(runCatching { cm == null || cm.activeNetwork != null }.getOrDefault(true))
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private var losing: Job? = null

    init {
        runCatching {
            cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: AndroidNetwork) {
                    scope.launch { losing?.cancel(); _online.value = true }
                }

                override fun onLost(network: AndroidNetwork) {
                    scope.launch {
                        losing?.cancel()
                        losing = scope.launch { delay(1_500); _online.value = false }
                    }
                }
            })
        }
    }
}
