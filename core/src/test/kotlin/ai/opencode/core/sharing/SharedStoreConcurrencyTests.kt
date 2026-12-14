package ai.opencode.core.sharing

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedStoreConcurrencyTests {
    @Test
    fun aSlowKeyDoesNotBlockAnotherKey() = runBlocking {
        val readStarted = CountDownLatch(1)
        val release = CountDownLatch(1)
        val bytes = object : SharedBytes {
            override fun read(kind: SharedStorageKind, id: String): ByteArray? {
                if (id == "slow") {
                    readStarted.countDown()
                    release.await(10, TimeUnit.SECONDS)
                }
                return null
            }

            override fun write(kind: SharedStorageKind, id: String, data: ByteArray?) {}
        }
        val store = SharedStore(bytes)
        val slowKey = SharedKey.appStorage("slow", 0)
        val fastKey = SharedKey.appStorage("fast", 0)

        val slow = async(Dispatchers.Default) { store.reference(slowKey) }
        assertTrue("the slow read started", readStarted.await(5, TimeUnit.SECONDS))
        val started = System.nanoTime()
        val fast = store.reference(fastKey)
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertTrue("the fast key waited ${elapsedMs}ms for the slow one", elapsedMs < 1_000)

        release.countDown()
        slow.await()
        assertEquals("one reference per key", fast, store.reference(fastKey))
    }
}
