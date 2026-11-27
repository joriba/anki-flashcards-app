package app.flashcards.data.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** What the device is connected to right now. */
data class NetState(val online: Boolean, val unmetered: Boolean)

/** Connectivity as a flow; tests use a fake. */
fun interface NetworkMonitor {
  fun state(): Flow<NetState>
}

class AndroidNetworkMonitor(context: Context) : NetworkMonitor {
  private val cm = context.getSystemService(ConnectivityManager::class.java)

  override fun state(): Flow<NetState> =
    callbackFlow {
        fun current(): NetState {
          val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return NetState(false, false)
          return NetState(
            online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            // Wi-Fi and ethernet; not mobile data or a phone's hotspot.
            unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
          )
        }
        val callback =
          object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
              trySend(current())
            }

            override fun onLost(network: Network) {
              trySend(current())
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
              trySend(current())
            }
          }
        trySend(current())
        cm.registerDefaultNetworkCallback(callback)
        awaitClose { cm.unregisterNetworkCallback(callback) }
      }
      .distinctUntilChanged()
}
