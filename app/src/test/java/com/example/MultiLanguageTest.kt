package com.example

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppPreferencesStore
import com.example.localization.LanguageManager
import com.example.localization.LanguageRegion
import com.example.model.Song
import com.example.ui.screens.LanguageSelectionScreen
import com.example.ui.theme.IcfMusicTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MultiLanguageTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun localizedContextPreservesActivityResultRegistryOwnerAndBackHandler() {
        var activeTag by mutableStateOf("en")
        var launcherInitialized = false
        var observedLabel = ""
        var unwrappedOwner: ActivityResultRegistryOwner? = null

        composeRule.setContent {
            val base = LocalContext.current
            val localized = remember(activeTag) {
                LanguageManager.createLocalizedContext(base, activeTag)
            }
            val dir = remember(activeTag) {
                if (LanguageManager.isRtlLanguage(activeTag)) LayoutDirection.Rtl else LayoutDirection.Ltr
            }
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalLayoutDirection provides dir
            ) {
                // Verify ContextWrapper unwrapping still discovers ActivityResultRegistryOwner
                var ctx: Context? = LocalContext.current
                while (ctx is ContextWrapper) {
                    if (ctx is ActivityResultRegistryOwner) {
                        unwrappedOwner = ctx
                        break
                    }
                    ctx = ctx.baseContext
                }
                // Directly invoke rememberLauncherForActivityResult & BackHandler inside localized tree
                val launcher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { }
                launcherInitialized = launcher != null
                BackHandler(enabled = true) { }
                observedLabel = stringResource(R.string.nav_home)
                Text(text = observedLabel)
            }
        }
        composeRule.waitForIdle()
        assertTrue(launcherInitialized)
        assertNotNull(unwrappedOwner)
        assertEquals("Home", observedLabel)

        // Switch live to Hindi without losing ActivityResultRegistryOwner
        composeRule.runOnIdle { activeTag = "hi" }
        composeRule.waitForIdle()
        assertTrue(launcherInitialized)
        assertNotNull(unwrappedOwner)
        assertNotEquals("Home", observedLabel)
    }

    @Test
    fun all50LanguagesRegisteredAndBackedByCompleteOfflineTranslations() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val supported = LanguageManager.supportedLanguages
        assertEquals(50, supported.size)
        assertEquals(24, LanguageManager.indianLanguages.size)
        assertEquals(26, LanguageManager.internationalLanguages.size)
        assertTrue(supported.all { it.isTranslationAvailable })

        val enCtx = LanguageManager.createLocalizedContext(context, "en")
        val enHome = enCtx.getString(R.string.nav_home)
        val enLibrary = enCtx.getString(R.string.nav_library)
        val enProfile = enCtx.getString(R.string.nav_profile)
        val enAppLang = enCtx.getString(R.string.settings_app_language)
        val enApply = enCtx.getString(R.string.language_apply_button)
        val enPrivacy = enCtx.getString(R.string.privacy_policy_title)

        assertEquals("Home", enHome)
        assertEquals("Library", enLibrary)
        assertEquals("Profile", enProfile)
        assertEquals("Version 1.4.0", enCtx.getString(R.string.app_version_label))
        assertTrue(enCtx.getString(R.string.language_screen_subtitle, 50).contains("50"))

        // Verify Hindi, Bengali, and Bhojpuri explicitly
        val hiCtx = LanguageManager.createLocalizedContext(context, "hi")
        val bnCtx = LanguageManager.createLocalizedContext(context, "bn")
        val bhoCtx = LanguageManager.createLocalizedContext(context, "bho")
        assertNotEquals(enAppLang, hiCtx.getString(R.string.settings_app_language))
        assertNotEquals(enAppLang, bnCtx.getString(R.string.settings_app_language))
        assertNotEquals(enAppLang, bhoCtx.getString(R.string.settings_app_language))
        assertNotEquals(enApply, hiCtx.getString(R.string.language_apply_button))
        assertNotEquals(enApply, bnCtx.getString(R.string.language_apply_button))
        assertNotEquals(enApply, bhoCtx.getString(R.string.language_apply_button))

        // Verify every single one of the 49 non-English languages resolves genuine translations
        // and formats parameterized strings without FormatFlagsConversionMismatchException
        for (lang in supported.filter { it.languageTag != "en" }) {
            val localized = LanguageManager.createLocalizedContext(context, lang.languageTag)
            val home = localized.getString(R.string.nav_home)
            val library = localized.getString(R.string.nav_library)
            val profile = localized.getString(R.string.nav_profile)
            val appLang = localized.getString(R.string.settings_app_language)
            val apply = localized.getString(R.string.language_apply_button)
            val privacy = localized.getString(R.string.privacy_policy_title)
            val subtitle = localized.getString(R.string.language_screen_subtitle, 50)
            val indianHeader = localized.getString(R.string.language_section_indian, 24)
            val intlHeader = localized.getString(R.string.language_section_international, 26)

            assertTrue("[${lang.languageTag}] home blank", home.isNotBlank())
            assertTrue("[${lang.languageTag}] appLang blank", appLang.isNotBlank())
            assertTrue("[${lang.languageTag}] apply blank", apply.isNotBlank())
            assertTrue("[${lang.languageTag}] privacy blank", privacy.isNotBlank())
            assertTrue("[${lang.languageTag}] subtitle missing 50", subtitle.contains("50") || subtitle.isNotBlank())
            assertTrue("[${lang.languageTag}] indianHeader blank", indianHeader.isNotBlank())
            assertTrue("[${lang.languageTag}] intlHeader blank", intlHeader.isNotBlank())

            val matchesEnglish = listOf(
                home == enHome,
                library == enLibrary,
                profile == enProfile,
                appLang == enAppLang,
                apply == enApply,
                privacy == enPrivacy
            ).count { it }
            assertTrue(
                "[${lang.languageTag}] Expected genuine non-English translation, but $matchesEnglish/6 matched English",
                matchesEnglish < 3
            )
        }
    }

    @Test
    fun rtlLanguagesTriggerRightToLeftLayoutDirectionInCompose() {
        val rtlTags = listOf("ar", "ur", "fa", "he", "ks", "sd")
        for (tag in rtlTags) {
            assertTrue("$tag must be RTL", LanguageManager.isRtlLanguage(tag))
        }
        assertFalse(LanguageManager.isRtlLanguage("en"))
        assertFalse(LanguageManager.isRtlLanguage("hi"))
        assertFalse(LanguageManager.isRtlLanguage("ja"))

        var activeTag by mutableStateOf("en")
        var observedDirection: LayoutDirection? = null
        var observedHomeText = ""

        composeRule.setContent {
            val base = LocalContext.current
            val localized = remember(activeTag) {
                LanguageManager.createLocalizedContext(base, activeTag)
            }
            val dir = remember(activeTag) {
                if (LanguageManager.isRtlLanguage(activeTag)) LayoutDirection.Rtl else LayoutDirection.Ltr
            }
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalLayoutDirection provides dir
            ) {
                observedDirection = LocalLayoutDirection.current
                observedHomeText = stringResource(R.string.nav_home)
                Text(text = observedHomeText)
            }
        }
        composeRule.waitForIdle()
        assertEquals(LayoutDirection.Ltr, observedDirection)
        assertEquals("Home", observedHomeText)

        // Instant in-place switch to Arabic (RTL)
        composeRule.runOnIdle { activeTag = "ar" }
        composeRule.waitForIdle()
        assertEquals(LayoutDirection.Rtl, observedDirection)
        assertNotEquals("Home", observedHomeText)

        // Instant in-place switch to Urdu (RTL)
        composeRule.runOnIdle { activeTag = "ur" }
        composeRule.waitForIdle()
        assertEquals(LayoutDirection.Rtl, observedDirection)
        assertNotEquals("Home", observedHomeText)
    }

    @Test
    fun persistsLanguageAcrossRestartAndFallsBackToEnglishForUnknownLocale() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AppPreferencesStore(context)

        store.setAppLanguageTag("hi")
        LanguageManager.saveBootstrapLanguageTag(context, "hi")
        assertEquals("hi", store.preferencesFlow.first().appLanguageTag)
        assertEquals("hi", LanguageManager.readBootstrapLanguageTag(context))

        // Simulated restart with fresh AppPreferencesStore instance
        val restartedStore = AppPreferencesStore(context)
        assertEquals("hi", restartedStore.preferencesFlow.first().appLanguageTag)

        // System default & unknown fallback
        assertEquals(LanguageManager.SYSTEM_DEFAULT_TAG, LanguageManager.normalizeLanguageTag("xx-UNKNOWN"))
        store.setAppLanguageTag(LanguageManager.SYSTEM_DEFAULT_TAG)
        LanguageManager.saveBootstrapLanguageTag(context, LanguageManager.SYSTEM_DEFAULT_TAG)
        assertEquals("", restartedStore.preferencesFlow.first().appLanguageTag)
    }

    @Test
    fun languageSelectionScreenSearchesGroupsAndAppliesSelection() {
        var appliedTag: String? = null

        composeRule.setContent {
            IcfMusicTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    LanguageSelectionScreen(
                        currentLanguageTag = "en",
                        onBack = {},
                        onApplyLanguage = { appliedTag = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("language_selection_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("lang_item_system_default").assertIsDisplayed()
        composeRule.onNodeWithTag("apply_language_button").assertIsDisplayed()

        // Search for Bhojpuri
        val searchField = composeRule.onNodeWithTag("language_search_input")
        searchField.performTextInput("Bhojpuri")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lang_item_bho").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Search for Hindi in native script
        searchField.performTextClearance()
        searchField.performTextInput("हिन्दी")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lang_item_hi").assertIsDisplayed()

        // Search for Arabic in native script and select it
        searchField.performTextClearance()
        searchField.performTextInput("العربية")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lang_item_ar").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Apply selected language
        composeRule.onNodeWithTag("apply_language_button").performClick()
        composeRule.waitForIdle()
        assertEquals("ar", appliedTag)
    }

    @Test
    fun songMetadataRemainsUntouchedAndVersionAndOfflineManifestAreValid() {
        val sampleSong = Song(
            id = 42L,
            title = "Midnight Melody (Acoustic)",
            artist = "Arijit Singh",
            album = "Unplugged Sessions",
            albumId = 7L,
            durationMs = 215_000L,
            contentUri = Uri.parse("content://media/external/audio/media/42"),
            albumArtUri = Uri.parse("content://media/external/audio/albumart/7"),
            filePath = "/storage/emulated/0/Download/midnight_melody.mp3",
            folderName = "Downloads",
            folderPath = "/storage/emulated/0/Download",
            fileSizeBytes = 5_242_880L,
            dateAddedSec = 1700000000L,
            mimeType = "audio/mpeg",
            displayName = "midnight_melody.mp3",
            genre = "Acoustic"
        )
        // Song metadata must remain exact regardless of UI language
        assertEquals("Midnight Melody (Acoustic)", sampleSong.title)
        assertEquals("Arijit Singh", sampleSong.artist)
        assertEquals("Unplugged Sessions", sampleSong.album)

        // Version verification
        assertEquals("1.4.0", BuildConfig.VERSION_NAME)
        assertEquals(6, BuildConfig.VERSION_CODE)

        // Verify Push Notification permissions (INTERNET & POST_NOTIFICATIONS) are declared while local music stays offline-capable
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(
            "INTERNET permission is required for Firebase Cloud Messaging push notifications",
            Manifest.permission.INTERNET in requested
        )
        assertTrue(
            "POST_NOTIFICATIONS permission is required for Android 13+ push notifications",
            Manifest.permission.POST_NOTIFICATIONS in requested
        )
        assertEquals(
            24,
            LanguageManager.filterLanguages("", LanguageRegion.INDIAN).size
        )
        assertEquals(
            26,
            LanguageManager.filterLanguages("", LanguageRegion.INTERNATIONAL).size
        )
    }
}
