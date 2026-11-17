package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.security.OxamSecureStore

/**
 * Restores active Strict Lock timers, blocked app lists, and anti-bypass policies immediately
 * upon device reboot ([Intent.ACTION_BOOT_COMPLETED] / [Intent.ACTION_LOCKED_BOOT_COMPLETED])
 * or app update ([Intent.ACTION_MY_PACKAGE_REPLACED]).
 */
class OxamBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action in SUPPORTED_ACTIONS) {
            val restored = OxamSecureStore.restoreIntoRepository(
                context = context,
                markBootRestored = true
            )
            OxamDevicePolicyHelper.syncUninstallPolicy(
                context = context,
                blockUninstall = restored.isStrictLockActive && !restored.temporaryUnlockActive
            )
        }
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
    }
}
