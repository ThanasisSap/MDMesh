package com.mdmesh.agent.dnd

import android.content.Context
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Bundle
import com.mdmesh.agent.admin.HelperProtection
import com.mdmesh.core.install.InstallManager
import com.mdmesh.core.install.InstallOutcome
import com.mdmesh.core.install.InstallRequest
import com.mdmesh.proto.DndHelperStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Local input for the future configuration adapter. Only approved policies may be passed to [approve]. */
data class HelperPolicy(val mode: Mode, val url: String? = null, val versionCode: Long? = null, val sha256: String? = null) {
    enum class Mode { ENABLED, DISABLED, REMOVED }

    fun validate() {
        if (mode != Mode.ENABLED) return
        require(url != null && (url.startsWith("https://") || url.startsWith("http://"))) { "APK URL required" }
        require(versionCode != null && versionCode > 0) { "APK version code required" }
        require(sha256 != null && Regex("^[0-9a-fA-F]{64}$").matches(sha256)) { "APK SHA-256 required" }
    }

    internal fun encode(): String = JSONObject().put("mode", mode.name).put("url", url)
        .put("version", versionCode).put("sha256", sha256).toString()

    companion object {
        internal fun decode(value: String): HelperPolicy {
            val json = JSONObject(value)
            return HelperPolicy(Mode.valueOf(json.getString("mode")), json.optString("url").ifEmpty { null },
                if (json.has("version") && !json.isNull("version")) json.getLong("version") else null,
                json.optString("sha256").ifEmpty { null }).also { it.validate() }
        }
    }
}

data class HelperReconcileResult(val state: String, val status: Bundle? = null, val error: String? = null)

/** Serializes policy changes and reconciliation, including installs and removals. */
@Singleton
class HelperReconciler internal constructor(context: Context, private val platform: HelperPlatform) {
    @Inject constructor(@ApplicationContext context: Context, installer: InstallManager) :
        this(context, AndroidHelperPlatform(context, installer))

    private val mutex = Mutex()
    private val prefs = context.getSharedPreferences("dnd_helper_policy", Context.MODE_PRIVATE)

    fun policyEnabled(): Boolean = prefs.getString("policy", null)?.let {
        runCatching { HelperPolicy.decode(it).mode == HelperPolicy.Mode.ENABLED }.getOrDefault(false)
    } ?: false

    /** Atomically save an approved policy before applying it. Identical policies do not reset the retry budget. */
    suspend fun approve(policy: HelperPolicy): HelperReconcileResult = mutex.withLock {
        policy.validate()
        val encoded = policy.encode()
        if (prefs.getString("policy", null) != encoded) {
            check(prefs.edit().putString("policy", encoded).putInt("attempts", 0)
                .remove("next_retry_at").remove("permanent_error").commit())
        }
        remember(reconcileLocked(policy, false))
    }

    /** Reapply the last approved policy after process restart or reboot. */
    suspend fun reconcile(networkRestored: Boolean = false): HelperReconcileResult = mutex.withLock {
        val encoded = prefs.getString("policy", null) ?: return@withLock HelperReconcileResult("unconfigured")
        val policy = runCatching { HelperPolicy.decode(encoded) }.getOrElse {
            return@withLock HelperReconcileResult("error", error = "stored helper policy is invalid")
        }
        remember(reconcileLocked(policy, networkRestored))
    }

    private fun remember(result: HelperReconcileResult): HelperReconcileResult {
        prefs.edit().putString("last_state", result.state).putString("last_error", result.error).apply()
        return result
    }

