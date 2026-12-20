package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.core.LanguagePreference
import com.example.core.UserSettings
import com.example.data.AssistantMode
import com.example.data.OwnerProfile
import com.example.data.PermissionPromptKind
import com.example.data.ResponseStyle
import com.example.ui.theme.AbhiSuccess

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionExplanationSheet(
    kind: PermissionPromptKind,
    onAllow: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp)
            ) {
                Icon(
                    imageVector = if (kind == PermissionPromptKind.MICROPHONE) {
                        Icons.Filled.Mic
                    } else {
                        Icons.Filled.Videocam
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(16.dp)
                        .size(32.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (kind == PermissionPromptKind.MICROPHONE) {
                    "Microphone Access"
                } else {
                    "Camera Access"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(
                    if (kind == PermissionPromptKind.MICROPHONE) {
                        R.string.privacy_notice_mic
                    } else {
                        R.string.privacy_notice_camera
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("permission_deny_button")
                ) {
                    Text("Not now")
                }
                Button(
                    onClick = onAllow,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("permission_allow_button")
                ) {
                    Text("Allow")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsAndVisualToolsSheet(
    settings: UserSettings,
    ownerProfile: OwnerProfile,
    currentUserName: String?,
    currentUserEmail: String?,
    currentUserPhotoUrl: String?,
    isVerifiedOwner: Boolean,
    isSavingOwnerProfile: Boolean,
    ownerProfileSaveMessage: String?,
    ownerProfileError: String?,
    onSaveOwnerProfile: (OwnerProfile) -> Unit,
    onClearOwnerFeedback: () -> Unit,
    onSignOut: () -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onLanguageChange: (LanguagePreference) -> Unit,
    onAssistantModeChange: (AssistantMode) -> Unit,
    onResponseStyleChange: (ResponseStyle) -> Unit,
    onOpenPrivacyMemory: () -> Unit,
    onContinuousModeChange: (Boolean) -> Unit,
    onAutoSpeakChange: (Boolean) -> Unit,
    onDarkThemeChange: (Boolean) -> Unit,
    onSearchRealPhoto: (String) -> Unit,
    onGenerateAiImage: (String) -> Unit,
    onClearSession: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var photoSearchQuery by remember { mutableStateOf("") }
    var aiImagePrompt by remember { mutableStateOf("") }

    var isEditingOwner by remember { mutableStateOf(false) }
    var editName by remember(ownerProfile) { mutableStateOf(ownerProfile.ownerName) }
    var editRole by remember(ownerProfile) { mutableStateOf(ownerProfile.ownerRole) }
    var editHandle by remember(ownerProfile) { mutableStateOf(ownerProfile.creatorHandle) }
    var editState by remember(ownerProfile) { mutableStateOf(ownerProfile.state) }
    var editCountry by remember(ownerProfile) { mutableStateOf(ownerProfile.country) }
    var editProjects by remember(ownerProfile) { mutableStateOf(ownerProfile.projects.joinToString(", ")) }
    var editInterests by remember(ownerProfile) { mutableStateOf(ownerProfile.interests.joinToString(", ")) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Voice, Visual & Profile",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Tune speech, language, appearance, visual tools, and account security.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Signed-In Google Account Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("google_account_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!currentUserPhotoUrl.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = currentUserPhotoUrl,
                            contentDescription = "Google account profile picture",
                            contentScale = ContentScale.Crop,
                            error = {
                                Icon(
                                    imageVector = Icons.Filled.AccountCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(42.dp)
                                )
                            },
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentUserName?.takeIf { it.isNotBlank() } ?: "Google Account",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentUserEmail?.takeIf { it.isNotBlank() } ?: "Signed in with Google",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onSignOut()
                        },
                        modifier = Modifier.testTag("account_switch_button")
                    ) {
                        Text("Switch")
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Verified Owner Profile Card (backed by Firestore with owner-only write rules)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("verified_owner_card")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Verified,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Verified Owner Profile",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isVerifiedOwner && !isEditingOwner) {
                            TextButton(
                                onClick = {
                                    onClearOwnerFeedback()
                                    isEditingOwner = true
                                },
                                modifier = Modifier.testTag("edit_owner_profile_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (!isEditingOwner) {
                        Text(
                            text = "${ownerProfile.ownerName} (${ownerProfile.creatorHandle})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${ownerProfile.ownerRole} · ${ownerProfile.state}, ${ownerProfile.country}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Projects",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ownerProfile.projects.forEach { project ->
                                AssistChip(
                                    onClick = {},
                                    label = { Text(project, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Interests: ${ownerProfile.interests.joinToString(" · ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = if (isVerifiedOwner) {
                                AbhiSuccess.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = if (isVerifiedOwner) AbhiSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isVerifiedOwner) {
                                        "Authenticated Owner · Write access unlocked"
                                    } else {
                                        "Read-only · Only the authenticated owner can edit"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isVerifiedOwner) AbhiSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text("Owner Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = editRole,
                            onValueChange = { editRole = it },
                            label = { Text("Role") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = editHandle,
                            onValueChange = { editHandle = it },
                            label = { Text("Creator Handle") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = editState,
                                onValueChange = { editState = it },
                                label = { Text("State") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = editCountry,
                                onValueChange = { editCountry = it },
                                label = { Text("Country") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = editProjects,
                            onValueChange = { editProjects = it },
                            label = { Text("Projects (comma-separated)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = editInterests,
                            onValueChange = { editInterests = it },
                            label = { Text("Interests (comma-separated)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { isEditingOwner = false },
                                enabled = !isSavingOwnerProfile,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = {
                                    val projectsList = editProjects
                                        .split(",")
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                    val interestsList = editInterests
                                        .split(",")
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                    onSaveOwnerProfile(
                                        ownerProfile.copy(
                                            ownerName = editName,
                                            ownerRole = editRole,
                                            creatorHandle = editHandle,
                                            state = editState,
                                            country = editCountry,
                                            projects = projectsList,
                                            interests = interestsList
                                        )
                                    )
                                    isEditingOwner = false
                                },
                                enabled = !isSavingOwnerProfile,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_owner_profile_button")
                            ) {
                                if (isSavingOwnerProfile) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Save")
                                }
                            }
                        }
                    }

                    if (!ownerProfileSaveMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = ownerProfileSaveMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = AbhiSuccess
                        )
                    }
                    if (!ownerProfileError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = ownerProfileError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Optional Real Photo Search & AI Image Generation
            Text(
                text = "Visual Services",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = photoSearchQuery,
                onValueChange = { photoSearchQuery = it },
                placeholder = { Text("Search real photo (e.g. Taj Mahal, Cow, Patna)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("photo_search_input"),
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val q = photoSearchQuery.trim()
                    if (q.isNotEmpty()) {
                        onSearchRealPhoto(q)
                        onDismiss()
                    }
                },
                enabled = photoSearchQuery.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("search_real_photo_button")
            ) {
                Icon(Icons.Filled.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Search Real Photograph")
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = aiImagePrompt,
                onValueChange = { aiImagePrompt = it },
                placeholder = { Text("Create AI image (e.g. Futuristic Nalanda library)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_image_prompt_input"),
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    val p = aiImagePrompt.trim()
                    if (p.isNotEmpty()) {
                        onGenerateAiImage(p)
                        onDismiss()
                    }
                },
                enabled = aiImagePrompt.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("generate_ai_image_button")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Generate AI Image")
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(16.dp))

            // Language Preference
            Text(
                text = "Language Mode",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LanguagePreference.entries.forEach { pref ->
                    FilterChip(
                        selected = settings.languagePreference == pref,
                        onClick = { onLanguageChange(pref) },
                        label = {
                            Text(
                                text = when (pref) {
                                    LanguagePreference.AUTO -> "Auto"
                                    LanguagePreference.HINDI -> "हिन्दी"
                                    LanguagePreference.MAITHILI -> "मैथिली"
                                    LanguagePreference.ENGLISH -> "English"
                                },
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("lang_chip_${pref.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // AI Mode & Response Style Personalization
            Text(
                text = "Assistant Persona",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistantMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.assistantMode == mode,
                        onClick = { onAssistantModeChange(mode) },
                        label = { Text(mode.label, maxLines = 1) },
                        modifier = Modifier.testTag("settings_mode_${mode.id.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Response Depth",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ResponseStyle.entries.forEach { style ->
                    FilterChip(
                        selected = settings.responseStyle == style,
                        onClick = { onResponseStyleChange(style) },
                        label = { Text(style.label, maxLines = 1) },
                        modifier = Modifier.testTag("response_style_${style.id.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Speech Rate
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Speech Speed",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = String.format("%.2fx", settings.speechRate),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = settings.speechRate,
                onValueChange = onSpeechRateChange,
                valueRange = 0.65f..1.5f,
                modifier = Modifier.testTag("speech_speed_slider")
            )

            Spacer(modifier = Modifier.height(8.dp))

            SettingToggleRow(
                title = "Auto-Speak Responses",
                subtitle = "Read answers aloud in the detected language",
                checked = settings.autoSpeakReplies,
                onCheckedChange = onAutoSpeakChange,
                testTag = "toggle_auto_speak"
            )
            SettingToggleRow(
                title = "Continuous Voice Mode",
                subtitle = "Listen again automatically after each reply",
                checked = settings.continuousMode,
                onCheckedChange = onContinuousModeChange,
                testTag = "toggle_continuous_mode"
            )
            SettingToggleRow(
                title = "Dark Accessibility Theme",
                subtitle = "White is default; enable dark mode for low light",
                checked = settings.darkTheme,
                onCheckedChange = onDarkThemeChange,
                testTag = "toggle_dark_theme"
            )

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenPrivacyMemory()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_privacy_dashboard_button")
            ) {
                Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open Privacy & AI Memory Dashboard")
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))

            // Privacy Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Privacy-first: Camera and mic never activate silently. Face detection runs purely on-device with no biometric ID or saved photos. Verified owner info is stored in Firestore and protected so only the authenticated owner can edit it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        onClearSession()
                        onDismiss()
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("clear_session_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Clear Session")
                }

                TextButton(
                    onClick = {
                        onDismiss()
                        onSignOut()
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (!currentUserEmail.isNullOrBlank()) "Sign Out" else "Sign Out"
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
