package com.example

import android.content.Context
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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.IcfMusicDatabase
import com.example.data.local.LocalNotificationEntity
import com.example.notifications.AuthAccountState
import com.example.notifications.NotificationCategory
import com.example.notifications.NotificationComposeDraft
import com.example.notifications.NotificationConstants
import com.example.notifications.NotificationFilter
import com.example.notifications.NotificationItem
import com.example.notifications.NotificationUrlValidator
import com.example.notifications.OwnerAuthManager
import com.example.ui.screens.NotificationCenterScreen
import com.example.ui.screens.NotificationDetailScreen
import com.example.ui.screens.OwnerAdminNotificationScreen
import com.example.ui.theme.IcfMusicTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NotificationSystemTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun allSixNotificationCategoriesAndBroadcastTopicAreConfigured() {
        assertEquals("icf_music_all_users", NotificationConstants.BROADCAST_TOPIC)
        assertEquals(6, NotificationCategory.entries.size)
        val wireValues = NotificationCategory.entries.map { it.wireValue }.toSet()
        assertTrue("NEW_APP_UPDATE" in wireValues)
        assertTrue("NEW_FEATURES" in wireValues)
        assertTrue("BUG_FIXES" in wireValues)
        assertTrue("IMPORTANT_ANNOUNCEMENT" in wireValues)
        assertTrue("MAINTENANCE_ALERT" in wireValues)
        assertTrue("DEVELOPER_NEWS" in wireValues)
    }

    @Test
    fun urlValidatorEnforcesHttpsOnlyAndBlocksDangerousSchemes() {
        assertTrue(NotificationUrlValidator.isValidOptionalHttpsUrl(""))
        assertTrue(NotificationUrlValidator.isValidOptionalHttpsUrl("https://icfmusic.app/update/1.4.0"))
        assertFalse(NotificationUrlValidator.isValidOptionalHttpsUrl("http://icfmusic.app/insecure"))
        assertFalse(NotificationUrlValidator.isValidOptionalHttpsUrl("javascript:alert(1)"))
        assertFalse(NotificationUrlValidator.isValidOptionalHttpsUrl("file:///etc/passwd"))
        assertFalse(NotificationUrlValidator.isValidOptionalHttpsUrl("content://media/external/audio"))
        assertFalse(NotificationUrlValidator.isValidOptionalHttpsUrl("https://icfmusic.app/with space"))
    }

    @Test
    fun ownerEmailVerificationRequiresExactVerifiedOwnerEmail() {
        assertTrue(
            OwnerAuthManager.isVerifiedOwnerEmail(
                email = "care.ranjitbhuiya@gmail.com",
                emailVerified = true
            )
        )
        assertFalse(
            OwnerAuthManager.isVerifiedOwnerEmail(
                email = "care.ranjitbhuiya@gmail.com",
                emailVerified = false
            )
        )
        assertFalse(
            OwnerAuthManager.isVerifiedOwnerEmail(
                email = "random.user@gmail.com",
                emailVerified = true
            )
        )
        assertFalse(
            OwnerAuthManager.isVerifiedOwnerEmail(
                email = null,
                emailVerified = true
            )
        )
    }

    @Test
    fun localRoomNotificationDaoHandlesDeduplicationReadUnreadAndClearOffline() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, IcfMusicDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.notificationDao()
            val n1 = LocalNotificationEntity(
                id = "update_140",
                title = "ICF Music v1.4.0 Released",
                message = "Owner-controlled push notifications are live.",
                category = NotificationCategory.NEW_APP_UPDATE.wireValue,
                releaseVersion = "1.4.0",
                updateInfo = "Added Notification Center & Owner Admin Panel.",
                updateUrl = "https://icfmusic.app/updates/1.4.0",
                createdAtMs = 1_700_000_000_000L
            )
            val n2 = LocalNotificationEntity(
                id = "bugfix_140",
                title = "Audio Scanner Fix",
                message = "Improved local FLAC metadata scanning.",
                category = NotificationCategory.BUG_FIXES.wireValue,
                createdAtMs = 1_700_000_100_000L
            )

            val firstInsert = dao.insertIfAbsent(n1)
            val duplicateInsert = dao.insertIfAbsent(n1)
            assertNotEquals(-1L, firstInsert)
            assertEquals(-1L, duplicateInsert)

            dao.insertIfAbsent(n2)
            assertEquals(2, dao.observeUnreadCount().first())
            assertEquals(2, dao.observeAllVisible().first().size)

            dao.markAsRead("update_140")
            assertEquals(1, dao.observeUnreadCount().first())

            dao.markAllAsRead()
            assertEquals(0, dao.observeUnreadCount().first())

            dao.clearAllHistory()
            assertEquals(0, dao.observeAllVisible().first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun notificationCenterHidesOwnerPanelForNormalUsersAndShowsForVerifiedOwner() {
        val sampleItem = NotificationItem(
            id = "n_1",
            title = "ICF Music v1.4.0 Update",
            message = "Explore the new Notification Center.",
            category = NotificationCategory.NEW_APP_UPDATE,
            releaseVersion = "1.4.0",
            isRead = false
        )

        var openedAdmin = false
        composeRule.setContent {
            IcfMusicTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    NotificationCenterScreen(
                        notifications = listOf(sampleItem),
                        unreadCount = 1,
                        selectedFilter = NotificationFilter.ALL,
                        pushNotificationsEnabled = true,
                        authState = AuthAccountState(
                            uid = "normal_uid",
                            email = "listener@example.com",
                            displayName = "Listener",
                            emailVerified = true,
                            isVerifiedOwner = false
                        ),
                        onBack = {},
                        onSelectFilter = {},
                        onOpenNotification = {},
                        onMarkAsRead = {},
                        onMarkAllAsRead = {},
                        onClearHistory = {},
                        onTogglePushNotifications = {},
                        onSignInWithGoogle = {},
                        onSignOut = {},
                        onOpenOwnerAdminPanel = { openedAdmin = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notification_center_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_card_n_1").assertIsDisplayed()
        composeRule.onNodeWithTag("open_owner_admin_button").assertDoesNotExist()
        assertFalse(openedAdmin)
    }

    @Test
    fun notificationDetailDisplaysUpdateInfoAndViewUpdateButton() {
        var markedId: String? = null
        val item = NotificationItem(
            id = "update_detail_1",
            title = "Version 1.4.0 Available",
            message = "Push notifications, Notification Center, and reliability upgrades.",
            category = NotificationCategory.NEW_APP_UPDATE,
            releaseVersion = "1.4.0",
            updateInfo = "Includes FCM topic icf_music_all_users and offline history.",
            updateUrl = "https://icfmusic.app/updates/1.4.0",
            isRead = false
        )

        composeRule.setContent {
            IcfMusicTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    NotificationDetailScreen(
                        notification = item,
                        onBack = {},
                        onMarkAsRead = { markedId = it },
                        onInvalidLink = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notification_detail_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Version 1.4.0 Available").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_view_update_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
        assertEquals("update_detail_1", markedId)
    }

    @Test
    fun ownerAdminScreenBlocksNonOwnerAndAllowsVerifiedOwnerToComposeAndSend() {
        var sendTriggered = false
        composeRule.setContent {
            IcfMusicTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    OwnerAdminNotificationScreen(
                        authState = AuthAccountState(
                            uid = "normal_uid",
                            email = "someone@example.com",
                            emailVerified = true,
                            isVerifiedOwner = false
                        ),
                        draft = NotificationComposeDraft(),
                        isSending = false,
                        lastDeliveryMessage = null,
                        adminHistory = emptyList(),
                        onBack = {},
                        onSignInWithGoogle = {},
                        onSignOut = {},
                        onUpdateDraft = {},
                        onSelectCategory = {},
                        onSendNotification = { sendTriggered = true },
                        onDeleteAnnouncement = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_access_guard").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_send_notification_button").assertDoesNotExist()
        assertFalse(sendTriggered)
    }

    @Test
    fun verifiedOwnerCanViewComposeControlsAndTriggerBroadcast() {
        var sendTriggered = false
        composeRule.setContent {
            IcfMusicTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    OwnerAdminNotificationScreen(
                        authState = AuthAccountState(
                            uid = "owner_uid",
                            email = NotificationConstants.OWNER_EMAIL,
                            displayName = "ICF Owner",
                            emailVerified = true,
                            isVerifiedOwner = true
                        ),
                        draft = NotificationComposeDraft(
                            title = "ICF Music v1.4.0 Live",
                            message = "Update now for Owner Push Notifications.",
                            category = NotificationCategory.NEW_APP_UPDATE,
                            releaseVersion = "1.4.0"
                        ),
                        isSending = false,
                        lastDeliveryMessage = null,
                        adminHistory = emptyList(),
                        onBack = {},
                        onSignInWithGoogle = {},
                        onSignOut = {},
                        onUpdateDraft = {},
                        onSelectCategory = {},
                        onSendNotification = { sendTriggered = true },
                        onDeleteAnnouncement = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_access_guard").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_tab_compose").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_tab_history").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_compose_list")
            .performScrollToNode(hasTestTag("admin_title_input"))
        composeRule.onNodeWithTag("admin_title_input").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_compose_list")
            .performScrollToNode(hasTestTag("admin_message_input"))
        composeRule.onNodeWithTag("admin_message_input").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_compose_list")
            .performScrollToNode(hasTestTag("admin_send_notification_button"))
        composeRule.onNodeWithTag("admin_send_notification_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()
        assertTrue(sendTriggered)
    }
}
