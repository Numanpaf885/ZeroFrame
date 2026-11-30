package io.github.numanpaf885.zeroframe.gallery

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import io.github.numanpaf885.zeroframe.TestMedia
import io.github.numanpaf885.zeroframe.core.permissions.StorageAccess
import io.github.numanpaf885.zeroframe.gallery.data.MediaStoreRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaStoreRepositoryTest {
    @get:Rule
    val timeout: Timeout = Timeout.seconds(300)

    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(*StorageAccess.mediaPermissions())

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val repo = MediaStoreRepository(context)

    @Before
    fun setUp() = TestMedia.cleanUp(context)

    @After
    fun tearDown() = TestMedia.cleanUp(context)

    @Test
    fun findsTestImageAndItsAlbum() = runTest {
        val created = TestMedia.createImage(context, "zf_repo_test.jpg")

        val item = repo.query(bucketId = null, newestFirst = true, limit = 500, offset = 0).firstOrNull { it.id == created.id }
        assertNotNull("test image not returned by MediaStore query", item)
        assertEquals("zf_repo_test.jpg", item!!.displayName)
        assertEquals(created.bytes.size.toLong(), item.size)

        val album = repo.albums().firstOrNull { it.bucketId == item.bucketId }
        assertNotNull(album)
        assertEquals(TestMedia.FOLDER, album!!.name)
        assertTrue(repo.count(item.bucketId) >= 1)
        assertTrue(repo.query(item.bucketId, newestFirst = false, limit = 10, offset = 0).any { it.id == created.id })
    }
}
