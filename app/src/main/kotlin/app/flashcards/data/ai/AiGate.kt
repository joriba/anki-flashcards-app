package app.flashcards.data.ai

import app.flashcards.data.ApiKeyStore
import app.flashcards.data.UserPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Whether AI buttons work right now, and if not, why. */
enum class AiStatus {
  Ready,
  NoKey,
  /** The user turned "Offline only" on. */
  OfflineOnly,
  NoConnection,
  /** "AI on Wi‑Fi only" is on and the phone is on mobile data. */
  NeedsWifi,
}

/** Combines the key, the two connectivity switches and the network into one [AiStatus]. */
class AiGate(private val keys: ApiKeyStore, private val prefs: UserPrefs, private val network: NetworkMonitor) {
  val status: Flow<AiStatus> =
    combine(keys.hasKey, prefs.offlineOnly, prefs.aiWifiOnly, network.state()) { hasKey, offline, wifiOnly, net ->
        when {
          offline -> AiStatus.OfflineOnly
          !hasKey -> AiStatus.NoKey
          !net.online -> AiStatus.NoConnection
          wifiOnly && !net.unmetered -> AiStatus.NeedsWifi
          else -> AiStatus.Ready
        }
      }
      .distinctUntilChanged()
}
