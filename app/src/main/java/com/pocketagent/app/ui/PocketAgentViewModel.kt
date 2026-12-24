package com.pocketagent.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketagent.app.PocketAgentApp
import com.pocketagent.app.data.ChatMessage
import com.pocketagent.app.data.LocalModelMetadata
import com.pocketagent.app.data.MessageSender
import com.pocketagent.app.engine.EngineStatus
import com.pocketagent.app.service.FloatingOrbService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PocketAgentViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PocketAgentApp
    private val modelRepository = app.modelRepository
    private val engineManager = app.engineManager

    private val _messages = MutableStateFlow(
        listOf(
            ChatMessage(
                sender = MessageSender.AGENT,
                text = "PocketAgent is ready. Tap the orb or start a Live Call to speak, " +
                    "or try commands like \"open Settings\", \"read screen\", or \"search Kotlin Compose\"."
            )
        )
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _models = MutableStateFlow(modelRepository.listModels())
    val models: StateFlow<List<LocalModelMetadata>> = _models.asStateFlow()

    private val _transferProgress = MutableStateFlow<Float?>(null)
    val transferProgress: StateFlow<Float?> = _transferProgress.asStateFlow()

    private val _transferLabel = MutableStateFlow<String?>(null)
    val transferLabel: StateFlow<String?> = _transferLabel.asStateFlow()

    private val _modelMessage = MutableStateFlow<String?>(null)
    val modelMessage: StateFlow<String?> = _modelMessage.asStateFlow()

    val engineStatus: StateFlow<EngineStatus> = engineManager.status

    init {
        viewModelScope.launch {
            FloatingOrbService.lastTranscript.collect { transcript ->
                if (!transcript.isNullOrBlank()) {
                    appendMessage(ChatMessage(sender = MessageSender.USER, text = transcript))
                }
            }
        }
    }

    fun sendPrompt(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        appendMessage(ChatMessage(sender = MessageSender.USER, text = text))
        viewModelScope.launch {
            val result = engineManager.processInput(text)
            appendMessage(
                ChatMessage(
                    sender = MessageSender.AGENT,
                    text = result.text,
                    actionBadge = result.actionSummary
                )
            )
        }
    }

    fun importModelFromUri(uri: Uri) {
        viewModelScope.launch {
            _transferLabel.value = "Importing .gguf model..."
            _transferProgress.value = 0f
            _modelMessage.value = null

            val outcome = modelRepository.importFromUri(uri) { progress ->
                _transferProgress.value = progress
            }

            _transferProgress.value = null
            _transferLabel.value = null

            outcome.onSuccess { model ->
                _models.value = modelRepository.listModels()
                if (model.isActive) {
                    val loaded = engineManager.activateModel(model.localPath)
                    _modelMessage.value = if (loaded) {
                        "Imported and loaded ${model.displayName} in native llama.cpp."
                    } else {
                        "Imported ${model.displayName}. Metadata saved; running in Command Fallback until libpocket_llama.so is bundled."
                    }
                } else {
                    _modelMessage.value = "Imported ${model.displayName}."
                }
            }.onFailure { err ->
                _modelMessage.value = "Import failed: ${err.message}"
            }
        }
    }

    fun downloadModelFromUrl(url: String) {
        viewModelScope.launch {
            _transferLabel.value = "Downloading .gguf..."
            _transferProgress.value = 0f
            _modelMessage.value = null

            val outcome = modelRepository.downloadFromUrl(url) { fraction, _, _ ->
                _transferProgress.value = if (fraction >= 0f) fraction else null
            }

            _transferProgress.value = null
            _transferLabel.value = null

            outcome.onSuccess { model ->
                _models.value = modelRepository.listModels()
                _modelMessage.value = "Downloaded ${model.displayName}."
            }.onFailure { err ->
                _modelMessage.value = "Download failed: ${err.message}"
            }
        }
    }

    fun activateModel(model: LocalModelMetadata) {
        viewModelScope.launch {
            _models.value = modelRepository.setActiveModel(model.id)
            val loaded = engineManager.activateModel(model.localPath)
            _modelMessage.value = if (loaded) {
                "Loaded ${model.displayName} into native llama.cpp."
            } else {
                "Selected ${model.displayName}. Native libpocket_llama.so is not bundled yet, so Command Fallback remains active."
            }
        }
    }

    fun deleteModel(modelId: String) {
        viewModelScope.launch {
            val active = modelRepository.getActiveModel()
            if (active?.id == modelId) {
                engineManager.deactivateModel()
            }
            _models.value = modelRepository.deleteModel(modelId)
            _modelMessage.value = "Removed model from device storage."
        }
    }

    fun clearModelMessage() {
        _modelMessage.value = null
    }

    private fun appendMessage(message: ChatMessage) {
        _messages.value = _messages.value + message
    }
}
