package com.pocketagent.app.engine

import android.content.Context
import com.pocketagent.app.agent.DeviceActionRouter
import com.pocketagent.app.data.EngineMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EngineStatus(
    val mode: EngineMode,
    val badgeText: String,
    val detailText: String
)

class InferenceEngineManager(context: Context) {

    private val actionRouter = DeviceActionRouter(context)
    private val fallbackEngine = CommandRouterEngine(actionRouter)
    private val nativeBridge = LlamaCppNativeBridge

    private val _status = MutableStateFlow(computeStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    suspend fun activateModel(modelPath: String): Boolean {
        val loaded = nativeBridge.loadModel(modelPath)
        _status.value = computeStatus()
        return loaded
    }

    suspend fun deactivateModel() {
        nativeBridge.unloadModel()
        _status.value = computeStatus()
    }

    suspend fun processInput(prompt: String): InferenceResult {
        // Always prioritize direct device control commands first for snappy responsiveness.
        val directAction = actionRouter.tryExecute(prompt)
        if (directAction != null) {
            val activeMode = if (nativeBridge.isReady) EngineMode.NATIVE_LLAMA_CPP else EngineMode.COMMAND_FALLBACK
            return InferenceResult(
                text = directAction.message,
                mode = activeMode,
                actionSummary = directAction.badge
            )
        }

        return if (nativeBridge.isReady) {
            val screenText = actionRouter.readScreenTextIfAvailable()
            nativeBridge.generate(prompt, screenText)
        } else {
            fallbackEngine.generate(prompt)
        }
    }

    private fun computeStatus(): EngineStatus {
        return if (nativeBridge.isReady) {
            EngineStatus(
                mode = EngineMode.NATIVE_LLAMA_CPP,
                badgeText = "LIVE LOCAL LLM",
                detailText = nativeBridge.statusLabel
            )
        } else {
            EngineStatus(
                mode = EngineMode.COMMAND_FALLBACK,
                badgeText = "COMMAND FALLBACK",
                detailText = nativeBridge.statusLabel
            )
        }
    }
}
