package ai.opencode.feature.system.notifications

import ai.opencode.feature.system.liveactivity.SessionActivityAttributes.ContentState.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionAttentionNotificationsTest {
    @Test
    fun everySettledPhaseHasItsOwnKind() {
        assertNull(SessionAttentionNotifications.kind(Phase.working))
        assertEquals(SessionAttentionNotifications.Kind.NeedsInput, SessionAttentionNotifications.kind(Phase.needsInput))
        assertEquals(SessionAttentionNotifications.Kind.Done, SessionAttentionNotifications.kind(Phase.done))
        assertEquals(SessionAttentionNotifications.Kind.Failed, SessionAttentionNotifications.kind(Phase.failed))
        assertEquals(SessionAttentionNotifications.Kind.Stopped, SessionAttentionNotifications.kind(Phase.stopped))
    }

    @Test
    fun kindsUseDifferentChannels() {
        val channels = SessionAttentionNotifications.Kind.entries.map { it.channel }
        assertEquals(channels.size, channels.distinct().size)
    }
}
