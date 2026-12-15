package ai.opencode.feature.auto

import ai.opencode.core.ui.OpenCodeAppTheme
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/**
 * The app's own car UI, built from OpenCode's components rather than the Car App Library
 * templates. A wide head unit gets the session rail and the chat side by side; the mic is the
 * primary control and the keyboard only appears in Parked mode.
 *
 * Started by adb (`am start -n ai.opencode.drive/.feature...CarHomeActivity`), or by an
 * Automotive OS launcher when the activity gets one.
 */
class CarHomeActivity : ComponentActivity() {
    companion object {
        /** QA preview: `am start ... -e preview Driving` (or Parked) renders that car state. */
        const val EXTRA_PREVIEW = "preview"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val preview = intent.getStringExtra(EXTRA_PREVIEW)?.let { name ->
            runCatching { CarRestriction.valueOf(name) }.getOrNull()
        }
        setContent {
            OpenCodeAppTheme {
                CarHomeScreen(previewRestriction = preview)
            }
        }
    }
}
