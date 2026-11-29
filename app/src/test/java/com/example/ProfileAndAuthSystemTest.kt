package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppPreferences
import com.example.model.PlaybackUiState
import com.example.profile.AccountRole
import com.example.profile.ActiveProfileUiState
import com.example.profile.LocalProfileStore
import com.example.profile.LocalUserProfile
import com.example.profile.ProfileAccountMode
import com.example.profile.ProfileValidators
import com.example.profile.UsernameValidationResult
import com.example.ui.screens.ProfileEditorScreen
import com.example.ui.screens.ProfileScreen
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ProfileAndAuthSystemTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun usernameValidatorEnforcesFormatLengthAndLocalUniqueness() {
        val taken = setOf("ranjit_icf", "music.fan")

        assertEquals(
            UsernameValidationResult.Blank,
            ProfileValidators.validateLocalUsername("   ", taken)
        )
        assertEquals(
            UsernameValidationResult.TooShortOrLong,
            ProfileValidators.validateLocalUsername("ab", taken)
        )
        assertEquals(
            UsernameValidationResult.InvalidCharacters,
            ProfileValidators.validateLocalUsername("bad name!", taken)
        )
        assertEquals(
            UsernameValidationResult.AlreadyTaken,
            ProfileValidators.validateLocalUsername("@Ranjit_ICF", taken)
        )
        // Same user editing their own profile can retain their current username
        assertEquals(
            UsernameValidationResult.Valid,
            ProfileValidators.validateLocalUsername("ranjit_icf", taken, currentProfileUsername = "ranjit_icf")
        )
        assertEquals(
            UsernameValidationResult.Valid,
            ProfileValidators.validateLocalUsername("new_listener.01", taken)
        )
    }

    @Test
    fun localProfileStorePersistsValidatesUniquenessAndDeletesOffline() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalProfileStore(context)
        store.deleteLocalProfile()
        store.reserveUsernameForTesting("taken_handle")

        val duplicateResult = store.saveLocalProfile(
            fullName = "Aarav Sharma",
            username = "taken_handle",
            dobEpochMs = 946684800000L, // 2000-01-01
            city = "Mumbai",
            photoPath = null
        )
        assertTrue(duplicateResult.isFailure)

        val saveResult = store.saveLocalProfile(
            fullName = "Aarav Sharma",
            username = "aarav.music",
            dobEpochMs = 946684800000L,
            city = "Mumbai",
            photoPath = null
        )
        assertTrue(saveResult.isSuccess)

        val snap = store.snapshotFlow.first()
        assertNotNull(snap.activeProfile)
        assertEquals("Aarav Sharma", snap.activeProfile?.fullName)
        assertEquals("aarav.music", snap.activeProfile?.username)
        assertEquals("Mumbai", snap.activeProfile?.city)
        assertTrue("aarav.music" in snap.registeredUsernames)

        store.deleteLocalProfile()
        val afterDelete = store.snapshotFlow.first()
        assertNull(afterDelete.activeProfile)
        assertFalse("aarav.music" in afterDelete.registeredUsernames)
    }

    @Test
    fun profileScreenShowsTwoLoginOptionsWhenNoProfileConfigured() {
        var createLocalClicked = false
        var continueGoogleClicked = false

        composeRule.setContent {
            IcfMusicTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    ProfileScreen(
                        preferences = AppPreferences(),
                        playbackState = PlaybackUiState(),
                        hasAudioPermission = true,
                        isScanning = false,
                        totalSongsCount = 42,
                        favoritesCount = 5,
                        playlistsCount = 3,
                        recentHistoryCount = 12,
                        onUpdateListenerName = {},
                        onOpenPhotoViewer = {},
                        onOpenPhotoCropper = {},
                        onRemoveProfilePhoto = {},
                        onProfileMessage = {},
                        onToggleDarkMode = {},
                        onSelectThemeMode = {},
                        onSelectAccent = {},
                        onToggleAutoScan = {},
                        onRescanMusic = {},
                        onRequestOrOpenPermissions = {},
                        onSelectDefaultSort = {},
                        onToggleShuffle = {},
                        onCycleRepeat = {},
                        onOpenRecentHistory = {},
                        onClearPlayHistory = {},
                        onOpenQuickShare = {},
                        profileState = ActiveProfileUiState(mode = ProfileAccountMode.NONE),
                        onOpenCreateLocalProfile = { createLocalClicked = true },
                        onContinueWithGoogle = { continueGoogleClicked = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_create_local_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("profile_continue_google_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("settings_owner_admin_button").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_owner_play_cms_button").assertDoesNotExist()

        assertTrue(createLocalClicked)
        assertTrue(continueGoogleClicked)
    }

    @Test
    fun profileScreenDisplaysLocalOfflineProfileDetailsAndHidesOwnerTools() {
        val localState = ActiveProfileUiState(
            mode = ProfileAccountMode.LOCAL,
            role = AccountRole.NORMAL_USER,
            localProfile = LocalUserProfile(
                id = "local_1",
                fullName = "Priya Nair",
                username = "priya_beats",
                dobEpochMs = 915148800000L, // 1999-01-01
                city = "Bengaluru"
            )
        )

        composeRule.setContent {
            IcfMusicTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    ProfileScreen(
                        preferences = AppPreferences(listenerName = "Priya Nair"),
                        playbackState = PlaybackUiState(),
                        hasAudioPermission = true,
                        isScanning = false,
                        totalSongsCount = 15,
                        favoritesCount = 2,
                        playlistsCount = 1,
                        recentHistoryCount = 4,
                        onUpdateListenerName = {},
                        onOpenPhotoViewer = {},
                        onOpenPhotoCropper = {},
                        onRemoveProfilePhoto = {},
                        onProfileMessage = {},
                        onToggleDarkMode = {},
                        onSelectThemeMode = {},
                        onSelectAccent = {},
                        onToggleAutoScan = {},
                        onRescanMusic = {},
                        onRequestOrOpenPermissions = {},
                        onSelectDefaultSort = {},
                        onToggleShuffle = {},
                        onCycleRepeat = {},
                        onOpenRecentHistory = {},
                        onClearPlayHistory = {},
                        onOpenQuickShare = {},
                        profileState = localState
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Priya Nair").assertIsDisplayed()
        composeRule.onNodeWithText("@priya_beats").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_local_offline_badge").assertIsDisplayed()
        composeRule.onNodeWithText("Bengaluru").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_owner_admin_button").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_owner_play_cms_button").assertDoesNotExist()
    }

    @Test
    fun profileScreenShowsGoogleAccountForNormalUserWithoutOwnerAccess() {
        val normalGoogleState = ActiveProfileUiState(
            mode = ProfileAccountMode.GOOGLE,
            role = AccountRole.NORMAL_USER,
            googleUid = "uid_listener_123",
            googleEmail = "listener@gmail.com",
            googleFullName = "Karan Verma",
            googlePhotoUrl = "https://lh3.googleusercontent.com/a/example-avatar"
        )

        composeRule.setContent {
            IcfMusicTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    ProfileScreen(
                        preferences = AppPreferences(listenerName = "Karan Verma"),
                        playbackState = PlaybackUiState(),
                        hasAudioPermission = true,
                        isScanning = false,
                        totalSongsCount = 20,
                        favoritesCount = 4,
                        playlistsCount = 2,
                        recentHistoryCount = 8,
                        onUpdateListenerName = {},
                        onOpenPhotoViewer = {},
                        onOpenPhotoCropper = {},
                        onRemoveProfilePhoto = {},
                        onProfileMessage = {},
                        onToggleDarkMode = {},
                        onSelectThemeMode = {},
                        onSelectAccent = {},
                        onToggleAutoScan = {},
                        onRescanMusic = {},
                        onRequestOrOpenPermissions = {},
                        onSelectDefaultSort = {},
                        onToggleShuffle = {},
                        onCycleRepeat = {},
                        onOpenRecentHistory = {},
                        onClearPlayHistory = {},
                        onOpenQuickShare = {},
                        isVerifiedOwner = false,
                        profileState = normalGoogleState
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Karan Verma").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_google_email_label").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_google_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_owner_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("profile_list")
            .performScrollToNode(hasTestTag("profile_switch_google_button"))
        composeRule.onNodeWithTag("profile_switch_google_button").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_list")
            .performScrollToNode(hasTestTag("profile_sign_out_button"))
        composeRule.onNodeWithTag("profile_sign_out_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_owner_admin_button").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_owner_play_cms_button").assertDoesNotExist()
    }

    @Test
    fun profileScreenUnlocksOwnerBadgeAndToolsOnlyForVerifiedOwner() {
        val ownerGoogleState = ActiveProfileUiState(
            mode = ProfileAccountMode.GOOGLE,
            role = AccountRole.OWNER,
            googleUid = "owner_uid_999",
            googleEmail = "care.ranjitbhuiya@gmail.com",
            googleFullName = "Ranjit Bhuiya",
            googlePhotoUrl = "https://lh3.googleusercontent.com/a/owner-avatar"
        )

        composeRule.setContent {
            IcfMusicTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    ProfileScreen(
                        preferences = AppPreferences(listenerName = "Ranjit Bhuiya"),
                        playbackState = PlaybackUiState(),
                        hasAudioPermission = true,
                        isScanning = false,
                        totalSongsCount = 50,
                        favoritesCount = 10,
                        playlistsCount = 5,
                        recentHistoryCount = 20,
                        onUpdateListenerName = {},
                        onOpenPhotoViewer = {},
                        onOpenPhotoCropper = {},
                        onRemoveProfilePhoto = {},
                        onProfileMessage = {},
                        onToggleDarkMode = {},
                        onSelectThemeMode = {},
                        onSelectAccent = {},
                        onToggleAutoScan = {},
                        onRescanMusic = {},
                        onRequestOrOpenPermissions = {},
                        onSelectDefaultSort = {},
                        onToggleShuffle = {},
                        onCycleRepeat = {},
                        onOpenRecentHistory = {},
                        onClearPlayHistory = {},
                        onOpenQuickShare = {},
                        isVerifiedOwner = true,
                        profileState = ownerGoogleState
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_owner_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_list")
            .performScrollToNode(hasTestTag("settings_owner_admin_button"))
        composeRule.onNodeWithTag("settings_owner_admin_button").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_list")
            .performScrollToNode(hasTestTag("settings_owner_play_cms_button"))
        composeRule.onNodeWithTag("settings_owner_play_cms_button").assertIsDisplayed()
        assertTrue(ownerGoogleState.isVerifiedOwner)
    }

    @Test
    fun profileEditorValidatesAndSubmitsLocalRegistrationForm() {
        var savedName: String? = null
        var savedUsername: String? = null
        var savedCity: String? = null

        composeRule.setContent {
            IcfMusicTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    ProfileEditorScreen(
                        isGoogleProfile = false,
                        profileState = ActiveProfileUiState(
                            mode = ProfileAccountMode.NONE,
                            registeredLocalUsernames = setOf("existing_user")
                        ),
                        draftPhotoPath = null,
                        onBack = {},
                        onRequestCropPhoto = {},
                        onClearDraftPhoto = {},
                        onSaveLocalProfile = { fullName, username, _, city, _ ->
                            savedName = fullName
                            savedUsername = username
                            savedCity = city
                        },
                        onSaveGoogleProfile = { _, _, _, _ -> },
                        onMessage = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_editor_list")
            .performScrollToNode(hasTestTag("profile_editor_fullname_input"))
        composeRule.onNodeWithTag("profile_editor_fullname_input").performTextInput("Rohan Das")

        composeRule.onNodeWithTag("profile_editor_list")
            .performScrollToNode(hasTestTag("profile_editor_username_input"))
        composeRule.onNodeWithTag("profile_editor_username_input").performTextInput("rohan_icf")

        composeRule.onNodeWithTag("profile_editor_list")
            .performScrollToNode(hasTestTag("profile_editor_city_input"))
        composeRule.onNodeWithTag("profile_editor_city_input").performTextInput("Kolkata")

        composeRule.onNodeWithTag("profile_editor_list")
            .performScrollToNode(hasTestTag("profile_editor_save_button"))
        composeRule.onNodeWithTag("profile_editor_save_button").performClick()
        composeRule.waitForIdle()

        assertEquals("Rohan Das", savedName)
        assertEquals("rohan_icf", savedUsername)
        assertEquals("Kolkata", savedCity)
    }
}
