package com.mdmesh.core.support

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RustDeskManagement @Inject constructor(@ApplicationContext private val context: Context) {
    /** Returns only the normalized password state; older providers are reported as unknown. */
    fun permanentPasswordState(): String {
        if (!supported()) return "unknown"
        return try {
            val result = context.contentResolver.call(Uri.parse(URI), "getPermanentPasswordState", null, null)
            when (result?.getString("state")) {
                "set" -> "set"
                "not_set" -> "not_set"
                else -> "unknown"
            }
        } catch (_: RuntimeException) {
            "unknown"
        }
    }

    fun supported(): Boolean = runCatching {
        context.packageName == "com.mdmesh.agent" &&
            context.packageManager.getPackageInfo(PACKAGE, 0).versionCode >= MIN_VERSION &&
            context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    @Suppress("ReturnCount") // Validate the privileged call with explicit fail-closed guards.
    fun apply(delivery: SupportDelivery): String {
        if (!supported()) return "unsupported"
        val extras = when (delivery.action) {
            "set" -> {
                val password = delivery.password ?: return "unsupported"
                if (password.length !in MIN_PASSWORD_UNITS..MAX_PASSWORD_UNITS) return "unsupported"
                Bundle().apply { putString("password", password) }
            }
            "clear" -> if (delivery.password == null) null else return "unsupported"
            else -> return "unsupported"
        }
        return try {
            val method = if (delivery.action == "set") "setPermanentPassword" else "clearPermanentPassword"
            val result = context.contentResolver.call(Uri.parse(URI), method, null, extras)
            if (result?.get("applied") == true) "applied" else "retry"
        } catch (_: SecurityException) {
            "unsupported"
        } catch (_: RuntimeException) {
            "retry" // Never propagate provider diagnostics: they may contain the secret.
        } finally { extras?.clear() }
    }

    companion object {
        const val PACKAGE = "com.digiparts.rustdesk"
        const val PERMISSION = "$PACKAGE.permission.MANAGE_REMOTE_SUPPORT"
        const val URI = "content://com.digiparts.rustdesk.management"
        private const val MIN_VERSION = 155003
        private const val MIN_PASSWORD_UNITS = 8
        private const val MAX_PASSWORD_UNITS = 256
        fun supportIntent(): Intent = Intent().setComponent(
            ComponentName(PACKAGE, "com.carriez.flutter_hbb.ManagedSupportActivity")
        )
    }
}
