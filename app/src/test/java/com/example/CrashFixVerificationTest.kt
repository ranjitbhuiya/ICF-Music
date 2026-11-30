package com.example

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.BitmapFactory
import android.os.Binder
import android.os.Looper
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppPreferencesStore
import com.example.data.local.IcfMusicDatabase
import com.example.localization.LanguageManager
import com.example.model.AppThemeMode
import com.example.playback.IcfMusicPlaybackService
import com.example.playback.MusicPlayerController
import com.example.quickshare.NearbyQuickShareEngine
import com.example.quickshare.NearbyQuickShareListener
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "xxxhdpi")
class CrashFixVerificationTest {

    @Test
    fun rasterDrawablesDoNotUpscaleUnderXxxhdpi() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val drawableIds = listOf(
            R.drawable.img_icf_splash_photo,
            R.drawable.img_default_album_art,
            R.drawable.img_empty_library_art,
            R.drawable.ic_icf_music_brand,
            R.drawable.ic_icf_music_launcher
        )

        for (resId in drawableIds) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, resId, opts)
            assertTrue("Drawable $resId must have valid width", opts.outWidth > 0)
            assertTrue("Drawable $resId must have valid height", opts.outHeight > 0)
            val estimatedBytes = opts.outWidth.toLong() * opts.outHeight.toLong() * 4L
            // Must stay well below Android's ~100 MB Canvas bitmap limit even on xxxhdpi devices
            assertTrue(
                "Drawable $resId decoded too large (${opts.outWidth}x${opts.outHeight}, $estimatedBytes bytes)",
                estimatedBytes < 20L * 1024L * 1024L
            )
            assertTrue(
                "Drawable $resId dimensions must fit GL texture limit (<= 2048px)",
                opts.outWidth <= 2048 && opts.outHeight <= 2048
            )
        }
    }

    @Test
    fun roomMigrationFromV1ToV4PreservesAllExistingUserData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_v1_v4_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Seed a real v1 SQLite database matching ICF Music v1 schema
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `favorite_songs` (`songId` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`))"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `playlists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `playlist_songs` (`playlistId` INTEGER NOT NULL, `songId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`playlistId`, `songId`), FOREIGN KEY(`playlistId`) REFERENCES `playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_playlist_songs_playlistId` ON `playlist_songs` (`playlistId`)"
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_playlist_songs_songId` ON `playlist_songs` (`songId`)"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `play_history` (`songId` INTEGER NOT NULL, `playedAt` INTEGER NOT NULL, `playCount` INTEGER NOT NULL, PRIMARY KEY(`songId`))"
            )
            sqlite.execSQL("INSERT INTO `favorite_songs` (`songId`, `addedAt`) VALUES (501, 1700000000)")
            sqlite.execSQL("INSERT INTO `playlists` (`id`, `name`, `createdAt`, `updatedAt`) VALUES (7, 'Gym Mix', 1700000000, 1700000100)")
            sqlite.execSQL("INSERT INTO `playlist_songs` (`playlistId`, `songId`, `position`, `addedAt`) VALUES (7, 501, 0, 1700000200)")
            sqlite.execSQL("INSERT INTO `play_history` (`songId`, `playedAt`, `playCount`) VALUES (501, 1700000300, 4)")
            sqlite.version = 1
        }

        val migratedDb = Room.databaseBuilder(context, IcfMusicDatabase::class.java, dbName)
            .openHelperFactory(FrameworkSQLiteOpenHelperFactory())
            .addMigrations(
                IcfMusicDatabase.MIGRATION_1_2,
                IcfMusicDatabase.MIGRATION_2_3,
                IcfMusicDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        try {
            assertEquals(listOf(501L), migratedDb.favoriteDao().observeFavoriteIds().first())
            val playlist = migratedDb.playlistDao().getPlaylistById(7L)
            assertNotNull(playlist)
            assertEquals("Gym Mix", playlist?.name)
            assertEquals(null, playlist?.customArtworkPath)
            assertEquals(1, migratedDb.playlistDao().getPlaylistSongs(7L).size)
            assertEquals(1, migratedDb.playHistoryDao().observeHistory().first().size)

            // Verify writing customArtworkPath works after migration
            migratedDb.playlistDao().updatePlaylistArtwork(7L, "/data/user/0/test/cover.jpg")
            assertEquals("/data/user/0/test/cover.jpg", migratedDb.playlistDao().getPlaylistById(7L)?.customArtworkPath)

            // Verify MIGRATION_3_4 is idempotent if run against a table that already has customArtworkPath
            val writableDb = migratedDb.openHelper.writableDatabase
            IcfMusicDatabase.MIGRATION_3_4.migrate(writableDb)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun dataStoreRecoversGracefullyFromCorruptedPreferencesFile() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsFile = File(context.filesDir, "datastore/icf_music_preferences.preferences_pb")
        prefsFile.parentFile?.mkdirs()
        prefsFile.writeBytes(byteArrayOf(0x00, 0xFF.toByte(), 0x7F, 0x13, 0x42, 0x99.toByte()))

        val store = AppPreferencesStore(context)
        val prefs = store.preferencesFlow.first()
        assertNotNull(prefs)
        assertEquals(AppThemeMode.OBSIDIAN_BLACK, prefs.themeMode)

        store.setListenerName("Verified User")
        val updated = store.preferencesFlow.first()
        assertEquals("Verified User", updated.listenerName)
    }

    @Test
    fun languageManagerWrapContextPreservesApplicationContextAndDefaults() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        LanguageManager.saveBootstrapLanguageTag(context, LanguageManager.SYSTEM_DEFAULT_TAG)

        // With system default, wrapContext must return the exact base context untouched
        val wrappedDefault = LanguageManager.wrapContext(context)
        assertSame(context, wrappedDefault)

        // Localized context wrapper must preserve applicationContext and resolve Hindi & Arabic safely
        val hindiCtx = LanguageManager.createLocalizedContext(context, "hi")
        assertNotNull(hindiCtx.applicationContext)
        assertTrue(hindiCtx.getString(R.string.app_name).isNotBlank())

        val arabicCtx = LanguageManager.createLocalizedContext(context, "ar")
        assertTrue(LanguageManager.isRtlLanguage("ar"))
        assertTrue(arabicCtx.getString(R.string.nav_home).isNotBlank())
    }

    @Test
    fun playbackServiceAndControllerLifecycleDoNotCrash() {
        val serviceController = Robolectric.buildService(IcfMusicPlaybackService::class.java)
            .create()
        val service = serviceController.get()
        assertNotNull(service)
        service.onTaskRemoved(null)
        serviceController.destroy()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val playerController = MusicPlayerController(
            context = context,
            onTrackStarted = {},
            onPersistPlaybackState = { _, _, _, _, _ -> }
        )
        // Safe operations when disconnected / offline
        playerController.togglePlayPause()
        playerController.skipNext()
        playerController.skipPrevious()
        playerController.seekTo(1500L)
        playerController.toggleShuffle()
        playerController.cycleRepeatMode()
        playerController.removeFromQueue(0)
        playerController.moveQueueItem(0, 1)
        val vol = playerController.getMusicVolumeFraction()
        assertTrue(vol in 0f..1f)
        playerController.setMusicVolumeFraction(0.5f)
        playerController.release()
    }

    @Test
    fun quickShareEngineCleanupDoesNotInitializePlayServicesWhenUnused() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val noopListener = object : NearbyQuickShareListener {
            override fun onPeerDiscovered(endpointId: String, deviceName: String) = Unit
            override fun onPeerLost(endpointId: String) = Unit
            override fun onConnectionInitiated(endpointId: String, peerName: String, authPin4Digit: String, isIncoming: Boolean) = Unit
            override fun onConnectionEstablished(endpointId: String) = Unit
            override fun onConnectionRejectedOrFailed(endpointId: String, reason: String) = Unit
            override fun onPeerDisconnected(endpointId: String) = Unit
            override fun onControlMessageReceived(endpointId: String, bytes: ByteArray) = Unit
            override fun onIncomingFilePayloadStarted(endpointId: String, payloadId: Long) = Unit
            override fun onPayloadProgress(payloadId: Long, bytesTransferred: Long, totalBytes: Long) = Unit
            override fun onPayloadCompleted(payloadId: Long, isIncoming: Boolean, inputStreamProvider: (() -> InputStream?)?, cleanup: () -> Unit) = Unit
            override fun onPayloadFailedOrCancelled(payloadId: Long, cancelled: Boolean) = Unit
        }
        val engine = NearbyQuickShareEngine(context, noopListener)
        engine.stopDiscovery()
        engine.stopAdvertising()
        engine.stopAll()
    }

    @Test
    fun mainActivityColdStartAndRestartDoNotCrash() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val serviceComponent = ComponentName(app, IcfMusicPlaybackService::class.java)
        Shadows.shadowOf(app).setComponentNameAndServiceForBindService(serviceComponent, Binder())

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            scenario.onActivity { activity ->
                assertNotNull(activity)
                assertTrue(activity.application is IcfMusicApplication)
            }
            // Simulate activity recreation (configuration change / restart)
            scenario.recreate()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            scenario.onActivity { activity ->
                assertNotNull(activity)
            }
        }
    }
}
