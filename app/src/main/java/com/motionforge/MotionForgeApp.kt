package com.motionforge

import android.app.Application
import android.util.Log
import com.motionforge.infrastructure.di.AppModule
import com.motionforge.infrastructure.logging.FileLogger
import java.io.File

class MotionForgeApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Initialize DI
        AppModule.initialize(this)

        // Initialize async file logger
        val logDir = File(filesDir, "logs")
        val fileLogger = FileLogger.init(logDir)
        fileLogger.start()

        Log.i(TAG, "MotionForge: initialized — version=${BuildConfig.VERSION_NAME}")
    }

    override fun onTerminate() {
        FileLogger.getInstance()?.stop()
        super.onTerminate()
    }

    companion object {
        private const val TAG = "MotionForge"

        @Volatile
        private var instance: MotionForgeApp? = null

        fun getInstance(): MotionForgeApp {
            return instance ?: throw IllegalStateException("MotionForgeApp not initialized")
        }
    }
}
