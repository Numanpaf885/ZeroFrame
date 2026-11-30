package io.github.numanpaf885.zeroframe.deepdelete

import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Size
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import io.github.numanpaf885.zeroframe.TestMedia
import io.github.numanpaf885.zeroframe.core.db.ZeroFrameDatabase
import io.github.numanpaf885.zeroframe.core.permissions.StorageAccess
import io.github.numanpaf885.zeroframe.gallery.data.MediaStoreRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs only against images this test creates in Pictures/ZeroFrameTest. On API 30+ CI grants
 * "All files access" before the run (toggling it during a test kills the app process).
 */
@RunWith(AndroidJUnit4::class)
class DeepDeleteTest {
    @get:Rule
    val timeout: Timeout = Timeout.seconds(300)

    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(*StorageAccess.mediaPermissions())

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val repo = MediaStoreRepository(context)
    private val db = Room.inMemoryDatabaseBuilder(context, ZeroFrameDatabase::class.java).build()
    private val deleter = DeepDeleter(context, repo, db.hashDao())

    @Before
    fun setUp() {
        TestMedia.cleanUp(context)
    }

    @After
    fun tearDown() {
        deleter.testHook = null
        TestMedia.cleanUp(context)
        db.close()
    }

    @Test
    fun pathMode_overwritesThenRemovesFileRowAndThumbnails() = runTest {
        val created = TestMedia.createImage(context, "zf_deep_path.jpg", TestMedia.jpeg(640, 480))
        val item = repo.item(created.id)!!
        createThumbnail(created.id, item.uri)
        val thumbsBefore = deleter.thumbnailFiles(item).filter { it.exists() }

        var checked = false
        deleter.testHook = { cp ->
            val now = cp.readBack()
            assertEquals("overwrite must keep the length", created.bytes.size, now.size)
            assertFalse("bytes must differ from the original", now.contentEquals(created.bytes))
            assertFalse("overwrite must not be zeros", now.all { it == 0.toByte() })
            checked = true
        }
        val report = deleter.deepDelete(listOf(item), requestConsent = { error("own test file needs no consent") }).single()

        assertTrue("test hook must run before deletion", checked)
        assertTrue(report.overwritten)
        assertNull(report.overwriteSkipped)
        assertEquals(true, report.renamed)
        assertTrue(report.deleted)
        assertTrue(report.rowGone)
        assertEquals(true, report.fileGone)
        assertNull("MediaStore row must be gone", repo.item(created.id))
        assertFalse("file must be gone", File(item.path!!).exists())
        assertThumbnailsGone(item, thumbsBefore, report)
    }

    /**
     * Where Android keeps thumbnails varies: API <= 28 exposes them (legacy table, .thumbnails), some
     * later releases keep them in MediaProvider's private storage. Whatever an app can reach must be
     * removed and counted; and afterwards Android must not serve a thumbnail for the item any more.
     */
    @Test
    fun thumbnailsAreGoneAfterDeepDelete() = runTest {
        val created = TestMedia.createImage(context, "zf_deep_thumb.jpg", TestMedia.jpeg(640, 480))
        val item = repo.item(created.id)!!
        createThumbnail(created.id, item.uri)
        val reachable = deleter.thumbnailFiles(item).filter { it.exists() }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            // API <= 28 creates the legacy thumbnail row + file synchronously; later MediaProvider writes lazily.
            assertTrue("no thumbnail found among ${deleter.thumbnailFiles(item)}", reachable.isNotEmpty())
        }

        val report = deleter.deepDelete(listOf(item), requestConsent = { false }).single()
        assertTrue(report.deleted)
        assertThumbnailsGone(item, reachable, report)
        assertFalse("Android still serves a thumbnail", thumbnailServed(created.id, item.uri))
    }

    /**
     * No reachable thumbnail copy may survive. The exact count is checked where Android writes its
     * thumbnails synchronously (API <= 28); from Android 10 MediaProvider writes and invalidates its
     * cache asynchronously, so the copies the test saw and the ones the deleter saw can differ.
     */
    private fun assertThumbnailsGone(item: io.github.numanpaf885.zeroframe.gallery.data.GalleryItem, before: List<File>, report: DeepDeleteReport) {
        val leftover = (deleter.thumbnailFiles(item) + before).distinct().filter { it.exists() }
        assertTrue("thumbnail copies left: $leftover (before: $before, reported removed: ${report.thumbnailsRemoved})", leftover.isEmpty())
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) assertEquals(before.size, report.thumbnailsRemoved)
    }

    private fun thumbnailServed(id: Long, uri: android.net.Uri): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                context.contentResolver.loadThumbnail(uri, Size(96, 96), null)
                true
            } catch (e: java.io.IOException) {
                false
            }
        } else {
            MediaStore.Images.Thumbnails.getThumbnail(context.contentResolver, id, MediaStore.Images.Thumbnails.MINI_KIND, null) != null
        }

    @Test
    fun uriMode_overwritesThroughContentUriThenDeletes() = runTest {
        val created = TestMedia.createImage(context, "zf_deep_uri.jpg")
        val item = repo.item(created.id)!!

        var checked = false
        deleter.testHook = { cp ->
            val now = cp.readBack()
            assertTrue(now.size >= created.bytes.size)
            assertFalse(now.copyOf(created.bytes.size).contentEquals(created.bytes))
            checked = true
        }
        val report = deleter.deepDelete(listOf(item), requestConsent = { error("own test file needs no consent") }, preferPath = false).single()

        assertTrue(checked)
        assertTrue(report.overwritten)
        assertNull("renaming needs path access", report.renamed)
        assertTrue(report.deleted)
        assertTrue(report.rowGone)
        assertNull(repo.item(created.id))
    }

    private fun createThumbnail(id: Long, uri: android.net.Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(uri, Size(96, 96), null)
        } else {
            MediaStore.Images.Thumbnails.getThumbnail(context.contentResolver, id, MediaStore.Images.Thumbnails.MINI_KIND, null)
        }
    }

    private fun shell(command: String) {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
    }
}
