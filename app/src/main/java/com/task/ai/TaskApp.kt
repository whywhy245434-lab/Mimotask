package com.task.ai

import android.app.Application
import com.task.ai.data.AppRepository
import com.task.ai.guard.GuardEngine

class TaskApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppRepository.init(this)
        GuardEngine.init(this)
    }
}
