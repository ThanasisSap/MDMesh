package com.mdmesh.core.config

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.util.Log
import android.view.accessibility.AccessibilityManager
import android.accessibilityservice.AccessibilityServiceInfo
import com.mdmesh.policy.wifi.DpmHandle
import com.mdmesh.proto.ConfigOutcome
import com.mdmesh.core.telemetry.EventSink
import com.mdmesh.proto.EventType

/** Applies and journals only restrictions made by this agent, including interrupted writes. */
class AppRestrictions(
    private val context: Context,
    private val handle: DpmHandle,
    private val events: EventSink? = null,
    private val protectedPackage: ((String) -> Boolean)? = null,
) {
    private val prefs = context.getSharedPreferences("mdm_app_restrictions", Context.MODE_PRIVATE)

    fun apply(desired: Map<String, String>, additionallyProtected: Set<String> = emptySet(), onlyPackages: Set<String>? = null): Map<String, String> {
        val blocks = prefs.getStringSet("blocks", emptySet()).orEmpty().toSet()
        val hides = prefs.getStringSet("hides", emptySet()).orEmpty().toSet()
        // The earlier experimental journal did not record which restriction it owned. Never guess.
        val legacy = prefs.getStringSet("packages", emptySet()).orEmpty().toSet()
        val results = linkedMapOf<String, String>()
        for (pkg in (blocks + hides + legacy + desired.keys).filter { onlyPackages == null || it in onlyPackages }.sorted()) {
            val result = runCatching {
                check(pkg !in legacy) { "legacy journal does not identify the restriction" }
                val mode = desired[pkg]
                if (mode != null && mode !in setOf("block", "hide")) ConfigOutcome.UNSUPPORTED
                else reconcile(
                    pkg, mode, additionallyProtected,
                    prefs.getStringSet("blocks", emptySet()).orEmpty().toMutableSet(),
                    prefs.getStringSet("hides", emptySet()).orEmpty().toMutableSet(),
                )
            }
                .getOrElse {
                    Log.w("AppRestrictions", "Failed to reconcile $pkg", it)
                    ConfigOutcome.failed(it.message ?: it.javaClass.simpleName)
                }
            results["appRestrictions.$pkg"] = result
        }
        return results
    }

    private fun save(blocks: Set<String>, hides: Set<String>) {
        check(prefs.edit().putStringSet("blocks", blocks.toSet()).putStringSet("hides", hides.toSet()).commit()) {
            "Could not save app restriction journal"
        }
    }

    private fun reconcile(pkg: String, mode: String?, additionallyProtected: Set<String>, blocks: MutableSet<String>, hides: MutableSet<String>): String {
        val dpm = handle.dpm
        val admin = handle.admin
        check(dpm.isDeviceOwnerApp(context.packageName)) { "Device Owner required" }
        val protected = pkg in additionallyProtected || mode != null && (protectedPackage?.invoke(pkg) ?: protected(pkg))
        val wanted = if (protected) null else mode
        // Keep journaled releases and protected packages on the existing fail-safe path.
        return if (wanted != null && !installed(pkg)) ConfigOutcome.deferred("Not installed")
        else reconcileInstalled(pkg, mode, wanted, blocks, hides)
    }

    private fun reconcileInstalled(
        pkg: String,
        mode: String?,
        wanted: String?,
        blocks: MutableSet<String>,
        hides: MutableSet<String>,
    ): String {
        val dpm = handle.dpm
        val admin = handle.admin
        val wasBlocked = pkg in blocks && dpm.isPackageSuspended(admin, pkg)
        val wasHidden = pkg in hides && dpm.isApplicationHidden(admin, pkg)
        if (pkg in hides && wanted != "hide") {
            dpm.setApplicationHidden(admin, pkg, false)
            check(!dpm.isApplicationHidden(admin, pkg)) { "could not unhide" }
            if (wasHidden) events?.record(EventType.APP_UNHIDDEN, pkg)
            hides.remove(pkg)
            save(blocks, hides)
        }
        if (pkg in blocks && wanted != "block") {
            check(dpm.setPackagesSuspended(admin, arrayOf(pkg), false).isEmpty()) { "could not unblock" }
            check(!dpm.isPackageSuspended(admin, pkg)) { "unblock not applied" }
            if (wasBlocked) events?.record(EventType.APP_UNBLOCKED, pkg)
            blocks.remove(pkg)
            save(blocks, hides)
        }
        if (wanted == null && mode != null) return ConfigOutcome.failed("protected application; restriction released")
        when (wanted) {
            "block" -> {
                if (pkg !in blocks) {
                    check(!dpm.isPackageSuspended(admin, pkg)) { "already blocked outside MDMesh" }
                    blocks.add(pkg)
                    save(blocks, hides)
                }
                check(dpm.setPackagesSuspended(admin, arrayOf(pkg), true).isEmpty()) { "could not block" }
                check(dpm.isPackageSuspended(admin, pkg)) { "block not applied" }
                if (!wasBlocked) events?.record(EventType.APP_BLOCKED, pkg)
            }
            "hide" -> {
                if (pkg !in hides) {
                    check(!dpm.isApplicationHidden(admin, pkg)) { "already hidden outside MDMesh" }
                    hides.add(pkg)
                    save(blocks, hides)
                }
                dpm.setApplicationHidden(admin, pkg, true)
                check(dpm.isApplicationHidden(admin, pkg)) { "hide not applied" }
                if (!wasHidden) events?.record(EventType.APP_HIDDEN, pkg)
            }
        }
        return ConfigOutcome.APPLIED
    }

    private fun installed(pkg: String): Boolean = try {
        @Suppress("DEPRECATION")
        context.packageManager.getApplicationInfo(pkg, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        try {
            @Suppress("DEPRECATION")
            val info = context.packageManager.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES)
            info.flags and ApplicationInfo.FLAG_INSTALLED != 0
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun protected(pkg: String): Boolean {
        val pm = context.packageManager
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launchers = pm.queryIntentActivities(home, 0).mapNotNull { it.activityInfo?.packageName }
        val ime = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')
        val dialer = context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        val sms = Telephony.Sms.getDefaultSmsPackage(context)
        val settings = pm.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)?.activityInfo?.packageName
        val accessibility = context.getSystemService(AccessibilityManager::class.java)
            ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .orEmpty().mapNotNull { it.resolveInfo?.serviceInfo?.packageName }
        val persistent = runCatching { pm.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_PERSISTENT != 0 }
            .getOrDefault(false)
        val admins = handle.dpm.activeAdmins.orEmpty().map { it.packageName }
        return pkg == context.packageName || pkg in launchers || pkg == ime || pkg == dialer || pkg == sms ||
            pkg == settings || pkg in accessibility || persistent || pkg in admins || pkg in SYSTEM_PACKAGES
    }

    companion object {
        private val SYSTEM_PACKAGES = setOf(
            "android", "com.android.systemui", "com.android.settings", "com.android.phone",
            "com.android.providers.settings", "com.android.permissioncontroller",
            "com.google.android.permissioncontroller", "com.android.packageinstaller",
            "com.google.android.gms", "com.android.networkstack", "com.google.android.networkstack",
        )
    }
}
