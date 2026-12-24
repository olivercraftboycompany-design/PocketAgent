package com.pocketagent.app.data

import java.util.UUID

enum class MessageSender { USER, AGENT, SYSTEM }

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val sender: MessageSender,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val actionBadge: String? = null
)

data class LocalModelMetadata(
    val id: String,
    val displayName: String,
    val fileName: String,
    val localPath: String,
    val sizeBytes: Long,
    val source: String,
    val addedAtMs: Long = System.currentTimeMillis(),
    val isActive: Boolean = false
)

enum class EngineMode {
    NATIVE_LLAMA_CPP,
    COMMAND_FALLBACK
}

enum class OrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    MUTED
}
