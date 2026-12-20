package com.example.data

import android.graphics.Bitmap
import com.example.core.UserSettings

enum class AssistantState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

data class GroundingSource(
    val title: String,
    val url: String
)

data class AttachedInlineMedia(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
)

sealed interface VisualMedia {
    data class RealPhoto(
        val imageUrl: String,
        val title: String,
        val description: String,
        val sourceName: String,
        val sourceUrl: String
    ) : VisualMedia

    data class UserPhoto(
        val bitmap: Bitmap,
        val caption: String
    ) : VisualMedia

    data class AiGeneratedImage(
        val bitmap: Bitmap,
        val prompt: String
    ) : VisualMedia

    data class AttachedPdf(
        val fileName: String,
        val sizeLabel: String
    ) : VisualMedia

    data class AttachedVideo(
        val fileName: String,
        val mimeType: String,
        val sizeLabel: String
    ) : VisualMedia
}

data class ConversationEntry(
    val id: Long,
    val userText: String,
    val aiText: String,
    val detectedLanguage: String,
    val groundingSources: List<GroundingSource> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
)

enum class PermissionPromptKind {
    MICROPHONE,
    CAMERA
}

data class RetryAction(
    val label: String,
    val prompt: String,
    val imageBitmap: Bitmap? = null,
    val inlineMedia: AttachedInlineMedia? = null
)

data class AssistantUiState(
    val assistantState: AssistantState = AssistantState.IDLE,
    val activeUserQuery: String = "",
    val partialTranscript: String = "",
    val aiResponseText: String = "",
    val aiResponseLanguage: String = "en",
    val isStreamingResponse: Boolean = false,
    val groundingSources: List<GroundingSource> = emptyList(),
    val searchEntryPointHtml: String? = null,
    val history: List<ConversationEntry> = emptyList(),
    val activeThreadId: String? = null,
    val activeThreadTitle: String = "New Conversation",
    val activeThreadPinned: Boolean = false,
    val savedThreads: List<ConversationThread> = emptyList(),
    val memories: List<MemoryItem> = emptyList(),
    val assistantItems: List<AssistantTaskItem> = emptyList(),
    val visualMedia: VisualMedia? = null,
    val isVisualLoading: Boolean = false,
    val visualLoadingLabel: String = "",
    val visualError: String? = null,
    val micEnabled: Boolean = false,
    val cameraEnabled: Boolean = false,
    val faceDetected: Boolean = false,
    val hasGreetedFaceThisSession: Boolean = false,
    val rmsLevel: Float = 0f,
    val statusNote: String? = null,
    val errorMessage: String? = null,
    val retryAction: RetryAction? = null,
    val pendingPermissionPrompt: PermissionPromptKind? = null,
    val showSettingsSheet: Boolean = false,
    val showHistorySheet: Boolean = false,
    val showAssistantSheet: Boolean = false,
    val showPrivacyMemorySheet: Boolean = false,
    val isOffline: Boolean = false,
    val attachedBitmap: Bitmap? = null,
    val attachedInlineMedia: AttachedInlineMedia? = null,
    val settings: UserSettings = UserSettings(),
    val ownerProfile: OwnerProfile = DEFAULT_VERIFIED_OWNER_PROFILE,
    val currentUserName: String? = null,
    val currentUserEmail: String? = null,
    val currentUserPhotoUrl: String? = null,
    val isVerifiedOwner: Boolean = false,
    val isSavingOwnerProfile: Boolean = false,
    val ownerProfileSaveMessage: String? = null,
    val ownerProfileError: String? = null
)