    /** Read actual package and service state without installing or changing the policy. */
    suspend fun inspect(): DndHelperStatus = mutex.withLock {
        val version = platform.installedVersion() ?: return@withLock DndHelperStatus(
            if (prefs.getString("last_state", null) == "error") "error" else "not_installed",
            error = prefs.getString("last_error", null),
        )
        if (!platform.sameSigner()) return@withLock DndHelperStatus("error", versionCode = version,
            error = "installed Helper signing certificate mismatch")
        try {
            val status = platform.command(HelperClient.Command.GET_STATUS)
            val access = status.getBoolean("policy_access")
            val enabled = status.getBoolean("enabled")
            val running = status.getBoolean("service_running")
            val filter = if (status.containsKey("interruption_filter")) status.getInt("interruption_filter") else null
            val error = helperReportedError(status.getString("error"), access) ?: prefs.getString("last_error", null)
            val state = when {
                enabled && !access -> "access_required"
                error != null -> "error"
                enabled && (!running || filter != NotificationManager.INTERRUPTION_FILTER_ALL) -> "starting"
                enabled -> "enabled"
                else -> "disabled"
            }
            DndHelperStatus(state, status.getString("version"), version, access, running, enabled, error, filter)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DndHelperStatus("error", versionCode = version, error = e.message ?: e.javaClass.simpleName)
        }
    }

