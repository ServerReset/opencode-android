package ai.opencode.feature.auto

import androidx.annotation.DrawableRes
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarIcon
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** A car screen with a scope that ends with it and the small template pieces every screen shares. */
abstract class AutoScreen(carContext: CarContext) : Screen(carContext) {
    protected val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                scope.cancel()
            }
        })
    }

    /** Refreshing a template the driver can't see yet throws nothing and does nothing. */
    protected fun invalidateIfVisible() {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) invalidate()
    }

    protected fun push(screen: Screen) {
        screenManager.push(screen)
    }

    protected fun icon(@DrawableRes resource: Int): CarIcon =
        CarIcon.Builder(IconCompat.createWithResource(carContext, resource)).build()

    @Suppress("DEPRECATION")
    protected fun messageTemplate(text: String, action: Action? = null, back: Boolean = false): Template =
        MessageTemplate.Builder(text)
            .setTitle(carContext.getString(R.string.auto_app_name))
            .setHeaderAction(if (back) Action.BACK else Action.APP_ICON)
            .apply { action?.let(::addAction) }
            .build()
}
