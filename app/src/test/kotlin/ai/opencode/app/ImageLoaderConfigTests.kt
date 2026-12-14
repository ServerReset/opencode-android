package ai.opencode.app

import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImageLoaderConfigTests {
    @Test
    fun imageCachesAreBounded() {
        val application = RuntimeEnvironment.getApplication() as OpenCodeApplication
        val loader = application.newImageLoader(application)
        assertEquals(64L * 1024 * 1024, loader.memoryCache?.maxSize)
        assertEquals(64L * 1024 * 1024, loader.diskCache?.maxSize)
    }
}
