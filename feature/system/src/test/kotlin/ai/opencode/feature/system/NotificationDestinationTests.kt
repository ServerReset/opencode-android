package ai.opencode.feature.system

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationDestinationTests {
    @Test
    fun intentCarriesTheSavedServerAndSession() {
        val intent = NotificationDestination(serverKey = "opencode|http://192.168.86.100:49375", sessionID = "ses_1")
            .intent(RuntimeEnvironment.getApplication(), Intent(Intent.ACTION_MAIN))
        assertNotNull(intent)
        assertEquals(NotificationDestination.ACTION_OPEN, intent!!.action)
        assertEquals("opencode|http://192.168.86.100:49375", intent.getStringExtra(NotificationDestination.EXTRA_SERVER))
        assertEquals("ses_1", intent.getStringExtra(NotificationDestination.EXTRA_SESSION))
    }
}
