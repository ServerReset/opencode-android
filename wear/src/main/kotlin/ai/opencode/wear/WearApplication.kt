package ai.opencode.wear

import ai.opencode.core.dependencies.AppContext
import ai.opencode.core.dependencies.DependencyValues
import android.app.Application

/** Installs the one process-wide dependency the shared server client reads. */
class WearApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DependencyValues.installRoot { this[AppContext] = applicationContext }
    }
}
