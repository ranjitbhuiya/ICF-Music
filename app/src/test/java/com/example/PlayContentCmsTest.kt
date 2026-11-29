package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.model.AccentPreset
import com.example.model.AppThemeMode
import com.example.model.BottomNavTab
import com.example.notifications.AuthAccountState
import com.example.play.PlayCategory
import com.example.play.PlayContentDraft
import com.example.play.PlayContentItem
import com.example.play.PlayContentType
import com.example.play.PlayFeedFilter
import com.example.play.PlayFeedUiState
import com.example.play.PlayUrlValidator
import com.example.play.formatPlayDuration
import com.example.ui.components.IcfBottomNavigationBar
import com.example.ui.screens.OwnerContentDashboardScreen
import com.example.ui.screens.PlayContentDetailScreen
import com.example.ui.screens.PlayHubScreen
import com.example.ui.theme.IcfMusicTheme
import com.example.viewmodel.PlayViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PlayContentCmsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun allTenContentTypesAndSixCategoriesAreConfigured() {
        assertEquals(10, PlayContentType.entries.size)
        assertEquals(6, PlayCategory.entries.size)

        PlayContentType.entries.forEach { type ->
            assertEquals(type, PlayContentType.fromWire(type.wireValue))
        }
        PlayCategory.entries.forEach { category ->
            assertEquals(category, PlayCategory.fromWire(category.wireValue))
        }
    }

    @Test
    fun urlValidatorEnforcesHttpsAndDetectsDirectPlayableStreams() {
        assertTrue(PlayUrlValidator.isValidOptionalHttpsUrl(""))
        assertTrue(PlayUrlValidator.isValidOptionalHttpsUrl("https://cdn.icfmusic.app/videos/official.mp4"))
        assertFalse(PlayUrlValidator.isValidOptionalHttpsUrl("http://cdn.icfmusic.app/insecure.mp4"))
        assertFalse(PlayUrlValidator.isValidOptionalHttpsUrl("javascript:alert(1)"))
        assertFalse(PlayUrlValidator.isValidOptionalHttpsUrl("file:///sdcard/video.mp4"))
        assertFalse(PlayUrlValidator.isValidOptionalHttpsUrl("https://cdn.icfmusic.app/has space.mp4"))

        assertTrue(PlayUrlValidator.isDirectPlayableMediaStream("https://cdn.icfmusic.app/video/clip.mp4"))
        assertTrue(PlayUrlValidator.isDirectPlayableMediaStream("https://cdn.icfmusic.app/live/master.m3u8?token=abc"))
        assertTrue(
            PlayUrlValidator.isDirectPlayableMediaStream(
                "https://firebasestorage.googleapis.com/v0/b/demo/o/play_media%2Fclip.mp4?alt=media"
            )
        )
        assertFalse(PlayUrlValidator.isDirectPlayableMediaStream("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("4:05", formatPlayDuration(245L))
        assertEquals("1:01:05", formatPlayDuration(3665L))
    }

    @Test
    fun filterPlayFeedNeverExposesDraftsAndOrdersNewestPublishedFirst() {
        val olderPublished = PlayContentItem(
            id = "old_1",
            title = "Classic Devotional Bhajan",
            description = "Morning prayer video",
            contentType = PlayContentType.DEVOTIONAL_VIDEO,
            category = PlayCategory.DEVOTIONAL_VIDEOS,
            streamUrl = "https://cdn.icfmusic.app/bhajan.mp4",
            published = true,
            featured = false,
            publishedAtMs = 1_700_000_000_000L
        )
        val newerPublished = PlayContentItem(
            id = "new_2",
            title = "Official ICF Music Anthem",
            description = "Featured music video premiere",
            contentType = PlayContentType.MUSIC_VIDEO,
            category = PlayCategory.MUSIC_VIDEOS,
            streamUrl = "https://cdn.icfmusic.app/anthem.mp4",
            published = true,
            featured = true,
            trending = true,
            publishedAtMs = 1_710_000_000_000L
        )
        val privateDraft = PlayContentItem(
            id = "draft_3",
            title = "Unreleased Secret Trailer",
            description = "Owner private draft",
            contentType = PlayContentType.MOVIE_TRAILER,
            category = PlayCategory.MOVIE_TRAILERS,
            streamUrl = "https://cdn.icfmusic.app/secret.mp4",
            published = false,
            featured = true,
            publishedAtMs = 1_720_000_000_000L
        )

        val allFeed = PlayViewModel.filterPlayFeed(
            items = listOf(olderPublished, privateDraft, newerPublished),
            filter = PlayFeedFilter.ALL,
            query = ""
        )
        assertEquals(listOf("new_2", "old_1"), allFeed.map { it.id })
        assertTrue(allFeed.none { it.id == "draft_3" })

        val featuredFeed = PlayViewModel.filterPlayFeed(
            items = listOf(olderPublished, privateDraft, newerPublished),
            filter = PlayFeedFilter.FEATURED,
            query = ""
        )
        assertEquals(listOf("new_2"), featuredFeed.map { it.id })

        val searchFeed = PlayViewModel.filterPlayFeed(
            items = listOf(olderPublished, privateDraft, newerPublished),
            filter = PlayFeedFilter.ALL,
            query = "bhajan"
        )
        assertEquals(listOf("old_1"), searchFeed.map { it.id })
    }

    @Test
    fun bottomNavigationReplacesDownloadsWithPlayInFourthSlot() {
        assertEquals(
            listOf(
                BottomNavTab.HOME,
                BottomNavTab.EXPLORE,
                BottomNavTab.LIBRARY,
                BottomNavTab.PLAY,
                BottomNavTab.PROFILE
            ),
            BottomNavTab.entries
        )

        var selected: BottomNavTab? = null
        composeRule.setContent {
            IcfMusicTheme(themeMode = AppThemeMode.OBSIDIAN_BLACK, accentPreset = AccentPreset.ROYAL_PURPLE) {
                IcfBottomNavigationBar(
                    selectedTab = BottomNavTab.PLAY,
                    themeMode = AppThemeMode.OBSIDIAN_BLACK,
                    accentPreset = AccentPreset.ROYAL_PURPLE,
                    onSelectTab = { selected = it }
                )
            }
        }

        composeRule.onNodeWithTag("bottom_nav_play").assertIsDisplayed().performClick()
        assertEquals(BottomNavTab.PLAY, selected)
    }

    @Test
    fun playHubHidesOwnerStudioFromNormalUsersAndShowsPublishedFeed() {
        val normalUser = AuthAccountState(
            uid = "user_normal_1",
            email = "listener@gmail.com",
            emailVerified = true,
            isVerifiedOwner = false
        )
        val publishedItem = PlayContentItem(
            id = "pub_video_1",
            title = "ICF Music Official Premiere",
            description = "Watch our newest release",
            contentType = PlayContentType.MUSIC_VIDEO,
            category = PlayCategory.MUSIC_VIDEOS,
            streamUrl = "https://cdn.icfmusic.app/premiere.mp4",
            published = true,
            featured = true,
            publishedAtMs = 1_710_000_000_000L
        )

        composeRule.setContent {
            IcfMusicTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayHubScreen(
                        feedState = PlayFeedUiState.Loaded(listOf(publishedItem)),
                        filteredItems = listOf(publishedItem),
                        searchQuery = "",
                        selectedFilter = PlayFeedFilter.ALL,
                        authState = normalUser,
                        onSearchQueryChange = {},
                        onSelectFilter = {},
                        onRefresh = {},
                        onSignInWithGoogle = {},
                        onOpenContent = {},
                        onOpenOwnerStudio = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("play_hub_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("play_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("play_featured_card_pub_video_1").assertIsDisplayed()
        composeRule.onNodeWithTag("play_owner_studio_button").assertDoesNotExist()
    }

    @Test
    fun playHubShowsOwnerStudioButtonForVerifiedOwner() {
        val ownerState = AuthAccountState(
            uid = "owner_uid_1",
            email = "care.ranjitbhuiya@gmail.com",
            emailVerified = true,
            isVerifiedOwner = true
        )
        var studioOpened = false

        composeRule.setContent {
            IcfMusicTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayHubScreen(
                        feedState = PlayFeedUiState.Loaded(emptyList()),
                        filteredItems = emptyList(),
                        searchQuery = "",
                        selectedFilter = PlayFeedFilter.ALL,
                        authState = ownerState,
                        onSearchQueryChange = {},
                        onSelectFilter = {},
                        onRefresh = {},
                        onSignInWithGoogle = {},
                        onOpenContent = {},
                        onOpenOwnerStudio = { studioOpened = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("play_owner_studio_button").assertIsDisplayed().performClick()
        assertTrue(studioOpened)
    }

    @Test
    fun ownerContentDashboardBlocksNormalUsersAndAllowsVerifiedOwner() {
        val normalUser = AuthAccountState(
            uid = "user_normal_2",
            email = "normal.user@gmail.com",
            emailVerified = true,
            isVerifiedOwner = false
        )

        composeRule.setContent {
            IcfMusicTheme {
                OwnerContentDashboardScreen(
                    authState = normalUser,
                    draft = PlayContentDraft(),
                    publishedItems = emptyList(),
                    draftItems = emptyList(),
                    isSubmitting = false,
                    isUploadingMedia = false,
                    uploadProgress = 0f,
                    statusBanner = null,
                    onBack = {},
                    onSignInWithGoogle = {},
                    onSignOut = {},
                    onStartNewVideo = {},
                    onStartNewPost = {},
                    onUpdateDraft = {},
                    onSelectContentType = {},
                    onSelectCategory = {},
                    onUploadThumbnail = {},
                    onUploadVideoFile = {},
                    onSaveOrPublish = {},
                    onEditItem = {},
                    onSetPublishedStatus = { _, _ -> },
                    onDeleteItem = {}
                )
            }
        }

        composeRule.onNodeWithTag("play_admin_access_guard").assertIsDisplayed()
        composeRule.onNodeWithTag("play_admin_publish_now_button").assertDoesNotExist()
        composeRule.onNodeWithTag("play_admin_save_draft_button").assertDoesNotExist()
    }

    @Test
    fun ownerContentDashboardDisplaysUploadDraftPublishAndPushControlsForOwner() {
        val ownerState = AuthAccountState(
            uid = "owner_uid_2",
            email = "care.ranjitbhuiya@gmail.com",
            emailVerified = true,
            isVerifiedOwner = true
        )
        var publishedTriggered = false

        composeRule.setContent {
            IcfMusicTheme {
                OwnerContentDashboardScreen(
                    authState = ownerState,
                    draft = PlayContentDraft(
                        title = "New Official Music Video",
                        description = "Available globally on ICF Music Play",
                        streamUrl = "https://cdn.icfmusic.app/official.mp4",
                        thumbnailUrl = "https://cdn.icfmusic.app/thumb.jpg",
                        sendPushNotification = true
                    ),
                    publishedItems = emptyList(),
                    draftItems = emptyList(),
                    isSubmitting = false,
                    isUploadingMedia = false,
                    uploadProgress = 0f,
                    statusBanner = null,
                    onBack = {},
                    onSignInWithGoogle = {},
                    onSignOut = {},
                    onStartNewVideo = {},
                    onStartNewPost = {},
                    onUpdateDraft = {},
                    onSelectContentType = {},
                    onSelectCategory = {},
                    onUploadThumbnail = {},
                    onUploadVideoFile = {},
                    onSaveOrPublish = { publishNow -> if (publishNow) publishedTriggered = true },
                    onEditItem = {},
                    onSetPublishedStatus = { _, _ -> },
                    onDeleteItem = {}
                )
            }
        }

        composeRule.onNodeWithTag("play_admin_tab_create").assertIsDisplayed()
        composeRule.onNodeWithTag("play_admin_tab_published").assertIsDisplayed()
        composeRule.onNodeWithTag("play_admin_tab_drafts").assertIsDisplayed()
        composeRule.onNodeWithTag("play_admin_access_guard").assertDoesNotExist()

        composeRule.onNode(hasTestTag("play_owner_dashboard_screen")).assertIsDisplayed()
        composeRule.onNodeWithTag("play_admin_create_list")
            .performScrollToNode(hasTestTag("play_admin_title_input"))
        composeRule.onNodeWithTag("play_admin_title_input").assertIsDisplayed()
        composeRule.onNodeWithText("New Official Music Video").assertIsDisplayed()

        // Scroll LazyColumn to Push Notification toggle and Publish Now action
        composeRule.onNodeWithTag("play_admin_create_list")
            .performScrollToNode(hasTestTag("play_admin_push_switch"))
        composeRule.onNodeWithTag("play_admin_push_switch").assertIsDisplayed()

        composeRule.onNodeWithTag("play_admin_create_list")
            .performScrollToNode(hasTestTag("play_admin_publish_now_button"))
        composeRule.onNodeWithTag("play_admin_save_draft_button").assertIsDisplayed()
        composeRule.onNodeWithTag("play_admin_publish_now_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        assertTrue(publishedTriggered)
    }

    @Test
    fun playContentDetailShowsReadOnlyActionsForNormalUserAndEditForOwner() {
        val postItem = PlayContentItem(
            id = "poster_1",
            title = "ICF Music Live Concert Poster",
            description = "Official announcement poster for listeners.",
            contentType = PlayContentType.PROMOTIONAL_POSTER,
            category = PlayCategory.ANNOUNCEMENTS,
            thumbnailUrl = "",
            published = true,
            likesEnabled = true,
            likeCount = 12L
        )
        var likedClicked = false

        composeRule.setContent {
            IcfMusicTheme {
                PlayContentDetailScreen(
                    item = postItem,
                    isLiked = false,
                    isVerifiedOwner = false,
                    onBack = {},
                    onPauseLocalMusic = {},
                    onToggleLike = { _, _ -> likedClicked = true },
                    onOwnerEdit = {},
                    onMessage = {}
                )
            }
        }

        composeRule.onNodeWithTag("play_detail_title").assertIsDisplayed()
        composeRule.onNodeWithTag("play_detail_like_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("play_detail_share_button").assertIsDisplayed()
        composeRule.onNodeWithTag("play_detail_owner_edit_button").assertDoesNotExist()
        assertTrue(likedClicked)
    }
}
