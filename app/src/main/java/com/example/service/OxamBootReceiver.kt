package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.security.OxamSecureStore
import com.example.session.ProtectionSessionManager

class OxamBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val appCtx = context.applicationContext
            val store = OxamSecureStore(appCtx)
            ProtectionSessionManager.reconcileFromStore(
                context = appCtx,
                store = store,
                isPostReboot = true
            )
        }
    }
}
