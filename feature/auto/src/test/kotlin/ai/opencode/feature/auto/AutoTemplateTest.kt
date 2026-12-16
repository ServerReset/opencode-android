package ai.opencode.feature.auto

import android.content.Context
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.SearchTemplate
import androidx.car.app.testing.TestCarContext
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The restored Android Auto surface, driven through the Car App Library's fake host. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AutoTemplateTest {
    private fun carContext(): TestCarContext =
        TestCarContext.createCarContext(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun sessionsWithoutAPairedServerAsksToPair() {
        val carContext = carContext()
        val template = SessionsScreen(carContext).onGetTemplate()
        assertTrue("expected the pairing message, was ${template::class.java.simpleName}", template is MessageTemplate)
    }

    @Test
    fun aSessionWithoutAPairedServerAsksToPair() {
        val carContext = carContext()
        val template = SessionScreen(carContext, "ses_test").onGetTemplate()
        assertTrue("expected the pairing message, was ${template::class.java.simpleName}", template is MessageTemplate)
    }

    @Test
    fun searchWithoutAPairedServerKeepsItsSearchTemplate() {
        val carContext = carContext()
        val template = SearchSessionsScreen(carContext).onGetTemplate()
        assertTrue("expected a search template, was ${template::class.java.simpleName}", template is SearchTemplate)
    }

    @Test
    fun aReplyScreenListsItsQuickReplies() {
        val carContext = carContext()
        val template = ReplyScreen(carContext) { }.onGetTemplate()
        assertTrue("expected a list template, was ${template::class.java.simpleName}", template is ListTemplate)
    }

    @Test
    fun theVoiceReplyScreenAsksForSpeechOrText() {
        val carContext = carContext()
        val template = VoiceReplyScreen(carContext).onGetTemplate()
        assertTrue("expected a search template, was ${template::class.java.simpleName}", template is SearchTemplate)
    }
}
