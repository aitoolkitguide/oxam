package com.example

import android.app.Application
import com.example.diagnostics.CrashDiagnosticsManager

class OxamApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        installCrashHandler()
    }

    private fun installCrashHandler() {
        val existing = Thread.getDefaultUncaughtExceptionHandler()
        if (existing is OxamUncaughtExceptionHandler) return
        Thread.setDefaultUncaughtExceptionHandler(
            OxamUncaughtExceptionHandler(
                application = this,
                delegate = existing
            )
        )
    }

    private class OxamUncaughtExceptionHandler(
        private val application: Application,
        private val delegate: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            runCatching {
                CrashDiagnosticsManager.recordUncaughtException(
                    context = application.applicationContext,
                    threadName = thread.name,
                    throwable = throwable
                )
            }
            delegate?.uncaughtException(thread, throwable)
        }
    }
}
