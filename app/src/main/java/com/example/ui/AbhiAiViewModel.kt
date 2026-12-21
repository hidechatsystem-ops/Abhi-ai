package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.LanguagePreference
import com.example.core.NetworkMonitor
import com.example.core.PreferencesRepository
import com.example.data.AbhiAiRepository
import com.example.data.AiStreamResult
import com.example.data.AssistantItemKind
import com.example.data.AssistantMode
import com.example.data.AssistantState
import com.example.data.AssistantUiState
import com.example.data.AttachedInlineMedia
import com.example.data.ConversationEntry
import com.example.data.ConversationThread
import com.example.data.MemoryCategory
import com.example.data.OwnerProfile
import com.example.data.OwnerProfileRepository
import com.example.data.PermissionPromptKind
import com.example.data.ResponseStyle
import com.example.data.RetryAction
import com.example.data.SavedTurn
import com.example.data.UserWorkspaceRepository
import com.example.data.VERIFIED_OWNER_EMAIL
import com.example.data.VisualMedia
import com.example.voice.VoiceEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

private const val TAG = "AbhiAiViewModel"
private const val MAX_INLINE_MEDIA_BYTES = 18 * 1024 * 1024

class AbhiAiViewModel(
    private val appContext: Application,
    private val ownerProfileRepository: OwnerProfileRepository,
    private val workspaceRepository: UserWorkspaceRepository,
    private val currentUserId: String,
    currentUserName: String?,
    currentUserEmail: String?,
    currentUserPhotoUrl: String?,
    isEmailVerified: Boolean
) : ViewModel() {

    private val aiRepository = AbhiAiRepository()
    private val preferencesRepository = PreferencesRepository(appContext)
    private val networkMonitor = NetworkMonitor(appContext)

    private val isVerifiedOwner =
        currentUserEmail?.equals(VERIFIED_OWNER_EMAIL, ignoreCase = true) == true && isEmailVerified

    private val _uiState = MutableStateFlow(
        AssistantUiState(
            currentUserName = currentUserName,
            currentUserEmail = currentUserEmail,
            currentUserPhotoUrl = currentUserPhotoUrl,
            isVerifiedOwner = isVerifiedOwner
        )
    )
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    private var activeInferenceJob: Job? = null
    private var continuousRestartJob: Job? = null
    private var entryIdCounter = 0L

    private val voiceEngine = VoiceEngine(
        context = appContext,
        onPartialResult = { partial ->
            _uiState.update {
                it.copy(
                    partialTranscript = partial,
                    errorMessage = null,
                    retryAction = null
                )
            }
        },
        onFinalResult = { transcript ->
            handleVoiceTranscript(transcript)
        },
        onRecognitionError = { message, isNoInput ->
            _uiState.update { current ->
                current.copy(
                    assistantState = AssistantState.IDLE,
                    micEnabled = false,
                    partialTranscript = "",
                    rmsLevel = 0f,
                    errorMessage = if (isNoInput) null else message,
                    statusNote = if (isNoInput) message else null,
                    retryAction = null
                )
            }
        },
        onSpeakingStarted = {
            _uiState.update { it.copy(assistantState = AssistantState.SPEAKING) }
        },
        onSpeakingFinished = {
            handleSpeakingFinished()
        }
    )

    init {
        viewModelScope.launch {
            preferencesRepository.settings.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            voiceEngine.rmsNormalized.collect { rms ->
                _uiState.update { it.copy(rmsLevel = rms) }
            }
        }
        if (currentUserId.isNotBlank()) {
            observeVerifiedOwnerProfile()
            observeWorkspaceCollections()
            if (isVerifiedOwner) {
                viewModelScope.launch {
                    ownerProfileRepository.seedDefaultIfOwner()
                }
            }
        }
        refreshNetworkStatus()
    }

    private fun unwrapFirestoreError(error: Throwable): Throwable? {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return null
        return firestoreError ?: error
    }

    private fun observeVerifiedOwnerProfile() {
        viewModelScope.launch {
            ownerProfileRepository.observeOwnerProfile()
                .catch { error ->
                    val root = unwrapFirestoreError(error) ?: throw error
                    Log.w(TAG, "Owner profile observation warning", root)
                    _uiState.update {
                        it.copy(
                            ownerProfileError = root.localizedMessage
                                ?: "Using verified cached owner profile."
                        )
                    }
                }
                .collect { profile ->
                    _uiState.update {
                        it.copy(
                            ownerProfile = profile,
                            ownerProfileError = null
                        )
                    }
                }
        }
    }

    private fun observeWorkspaceCollections() {
        viewModelScope.launch {
            workspaceRepository.observeMemories()
                .catch { error ->
                    val root = unwrapFirestoreError(error) ?: throw error
                    Log.w(TAG, "Memories observation warning", root)
                }
                .collect { list ->
                    _uiState.update { it.copy(memories = list) }
                }
        }
        viewModelScope.launch {
            workspaceRepository.observeAssistantItems()
                .catch { error ->
                    val root = unwrapFirestoreError(error) ?: throw error
                    Log.w(TAG, "Assistant items observation warning", root)
                }
                .collect { list ->
                    _uiState.update { it.copy(assistantItems = list) }
                }
        }
        viewModelScope.launch {
            workspaceRepository.observeConversations()
                .catch { error ->
                    val root = unwrapFirestoreError(error) ?: throw error
                    Log.w(TAG, "Conversations observation warning", root)
                }
                .collect { list ->
                    val sorted = list.sortedWith(
                        compareByDescending<ConversationThread> { it.pinned }
                            .thenByDescending { it.updatedAt?.seconds ?: 0L }
                    )
                    _uiState.update { it.copy(savedThreads = sorted) }
                }
        }
    }

    // --- Owner Profile CRUD ---
    fun saveOwnerProfile(updated: OwnerProfile) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSavingOwnerProfile = true,
                    ownerProfileSaveMessage = null,
                    ownerProfileError = null
                )
            }
            val result = ownerProfileRepository.updateOwnerProfile(updated)
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSavingOwnerProfile = false,
                            ownerProfileSaveMessage = "Verified owner profile saved securely."
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSavingOwnerProfile = false,
                            ownerProfileError = error.localizedMessage
                                ?: "Could not update owner profile."
                        )
                    }
                }
            )
        }
    }

    fun clearOwnerProfileFeedback() {
        _uiState.update {
            it.copy(ownerProfileSaveMessage = null, ownerProfileError = null)
        }
    }

    // --- Sheet Open / Close Controls ---
    fun openSettingsSheet() {
        _uiState.update {
            it.copy(
                showSettingsSheet = true,
                ownerProfileSaveMessage = null,
                ownerProfileError = null
            )
        }
    }

    fun closeSettingsSheet() {
        _uiState.update { it.copy(showSettingsSheet = false) }
    }

    fun openHistorySheet() {
        _uiState.update { it.copy(showHistorySheet = true) }
    }

    fun closeHistorySheet() {
        _uiState.update { it.copy(showHistorySheet = false) }
    }

    fun openAssistantSheet() {
        _uiState.update { it.copy(showAssistantSheet = true) }
    }

    fun closeAssistantSheet() {
        _uiState.update { it.copy(showAssistantSheet = false) }
    }

    fun openPrivacyMemorySheet() {
        _uiState.update { it.copy(showPrivacyMemorySheet = true) }
    }

    fun closePrivacyMemorySheet() {
        _uiState.update { it.copy(showPrivacyMemorySheet = false) }
    }

    // --- AI Memory & Privacy Controls ---
    fun updateMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setMemoryEnabled(enabled) }
        _uiState.update {
            it.copy(
                statusNote = if (enabled) "AI Memory enabled." else "AI Memory paused."
            )
        }
    }

    fun addMemory(content: String, category: MemoryCategory) {
        viewModelScope.launch {
            val res = workspaceRepository.addMemory(content, category)
            res.onSuccess {
                _uiState.update { it.copy(statusNote = "Saved to AI Memory.") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Failed to save memory.") }
            }
        }
    }

    fun saveLastReplySummaryToMemory() {
        val current = _uiState.value
        val candidate = current.activeUserQuery.ifBlank { current.aiResponseText }.trim()
        if (candidate.length < 2) return
        addMemory(candidate.take(260), MemoryCategory.FACT)
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            workspaceRepository.deleteMemory(memoryId)
        }
    }

    fun clearAllMemories() {
        val ids = _uiState.value.memories.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            workspaceRepository.clearAllMemories(ids).onSuccess {
                _uiState.update { it.copy(statusNote = "All AI memories deleted.") }
            }
        }
    }

    // --- Personal Assistant (Tasks, Notes, Reminders) ---
    fun addAssistantItem(
        kind: AssistantItemKind,
        title: String,
        details: String = "",
        dueLabel: String = ""
    ) {
        viewModelScope.launch {
            workspaceRepository.addAssistantItem(kind, title, details, dueLabel)
                .onSuccess {
                    _uiState.update { it.copy(statusNote = "${kind.label} saved.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Could not save item.") }
                }
        }
    }

    fun saveCurrentAnswerAsNote() {
        val current = _uiState.value
        if (current.aiResponseText.isBlank()) return
        val noteTitle = current.activeUserQuery.ifBlank { "ABHI AI Note" }.take(120)
        val noteBody = current.aiResponseText.take(580)
        addAssistantItem(AssistantItemKind.NOTE, noteTitle, noteBody)
    }

    fun toggleAssistantItemCompleted(itemId: String, completed: Boolean) {
        viewModelScope.launch {
            workspaceRepository.toggleAssistantItemCompleted(itemId, completed)
        }
    }

    fun deleteAssistantItem(itemId: String) {
        viewModelScope.launch {
            workspaceRepository.deleteAssistantItem(itemId)
        }
    }

    // --- Conversation History Controls ---
    fun loadConversationThread(thread: ConversationThread) {
        activeInferenceJob?.cancel()
        continuousRestartJob?.cancel()
        stopAllSpeech()
        voiceEngine.stopListening()

        val savedTurns = thread.messages
        aiRepository.replaceSessionHistory(savedTurns)

        val entries = mutableListOf<ConversationEntry>()
        var i = 0
        while (i < savedTurns.size) {
            val turn = savedTurns[i]
            if (turn.role == "user") {
                val next = savedTurns.getOrNull(i + 1)
                if (next != null && next.role == "model") {
                    entries.add(
                        ConversationEntry(
                            id = ++entryIdCounter,
                            userText = turn.text,
                            aiText = next.text,
                            detectedLanguage = next.lang.ifBlank { "en" }
                        )
                    )
                    i += 2
                    continue
                }
            }
            i++
        }

        val lastEntry = entries.lastOrNull()
        _uiState.update {
            it.copy(
                assistantState = AssistantState.IDLE,
                activeThreadId = thread.id,
                activeThreadTitle = thread.title,
                activeThreadPinned = thread.pinned,
                activeUserQuery = lastEntry?.userText.orEmpty(),
                aiResponseText = lastEntry?.aiText.orEmpty(),
                aiResponseLanguage = lastEntry?.detectedLanguage ?: "en",
                groundingSources = emptyList(),
                searchEntryPointHtml = null,
                history = entries,
                showHistorySheet = false,
                statusNote = "Loaded \"${thread.title}\"."
            )
        }
        viewModelScope.launch {
            preferencesRepository.setAssistantMode(AssistantMode.fromId(thread.mode))
        }
    }

    fun renameConversation(threadId: String, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            workspaceRepository.renameConversation(threadId, cleaned).onSuccess {
                if (_uiState.value.activeThreadId == threadId) {
                    _uiState.update { it.copy(activeThreadTitle = cleaned.take(100)) }
                }
            }
        }
    }

    fun toggleConversationPinned(threadId: String, pinned: Boolean) {
        viewModelScope.launch {
            workspaceRepository.setConversationPinned(threadId, pinned).onSuccess {
                if (_uiState.value.activeThreadId == threadId) {
                    _uiState.update { it.copy(activeThreadPinned = pinned) }
                }
            }
        }
    }

    fun deleteConversation(threadId: String) {
        viewModelScope.launch {
            workspaceRepository.deleteConversation(threadId).onSuccess {
                if (_uiState.value.activeThreadId == threadId) {
                    clearSession()
                }
            }
        }
    }

    private fun persistActiveConversation(historyEntries: List<ConversationEntry>, latestAiText: String) {
        if (currentUserId.isBlank() || historyEntries.isEmpty()) return
        val current = _uiState.value
        val existingId = current.activeThreadId
        val title = if (existingId == null || current.activeThreadTitle == "New Conversation") {
            historyEntries.first().userText.trim().take(54).ifBlank { "Conversation" }
        } else {
            current.activeThreadTitle
        }
        val turns = historyEntries.flatMap { entry ->
            listOf(
                SavedTurn(role = "user", text = entry.userText, lang = entry.detectedLanguage),
                SavedTurn(role = "model", text = entry.aiText, lang = entry.detectedLanguage)
            )
        }
        val preview = latestAiText.trim().replace("\n", " ").take(280)
        viewModelScope.launch {
            workspaceRepository.saveOrUpdateConversation(
                existingThreadId = existingId,
                title = title,
                pinned = current.activeThreadPinned,
                mode = current.settings.assistantMode,
                lastPreview = preview,
                turns = turns
            ).onSuccess { savedId ->
                _uiState.update {
                    it.copy(
                        activeThreadId = savedId,
                        activeThreadTitle = title
                    )
                }
            }
        }
    }

    // --- PDF & Video Document Attachments ---
    fun attachPdfFromUri(uri: Uri) {
        viewModelScope.launch {
            readInlineMediaFromUri(uri, defaultMime = "application/pdf", isVideo = false)
        }
    }

    fun attachVideoFromUri(uri: Uri) {
        viewModelScope.launch {
            readInlineMediaFromUri(uri, defaultMime = "video/mp4", isVideo = true)
        }
    }

    private suspend fun readInlineMediaFromUri(uri: Uri, defaultMime: String, isVideo: Boolean) {
        _uiState.update {
            it.copy(
                isVisualLoading = true,
                visualLoadingLabel = if (isVideo) "Preparing video for AI analysis…" else "Reading PDF document…",
                visualError = null,
                errorMessage = null
            )
        }
        try {
            val loaded = withContext(Dispatchers.IO) {
                val resolver = appContext.contentResolver
                val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: defaultMime
                var displayName = if (isVideo) "Selected video" else "Document.pdf"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                        }
                    }
                }
                val stream = resolver.openInputStream(uri)
                    ?: throw IllegalStateException("Unable to open selected file.")
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0
                stream.use { input ->
                    while (true) {
                        val read = input.read(chunk)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_INLINE_MEDIA_BYTES) {
                            throw IllegalArgumentException(
                                "File exceeds 18 MB limit for AI analysis. Please select a smaller file."
                            )
                        }
                        buffer.write(chunk, 0, read)
                    }
                }
                val bytes = buffer.toByteArray()
                val sizeLabel = formatReadableSize(bytes.size)
                Triple(displayName, mime, bytes to sizeLabel)
            }
            val (name, mime, payloadPair) = loaded
            val (bytes, sizeLabel) = payloadPair
            val mediaCard = if (isVideo) {
                VisualMedia.AttachedVideo(fileName = name, mimeType = mime, sizeLabel = sizeLabel)
            } else {
                VisualMedia.AttachedPdf(fileName = name, sizeLabel = sizeLabel)
            }
            _uiState.update {
                it.copy(
                    isVisualLoading = false,
                    attachedBitmap = null,
                    attachedInlineMedia = AttachedInlineMedia(fileName = name, mimeType = mime, bytes = bytes),
                    visualMedia = mediaCard,
                    statusNote = if (isVideo) {
                        "Video attached ($sizeLabel). Ask ABHI AI to explain it."
                    } else {
                        "PDF attached ($sizeLabel). Ask to summarize, translate, or explain it."
                    }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach inline media", e)
            _uiState.update {
                it.copy(
                    isVisualLoading = false,
                    visualError = e.localizedMessage ?: "Could not load selected file."
                )
            }
        }
    }

    private fun formatReadableSize(bytes: Int): String {
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format(Locale.ENGLISH, "%.1f MB", mb)
        } else {
            String.format(Locale.ENGLISH, "%.0f KB", kb.coerceAtLeast(1.0))
        }
    }

    // --- Hardware, Voice, Camera & Inference ---
    fun refreshNetworkStatus() {
        val online = networkMonitor.isConnected()
        _uiState.update { it.copy(isOffline = !online) }
    }

    fun playWelcomeSound() {
        voiceEngine.playWelcomeChime()
    }

    fun requestPermissionPrompt(kind: PermissionPromptKind) {
        _uiState.update { it.copy(pendingPermissionPrompt = kind) }
    }

    fun dismissPermissionPrompt() {
        _uiState.update { it.copy(pendingPermissionPrompt = null) }
    }

    fun onMicPermissionDenied() {
        _uiState.update {
            it.copy(
                pendingPermissionPrompt = null,
                micEnabled = false,
                assistantState = AssistantState.IDLE,
                errorMessage = appContext.getString(R.string.error_mic_permission),
                retryAction = null
            )
        }
    }

    fun onCameraPermissionDenied() {
        _uiState.update {
            it.copy(
                pendingPermissionPrompt = null,
                cameraEnabled = false,
                faceDetected = false,
                errorMessage = appContext.getString(R.string.error_camera_permission),
                retryAction = null
            )
        }
    }

    fun startListening() {
        refreshNetworkStatus()
        continuousRestartJob?.cancel()
        activeInferenceJob?.cancel()
        stopAllSpeech()

        if (!networkMonitor.isConnected()) {
            _uiState.update {
                it.copy(
                    isOffline = true,
                    micEnabled = false,
                    assistantState = AssistantState.IDLE,
                    errorMessage = appContext.getString(R.string.error_no_internet)
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                micEnabled = true,
                assistantState = AssistantState.LISTENING,
                partialTranscript = "",
                statusNote = null,
                errorMessage = null,
                retryAction = null
            )
        }
        voiceEngine.startListening(_uiState.value.settings.languagePreference.code)
    }

    fun stopListening() {
        continuousRestartJob?.cancel()
        voiceEngine.stopListening()
        _uiState.update {
            it.copy(
                micEnabled = false,
                partialTranscript = "",
                rmsLevel = 0f,
                assistantState = if (it.assistantState == AssistantState.LISTENING) {
                    AssistantState.IDLE
                } else {
                    it.assistantState
                }
            )
        }
    }

    fun stopSpeaking() {
        continuousRestartJob?.cancel()
        stopAllSpeech()
        _uiState.update {
            it.copy(
                assistantState = if (it.assistantState == AssistantState.SPEAKING) {
                    AssistantState.IDLE
                } else {
                    it.assistantState
                },
                statusNote = "Speech stopped."
            )
        }
    }

    fun toggleOrbInteraction() {
        when (_uiState.value.assistantState) {
            AssistantState.IDLE -> startListening()
            AssistantState.LISTENING -> stopListening()
            AssistantState.THINKING -> {
                activeInferenceJob?.cancel()
                _uiState.update {
                    it.copy(
                        assistantState = AssistantState.IDLE,
                        isStreamingResponse = false
                    )
                }
            }
            AssistantState.SPEAKING -> {
                stopAllSpeech()
                startListening()
            }
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                cameraEnabled = enabled,
                faceDetected = if (enabled) it.faceDetected else false,
                hasGreetedFaceThisSession = if (enabled) it.hasGreetedFaceThisSession else false,
                statusNote = if (enabled) {
                    "Camera ON — on-device presence detection active."
                } else {
                    "Camera OFF — processing stopped."
                }
            )
        }
    }

    fun onFacePresenceChanged(present: Boolean) {
        _uiState.update { it.copy(faceDetected = present) }
    }

    fun onFirstFaceDetected() {
        val current = _uiState.value
        if (!current.cameraEnabled || current.hasGreetedFaceThisSession) return
        if (current.assistantState == AssistantState.LISTENING ||
            current.assistantState == AssistantState.THINKING ||
            current.assistantState == AssistantState.SPEAKING
        ) {
            return
        }

        val useHindi = current.settings.languagePreference == LanguagePreference.HINDI
        val greeting = appContext.getString(
            if (useHindi) R.string.face_greeting_hi else R.string.face_greeting_en
        )
        val langCode = if (useHindi) "hi" else "en"

        _uiState.update {
            it.copy(
                hasGreetedFaceThisSession = true,
                faceDetected = true,
                aiResponseText = greeting,
                aiResponseLanguage = langCode,
                statusNote = "Welcome greeting delivered."
            )
        }
        if (current.settings.autoSpeakReplies) {
            voiceEngine.speak(greeting, langCode, current.settings.speechRate)
        }
    }

    fun attachPhotoForQuestion(bitmap: Bitmap, caption: String = "Attached photo") {
        _uiState.update {
            it.copy(
                attachedBitmap = bitmap,
                attachedInlineMedia = null,
                visualMedia = VisualMedia.UserPhoto(bitmap = bitmap, caption = caption),
                visualError = null,
                errorMessage = null,
                statusNote = "Photo ready. Ask anything about it by voice or text."
            )
        }
    }

    fun clearVisualMedia() {
        _uiState.update {
            it.copy(
                visualMedia = null,
                attachedBitmap = null,
                attachedInlineMedia = null,
                visualError = null,
                isVisualLoading = false
            )
        }
    }

    fun submitTextPrompt(rawPrompt: String, overrideBitmap: Bitmap? = null) {
        val trimmed = rawPrompt.trim()
        val imageToSend = overrideBitmap ?: _uiState.value.attachedBitmap
        val inlineToSend = if (overrideBitmap == null) _uiState.value.attachedInlineMedia else null

        if (trimmed.isEmpty() && imageToSend == null && inlineToSend == null) {
            _uiState.update {
                it.copy(statusNote = appContext.getString(R.string.error_empty_voice))
            }
            return
        }
        val langPref = _uiState.value.settings.languagePreference
        val useDevanagariPrompt =
            langPref == LanguagePreference.HINDI ||
                langPref == LanguagePreference.MAITHILI
        val finalPrompt = when {
            trimmed.isNotEmpty() -> trimmed
            inlineToSend != null && inlineToSend.mimeType.startsWith("video/") ->
                if (useDevanagariPrompt) "इस वीडियो में क्या हो रहा है? विस्तार से समझाएं।" else "Explain what happens in this video clearly."
            inlineToSend != null ->
                if (useDevanagariPrompt) "इस PDF दस्तावेज़ का मुख्य सारांश हिंदी में समझाएं।" else "Read and summarize the key points of this PDF document clearly."
            else ->
                if (useDevanagariPrompt) "इस तस्वीर में क्या है? कृपया सरल भाषा में समझाएं।" else "Describe what you see in this photo clearly."
        }
        sendToAi(finalPrompt, imageToSend, inlineToSend)
    }

    private fun handleVoiceTranscript(transcript: String) {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(
                    micEnabled = false,
                    assistantState = AssistantState.IDLE,
                    partialTranscript = "",
                    statusNote = appContext.getString(R.string.error_empty_voice)
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                micEnabled = false,
                partialTranscript = ""
            )
        }
        sendToAi(trimmed, _uiState.value.attachedBitmap, _uiState.value.attachedInlineMedia)
    }

    private fun sendToAi(
        prompt: String,
        attachedImage: Bitmap?,
        attachedInline: AttachedInlineMedia?
    ) {
        refreshNetworkStatus()
        if (!networkMonitor.isConnected()) {
            _uiState.update {
                it.copy(
                    isOffline = true,
                    assistantState = AssistantState.IDLE,
                    errorMessage = appContext.getString(R.string.error_no_internet),
                    retryAction = RetryAction("Retry", prompt, attachedImage, attachedInline)
                )
            }
            return
        }

        activeInferenceJob?.cancel()
        continuousRestartJob?.cancel()
        stopAllSpeech()

        _uiState.update {
            it.copy(
                assistantState = AssistantState.THINKING,
                activeUserQuery = prompt,
                aiResponseText = "",
                groundingSources = emptyList(),
                searchEntryPointHtml = null,
                isStreamingResponse = true,
                errorMessage = null,
                retryAction = null,
                statusNote = null
            )
        }

        val snapshot = _uiState.value
        val activeMemories = if (snapshot.settings.memoryEnabled) snapshot.memories else emptyList()

        activeInferenceJob = viewModelScope.launch {
            try {
                var finalStreamResult = AiStreamResult(text = "")
                aiRepository.streamReply(
                    userPrompt = prompt,
                    attachedImage = attachedImage,
                    attachedInlineMedia = attachedInline,
                    languageHint = snapshot.settings.languagePreference.code,
                    ownerProfile = snapshot.ownerProfile,
                    mode = snapshot.settings.assistantMode,
                    responseStyle = snapshot.settings.responseStyle,
                    approvedMemories = activeMemories
                ).collect { progress ->
                    finalStreamResult = progress
                    val (cleanVisible, _) = AbhiAiRepository.stripPhotoMarker(progress.text)
                    val detectedLang = AbhiAiRepository.detectLanguageCode(cleanVisible.ifBlank { prompt })
                    _uiState.update {
                        it.copy(
                            aiResponseText = cleanVisible,
                            aiResponseLanguage = detectedLang,
                            groundingSources = progress.groundingSources,
                            searchEntryPointHtml = progress.searchEntryPointHtml,
                            isStreamingResponse = true
                        )
                    }
                }

                val (cleanReply, suggestedPhotoQuery) = AbhiAiRepository.stripPhotoMarker(finalStreamResult.text)
                if (cleanReply.isBlank()) {
                    _uiState.update {
                        it.copy(
                            assistantState = AssistantState.IDLE,
                            isStreamingResponse = false,
                            errorMessage = "ABHI AI returned an empty response. Please try again.",
                            retryAction = RetryAction("Retry", prompt, attachedImage, attachedInline)
                        )
                    }
                    return@launch
                }

                val replyLang = AbhiAiRepository.detectLanguageCode(cleanReply)
                val newEntry = ConversationEntry(
                    id = ++entryIdCounter,
                    userText = prompt,
                    aiText = cleanReply,
                    detectedLanguage = replyLang,
                    groundingSources = finalStreamResult.groundingSources
                )
                val updatedHistory = (_uiState.value.history + newEntry).takeLast(20)

                _uiState.update { current ->
                    current.copy(
                        aiResponseText = cleanReply,
                        aiResponseLanguage = replyLang,
                        groundingSources = finalStreamResult.groundingSources,
                        searchEntryPointHtml = finalStreamResult.searchEntryPointHtml,
                        isStreamingResponse = false,
                        assistantState = if (current.settings.autoSpeakReplies) {
                            AssistantState.SPEAKING
                        } else {
                            AssistantState.IDLE
                        },
                        attachedBitmap = null,
                        attachedInlineMedia = null,
                        history = updatedHistory
                    )
                }

                persistActiveConversation(updatedHistory, cleanReply)

                if (!suggestedPhotoQuery.isNullOrBlank() && attachedImage == null && attachedInline == null) {
                    launch { searchRealPhotoInternal(suggestedPhotoQuery, showErrors = false) }
                }

                val currentSettings = _uiState.value.settings
                if (currentSettings.autoSpeakReplies) {
                    if (finalStreamResult.provider == "puter") {
                        // Puter answer: speak with Puter's ElevenLabs voice, fall back to phone voice.
                        com.example.data.PuterBridge.speak(
                            text = cleanReply,
                            onStart = {},
                            onDone = { viewModelScope.launch { handleSpeakingFinished() } },
                            onError = { reason ->
                                Log.w(TAG, "Puter voice failed: $reason")
                                viewModelScope.launch {
                                    voiceEngine.speak(
                                        text = cleanReply,
                                        languageCode = replyLang,
                                        speechRate = currentSettings.speechRate
                                    )
                                }
                            }
                        )
                    } else {
                        voiceEngine.speak(
                            text = cleanReply,
                            languageCode = replyLang,
                            speechRate = currentSettings.speechRate
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI inference timed out", e)
                _uiState.update {
                    it.copy(
                        assistantState = AssistantState.IDLE,
                        isStreamingResponse = false,
                        errorMessage = appContext.getString(R.string.error_timeout),
                        retryAction = RetryAction("Retry", prompt, attachedImage, attachedInline)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI inference failed", e)
                _uiState.update {
                    it.copy(
                        assistantState = AssistantState.IDLE,
                        isStreamingResponse = false,
                        errorMessage = aiRepository.formatErrorMessage(e),
                        retryAction = RetryAction("Retry", prompt, attachedImage, attachedInline)
                    )
                }
            }
        }
    }

    private fun stopAllSpeech() {
        voiceEngine.stopSpeaking()
        com.example.data.PuterBridge.stopSpeaking()
    }

    private fun handleSpeakingFinished() {
        val current = _uiState.value
        _uiState.update {
            if (it.assistantState == AssistantState.SPEAKING) {
                it.copy(assistantState = AssistantState.IDLE)
            } else {
                it
            }
        }
        if (current.settings.continuousMode &&
            current.errorMessage == null &&
            !current.isOffline &&
            !current.showSettingsSheet &&
            !current.showHistorySheet &&
            !current.showAssistantSheet &&
            !current.showPrivacyMemorySheet &&
            current.pendingPermissionPrompt == null
        ) {
            continuousRestartJob?.cancel()
            continuousRestartJob = viewModelScope.launch {
                delay(550L)
                if (_uiState.value.assistantState == AssistantState.IDLE &&
                    _uiState.value.settings.continuousMode &&
                    !_uiState.value.showSettingsSheet &&
                    _uiState.value.pendingPermissionPrompt == null
                ) {
                    startListening()
                }
            }
        }
    }

    fun replayLastAnswer() {
        val current = _uiState.value
        if (current.aiResponseText.isBlank()) return
        voiceEngine.speak(
            text = current.aiResponseText,
            languageCode = current.aiResponseLanguage,
            speechRate = current.settings.speechRate,
            forceReplay = true
        )
    }

    fun searchRealPhoto(query: String) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return
        refreshNetworkStatus()
        if (!networkMonitor.isConnected()) {
            _uiState.update {
                it.copy(
                    isOffline = true,
                    visualError = appContext.getString(R.string.error_no_internet)
                )
            }
            return
        }
        viewModelScope.launch {
            searchRealPhotoInternal(cleaned, showErrors = true)
        }
    }

    private suspend fun searchRealPhotoInternal(query: String, showErrors: Boolean) {
        _uiState.update {
            it.copy(
                isVisualLoading = true,
                visualLoadingLabel = "Searching real photograph for \"$query\"…",
                visualError = null
            )
        }
        try {
            val photo = aiRepository.searchRealPhoto(query)
            if (photo != null) {
                _uiState.update {
                    it.copy(
                        visualMedia = photo,
                        isVisualLoading = false,
                        visualError = null
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isVisualLoading = false,
                        visualError = if (showErrors) {
                            "No verified photograph found for \"$query\". Try a simpler English search term."
                        } else null
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Real photo search failed", e)
            _uiState.update {
                it.copy(
                    isVisualLoading = false,
                    visualError = if (showErrors) "Could not load photograph. Please check your connection." else null
                )
            }
        }
    }

    fun generateAiImage(prompt: String) {
        val cleaned = prompt.trim()
        if (cleaned.isEmpty()) return
        refreshNetworkStatus()
        if (!networkMonitor.isConnected()) {
            _uiState.update {
                it.copy(
                    isOffline = true,
                    visualError = appContext.getString(R.string.error_no_internet)
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isVisualLoading = true,
                    visualLoadingLabel = "Creating AI image (may take 30–60s)…",
                    visualError = null
                )
            }
            try {
                val bitmap = aiRepository.generateAiImage(cleaned)
                _uiState.update {
                    it.copy(
                        visualMedia = VisualMedia.AiGeneratedImage(bitmap = bitmap, prompt = cleaned),
                        isVisualLoading = false,
                        visualError = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI image generation failed", e)
                _uiState.update {
                    it.copy(
                        isVisualLoading = false,
                        visualError = aiRepository.formatErrorMessage(e)
                    )
                }
            }
        }
    }

    fun retryLastError() {
        val retry = _uiState.value.retryAction
        if (retry != null) {
            sendToAi(retry.prompt, retry.imageBitmap, retry.inlineMedia)
        } else {
            refreshNetworkStatus()
            _uiState.update { it.copy(errorMessage = null) }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null, retryAction = null) }
    }

    fun clearSession() {
        activeInferenceJob?.cancel()
        continuousRestartJob?.cancel()
        stopAllSpeech()
        voiceEngine.stopListening()
        aiRepository.clearSessionHistory()
        _uiState.update {
            it.copy(
                assistantState = AssistantState.IDLE,
                activeThreadId = null,
                activeThreadTitle = "New Conversation",
                activeThreadPinned = false,
                activeUserQuery = "",
                partialTranscript = "",
                aiResponseText = "",
                groundingSources = emptyList(),
                searchEntryPointHtml = null,
                isStreamingResponse = false,
                history = emptyList(),
                visualMedia = null,
                attachedBitmap = null,
                attachedInlineMedia = null,
                visualError = null,
                errorMessage = null,
                retryAction = null,
                statusNote = "New conversation started."
            )
        }
    }

    fun updateSpeechRate(rate: Float) {
        viewModelScope.launch { preferencesRepository.setSpeechRate(rate) }
    }

    fun updateLanguagePreference(pref: LanguagePreference) {
        viewModelScope.launch { preferencesRepository.setLanguagePreference(pref) }
    }

    fun updateContinuousMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setContinuousMode(enabled) }
    }

    fun updateAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoSpeak(enabled) }
        if (!enabled) stopAllSpeech()
    }

    fun updateDarkTheme(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDarkTheme(enabled) }
    }

    fun updateAssistantMode(mode: AssistantMode) {
        viewModelScope.launch { preferencesRepository.setAssistantMode(mode) }
        _uiState.update { it.copy(statusNote = "${mode.label} mode active.") }
    }

    fun updateResponseStyle(style: ResponseStyle) {
        viewModelScope.launch { preferencesRepository.setResponseStyle(style) }
    }

    override fun onCleared() {
        super.onCleared()
        activeInferenceJob?.cancel()
        continuousRestartJob?.cancel()
        voiceEngine.release()
    }
}
