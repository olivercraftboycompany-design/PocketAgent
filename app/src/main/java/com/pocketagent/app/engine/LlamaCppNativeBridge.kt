package com.pocketagent.app.engine

import com.pocketagent.app.data.EngineMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * JNI bridge for a user-supplied native llama.cpp shared library (`libpocket_llama.so`).
 *
 * When the native library is not packaged in jniLibs/, [isNativeAvailable] stays false
 * and [InferenceEngineManager] safely runs in [EngineMode.COMMAND_FALLBACK].
 */
object LlamaCppNativeBridge : LocalInferenceEngine {

    val isNativeAvailable: Boolean = runCatching {
        System.loadLibrary("pocket_llama")
        true
    }.getOrDefault(false)

    private var nativeHandle: Long = 0L
    private var loadedModelName: String? = null

    override val mode: EngineMode = EngineMode.NATIVE_LLAMA_CPP

    override val isReady: Boolean
        get() = isNativeAvailable && nativeHandle != 0L

    override val statusLabel: String
        get() = when {
            !isNativeAvailable -> "Native libpocket_llama.so not bundled"
            nativeHandle == 0L -> "llama.cpp ready (no model loaded)"
            else -> "Live llama.cpp • ${loadedModelName ?: "Model"}"
        }

    override suspend fun loadModel(modelPath: String): Boolean = withContext(Dispatchers.IO) {
        if (!isNativeAvailable) return@withContext false
        val file = File(modelPath)
        if (!file.exists()) return@withContext false
        unloadModel()
        nativeHandle = runCatching { nativeLoadModel(file.absolutePath, 2048, 4) }.getOrDefault(0L)
        if (nativeHandle != 0L) {
            loadedModelName = file.nameWithoutExtension
            true
        } else {
            false
        }
    }

    override suspend fun unloadModel() = withContext(Dispatchers.IO) {
        if (isNativeAvailable && nativeHandle != 0L) {
            runCatching { nativeFreeModel(nativeHandle) }
        }
        nativeHandle = 0L
        loadedModelName = null
    }

    override suspend fun generate(prompt: String, screenContext: String?): InferenceResult =
        withContext(Dispatchers.IO) {
            if (!isReady) {
                return@withContext InferenceResult(
                    text = "Native llama.cpp engine is not loaded.",
                    mode = EngineMode.COMMAND_FALLBACK
                )
            }
            val fullPrompt = buildString {
                if (!screenContext.isNullOrBlank()) {
                    appendLine("Visible screen context:")
                    appendLine(screenContext.take(1500))
                    appendLine()
                }
                appendLine("User: $prompt")
                append("Assistant:")
            }
            val response = runCatching { nativeGenerate(nativeHandle, fullPrompt, 256) }
                .getOrElse { "Native inference error: ${it.message}" }
            InferenceResult(text = response.trim(), mode = EngineMode.NATIVE_LLAMA_CPP)
        }

    private external fun nativeLoadModel(modelPath: String, contextSize: Int, threads: Int): Long
    private external fun nativeGenerate(handle: Long, prompt: String, maxTokens: Int): String
    private external fun nativeFreeModel(handle: Long)
}
