package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AssistantMode(
    val id: String,
    val label: String,
    val subtitle: String,
    val starterHint: String
) {
    GENERAL(
        id = "GENERAL",
        label = "Assistant",
        subtitle = "Global AI, live search & everyday help",
        starterHint = "Ask in Hindi, Maithili, English, or Hinglish…"
    ),
    TEACHER(
        id = "TEACHER",
        label = "Teacher",
        subtitle = "Maths, Science, English & Hindi step by step",
        starterHint = "Ask any Maths, Science, or grammar problem…"
    ),
    CODER(
        id = "CODER",
        label = "Coder",
        subtitle = "Kotlin, Java, Python, JS, HTML & CSS",
        starterHint = "Ask to write, explain, or debug code…"
    ),
    CREATOR(
        id = "CREATOR",
        label = "Creator",
        subtitle = "YouTube scripts, titles, captions & prompts",
        starterHint = "Ask for a video script, title, or prompt…"
    ),
    TRANSLATOR(
        id = "TRANSLATOR",
        label = "Translator",
        subtitle = "Hindi, Maithili, Hinglish, English & global",
        starterHint = "Enter text and language to translate…"
    );

    companion object {
        fun fromId(raw: String?): AssistantMode =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: GENERAL
    }
}

enum class ResponseStyle(val id: String, val label: String) {
    CONCISE("CONCISE", "Concise"),
    BALANCED("BALANCED", "Balanced"),
    DETAILED("DETAILED", "Detailed");

    companion object {
        fun fromId(raw: String?): ResponseStyle =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

enum class MemoryCategory(val id: String, val label: String) {
    PREFERENCE("PREFERENCE", "Preference"),
    FACT("FACT", "Personal Fact"),
    GOAL("GOAL", "Goal"),
    STUDY("STUDY", "Study Topic");

    companion object {
        fun fromId(raw: String?): MemoryCategory =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: FACT
    }
}

enum class AssistantItemKind(val id: String, val label: String) {
    TASK("TASK", "Task"),
    NOTE("NOTE", "Note"),
    REMINDER("REMINDER", "Reminder");

    companion object {
        fun fromId(raw: String?): AssistantItemKind =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: TASK
    }
}

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val content: String = "",
    val category: String = MemoryCategory.FACT.id,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AssistantTaskItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val kind: String = AssistantItemKind.TASK.id,
    val title: String = "",
    val details: String = "",
    val dueLabel: String = "",
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedTurn(
    val role: String = "user",
    val text: String = "",
    val lang: String = "en"
)

@Keep
@IgnoreExtraProperties
data class ConversationThread(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Conversation",
    val pinned: Boolean = false,
    val mode: String = AssistantMode.GENERAL.id,
    val lastPreview: String = "",
    val messages: List<SavedTurn> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
