package com.mdmesh.agent.admin

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.ComponentName
import android.os.Build

/** Changes only the helper's restrictions, preserving every other protected package. */
object HelperProtection {
    const val PACKAGE = "com.mdmesh.dndhelper"

    @Synchronized
    fun restore(context: Context) {
        val prefs = context.getSharedPreferences("helper_protection", Context.MODE_PRIVATE)
        if (prefs.getBoolean("enabled", false)) apply(context, true)
    }

    @Synchronized
    fun set(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences("helper_protection", Context.MODE_PRIVATE)
        if (enabled) check(prefs.edit().putBoolean("enabled", true).commit())
        apply(context, enabled)
        if (!enabled) check(prefs.edit().putBoolean("enabled", false).commit())
    }

    @Synchronized
    fun protectAgent(dpm: DevicePolicyManager, admin: ComponentName, agent: String) {
        val current = dpm.getUserControlDisabledPackages(admin)
        dpm.setUserControlDisabledPackages(admin, withAgentProtected(current, agent))
    }

    @Synchronized
    private fun apply(context: Context, enabled: Boolean) {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        check(dpm.isDeviceOwnerApp(context.packageName)) { "Device Owner required" }
        val admin = AdminReceiver.componentName(context)
        dpm.setUninstallBlocked(admin, PACKAGE, enabled)
        check(dpm.isUninstallBlocked(admin, PACKAGE) == enabled) { "Helper uninstall protection not applied" }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val current = dpm.getUserControlDisabledPackages(admin)
            dpm.setUserControlDisabledPackages(admin, helperProtectedPackages(current, enabled))
            check((PACKAGE in dpm.getUserControlDisabledPackages(admin)) == enabled) {
                "Helper user-control protection not applied"
            }
        } else if (enabled) {
            error("Helper Force Stop and Clear Data protection requires Android 11 or later")
        }
    }
}

internal fun helperProtectedPackages(current: List<String>, enabled: Boolean): List<String> =
    if (enabled) (current + HelperProtection.PACKAGE).distinct() else current.filterNot { it == HelperProtection.PACKAGE }
