package com.pocketagent.app.engine

import com.pocketagent.app.data.EngineMode

data class InferenceResult(
    val text: String,
    val mode: EngineMode,
    val actionSummary: String? = null
)

interface LocalInferenceEngine {
    val mode: EngineMode
    val isReady: Boolean
    val statusLabel: String

    suspend fun loadModel(modelPath: String): Boolean
    suspend fun unloadModel()
    suspend fun generate(prompt: String, screenContext: String? = null): InferenceResult
}