    private suspend fun reconcileLocked(policy: HelperPolicy, networkRestored: Boolean): HelperReconcileResult {
        try {
            val installedVersion = platform.installedVersion()
            val installed = installedVersion != null
            if (installed && !platform.sameSigner()) {
                val mismatch = "installed Helper signing certificate mismatch"
                val releaseError = if (policy.mode == HelperPolicy.Mode.DISABLED) {
                    runCatching { platform.protect(false) }.exceptionOrNull()?.message
                } else null
                return HelperReconcileResult("error", error = if (releaseError == null) mismatch else "$mismatch; $releaseError")
            }
            if (policy.mode == HelperPolicy.Mode.REMOVED) {
                if (!installed) return HelperReconcileResult("removed")
                platform.command(HelperClient.Command.DISABLE)
                var removed = false
                try {
                    platform.protect(false)
                    return when (val result = platform.uninstall()) {
                        is InstallOutcome.Failure -> HelperReconcileResult("error", error = result.reason)
                        else -> {
                            removed = true
                            HelperReconcileResult("removed")
                        }
                    }
                } finally {
                    if (!removed) platform.protect(true)
                }
            }

            // Turning the policy off must not depend on an APK download or an available library entry.
            if (policy.mode == HelperPolicy.Mode.DISABLED) {
                if (!installed) {
                    platform.protect(false)
                    return HelperReconcileResult("disabled")
                }
                platform.command(HelperClient.Command.DISABLE)
                val status = platform.command(HelperClient.Command.GET_STATUS)
                if (status.getBoolean("enabled")) return HelperReconcileResult("error", status, "Helper policy not applied")
                platform.protect(false)
                return HelperReconcileResult("disabled", status)
            }

            // InstallManager checks its version gate before download. Count only operations that could download.
            // An already installed trusted Helper remains protected while an upgrade is waiting for network.
            if (installed) {
                platform.protect(true)
                // Keep the trusted installed Helper running even while an upgrade waits for connectivity.
                try {
                    val current = platform.command(HelperClient.Command.GET_STATUS)
                    if (!current.getBoolean("enabled") || !current.getBoolean("service_running")) {
                        platform.command(HelperClient.Command.ENABLE)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // An update may replace an older Helper that cannot answer this command.
                }
            }
            val needsInstall = com.mdmesh.core.install.VersionPolicy.shouldInstall(installedVersion, policy.versionCode)
            if (needsInstall == com.mdmesh.core.install.VersionPolicy.Decision.Install) {
                prefs.getString("permanent_error", null)?.let { return HelperReconcileResult("error", error = it) }
                if (!networkRestored && System.currentTimeMillis() < prefs.getLong("next_retry_at", 0)) {
                    return HelperReconcileResult("error", error = prefs.getString("last_error", null) ?: "Helper install retry pending")
                }
            }
            val outcome = platform.install(policy)
            if (outcome is InstallOutcome.Failure) {
                if (needsInstall == com.mdmesh.core.install.VersionPolicy.Decision.Install) {
                    val edit = prefs.edit()
                    if (permanentHelperInstallFailure(outcome.reason)) edit.putString("permanent_error", outcome.reason)
                    else {
                        val attempts = (prefs.getInt("attempts", 0) + 1).coerceAtMost(7)
                        edit.putInt("attempts", attempts).putLong("next_retry_at", System.currentTimeMillis() + helperRetryDelay(attempts))
                    }
                    check(edit.commit())
                }
                return HelperReconcileResult("error", error = outcome.reason)
            }
            prefs.edit().putInt("attempts", 0).remove("next_retry_at").remove("permanent_error").commit()
            if (platform.installedVersion() == null || !platform.sameSigner()) {
                return HelperReconcileResult("error", error = "installed Helper signing certificate mismatch or package missing")
            }
            platform.protect(true)
            val before = platform.command(HelperClient.Command.GET_STATUS)
            val enabled = policy.mode == HelperPolicy.Mode.ENABLED
            if (before.getBoolean("enabled") != enabled || enabled && !before.getBoolean("service_running")) {
                platform.command(if (enabled) HelperClient.Command.ENABLE else HelperClient.Command.DISABLE)
            }
            val status = platform.command(HelperClient.Command.GET_STATUS)
            if (enabled && !status.getBoolean("policy_access")) return HelperReconcileResult("access_required", status)
            val error = helperReportedError(status.getString("error"), status.getBoolean("policy_access"))
            if (enabled && error != null) return HelperReconcileResult("error", status, error)
            if (status.getBoolean("enabled") != enabled) return HelperReconcileResult("error", status, "Helper policy not applied")
            if (enabled && (!status.getBoolean("service_running") || !status.containsKey("interruption_filter") ||
                    status.getInt("interruption_filter") != NotificationManager.INTERRUPTION_FILTER_ALL)) {
                return HelperReconcileResult("starting", status)
            }
            return HelperReconcileResult(if (enabled) "enabled" else "disabled", status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return HelperReconcileResult("error", error = e.message ?: e.javaClass.simpleName)
        }
    }

}

internal fun helperRetryDelay(attempts: Int): Long = 30_000L shl (attempts - 1).coerceIn(0, 6)

internal fun helperReportedError(error: String?, access: Boolean): String? =
    error?.takeUnless { access && it.startsWith("Notification Policy Access missing") }

internal fun permanentHelperInstallFailure(reason: String): Boolean = listOf(
    "checksum mismatch", "signing certificate mismatch", "APK package name mismatch",
    "APK version code mismatch", "invalid APK archive", "strict APK verification", "refused: no sha256",
    "refused: malformed sha256", "downgrade",
).any { reason.contains(it, ignoreCase = true) }

/** Platform boundary keeps the state machine testable without replacing Android's installer. */
internal interface HelperPlatform {
    fun installedVersion(): Long?
    fun sameSigner(): Boolean
    fun protect(enabled: Boolean)
    suspend fun install(policy: HelperPolicy): InstallOutcome
    suspend fun uninstall(): InstallOutcome
    suspend fun command(command: HelperClient.Command): Bundle
}

private class AndroidHelperPlatform(private val context: Context, private val installer: InstallManager) : HelperPlatform {
    override fun sameSigner(): Boolean = context.packageManager.checkSignatures(context.packageName,
        HelperProtection.PACKAGE) == PackageManager.SIGNATURE_MATCH

    override fun protect(enabled: Boolean) = HelperProtection.set(context, enabled)

    override suspend fun install(policy: HelperPolicy): InstallOutcome = installer.install(
        InstallRequest(url = policy.url, packageName = HelperProtection.PACKAGE, versionCode = policy.versionCode,
            sha256 = policy.sha256, sameSignerAs = context.packageName),
    )

    override suspend fun uninstall(): InstallOutcome = installer.uninstall(HelperProtection.PACKAGE)

    @Suppress("DEPRECATION")
    override fun installedVersion(): Long? = try {
        val info = context.packageManager.getPackageInfo(HelperProtection.PACKAGE, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    } catch (_: PackageManager.NameNotFoundException) { null }

    override suspend fun command(command: HelperClient.Command): Bundle = withTimeoutOrNull(15_000) {
        suspendCancellableCoroutine { continuation ->
            HelperClient.send(context, command) { result ->
                if (continuation.isActive) continuation.resume(result)
            }
        }.getOrThrow()
    } ?: error("Helper command timed out")

}
