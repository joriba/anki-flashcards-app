package app.flashcards.data.ai

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.flashcards.data.InMemoryApiKeyStore
import app.flashcards.data.UserPrefs
import app.flashcards.testing.FakeNetwork
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AiGateTest {
  @get:Rule val tmp = TemporaryFolder()
  private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val prefs by lazy { UserPrefs(PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "p.preferences_pb") }) }
  private val keys = InMemoryApiKeyStore("sk-ant-x")
  private val net = FakeNetwork()
  private val gate by lazy { AiGate(keys, prefs, net) }

  @After fun tearDown() = scope.cancel()

  private suspend fun status() = gate.status.first()

  @Test
  fun readyWithAKeyAndAConnection() = runTest { assertEquals(AiStatus.Ready, status()) }

  @Test
  fun noKey() = runTest {
    keys.set(null)
    assertEquals(AiStatus.NoKey, status())
  }

  @Test
  fun offlineOnlyWinsOverEverything() = runTest {
    keys.set(null)
    net.state.value = NetState(online = false, unmetered = false)
    prefs.setOfflineOnly(true)
    assertEquals(AiStatus.OfflineOnly, status())
  }

  @Test
  fun noConnection() = runTest {
    net.state.value = NetState(online = false, unmetered = false)
    assertEquals(AiStatus.NoConnection, status())
  }

  @Test
  fun wifiOnlyWaitsOnMobileData() = runTest {
    net.state.value = NetState(online = true, unmetered = false)
    assertEquals(AiStatus.Ready, status())
    prefs.setAiWifiOnly(true)
    assertEquals(AiStatus.NeedsWifi, status())
    net.state.value = NetState(online = true, unmetered = true)
    assertEquals(AiStatus.Ready, status())
  }
}
