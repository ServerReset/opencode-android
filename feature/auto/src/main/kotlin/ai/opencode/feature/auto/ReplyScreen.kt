package ai.opencode.feature.auto

import androidx.car.app.CarContext
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template

/**
 * The reply menu: one tap for the common instructions, or the car's voice input for
 * anything else. Both end in [onReply].
 */
class ReplyScreen(
    carContext: CarContext,
    private val onReply: (String) -> Unit,
) : AutoScreen(carContext) {
    override fun onGetTemplate(): Template {
        val list = ItemList.Builder()
        list.addItem(
            Row.Builder()
                .setTitle(carContext.getString(R.string.auto_reply_speak))
                .setOnClickListener { openVoice() }
                .build(),
        )
        for (suggestion in suggestions()) {
            list.addItem(
                Row.Builder()
                    .setTitle(suggestion)
                    .setOnClickListener { send(suggestion) }
                    .build(),
            )
        }
        return ListTemplate.Builder()
            .setTitle(carContext.getString(R.string.auto_reply_title))
            .setHeaderAction(Action.BACK)
            .setSingleList(list.build())
            .build()
    }

    private fun suggestions(): List<String> = listOf(
        carContext.getString(R.string.auto_reply_quick_continue),
        carContext.getString(R.string.auto_reply_quick_fix),
        carContext.getString(R.string.auto_reply_quick_status),
        carContext.getString(R.string.auto_reply_quick_tests),
    )

    private fun send(text: String) {
        onReply(text)
        screenManager.pop()
    }

    private fun openVoice() {
        screenManager.pushForResult(VoiceReplyScreen(carContext)) { result ->
            val text = (result as? String)?.trim().orEmpty()
            if (text.isNotEmpty()) send(text)
        }
    }
}
