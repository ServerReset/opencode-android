package ai.opencode.app

import ai.opencode.core.log.AppLog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Debug
import java.io.File
import kotlin.concurrent.thread

/**
 * Debug builds only: forces a full GC, then writes an HPROF into the app cache, so a heap
 * analysis sees what is reachable and not what just hasn't been collected.
 *
 * `adb shell am broadcast -a ai.opencode.drive.debug.HEAP_DUMP -p ai.opencode.drive.debug`
 */
class DebugHeapDumpReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val pending = goAsync()
        thread(name = "debug-heap-dump") {
            try {
                Runtime.getRuntime().gc()
                Runtime.getRuntime().gc()
                val file = File(context.cacheDir, "debug-heap.hprof")
                file.delete()
                Debug.dumpHprofData(file.absolutePath)
                AppLog.app.notice { "Debug heap dump: ${file.length()} bytes, limit=${Runtime.getRuntime().maxMemory()}" }
            } catch (failure: Throwable) {
                AppLog.app.error { "Debug heap dump failed: ${failure::class.java.simpleName}" }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION = "ai.opencode.drive.debug.HEAP_DUMP"
    }
}
