package io.github.numanpaf885.zeroframe.scanner

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import io.github.numanpaf885.zeroframe.TestMedia
import io.github.numanpaf885.zeroframe.core.db.ZeroFrameDatabase
import io.github.numanpaf885.zeroframe.core.permissions.StorageAccess
import io.github.numanpaf885.zeroframe.deepdelete.DeepDeleter
import io.github.numanpaf885.zeroframe.deepdelete.SimilarFinder
import io.github.numanpaf885.zeroframe.gallery.data.MediaStoreRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import java.io.File
import kotlin.time.Duration.Companion.minutes

/** Full scan of the emulator; the only files it acts on are the ones this test creates. */
@RunWith(AndroidJUnit4::class)
class ScannerTest {
    @get:Rule
    val timeout: Timeout = Timeout.seconds(300)

    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(*StorageAccess.mediaPermissions())

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val repo = MediaStoreRepository(context)
    private val db = Room.inMemoryDatabaseBuilder(context, ZeroFrameDatabase::class.java).build()
    private val engine = ScanEngine(context, repo, SimilarFinder(context, repo, db.hashDao()))
    private val deleter = DeepDeleter(context, repo, db.hashDao())
    private val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), TestMedia.FOLDER)

    @Before
    fun setUp() {
        dir.deleteRecursively()
        TestMedia.cleanUp(context)
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
        TestMedia.cleanUp(context)
        db.close()
    }

    @Test
    fun fullScanFindsPlantedLeftoversAndDeepDeletesThem() = runTest(timeout = 10.minutes) {
        val hidden = File(dir, ".hidden/zf_hidden.jpg").apply { parentFile!!.mkdirs(); writeBytes(TestMedia.jpeg(200, 150)) }
        val disguised = File(dir, "zf_notes.txt").apply { writeBytes(TestMedia.jpeg(180, 120)) }
        val jpeg = TestMedia.jpeg(160, 160)
        val prefix = ByteArray(4096) { (it % 200).toByte() }
        val blob = File(dir, "zf_blob.bin").apply { writeBytes(prefix + jpeg + ByteArray(1024)) }
        val visible = TestMedia.createImage(context, "zf_visible.jpg") // a normal gallery photo
        assertTrue(engine.canFullScan())

        val findings = engine.scan(full = true) {}
        val byPath = findings.associateBy {
            when (val s = it.source) {
                is FindingSource.Plain -> s.path
                is FindingSource.Embedded -> s.path
                is FindingSource.Media -> s.item.path
            }
        }
        val visiblePath = repo.item(visible.id)!!.path
        assertTrue("photos the gallery shows must never be listed", findings.none {
            (it.source as? FindingSource.Media)?.item?.id == visible.id || (visiblePath != null && byPath.containsKey(visiblePath))
        })
        assertTrue("only trashed MediaStore items may be findings", findings.all { (it.source as? FindingSource.Media)?.trashed != false })
        assertEquals(FindingCategory.Hidden, byPath[hidden.path]?.category)
        assertEquals(FindingCategory.Disguised, byPath[disguised.path]?.category)
        val embedded = byPath[blob.path]
        assertNotNull("JPEG inside the blob not found", embedded)
        assertTrue(embedded!!.category == FindingCategory.Embedded || embedded.category == FindingCategory.Orphans)
        val range = embedded.source as FindingSource.Embedded
        assertEquals(prefix.size.toLong(), range.offset)
        assertEquals(jpeg.size.toLong(), range.length)

        // Deep delete the planted leftovers.
        val report = deleter.deepDeleteFile(hidden.path)
        assertTrue(report.overwritten)
        assertTrue(report.deleted)
        assertFalse(hidden.exists())
        var checked = false
        deleter.testHook = { cp ->
            assertFalse(cp.readBack().contentEquals(jpeg))
            checked = true
        }
        val embeddedReport = deleter.overwriteEmbedded(blob.path, range.offset, range.length, embedded.name)
        deleter.testHook = null
        assertTrue(checked)
        assertTrue(embeddedReport.overwritten)
        assertTrue("container file is kept", blob.exists())
        assertEquals((prefix.size + jpeg.size + 1024).toLong(), blob.length())
        assertTrue(blob.readBytes().copyOfRange(0, prefix.size).contentEquals(prefix))
    }

    private fun shell(command: String) {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
    }
}
