package ai.opencode.server

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocalNetworkPermissionTests {
    @Before
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetDispatcher() = Dispatchers.resetMain()

    @Test
    fun onlyALocalServerWithoutAccessIsBlocked() {
        val off = LocalNetworkPermission(isGranted = { false }, openSettings = {})
        assertTrue(off.blocks(OpenCodeServer(url = "http://192.168.1.5:4096", username = "", password = "")))
        assertFalse(off.blocks(OpenCodeServer(url = "https://example.com", username = "", password = "")))

        val on = LocalNetworkPermission(isGranted = { true }, openSettings = {})
        assertTrue(on.hasAccess())
        assertFalse(on.blocks(OpenCodeServer(url = "http://192.168.1.5:4096", username = "", password = "")))
    }

    @Test
    fun requestNeedsARegisteredRequester() = runBlocking {
        var granted = false
        val permission = LocalNetworkPermission(isGranted = { granted }, openSettings = {})
        assertFalse(permission.request())

        val remove = permission.register {
            granted = true
            true
        }
        assertTrue(permission.request())
        remove()
        assertFalse(permission.request())
    }
}
