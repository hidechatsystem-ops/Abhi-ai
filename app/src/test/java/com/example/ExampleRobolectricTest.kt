package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.core.LanguagePreference
import com.example.core.PreferencesRepository
import com.example.core.UserSettings
import com.example.data.AssistantItemKind
import com.example.data.AssistantMode
import com.example.data.AssistantTaskItem
import com.example.data.ConversationThread
import com.example.data.DEFAULT_VERIFIED_OWNER_PROFILE
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.ResponseStyle
import com.example.data.SavedTurn
import com.example.ui.components.ConversationHistorySheet
import com.example.ui.components.PersonalAssistantSheet
import com.example.ui.components.PrivacyAndMemorySheet
import com.example.ui.components.SettingsAndVisualToolsSheet
import com.example.ui.theme.AbhiAiTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36]) // Keep pinned to 36; Robolectric 4.16.1 does not support API 37
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `preferences repository persists mode style language and privacy flags`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = PreferencesRepository(context)

        repo.setAssistantMode(AssistantMode.TEACHER)
        repo.setResponseStyle(ResponseStyle.CONCISE)
        repo.setLanguagePreference(LanguagePreference.MAITHILI)
        repo.setMemoryEnabled(false)
        repo.setSpeechRate(1.25f)

        val updated = repo.settings.first()
        assertEquals(AssistantMode.TEACHER, updated.assistantMode)
        assertEquals(ResponseStyle.CONCISE, updated.responseStyle)
        assertEquals(LanguagePreference.MAITHILI, updated.languagePreference)
        assertEquals(false, updated.memoryEnabled)
        assertEquals(1.25f, updated.speechRate, 0.01f)
    }

    @Test
    fun `conversation history sheet renders filters and handles search and new chat`() {
        var newChatClicked = false
        var selectedId: String? = null
        val threads = listOf(
            ConversationThread(
                id = "th1",
                userId = "u1",
                title = "Bihar Festival Guide",
                pinned = true,
                mode = AssistantMode.GENERAL.id,
                lastPreview = "Chhath Puja is a major festival in Bihar.",
                messages = listOf(SavedTurn("user", "Tell me about Chhath", "en"), SavedTurn("model", "Chhath Puja...", "en"))
            ),
            ConversationThread(
                id = "th2",
                userId = "u1",
                title = "Kotlin Coroutines Debug",
                pinned = false,
                mode = AssistantMode.CODER.id,
                lastPreview = "Use viewModelScope.launch cleanly.",
                messages = emptyList()
            )
        )

        composeRule.setContent {
            AbhiAiTheme {
                ConversationHistorySheet(
                    threads = threads,
                    activeThreadId = "th1",
                    onSelectThread = { selectedId = it.id },
                    onNewChat = { newChatClicked = true },
                    onRenameThread = { _, _ -> },
                    onTogglePin = { _, _ -> },
                    onDeleteThread = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Bihar Festival Guide").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Kotlin Coroutines Debug").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("history_search_input").performScrollTo().performTextInput("Kotlin")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Kotlin Coroutines Debug").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("thread_card_th2").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("thread_open_th2").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("th2", selectedId)

        composeRule.onNodeWithTag("history_new_chat_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(newChatClicked)
    }

    @Test
    fun `personal assistant sheet creates task item via form`() {
        var addedTitle: String? = null
        composeRule.setContent {
            AbhiAiTheme {
                PersonalAssistantSheet(
                    items = listOf(
                        AssistantTaskItem(
                            id = "item1",
                            userId = "u1",
                            kind = AssistantItemKind.NOTE.id,
                            title = "Study Trigonometry",
                            details = "Chapter 8 identities",
                            dueLabel = "Tomorrow 7 AM",
                            completed = false
                        )
                    ),
                    onAddItem = { _, title, _, _ -> addedTitle = title },
                    onToggleCompleted = { _, _ -> },
                    onDeleteItem = {},
                    onAskAiHelp = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Study Trigonometry").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("assistant_item_title_input").performScrollTo().performTextInput("Finish Kotlin Upgrade")
        composeRule.onNodeWithTag("add_assistant_item_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("Finish Kotlin Upgrade", addedTitle)
    }

    @Test
    fun `privacy and memory sheet adds memory and exposes toggles`() {
        var savedMemory: String? = null
        composeRule.setContent {
            AbhiAiTheme {
                PrivacyAndMemorySheet(
                    micEnabled = false,
                    cameraEnabled = false,
                    memoryEnabled = true,
                    memories = listOf(
                        MemoryItem(
                            id = "m1",
                            userId = "u1",
                            content = "Prefer Hindi examples",
                            category = MemoryCategory.PREFERENCE.id
                        )
                    ),
                    onToggleMic = {},
                    onToggleCamera = {},
                    onToggleMemory = {},
                    onAddMemory = { content, _ -> savedMemory = content },
                    onDeleteMemory = {},
                    onClearAllMemories = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Prefer Hindi examples").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("add_memory_input").performScrollTo().performTextInput("Lives in Patna Bihar")
        composeRule.onNodeWithTag("save_memory_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("Lives in Patna Bihar", savedMemory)
    }

    @Test
    fun `settings sheet renders Google account card persona modes and privacy shortcut`() {
        var privacyOpened = false
        var selectedMode: AssistantMode? = null
        composeRule.setContent {
            AbhiAiTheme {
                SettingsAndVisualToolsSheet(
                    settings = UserSettings(),
                    ownerProfile = DEFAULT_VERIFIED_OWNER_PROFILE,
                    currentUserName = "Abhishek Kumar",
                    currentUserEmail = "cmind8256@gmail.com",
                    currentUserPhotoUrl = null,
                    isVerifiedOwner = true,
                    isSavingOwnerProfile = false,
                    ownerProfileSaveMessage = null,
                    ownerProfileError = null,
                    onSaveOwnerProfile = {},
                    onClearOwnerFeedback = {},
                    onSignOut = {},
                    onSpeechRateChange = {},
                    onLanguageChange = {},
                    onAssistantModeChange = { selectedMode = it },
                    onResponseStyleChange = {},
                    onOpenPrivacyMemory = { privacyOpened = true },
                    onContinuousModeChange = {},
                    onAutoSpeakChange = {},
                    onDarkThemeChange = {},
                    onSearchRealPhoto = {},
                    onGenerateAiImage = {},
                    onClearSession = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("google_account_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("verified_owner_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_mode_coder").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(AssistantMode.CODER, selectedMode)

        composeRule.onNodeWithTag("open_privacy_dashboard_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(privacyOpened)
    }
}
