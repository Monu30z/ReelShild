package com.example.service

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.R
import com.example.data.ShieldPreferencesManager

class ReelShieldDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        val prefs = ShieldPreferencesManager(context)
        val config = prefs.loadConfig()
        return if (config.isTaskTimerActive()) {
            val remaining = config.remainingTaskSeconds()
            val mins = remaining / 60
            val secs = remaining % 60
            val taskName = config.activeTaskTitle.ifBlank { "Focus Task" }
            "Task Lock Active: \"$taskName\" still has %02d:%02d remaining. Disabling removes uninstall protection early."
                .format(mins, secs)
        } else {
            context.getString(R.string.device_admin_disable_warning_idle)
        }
    }

    companion object {
        fun getComponentName(context: Context): ComponentName {
            return ComponentName(context.applicationContext, ReelShieldDeviceAdminReceiver::class.java)
        }

        fun isAdminActive(context: Context): Boolean {
            return try {
                val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                dpm?.isAdminActive(getComponentName(context)) == true
            } catch (_: Exception) {
                false
            }
        }

        fun createActivationIntent(context: Context): Intent {
            return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, getComponentName(context))
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    context.getString(R.string.device_admin_add_explanation)
                )
            }
        }
    }
}
