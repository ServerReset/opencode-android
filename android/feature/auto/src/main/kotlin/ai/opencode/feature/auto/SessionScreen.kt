package ai.opencode.feature.auto

import ai.opencode.feature.drive.DriveClient
import ai.opencode.feature.drive.DriveMessage
import ai.opencode.feature.drive.DrivePermission
import ai.opencode.feature.drive.DriveSpeaker
import ai.opencode.server.OpenCodeClientError
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.model.OpenCodePermissionReply
import ai.opencode.server.model.OpenCodeSession
import androidx.car.app.CarContext
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** How many changed templates a run may push before the driver refreshes by hand (the host allows 5 per task). */
private const val MAX_AUTO_REFRESHES = 3

/**
 * One session: its newest messages, a permission it is blocked on, and the two things a
 * driver does about them - speak a reply, or stop the run.
 */
class SessionScreen(
    carContext: CarContext,
    private val sessionID: String,
) : AutoScreen(carContext) {
    private sealed interface State {
        data object Loading : State
        data object Ready : State
        data object NoServer : State
        data class Failed(val message: String) : State
    }

    private val drive = DriveClient()
    private var state: State = State.Loading
    private var server: OpenCodeServer? = null
    private var session: OpenCodeSession? = null
    private var messages: List<DriveMessage> = emptyList()
    private var permission: DrivePermission? = null
    private var hasPendingForm = false
    private var running = false
    private var loading = false
    private var notice: String? = null
    private var ticker: Job? = null
    private var autoRefreshes = 0

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                startTicker()
            }

            override fun onStop(owner: LifecycleOwner) {
                ticker?.cancel()
                ticker = null
            }
        })
        load()
    }

    private fun load(silent: Boolean = false) {
        if (loading) return
        loading = true
        if (!silent) {
            autoRefreshes = 0
            state = State.Loading
            invalidateIfVisible()
        }
        val saved = AutoServers.saved()
        if (saved == null) {
            loading = false
            state = State.NoServer
            invalidateIfVisible()
            return
        }
        server = saved
        scope.launch {
            try {
                val fresh = drive.session(saved, sessionID)
                val detail = drive.sessionDetail(saved, fresh)
                val changed = messages != detail.messages || permission != detail.permission ||
                    hasPendingForm != detail.hasPendingForm || running != detail.isActive ||
                    session?.title != fresh.title
                session = fresh
                messages = detail.messages
                permission = detail.permission
                hasPendingForm = detail.hasPendingForm
                running = detail.isActive
                state = State.Ready
                if (!silent || changed) invalidateIfVisible()
                startTicker()
            } catch (error: CancellationException) {
                throw error
            } catch (error: OpenCodeClientError) {
                if (!silent) state = State.Failed(error.message)
                invalidateIfVisible()
            } catch (error: Exception) {
                if (!silent) state = State.Failed(error.message ?: carContext.getString(R.string.auto_session_title))
                invalidateIfVisible()
            } finally {
                loading = false
            }
        }
    }

    /**
     * While the agent works, the screen follows it - but only a few times. Every changed
     * template spends the host's per-task quota (5), so a run that never settles cannot
     * refresh forever; the driver taps Refresh after that.
     */
    private fun startTicker() {
        if (ticker?.isActive == true || !running || autoRefreshes >= MAX_AUTO_REFRESHES) return
        ticker = scope.launch {
            try {
                while (isActive && autoRefreshes < MAX_AUTO_REFRESHES) {
                    delay(12_000)
                    autoRefreshes += 1
                    load(silent = true)
                }
            } finally {
                ticker = null
                if (running) invalidateIfVisible()
            }
        }
    }

    private fun sendReply(text: String) {
        val server = server ?: return
        notice = carContext.getString(R.string.auto_sending)
        invalidateIfVisible()
        scope.launch {
            try {
                drive.send(server, sessionID, text)
                notice = carContext.getString(R.string.auto_sent)
                running = true
                autoRefreshes = 0
                startTicker()
            } catch (error: CancellationException) {
                throw error
            } catch (error: OpenCodeClientError) {
                notice = carContext.getString(R.string.auto_send_failed, error.message)
            }
            invalidateIfVisible()
            load(silent = true)
        }
    }

    private fun stopRun() {
        val server = server ?: return
        scope.launch {
            try {
                val stopped = drive.stop(server, sessionID)
                notice = if (stopped) carContext.getString(R.string.auto_stopped) else carContext.getString(R.string.auto_session_idle)
                running = false
                ticker?.cancel()
                ticker = null
            } catch (error: CancellationException) {
                throw error
            } catch (error: OpenCodeClientError) {
                notice = carContext.getString(R.string.auto_stop_failed, error.message)
            }
            invalidateIfVisible()
            load(silent = true)
        }
    }

    private fun answer(reply: OpenCodePermissionReply) {
        val server = server ?: return
        val pending = permission ?: return
        scope.launch {
            try {
                drive.answerPermission(server, sessionID, pending.id, reply)
                notice = carContext.getString(
                    if (reply == OpenCodePermissionReply.Reject) R.string.auto_permission_rejected else R.string.auto_permission_approved,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: OpenCodeClientError) {
                notice = carContext.getString(R.string.auto_permission_failed, error.message)
            }
            invalidateIfVisible()
            load(silent = true)
        }
    }

    override fun onGetTemplate(): Template = when (val current = state) {
        State.Loading -> messageTemplate(carContext.getString(R.string.auto_session_loading), back = true)
        State.NoServer -> messageTemplate(
            carContext.getString(R.string.auto_no_server),
            action = Action.Builder()
                .setTitle(carContext.getString(R.string.auto_retry))
                .setOnClickListener { load() }
                .build(),
            back = true,
        )
        is State.Failed -> messageTemplate(
            carContext.getString(R.string.auto_session_error, current.message),
            action = Action.Builder()
                .setTitle(carContext.getString(R.string.auto_retry))
                .setOnClickListener { load() }
                .build(),
            back = true,
        )
        State.Ready -> sessionTemplate()
    }

    @Suppress("DEPRECATION")
    private fun sessionTemplate(): Template {
        val list = ItemList.Builder()
        notice?.let { text ->
            list.addItem(
                Row.Builder()
                    .setTitle(text)
                    .build(),
            )
        }
        list.addItem(
            Row.Builder()
                .setTitle(carContext.getString(R.string.auto_speak_reply))
                .setOnClickListener { push(VoiceReplyScreen(carContext)) }
                .build(),
        )
        list.addItem(
            Row.Builder()
                .setTitle(carContext.getString(R.string.auto_quick_replies))
                .setOnClickListener { push(ReplyScreen(carContext, onReply = ::sendReply)) }
                .build(),
        )
        permission?.let { pending ->
            list.addItem(
                Row.Builder()
                    .setTitle(carContext.getString(R.string.auto_approve))
                    .addText(pending.title)
                    .setOnClickListener { answer(OpenCodePermissionReply.Once) }
                    .build(),
            )
            list.addItem(
                Row.Builder()
                    .setTitle(carContext.getString(R.string.auto_reject))
                    .addText(pending.title)
                    .setOnClickListener { answer(OpenCodePermissionReply.Reject) }
                    .build(),
            )
        }
        if (running && autoRefreshes >= MAX_AUTO_REFRESHES) {
            list.addItem(
                Row.Builder()
                    .setTitle(carContext.getString(R.string.auto_session_refresh))
                    .setOnClickListener {
                        autoRefreshes = 0
                        load(silent = true)
                    }
                    .build(),
            )
        }
        if (hasPendingForm) {
            list.addItem(Row.Builder().setTitle(carContext.getString(R.string.auto_pending_form)).build())
        }
        if (messages.isEmpty()) list.setNoItemsMessage(carContext.getString(R.string.auto_session_empty))
        for (message in messages) {
            list.addItem(
                Row.Builder()
                    .setTitle(speakerLabel(message.speaker))
                    .addText(message.text)
                    .build(),
            )
        }
        return ListTemplate.Builder()
            .setTitle(session?.title ?: carContext.getString(R.string.auto_session_title))
            .setHeaderAction(Action.BACK)
            .setSingleList(list.build())
            .setActionStrip(actionStrip())
            .build()
    }

    private fun actionStrip(): ActionStrip {
        val strip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle(carContext.getString(R.string.auto_respond))
                    .setOnClickListener { push(VoiceReplyScreen(carContext)) }
                    .build(),
            )
        if (running) {
            strip.addAction(
                Action.Builder()
                    .setIcon(icon(R.drawable.auto_stop))
                    .setOnClickListener { stopRun() }
                    .build(),
            )
        } else {
            strip.addAction(
                Action.Builder()
                    .setIcon(icon(R.drawable.auto_refresh))
                    .setOnClickListener { load(silent = true) }
                    .build(),
            )
        }
        return strip.build()
    }

    private fun speakerLabel(speaker: DriveSpeaker): String = carContext.getString(
        when (speaker) {
            DriveSpeaker.You -> R.string.auto_message_you
            DriveSpeaker.Assistant -> R.string.auto_message_assistant
            DriveSpeaker.Tool -> R.string.auto_message_tool
            DriveSpeaker.System -> R.string.auto_message_system
        },
    )
}
