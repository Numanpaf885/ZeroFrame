package io.github.numanpaf885.zeroframe.wipe

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import java.io.File
import kotlin.time.Duration.Companion.minutes

/** Free-space wipe on the emulator's internal storage, capped at 50 MB. */
@RunWith(AndroidJUnit4::class)
class WipeEngineTest {
    @get:Rule
    val timeout: Timeout = Timeout.seconds(300)

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val engine = WipeEngine(context)
    private val cap = 50L * 1024 * 1024

    @Test
    fun fillsUpToTheCapThenDeletesFillFiles() = runTest(timeout = 5.minutes) {
        val volume = engine.volumes().first { !it.removable }
        assertTrue("emulator needs > 50 MB above the safety margin", WipeMath.bytesToFill(volume.stats()) >= cap)
        var filesSeen = 0
        var bytesOnDisk = 0L
        val written = engine.run(volume, cap = cap) { w, _ ->
            if (w >= cap / 2 && filesSeen == 0) {
                val files = volume.fillDir.listFiles().orEmpty()
                filesSeen = files.size
                bytesOnDisk = files.sumOf { it.length() }
            }
        }
        assertEquals(cap, written)
        assertTrue("fill files exist while running", filesSeen >= 1)
        assertTrue(bytesOnDisk > 0)
        assertFalse("fill files deleted afterwards", volume.fillDir.listFiles().orEmpty().isNotEmpty())
    }

    @Test
    fun cancelStillDeletesFillFiles() = runTest(timeout = 5.minutes) {
        val volume = engine.volumes().first { !it.removable }
        val written = engine.run(volume, cap = cap, shouldStop = { volume.fillDir.listFiles().orEmpty().sumOf { it.length() } > cap / 5 })
        assertTrue(written in 1 until cap)
        assertFalse(volume.fillDir.listFiles().orEmpty().isNotEmpty())
    }

    @Test
    fun leftoverFillFilesAreCleanedUpOnStart() {
        val volume = engine.volumes().first { !it.removable }
        volume.fillDir.mkdirs()
        val stray = File(volume.fillDir, "fill_0.bin").apply { writeBytes(ByteArray(4096)) }
        engine.cleanupAll()
        assertFalse(stray.exists())
    }
}
