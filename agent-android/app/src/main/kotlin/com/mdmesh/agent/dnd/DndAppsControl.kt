package com.mdmesh.agent.dnd

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.UserManager
import com.mdmesh.agent.admin.AdminReceiver
import com.mdmesh.core.kiosk.AppsControlLock
import com.mdmesh.core.kiosk.KioskGuard

/** Shares the device-wide app-control restriction with kiosk and preserves pre-existing ownership. */
internal class DndAppsControl(private val context: Context, private val guard: KioskGuard, private val kioskActive: () -> Boolean) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val oldTest = context.getSharedPreferences("apps_control_test", Context.MODE_PRIVATE)

    fun apply(enabled: Boolean) = synchronized(AppsControlLock) {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        check(dpm.isDeviceOwnerApp(context.packageName)) { "Device Owner required" }
        val admin = AdminReceiver.componentName(context)
        val key = UserManager.DISALLOW_APPS_CONTROL
        val kiosk = guard.armed() || kioskActive()
        val legacyTest = oldTest.getBoolean("held", false)
        val ours = prefs.getBoolean("held", false)
        if (enabled) {
            if (!ours) {
                val preexisting = dpm.getUserRestrictions(admin).getBoolean(key) && !kiosk && !legacyTest
                check(prefs.edit().putBoolean("held", true).putBoolean("preserve", preexisting).commit())
            }
            dpm.addUserRestriction(admin, key)
            check(dpm.getUserRestrictions(admin).getBoolean(key)) { "app control restriction not applied" }
        } else if (ours || legacyTest) {
            if (!kiosk && !prefs.getBoolean("preserve", false)) {
                dpm.clearUserRestriction(admin, key)
                check(!dpm.getUserRestrictions(admin).getBoolean(key)) { "app control restriction not cleared" }
            }
            check(prefs.edit().putBoolean("held", false).commit())
        }
        if (legacyTest) check(oldTest.edit().remove("held").commit())
    }

    companion object {
        private const val PREFS = "dnd_apps_control"

        /** Read before config re-apply, including an upgrade from the temporary test build. */
        fun held(context: Context): Boolean {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return prefs.getBoolean("held", false) || prefs.getBoolean("preserve", false) ||
                context.getSharedPreferences("apps_control_test", Context.MODE_PRIVATE).getBoolean("held", false)
        }
    }
}
