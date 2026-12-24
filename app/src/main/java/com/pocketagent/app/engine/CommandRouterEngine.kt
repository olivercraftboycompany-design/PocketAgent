package com.pocketagent.app.engine

import com.pocketagent.app.agent.DeviceActionRouter
import com.pocketagent.app.data.EngineMode

/**
 * Deterministic on-device command router used whenever no native llama.cpp `.so`
 * or `.gguf` model is loaded. Supports direct device actions right out of the box.
 */
class CommandRouterEngine(
    private val actionRouter: DeviceActionRouter
) : LocalInferenceEngine {

    override val mode: EngineMode = EngineMode.COMMAND_FALLBACK
    override val isReady: Boolean = true
    override val statusLabel: String = "Command Fallback (No native llama.cpp)"

    override suspend fun loadModel(modelPath: String): Boolean = false

    override suspend fun unloadModel() = Unit

    override suspend fun generate(prompt: String, screenContext: String?): InferenceResult {
        val actionOutcome = actionRouter.tryExecute(prompt)
        if (actionOutcome != null) {
            return InferenceResult(
                text = actionOutcome.message,
                mode = EngineMode.COMMAND_FALLBACK,
                actionSummary = actionOutcome.badge
            )
        }

        val reply = "Running in built-in Command Router mode (no native llama.cpp engine loaded). " +
            "You can still ask me to open apps (e.g. \"open YouTube\"), read the screen, " +
            "tap buttons (e.g. \"tap Search\"), type text (e.g. \"type hello\"), swipe, " +
            "go Home/Back/Recents, or search the web (e.g. \"search Android Compose\")."

        return InferenceResult(
            text = reply,
            mode = EngineMode.COMMAND_FALLBACK
        )
    }
}
