package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AssistantMode
import com.example.data.AssistantState
import com.example.data.PermissionPromptKind
import com.example.ui.components.AbhiAiOrb
import com.example.ui.components.CameraStatusOverlay
import com.example.ui.components.ConversationHistorySheet
import com.example.ui.components.PermissionExplanationSheet
import com.example.ui.components.PersonalAssistantSheet
import com.example.ui.components.PrivacyAndMemorySheet
import com.example.ui.components.SettingsAndVisualToolsSheet
import com.example.ui.components.VisualMediaCard
import com.example.ui.components.VoiceWaveform
import com.example.ui.theme.AbhiElectricBlue
import com.example.ui.theme.AbhiError
import com.example.ui.theme.AbhiIce
import com.example.ui.theme.AbhiPearl
import com.example.ui.theme.AbhiSkyCyan
import com.example.ui.theme.AbhiSoftCyan
import com.example.ui.theme.AbhiSuccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AbhiAiScreen(
    viewModel: AbhiAiViewModel,
    onSignedOutRequested: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val focusManager = LocalFocusManager.current
    var textInput by remember { mutableStateOf("") }

    // Runtime permission launchers
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.dismissPermissionPrompt()
        if (granted) {
            viewModel.startListening()
        } else {
            viewModel.onMicPermissionDenied()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.dismissPermissionPrompt()
        if (granted) {
            viewModel.setCameraEnabled(true)
        } else {
            viewModel.onCameraPermissionDenied()
        }
    }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val src = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                        decoder.isMutableRequired = false
                    }.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                viewModel.attachPhotoForQuestion(bitmap, "Selected photo for Visual AI")
            } catch (e: Exception) {
                Toast.makeText(context, "Could not open selected photo.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Zero-permission Android Video Picker
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachVideoFromUri(uri)
        }
    }

    // Zero-permission Storage Access Framework PDF Document Picker
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.attachPdfFromUri(uri)
        }
    }

    fun handleMicToggle() {
        if (state.micEnabled || state.assistantState == AssistantState.LISTENING) {
            viewModel.stopListening()
            return
        }
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            viewModel.startListening()
        } else {
            viewModel.requestPermissionPrompt(PermissionPromptKind.MICROPHONE)
        }
    }

    fun handleCameraToggle() {
        if (state.cameraEnabled) {
            viewModel.setCameraEnabled(false)
            return
        }
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            viewModel.setCameraEnabled(true)
        } else {
            viewModel.requestPermissionPrompt(PermissionPromptKind.CAMERA)
        }
    }

    val backgroundBrush = if (state.settings.darkTheme) {
        Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.background,
                Color(0xFF0A162E),
                MaterialTheme.colorScheme.background
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White, AbhiPearl, AbhiIce.copy(alpha = 0.7f))
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimal Glass Header with live privacy indicators
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "ABHI AI",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.tagline),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Explicit Camera indicator pill (tappable to turn ON/OFF)
                    StatusIndicatorPill(
                        active = state.cameraEnabled,
                        activeColor = AbhiSuccess,
                        icon = if (state.cameraEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                        label = if (state.cameraEnabled) "CAM" else "OFF",
                        onClick = { handleCameraToggle() },
                        testTag = "header_camera_indicator"
                    )

                    // Explicit Mic indicator pill (tappable to turn ON/OFF)
                    StatusIndicatorPill(
                        active = state.micEnabled || state.assistantState == AssistantState.LISTENING,
                        activeColor = AbhiElectricBlue,
                        icon = if (state.micEnabled || state.assistantState == AssistantState.LISTENING) {
                            Icons.Filled.Mic
                        } else {
                            Icons.Filled.MicOff
                        },
                        label = if (state.micEnabled || state.assistantState == AssistantState.LISTENING) "MIC" else "OFF",
                        onClick = { handleMicToggle() },
                        testTag = "header_mic_indicator"
                    )

                    IconButton(
                        onClick = { viewModel.openSettingsSheet() },
                        modifier = Modifier.testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = stringResource(R.string.cd_settings),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Compact Workspace Quick Bar: History, Tasks & Notes, Memory & Privacy
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = { viewModel.openHistorySheet() },
                    leadingIcon = {
                        Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = {
                        Text(
                            text = if (state.savedThreads.isEmpty()) "History" else "History (${state.savedThreads.size})",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier.testTag("open_history_button")
                )
                AssistChip(
                    onClick = { viewModel.openAssistantSheet() },
                    leadingIcon = {
                        Icon(Icons.Filled.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = {
                        val pendingCount = state.assistantItems.count { !it.completed }
                        Text(
                            text = if (pendingCount == 0) "Tasks & Notes" else "Tasks ($pendingCount)",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier.testTag("open_assistant_button")
                )
                AssistChip(
                    onClick = { viewModel.openPrivacyMemorySheet() },
                    leadingIcon = {
                        Icon(Icons.Filled.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = {
                        Text(
                            text = "Memory & Privacy (${state.memories.size})",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier.testTag("open_memory_privacy_button")
                )
            }

            // Scrollable Main Center Canvas
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(6.dp))

                // Conversation Status Pill
                val statusText = when (state.assistantState) {
                    AssistantState.IDLE -> stringResource(R.string.status_idle)
                    AssistantState.LISTENING -> stringResource(R.string.status_listening)
                    AssistantState.THINKING -> stringResource(R.string.status_thinking)
                    AssistantState.SPEAKING -> stringResource(R.string.status_speaking)
                }
                val statusColor = when (state.assistantState) {
                    AssistantState.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
                    AssistantState.LISTENING -> AbhiSoftCyan
                    AssistantState.THINKING -> AbhiElectricBlue
                    AssistantState.SPEAKING -> AbhiSuccess
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelLarge,
                            color = statusColor
                        )
                        if (state.isOffline) {
                            Icon(
                                imageVector = Icons.Filled.WifiOff,
                                contentDescription = "Offline",
                                tint = AbhiError,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Animated 3D Central AI Orb
                AbhiAiOrb(
                    state = state.assistantState,
                    rmsLevel = state.rmsLevel,
                    orbSize = if (state.cameraEnabled || state.visualMedia != null) 168.dp else 212.dp,
                    onClick = {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (state.assistantState == AssistantState.IDLE && !hasPerm) {
                            viewModel.requestPermissionPrompt(PermissionPromptKind.MICROPHONE)
                        } else {
                            viewModel.toggleOrbInteraction()
                        }
                    }
                )

                // Reactive Voice Waveform
                VoiceWaveform(
                    state = state.assistantState,
                    rmsLevel = state.rmsLevel
                )

                // Stop Speaking quick action button when speaking
                AnimatedVisibility(
                    visible = state.assistantState == AssistantState.SPEAKING,
                    enter = fadeIn() + slideInVertically(),
                    exit = fadeOut() + slideOutVertically()
                ) {
                    FilledTonalButton(
                        onClick = { viewModel.stopSpeaking() },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = AbhiElectricBlue.copy(alpha = 0.12f),
                            contentColor = AbhiElectricBlue
                        ),
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .testTag("stop_speaking_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.StopCircle,
                            contentDescription = stringResource(R.string.cd_stop_speaking),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.stop_speaking))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Live CameraX Preview (ONLY shown when user turns Camera ON)
                AnimatedVisibility(visible = state.cameraEnabled) {
                    CameraStatusOverlay(
                        faceDetected = state.faceDetected,
                        onFacePresenceChanged = { viewModel.onFacePresenceChanged(it) },
                        onFirstFaceDetected = { viewModel.onFirstFaceDetected() },
                        onPhotoCaptured = { bitmap ->
                            viewModel.attachPhotoForQuestion(bitmap, "Captured photo — ask a question below")
                        },
                        onCloseCamera = { viewModel.setCameraEnabled(false) },
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }

                // Live partial voice transcript pill
                AnimatedVisibility(visible = state.partialTranscript.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        Text(
                            text = "“${state.partialTranscript}”",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                // Error Banner with Retry button
                AnimatedVisibility(visible = state.errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, AbhiError.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .testTag("error_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = AbhiError,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            if (state.retryAction != null) {
                                TextButton(
                                    onClick = { viewModel.retryLastError() },
                                    modifier = Modifier.testTag("retry_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.retry))
                                }
                            } else {
                                IconButton(onClick = { viewModel.dismissError() }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.cd_close),
                                        tint = AbhiError,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Visual Media Display Area (Photo / PDF / Video / AI Image)
                VisualMediaCard(
                    media = state.visualMedia,
                    isLoading = state.isVisualLoading,
                    loadingLabel = state.visualLoadingLabel,
                    visualError = state.visualError,
                    onDismiss = { viewModel.clearVisualMedia() },
                    onQuickPrompt = { quick -> viewModel.submitTextPrompt(quick) },
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // AI Response Glass Card
                if (state.aiResponseText.isNotBlank() || state.activeUserQuery.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        tonalElevation = 3.dp,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_response_card")
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            if (state.activeUserQuery.isNotBlank()) {
                                Text(
                                    text = "You: ${state.activeUserQuery}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            Text(
                                text = state.aiResponseText.ifBlank {
                                    if (state.isStreamingResponse) "Searching & preparing your answer…" else ""
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (state.groundingSources.isNotEmpty() && !state.isStreamingResponse) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Public,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Verified Sources",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.testTag("grounding_sources_list")
                                ) {
                                    state.groundingSources.take(5).forEach { source ->
                                        AssistChip(
                                            onClick = {
                                                try {
                                                    val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(source.url))
                                                    context.startActivity(viewIntent)
                                                } catch (_: Exception) {
                                                    Toast.makeText(context, "Unable to open link.", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            label = {
                                                Text(
                                                    text = source.title,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            trailingIcon = {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                    contentDescription = "Open source link",
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            val searchSuggestionsHtml = state.searchEntryPointHtml
                            if (!searchSuggestionsHtml.isNullOrBlank() && !state.isStreamingResponse) {
                                Spacer(modifier = Modifier.height(8.dp))
                                AndroidView(
                                    factory = { ctx ->
                                        WebView(ctx).apply {
                                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                            settings.javaScriptEnabled = false
                                            webViewClient = object : WebViewClient() {
                                                override fun shouldOverrideUrlLoading(
                                                    view: WebView?,
                                                    request: WebResourceRequest?
                                                ): Boolean {
                                                    val url = request?.url ?: return false
                                                    return try {
                                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, url))
                                                        true
                                                    } catch (_: Exception) {
                                                        false
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    update = { webView ->
                                        webView.loadDataWithBaseURL(
                                            null,
                                            searchSuggestionsHtml,
                                            "text/html",
                                            "UTF-8",
                                            null
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("google_search_suggestions_view")
                                )
                            }

                            if (state.aiResponseText.isNotBlank() && !state.isStreamingResponse) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            viewModel.saveLastReplySummaryToMemory()
                                            Toast.makeText(context, "Saved to AI Memory", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("save_to_memory_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.BookmarkAdd,
                                            contentDescription = "Save to AI Memory",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            viewModel.saveCurrentAnswerAsNote()
                                            Toast.makeText(context, "Saved as Note", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("save_as_note_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.NoteAdd,
                                            contentDescription = "Save answer as Note",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.replayLastAnswer() },
                                        modifier = Modifier.testTag("replay_voice_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = stringResource(R.string.cd_replay_voice),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("ABHI AI", state.aiResponseText))
                                            Toast.makeText(context, "Answer copied", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("copy_answer_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "Copy answer",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Calm first-launch prompt suggestions tailored to active AssistantMode
                    Text(
                        text = state.settings.assistantMode.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val starters = when (state.settings.assistantMode) {
                        AssistantMode.GENERAL -> listOf(
                            "Time in India & Tokyo",
                            "Bihar festivals this year",
                            "भारत की राजधानी क्या है?",
                            "मिथिला पेंटिंग की विशेषता बताउ",
                            "Show photo of a cow"
                        )
                        AssistantMode.TEACHER -> listOf(
                            "Solve x² - 5x + 6 = 0 step by step",
                            "Explain photosynthesis simply in Hindi",
                            "Teach English active vs passive voice"
                        )
                        AssistantMode.CODER -> listOf(
                            "Write a Kotlin coroutine retry helper",
                            "Explain Python list comprehension",
                            "Build responsive CSS flex card"
                        )
                        AssistantMode.CREATOR -> listOf(
                            "YouTube Shorts script on AI in Bihar",
                            "5 viral titles & hashtags for tech reel",
                            "Prompt for futuristic Patna skyline"
                        )
                        AssistantMode.TRANSLATOR -> listOf(
                            "Translate to Hindi & Maithili: Welcome friend",
                            "Translate to English: हम बिहार सँ छी",
                            "Translate to Hinglish: Good morning, let's build!"
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        starters.forEach { sample ->
                            SuggestionChip(
                                onClick = { viewModel.submitTextPrompt(sample) },
                                label = { Text(sample, style = MaterialTheme.typography.labelMedium) },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            )
                        }
                    }
                }

                // Subtle status feedback line (never intrusive)
                if (!state.statusNote.isNullOrBlank() && state.errorMessage == null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = state.statusNote.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            // Glassmorphic Bottom Action Dock
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    // AI Mode Selector & Document/Video Quick Attach Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssistantMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.settings.assistantMode == mode,
                                onClick = { viewModel.updateAssistantMode(mode) },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("mode_chip_${mode.id.lowercase()}")
                            )
                        }
                        AssistChip(
                            onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                            leadingIcon = {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            label = { Text("PDF", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("pick_pdf_button")
                        )
                        AssistChip(
                            onClick = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.VideoFile, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            label = { Text("Video", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("pick_video_button")
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Text input row (supports Hindi/Maithili/English typing or asking about photo/PDF/video)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            placeholder = {
                                Text(
                                    text = when {
                                        state.attachedBitmap != null -> "Ask about this photo…"
                                        state.attachedInlineMedia?.mimeType?.startsWith("video/") == true ->
                                            "Ask about this video…"
                                        state.attachedInlineMedia != null -> "Ask about this PDF…"
                                        else -> state.settings.assistantMode.starterHint
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(22.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedBorderColor = MaterialTheme.colorScheme.primary
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (textInput.isNotBlank() ||
                                        state.attachedBitmap != null ||
                                        state.attachedInlineMedia != null
                                    ) {
                                        viewModel.submitTextPrompt(textInput)
                                        textInput = ""
                                        focusManager.clearFocus()
                                    }
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("prompt_text_input")
                        )

                        FilledIconButton(
                            onClick = {
                                viewModel.submitTextPrompt(textInput)
                                textInput = ""
                                focusManager.clearFocus()
                            },
                            enabled = textInput.isNotBlank() ||
                                state.attachedBitmap != null ||
                                state.attachedInlineMedia != null,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("send_message_button"),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.cd_send_message),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Primary hardware controls: Photo Picker, Camera ON/OFF, Mic ON/OFF, Stop
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pick_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = stringResource(R.string.cd_pick_photo),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        FilledTonalIconButton(
                            onClick = { handleCameraToggle() },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (state.cameraEnabled) {
                                    AbhiSuccess.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("camera_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (state.cameraEnabled) {
                                    Icons.Filled.Videocam
                                } else {
                                    Icons.Filled.VideocamOff
                                },
                                contentDescription = stringResource(R.string.cd_camera_toggle),
                                tint = if (state.cameraEnabled) AbhiSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // Large Primary Mic ON/OFF Control
                        val isListening = state.assistantState == AssistantState.LISTENING || state.micEnabled
                        FilledIconButton(
                            onClick = { handleMicToggle() },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (isListening) AbhiSoftCyan else AbhiElectricBlue,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .size(58.dp)
                                .testTag("mic_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Filled.Mic else Icons.Filled.MicOff,
                                contentDescription = stringResource(R.string.cd_mic_toggle),
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        FilledTonalIconButton(
                            onClick = { viewModel.stopSpeaking() },
                            enabled = state.assistantState == AssistantState.SPEAKING,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("dock_stop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.StopCircle,
                                contentDescription = stringResource(R.string.cd_stop_speaking),
                                tint = if (state.assistantState == AssistantState.SPEAKING) {
                                    AbhiError
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Permission Rationale Modal Sheet
    state.pendingPermissionPrompt?.let { kind ->
        PermissionExplanationSheet(
            kind = kind,
            onAllow = {
                if (kind == PermissionPromptKind.MICROPHONE) {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onDismiss = { viewModel.dismissPermissionPrompt() }
        )
    }

    // Settings, Verified Owner Profile & Visual Services Modal Sheet
    if (state.showSettingsSheet) {
        SettingsAndVisualToolsSheet(
            settings = state.settings,
            ownerProfile = state.ownerProfile,
            currentUserName = state.currentUserName,
            currentUserEmail = state.currentUserEmail,
            currentUserPhotoUrl = state.currentUserPhotoUrl,
            isVerifiedOwner = state.isVerifiedOwner,
            isSavingOwnerProfile = state.isSavingOwnerProfile,
            ownerProfileSaveMessage = state.ownerProfileSaveMessage,
            ownerProfileError = state.ownerProfileError,
            onSaveOwnerProfile = { viewModel.saveOwnerProfile(it) },
            onClearOwnerFeedback = { viewModel.clearOwnerProfileFeedback() },
            onSignOut = {
                onSignedOutRequested()
                signOut(
                    credentialManager = credentialManager,
                    scope = scope
                )
            },
            onSpeechRateChange = { viewModel.updateSpeechRate(it) },
            onLanguageChange = { viewModel.updateLanguagePreference(it) },
            onAssistantModeChange = { viewModel.updateAssistantMode(it) },
            onResponseStyleChange = { viewModel.updateResponseStyle(it) },
            onOpenPrivacyMemory = { viewModel.openPrivacyMemorySheet() },
            onContinuousModeChange = { viewModel.updateContinuousMode(it) },
            onAutoSpeakChange = { viewModel.updateAutoSpeak(it) },
            onDarkThemeChange = { viewModel.updateDarkTheme(it) },
            onSearchRealPhoto = { viewModel.searchRealPhoto(it) },
            onGenerateAiImage = { viewModel.generateAiImage(it) },
            onClearSession = { viewModel.clearSession() },
            onDismiss = { viewModel.closeSettingsSheet() }
        )
    }

    if (state.showHistorySheet) {
        ConversationHistorySheet(
            threads = state.savedThreads,
            activeThreadId = state.activeThreadId,
            onSelectThread = { viewModel.loadConversationThread(it) },
            onNewChat = { viewModel.clearSession() },
            onRenameThread = { id, title -> viewModel.renameConversation(id, title) },
            onTogglePin = { id, pinned -> viewModel.toggleConversationPinned(id, pinned) },
            onDeleteThread = { viewModel.deleteConversation(it) },
            onDismiss = { viewModel.closeHistorySheet() }
        )
    }

    if (state.showAssistantSheet) {
        PersonalAssistantSheet(
            items = state.assistantItems,
            onAddItem = { kind, title, details, due ->
                viewModel.addAssistantItem(kind, title, details, due)
            },
            onToggleCompleted = { id, done -> viewModel.toggleAssistantItemCompleted(id, done) },
            onDeleteItem = { viewModel.deleteAssistantItem(it) },
            onAskAiHelp = { prompt -> viewModel.submitTextPrompt(prompt) },
            onDismiss = { viewModel.closeAssistantSheet() }
        )
    }

    if (state.showPrivacyMemorySheet) {
        PrivacyAndMemorySheet(
            micEnabled = state.micEnabled || state.assistantState == AssistantState.LISTENING,
            cameraEnabled = state.cameraEnabled,
            memoryEnabled = state.settings.memoryEnabled,
            memories = state.memories,
            onToggleMic = { handleMicToggle() },
            onToggleCamera = { handleCameraToggle() },
            onToggleMemory = { viewModel.updateMemoryEnabled(it) },
            onAddMemory = { content, category -> viewModel.addMemory(content, category) },
            onDeleteMemory = { viewModel.deleteMemory(it) },
            onClearAllMemories = { viewModel.clearAllMemories() },
            onDismiss = { viewModel.closePrivacyMemorySheet() }
        )
    }
}

@Composable
private fun StatusIndicatorPill(
    active: Boolean,
    activeColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) activeColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) activeColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
            )
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
