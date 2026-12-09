package ai.opencode.feature.auto

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

/**
 * The phone app's Android Auto / Automotive entry point. It runs in the same process as the
 * phone app, so the saved server and its credentials are the ones the driver already paired.
 */
class OpenCodeCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator {
        // A debug build is installed by hand next to a car host that may be a preview build.
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        // The library's sample list holds the Android Auto and Automotive template hosts.
        return HostValidator.Builder(applicationContext)
            .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
            .build()
    }

    override fun onCreateSession(): Session = AutoSession()
}

private class AutoSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen = SessionsScreen(carContext)
}
