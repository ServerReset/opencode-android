package ai.opencode.feature.auto

import androidx.car.app.CarContext
import androidx.car.app.model.Action
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template

/**
 * The voice-first reply box. The car's keyboard has the microphone; whatever it hears or the
 * driver types is handed to the session and this screen closes.
 */
class ReplyScreen(
    carContext: CarContext,
    private val onReply: (String) -> Unit,
) : AutoScreen(carContext) {
    private var submitted = false

    private val callback = object : SearchTemplate.SearchCallback {
        override fun onSearchSubmitted(searchText: String) {
            if (submitted) return
            val text = searchText.trim()
            if (text.isEmpty()) return
            submitted = true
            onReply(text)
            screenManager.pop()
        }
    }

    override fun onGetTemplate(): Template =
        SearchTemplate.Builder(callback)
            .setSearchHint(carContext.getString(R.string.auto_reply_hint))
            .setShowKeyboardByDefault(false)
            .setHeaderAction(Action.BACK)
            .build()
}
