package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppPreferencesStore
import com.example.data.local.ProfilePhotoStorageManager
import com.example.ui.components.ProfilePhotoCropperScreen
import com.example.ui.theme.IcfMusicTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ProfilePhotoTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun computeCropRectCentersLandscapePhotoAndClampsZoomPan() {
        val (left, top, size) = ProfilePhotoStorageManager.computeCropRectPx(
            bitmapWidth = 1600,
            bitmapHeight = 800,
            viewportSizePx = 400f,
            scale = 1f,
            offsetX = 0f,
            offsetY = 0f
        )
        assertEquals(400, left)
        assertEquals(0, top)
        assertEquals(800, size)

        val (zLeft, zTop, zSize) = ProfilePhotoStorageManager.computeCropRectPx(
            bitmapWidth = 1600,
            bitmapHeight = 800,
            viewportSizePx = 400f,
            scale = 2f,
            offsetX = 5000f,
            offsetY = -5000f
        )
        assertEquals(400, zSize)
        assertTrue(zLeft in 0..(1600 - zSize))
        assertTrue(zTop in 0..(800 - zSize))
    }

    @Test
    fun cropSaveReplaceAndDeleteOperateStrictlyInAppPrivateProfileStorage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val srcBitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.MAGENTA)
        }

        val firstPath = ProfilePhotoStorageManager.cropAndSaveProfilePhoto(
            context = context,
            sourceBitmap = srcBitmap,
            cropLeftPx = 100,
            cropTopPx = 0,
            cropSizePx = 600,
            previousPhotoPath = null
        )
        assertNotNull(firstPath)
        val firstFile = File(firstPath!!)
        assertTrue(firstFile.exists())
        assertTrue(firstFile.canonicalPath.startsWith(File(context.filesDir, "profile").canonicalPath))
        assertTrue(ProfilePhotoStorageManager.isValidExistingPhoto(firstPath))

        val secondPath = ProfilePhotoStorageManager.cropAndSaveProfilePhoto(
            context = context,
            sourceBitmap = srcBitmap,
            cropLeftPx = 0,
            cropTopPx = 0,
            cropSizePx = 600,
            previousPhotoPath = firstPath
        )
        assertNotNull(secondPath)
        assertFalse(firstFile.exists())
        assertTrue(ProfilePhotoStorageManager.isValidExistingPhoto(secondPath))

        ProfilePhotoStorageManager.deleteProfilePhoto(context, secondPath)
        assertFalse(ProfilePhotoStorageManager.isValidExistingPhoto(secondPath))

        val outsideFile = File(context.cacheDir, "unrelated_file.txt").apply { writeText("keep") }
        ProfilePhotoStorageManager.deleteProfilePhoto(context, outsideFile.absolutePath)
        assertTrue(outsideFile.exists())
        outsideFile.delete()
        srcBitmap.recycle()
    }

    @Test
    fun persistsAndRemovesProfilePhotoPathInLocalDataStore() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AppPreferencesStore(context)

        store.setProfilePhotoPath("/data/user/0/com.icfmusic.player/files/profile/avatar_test.jpg")
        val saved = store.preferencesFlow.first()
        assertEquals(
            "/data/user/0/com.icfmusic.player/files/profile/avatar_test.jpg",
            saved.profilePhotoPath
        )

        store.setProfilePhotoPath(null)
        val cleared = store.preferencesFlow.first()
        assertNull(cleared.profilePhotoPath)
    }

    @Test
    fun cropScreenKeepsCancelAndSavePhotoFullyVisibleOnSmallScreenWithTallPortraitPhoto() {
        val tallPortraitBitmap = Bitmap.createBitmap(900, 1800, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
        }
        var cancelled = false

        composeRule.setContent {
            IcfMusicTheme {
                // Simulate a compact 320x568dp screen
                Box(modifier = Modifier.size(width = 320.dp, height = 568.dp)) {
                    ProfilePhotoCropperScreen(
                        sourceUri = null,
                        previousPhotoPath = null,
                        preloadedBitmap = tallPortraitBitmap,
                        onCancel = { cancelled = true },
                        onSaved = {},
                        onError = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val cancelNode = composeRule.onNodeWithTag("crop_cancel_button")
        val saveNode = composeRule.onNodeWithTag("crop_save_button")

        cancelNode.assertIsDisplayed().assertIsEnabled()
        saveNode.assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
        composeRule.onNodeWithText("Save Photo").assertIsDisplayed()

        val cancelBounds = cancelNode.getUnclippedBoundsInRoot()
        val saveBounds = saveNode.getUnclippedBoundsInRoot()

        // Cancel must be strictly to the left of Save Photo and both strictly inside 568dp height
        assertTrue(cancelBounds.right <= saveBounds.left)
        assertTrue(cancelBounds.bottom <= 568.dp)
        assertTrue(saveBounds.bottom <= 568.dp)
        assertTrue(cancelBounds.top >= 0.dp)
        assertTrue(saveBounds.top >= 0.dp)

        cancelNode.performClick()
        composeRule.waitForIdle()
        assertTrue(cancelled)
        tallPortraitBitmap.recycle()
    }

    @Test
    fun cropScreenSavesPhotoAndKeepsButtonsVisibleOnShortLandscapeScreen() {
        val wideBitmap = Bitmap.createBitmap(1600, 900, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.GREEN)
        }
        var savedPath: String? = null

        composeRule.setContent {
            IcfMusicTheme {
                // Simulate short landscape / split-screen viewport
                Box(modifier = Modifier.size(width = 640.dp, height = 380.dp)) {
                    ProfilePhotoCropperScreen(
                        sourceUri = null,
                        previousPhotoPath = null,
                        preloadedBitmap = wideBitmap,
                        onCancel = {},
                        onSaved = { savedPath = it },
                        onError = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val saveNode = composeRule.onNodeWithTag("crop_save_button")
        val cancelNode = composeRule.onNodeWithTag("crop_cancel_button")

        cancelNode.assertIsDisplayed().assertIsEnabled()
        saveNode.assertIsDisplayed().assertIsEnabled()
        assertTrue(saveNode.getUnclippedBoundsInRoot().bottom <= 380.dp)
        assertTrue(cancelNode.getUnclippedBoundsInRoot().bottom <= 380.dp)

        saveNode.performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { savedPath != null }

        assertNotNull(savedPath)
        assertTrue(ProfilePhotoStorageManager.isValidExistingPhoto(savedPath))

        val context = ApplicationProvider.getApplicationContext<Context>()
        ProfilePhotoStorageManager.deleteProfilePhoto(context, savedPath)
        wideBitmap.recycle()
    }

    @Test
    fun appVersionResourcesMatch140() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("ICF Music", context.getString(R.string.app_name))
        assertEquals("Version 1.4.0", context.getString(R.string.app_version_label))
    }
}
