package app.videohook

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether the phone is on Wi-Fi (or a cable) right now. */
class WifiWatch(context: Context) {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    init {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        _connected.value = manager.getNetworkCapabilities(manager.activeNetwork).isWifi()
        manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                _connected.value = capabilities.isWifi()
            }

            override fun onLost(network: Network) {
                _connected.value = false
            }
        })
    }

    private fun NetworkCapabilities?.isWifi() = this != null &&
        (hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
}
