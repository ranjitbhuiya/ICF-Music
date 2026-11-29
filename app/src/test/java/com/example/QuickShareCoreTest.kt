package com.example

import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.IcfMusicDatabase
import com.example.data.local.TransferHistoryEntity
import com.example.quickshare.DuplicateResolution
import com.example.quickshare.FileTransferStatus
import com.example.quickshare.QrCodeGenerator
import com.example.quickshare.QuickShareFileCategory
import com.example.quickshare.QuickShareUtils
import com.example.quickshare.SelectedShareFile
import com.example.quickshare.TransferDirection
import com.example.quickshare.TransferManifestProtocol
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class QuickShareCoreTest {

    @Test
    fun categorizesSupportedFileTypesAccurately() {
        assertEquals(QuickShareFileCategory.MUSIC, QuickShareUtils.categorizeFile("track.mp3", "audio/mpeg"))
        assertEquals(QuickShareFileCategory.MUSIC, QuickShareUtils.categorizeFile("lossless.flac", null))
        assertEquals(QuickShareFileCategory.PHOTOS, QuickShareUtils.categorizeFile("pic.jpg", "image/jpeg"))
        assertEquals(QuickShareFileCategory.VIDEOS, QuickShareUtils.categorizeFile("clip.mp4", "video/mp4"))
        assertEquals(QuickShareFileCategory.DOCUMENTS, QuickShareUtils.categorizeFile("report.pdf", "application/pdf"))
        assertEquals(QuickShareFileCategory.DOCUMENTS, QuickShareUtils.categorizeFile("notes.docx", null))
        assertEquals(QuickShareFileCategory.OTHER_FILES, QuickShareUtils.categorizeFile("archive.zip", "application/zip"))
    }

    @Test
    fun sanitizesPathTraversalAndIllegalFilenameChars() {
        assertEquals("song.mp3", QuickShareUtils.sanitizeFileName("../../etc/song.mp3"))
        assertEquals("my_file_.pdf", QuickShareUtils.sanitizeFileName("C:\\temp\\my:file?.pdf"))
        assertEquals("fallback.bin", QuickShareUtils.sanitizeFileName("...", "fallback.bin"))
        val longName = "a".repeat(200) + ".mp3"
        val sanitized = QuickShareUtils.sanitizeFileName(longName)
        assertTrue(sanitized.length <= 160)
        assertTrue(sanitized.endsWith(".mp3"))
    }

    @Test
    fun resolvesDuplicateFilenamesWithoutOverwriting() {
        val existing = setOf("anthem.mp3", "Anthem (1).mp3")
        val unique = QuickShareUtils.resolveUniqueFileName("anthem.mp3", existing)
        assertEquals("anthem (2).mp3", unique)

        val noCollision = QuickShareUtils.resolveUniqueFileName("fresh.flac", existing)
        assertEquals("fresh.flac", noCollision)
    }

    @Test
    fun protocolEncodesAndDecodesManifestApprovalAndFileMeta() {
        val selected = listOf(
            SelectedShareFile(
                id = "f1",
                uri = Uri.parse("content://media/external/audio/media/1"),
                displayName = "Midnight.mp3",
                mimeType = "audio/mpeg",
                sizeBytes = 5_242_880L,
                category = QuickShareFileCategory.MUSIC
            ),
            SelectedShareFile(
                id = "f2",
                uri = Uri.parse("content://media/external/downloads/2"),
                displayName = "Guide.pdf",
                mimeType = "application/pdf",
                sizeBytes = 1_048_576L,
                category = QuickShareFileCategory.DOCUMENTS
            )
        )

        val manifestBytes = TransferManifestProtocol.encodeManifest("Ranjit's Phone", selected)
        val parsedManifest = TransferManifestProtocol.parseType(manifestBytes)
        assertNotNull(parsedManifest)
        assertEquals(TransferManifestProtocol.TYPE_MANIFEST, parsedManifest!!.first)
        val decodedManifest = TransferManifestProtocol.decodeManifest(parsedManifest.second)
        assertEquals("Ranjit's Phone", decodedManifest.senderName)
        assertEquals(2, decodedManifest.files.size)
        assertEquals("Midnight.mp3", decodedManifest.files[0].displayName)
        assertEquals(QuickShareFileCategory.DOCUMENTS, decodedManifest.files[1].category)

        val approvalBytes = TransferManifestProtocol.encodeApproval(
            accepted = true,
            resolutions = mapOf("f1" to DuplicateResolution.KEEP_BOTH, "f2" to DuplicateResolution.SKIP)
        )
        val parsedApproval = TransferManifestProtocol.parseType(approvalBytes)!!
        assertEquals(TransferManifestProtocol.TYPE_APPROVAL, parsedApproval.first)
        val decodedApproval = TransferManifestProtocol.decodeApproval(parsedApproval.second)
        assertTrue(decodedApproval.accepted)
        assertEquals(DuplicateResolution.KEEP_BOTH, decodedApproval.resolutions["f1"])
        assertEquals(DuplicateResolution.SKIP, decodedApproval.resolutions["f2"])

        val metaBytes = TransferManifestProtocol.encodeFileMeta(
            TransferManifestProtocol.FileMetaMessage(
                payloadId = 999L,
                fileId = "f1",
                displayName = "Midnight.mp3",
                mimeType = "audio/mpeg",
                sizeBytes = 5_242_880L,
                category = QuickShareFileCategory.MUSIC,
                resolution = DuplicateResolution.REPLACE
            )
        )
        val parsedMeta = TransferManifestProtocol.parseType(metaBytes)!!
        val decodedMeta = TransferManifestProtocol.decodeFileMeta(parsedMeta.second)
        assertEquals(999L, decodedMeta.payloadId)
        assertEquals(DuplicateResolution.REPLACE, decodedMeta.resolution)
    }

    @Test
    fun computesSpeedAndEtaFormattingCleanly() {
        val (speed, eta) = QuickShareUtils.computeSpeedAndEta(
            bytesDelta = 2_000_000L,
            elapsedMs = 1000L,
            previousEmaSpeed = 0L,
            remainingBytes = 10_000_000L
        )
        assertEquals(2_000_000L, speed)
        assertEquals(5_000L, eta)
        assertTrue(QuickShareUtils.formatTransferSpeed(speed).endsWith("/s"))
        assertEquals("5s left", QuickShareUtils.formatEta(eta))
    }

    @Test
    fun generatesOfflineQrCodeBitmapSuccessfully() {
        val payload = QuickShareUtils.buildQrSessionPayload("ICF • Pixel", "K9M2")
        val bmp = QrCodeGenerator.generateBitmap(payload, sizePx = 256)
        assertNotNull(bmp)
        assertEquals(256, bmp!!.width)
        assertEquals(256, bmp.height)
    }

    @Test
    fun persistsAndQueriesTransferHistoryInRoom() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            IcfMusicDatabase::class.java
        ).allowMainThreadQueries().build()

        try {
            val dao = db.transferHistoryDao()
            dao.insert(
                TransferHistoryEntity(
                    direction = TransferDirection.RECEIVED.name,
                    peerDeviceName = "Friend Phone",
                    fileName = "Sunset.mp3",
                    category = QuickShareFileCategory.MUSIC.name,
                    mimeType = "audio/mpeg",
                    sizeBytes = 4_200_000L,
                    savedUri = "content://downloads/icf/1",
                    relativePath = "Download/ICF Music/Music/Sunset.mp3",
                    status = FileTransferStatus.COMPLETED.name,
                    timestampMs = 1_700_000_000_000L
                )
            )
            val rows = dao.observeAll().first()
            assertEquals(1, rows.size)
            assertEquals("Sunset.mp3", rows[0].fileName)
            assertEquals("Friend Phone", rows[0].peerDeviceName)

            dao.clearAll()
            assertFalse(dao.observeAll().first().isNotEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun buildConfigMatchesReleaseVersion140() {
        assertEquals("1.4.0", BuildConfig.VERSION_NAME)
        assertEquals(6, BuildConfig.VERSION_CODE)
    }
}
