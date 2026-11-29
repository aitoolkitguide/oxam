package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.diagnostics.CrashDiagnosticsManager
import com.example.diagnostics.DiagnosticCategory
import com.example.diagnostics.DiagnosticSeverity
import com.example.security.OxamSecureStore
import com.example.session.ProtectionSessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class OxamBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val appCtx = context.applicationContext
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val store = OxamSecureStore(appCtx)
                    ProtectionSessionManager.reconcileFromStore(
                        context = appCtx,
                        store = store,
                        isPostReboot = true,
                        syncForegroundService = true
                    )
                } catch (t: Throwable) {
                    CrashDiagnosticsManager.recordEvent(
                        context = appCtx,
                        category = DiagnosticCategory.SERVICE_FAILURE,
                        severity = DiagnosticSeverity.HIGH,
                        source = "OxamBootReceiver",
                        message = "Post-boot reconciliation failed: ${t.message}",
                        throwable = t
                    )
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
