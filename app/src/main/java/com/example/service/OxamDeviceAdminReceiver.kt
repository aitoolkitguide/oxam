package com.example.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

class OxamDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        OxamShieldRepository.setDeviceAdminActive(true)
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        OxamShieldRepository.setDeviceAdminActive(false)
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        val config = OxamShieldRepository.config.value
        val isStrict = config.isBlockingEnforced && config.strictModeEnabled
        return if (isStrict) {
            OxamShieldRepository.recordAntiBypassIntercept("Device Admin disable requested during Strict Mode")
            "Strict Mode is currently active. End or recover your focus session inside Oxam first."
        } else {
            "Disabling Oxam Device Admin removes optional Strict Mode tamper warnings."
        }
    }
}
