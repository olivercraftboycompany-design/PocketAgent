package com.pocketagent.app

import android.app.Application
import com.pocketagent.app.data.ModelRepository
import com.pocketagent.app.engine.InferenceEngineManager

class PocketAgentApp : Application() {
    lateinit var modelRepository: ModelRepository
        private set

    lateinit var engineManager: InferenceEngineManager
        private set

    override fun onCreate() {
        super.onCreate()
        modelRepository = ModelRepository(this)
        engineManager = InferenceEngineManager(this)
    }
}
