package ai.opencode.feature.settings

import ai.opencode.core.sharing.SessionActivityLimit
import ai.opencode.core.sharing.SharedKeys
import ai.opencode.core.sharing.SharedStore
import ai.opencode.core.store.TestStore
import ai.opencode.core.testing.TestIsolationRule
import ai.opencode.server.OpenCodeServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SessionActivityLimitSettingTests {
    @get:Rule val isolation = TestIsolationRule()

    @Test
    fun theSliderWritesEveryChoiceIncludingMaximumAndOff() = runTest {
        val shared = SettingsTestShared()
        val server = OpenCodeServer(url = "http://localhost:9", username = "", password = "")
        val store = TestStore(HomeSettingsFeature.State(server = server), HomeSettingsFeature(), this) {
            this[SharedStore] = shared.store
        }

        assertEquals(SessionActivityLimit.One, shared.get(SharedKeys.sessionActivityLimit))
        store.send(HomeSettingsFeature.Action.SessionActivityLimitChanged(SessionActivityLimit.Maximum))
        assertEquals(SessionActivityLimit.Maximum, shared.get(SharedKeys.sessionActivityLimit))
        store.send(HomeSettingsFeature.Action.SessionActivityLimitChanged(SessionActivityLimit.Off))
        assertEquals(SessionActivityLimit.Off, shared.get(SharedKeys.sessionActivityLimit))
        store.send(HomeSettingsFeature.Action.SessionActivityLimitChanged(SessionActivityLimit.Two))
        assertEquals(SessionActivityLimit.Two, shared.get(SharedKeys.sessionActivityLimit))
        store.finish()
    }
}
