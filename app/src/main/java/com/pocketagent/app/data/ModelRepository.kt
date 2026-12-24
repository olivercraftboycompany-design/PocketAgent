package com.pocketagent.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

class ModelRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("pocket_agent_models", Context.MODE_PRIVATE)
    private val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun listModels(): List<LocalModelMetadata> {
        val raw = prefs.getString(KEY_MODELS_JSON, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val path = obj.getString("localPath")
                    if (File(path).exists()) {
                        add(
                            LocalModelMetadata(
                                id = obj.getString("id"),
                                displayName = obj.getString("displayName"),
                                fileName = obj.getString("fileName"),
                                localPath = path,
                                sizeBytes = obj.getLong("sizeBytes"),
                                source = obj.getString("source"),
                                addedAtMs = obj.getLong("addedAtMs"),
                                isActive = obj.optBoolean("isActive", false)
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getActiveModel(): LocalModelMetadata? = listModels().firstOrNull { it.isActive }

    fun setActiveModel(modelId: String): List<LocalModelMetadata> {
        val updated = listModels().map { it.copy(isActive = it.id == modelId) }
        saveModels(updated)
        return updated
    }

    fun deleteModel(modelId: String): List<LocalModelMetadata> {
        val current = listModels()
        val target = current.firstOrNull { it.id == modelId }
        if (target != null) {
            runCatching { File(target.localPath).delete() }
        }
        val remaining = current.filterNot { it.id == modelId }
        saveModels(remaining)
        return remaining
    }

    suspend fun importFromUri(
        uri: Uri,
        onProgress: (Float) -> Unit
    ): Result<LocalModelMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "model_${System.currentTimeMillis()}.gguf"
            var totalSize = -1L

            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        val queried = cursor.getString(nameIdx)
                        if (!queried.isNullOrBlank()) displayName = queried
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        totalSize = cursor.getLong(sizeIdx)
                    }
                }
            }

            if (!displayName.lowercase().endsWith(".gguf")) {
                error("Selected file must end with .gguf")
            }

            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val destFile = File(modelsDir, safeName)

            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 8)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (totalSize > 0) {
                            onProgress((copied.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            } ?: error("Unable to open selected document stream.")

            onProgress(1f)
            val model = LocalModelMetadata(
                id = UUID.randomUUID().toString(),
                displayName = displayName.removeSuffix(".gguf"),
                fileName = safeName,
                localPath = destFile.absolutePath,
                sizeBytes = destFile.length(),
                source = "SAF Import",
                isActive = listModels().none { it.isActive }
            )
            saveModels(listModels().filterNot { it.fileName == safeName } + model)
            model
        }
    }

    suspend fun downloadFromUrl(
        rawUrl: String,
        onProgress: (Float, Long, Long) -> Unit
    ): Result<LocalModelMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            val url = rawUrl.trim()
            require(url.startsWith("https://")) { "URL must use https://" }
            require(url.contains(".gguf", ignoreCase = true)) { "URL must point to a .gguf file" }

            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Download failed (HTTP ${response.code})")
                }
                val body = response.body ?: error("Empty response body")
                val totalBytes = body.contentLength()
                val rawFileName = url.substringAfterLast('/').substringBefore('?')
                    .ifBlank { "downloaded_${System.currentTimeMillis()}.gguf" }
                val safeName = rawFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val destFile = File(modelsDir, safeName)

                body.byteStream().use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 8)
                        var downloaded = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val fraction = if (totalBytes > 0) {
                                (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                -1f
                            }
                            onProgress(fraction, downloaded, totalBytes)
                        }
                        output.flush()
                    }
                }

                val model = LocalModelMetadata(
                    id = UUID.randomUUID().toString(),
                    displayName = rawFileName.removeSuffix(".gguf"),
                    fileName = safeName,
                    localPath = destFile.absolutePath,
                    sizeBytes = destFile.length(),
                    source = "Hugging Face URL",
                    isActive = listModels().none { it.isActive }
                )
                saveModels(listModels().filterNot { it.fileName == safeName } + model)
                model
            }
        }
    }

    private fun saveModels(models: List<LocalModelMetadata>) {
        val array = JSONArray()
        models.forEach { model ->
            array.put(
                JSONObject().apply {
                    put("id", model.id)
                    put("displayName", model.displayName)
                    put("fileName", model.fileName)
                    put("localPath", model.localPath)
                    put("sizeBytes", model.sizeBytes)
                    put("source", model.source)
                    put("addedAtMs", model.addedAtMs)
                    put("isActive", model.isActive)
                }
            )
        }
        prefs.edit().putString(KEY_MODELS_JSON, array.toString()).apply()
    }

    private companion object {
        const val KEY_MODELS_JSON = "models_list_json"
    }
}
