package app.harmonica

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/**
 * Follows the connection the system uses, for as long as the process lives. `tell` hears whether
 * there is one at all and whether it is paid for by the byte, as mobile data and hotspots are.
 */
class Connection(context: Context, private val tell: (reachable: Boolean, metered: Boolean) -> Unit) {
    init {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        // The callback says nothing when there is no connection to begin with.
        if (manager.activeNetwork == null) tell(false, false)
        manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            private var told: Boolean? = null

            override fun onCapabilitiesChanged(network: Network, about: NetworkCapabilities) {
                val metered = !about.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                // It also fires for every change of the signal.
                if (metered == told) return
                told = metered
                tell(true, metered)
            }

            override fun onLost(network: Network) {
                told = null
                tell(false, false)
            }
        })
    }
}
