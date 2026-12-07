package com.mdmesh.agent.dnd

import android.content.Context
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import com.mdmesh.core.install.InstallOutcome
import com.mdmesh.core.install.VersionPolicy
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HelperReconcilerTest {
    private lateinit var context: Context
    private lateinit var fake: FakePlatform
    private val policy = HelperPolicy(HelperPolicy.Mode.ENABLED, "https://example.test/a.apk", 3, "a".repeat(64))

    @Before fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("dnd_helper_policy", Context.MODE_PRIVATE).edit().clear().commit()
        fake = FakePlatform()
    }

    @Test fun `installs once, restores offline policy and reports access required`() = runTest {
        val reconciler = HelperReconciler(context, fake)
        fake.access = false
        assertEquals("access_required", reconciler.approve(policy).state)
        assertEquals("access_required", HelperReconciler(context, fake).reconcile().state)
        assertEquals(1, fake.downloads)
        assertTrue(fake.protected)
        assertTrue(fake.enabled)
        fake.access = true
        assertEquals("enabled", reconciler.reconcile().state)
    }

    @Test fun `different signer never installs or removes`() = runTest {
        fake.version = 2
        fake.sameSigner = false
        val reconciler = HelperReconciler(context, fake)
        assertEquals("error", reconciler.approve(policy).state)
        assertEquals("error", reconciler.approve(HelperPolicy(HelperPolicy.Mode.REMOVED)).state)
        assertEquals(0, fake.downloads)
        assertEquals(0, fake.removals)
    }

    @Test fun `a newer installed version is never downgraded`() = runTest {
        fake.version = 4
        val result = HelperReconciler(context, fake).approve(policy)
        assertEquals("error", result.state)
        assertEquals(0, fake.downloads)
        assertEquals(0, fake.removals)
    }

    @Test fun `failed downloads back off and recover when network returns`() = runTest {
        fake.failInstall = true
        val reconciler = HelperReconciler(context, fake)
        assertEquals("error", reconciler.approve(policy).state)
        repeat(3) { assertEquals("error", reconciler.approve(policy).state) }
        assertEquals("error", HelperReconciler(context, fake).reconcile().state)
        assertEquals(1, fake.downloads)
        repeat(3) { reconciler.reconcile(networkRestored = true) }
        fake.failInstall = false
        assertEquals("enabled", reconciler.reconcile(networkRestored = true).state)
        assertEquals(5, fake.downloads)
        assertEquals(30_000L, helperRetryDelay(1))
        assertEquals(1_920_000L, helperRetryDelay(100))
    }

    @Test fun `permanent verification failure is not retried on network restoration`() = runTest {
        fake.failInstall = true
        fake.failureReason = "APK signing certificate mismatch"
        val reconciler = HelperReconciler(context, fake)
        assertEquals("error", reconciler.approve(policy).state)
        repeat(3) { assertEquals("error", reconciler.reconcile(networkRestored = true).state) }
        assertEquals(1, fake.downloads)
    }

    @Test fun `installed helper stays protected while update download fails`() = runTest {
        fake.version = 2
        fake.failInstall = true
        assertEquals("error", HelperReconciler(context, fake).approve(policy).state)
        assertTrue(fake.protected)
        assertTrue(fake.enabled)
    }

    @Test fun `admin disable releases protection for mismatched signer without sending commands`() = runTest {
        fake.version = 2
        fake.sameSigner = false
        fake.protected = true
        val result = HelperReconciler(context, fake).approve(HelperPolicy(HelperPolicy.Mode.DISABLED))
        assertEquals("error", result.state)
        assertTrue(result.error!!.contains("signing certificate mismatch"))
        assertFalse(fake.protected)
        assertEquals(0, fake.commands)
        assertEquals(0, fake.removals)
    }

    @Test fun `removal failure restores protection and disabled policy stops helper`() = runTest {
        val reconciler = HelperReconciler(context, fake)
        reconciler.approve(policy)
        assertEquals("disabled", reconciler.approve(policy.copy(mode = HelperPolicy.Mode.DISABLED)).state)
        assertFalse(fake.enabled)
        fake.failRemoval = true
        assertEquals("error", reconciler.approve(HelperPolicy(HelperPolicy.Mode.REMOVED)).state)
        assertTrue(fake.protected)
        fake.failRemoval = false
        assertEquals("removed", reconciler.reconcile().state)
        assertNull(fake.version)
    }

    @Test fun `concurrent approvals serialize downloads`() = runTest {
        val reconciler = HelperReconciler(context, fake)
        val one = async { reconciler.approve(policy) }
        val two = async { reconciler.approve(policy) }
        one.await(); two.await()
        assertEquals(1, fake.downloads)
    }

    @Test fun `disabled policy needs no APK and never installs`() = runTest {
        val reconciler = HelperReconciler(context, fake)
        assertEquals("disabled", reconciler.approve(HelperPolicy(HelperPolicy.Mode.DISABLED)).state)
        assertEquals(0, fake.downloads)
        reconciler.approve(policy)
        assertEquals("disabled", reconciler.approve(HelperPolicy(HelperPolicy.Mode.DISABLED)).state)
        assertFalse(fake.enabled)
        assertEquals(1, fake.downloads)
    }

    @Test fun `inspection reports actual Helper access and service status`() = runTest {
        fake.version = 3
        fake.enabled = true
        fake.access = false
        fake.helperError = "Notification Policy Access missing"
        val status = HelperReconciler(context, fake).inspect()
        assertEquals("access_required", status.state)
        assertEquals(3L, status.versionCode)
        assertEquals(false, status.policyAccess)
        assertEquals(true, status.serviceRunning)
        fake.access = true
        assertEquals("enabled", HelperReconciler(context, fake).inspect().state)
    }

    @Test fun `enabled helper remains deferred while DND is still active`() = runTest {
        fake.filter = android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
        val reconciler = HelperReconciler(context, fake)
        assertEquals("starting", reconciler.approve(policy).state)
        assertEquals("starting", reconciler.inspect().state)
        fake.filter = android.app.NotificationManager.INTERRUPTION_FILTER_ALL
        assertEquals("enabled", reconciler.reconcile().state)
    }

    private class FakePlatform : HelperPlatform {
        var version: Long? = null
        var sameSigner = true
        var protected = false
        var enabled = false
        var access = true
        var filter = android.app.NotificationManager.INTERRUPTION_FILTER_ALL
        var helperError: String? = null
        var downloads = 0
        var removals = 0
        var failInstall = false
        var failureReason = "download failed"
        var commands = 0
        var failRemoval = false
        override fun installedVersion() = version
        override fun sameSigner() = sameSigner
        override fun protect(enabled: Boolean) { protected = enabled }
        override suspend fun install(policy: HelperPolicy): InstallOutcome =
            when (VersionPolicy.shouldInstall(version, policy.versionCode)) {
                VersionPolicy.Decision.Install -> {
                    downloads++
                    delay(1)
                    if (failInstall) InstallOutcome.Failure(null, failureReason)
                    else { version = policy.versionCode; InstallOutcome.Success }
                }
                VersionPolicy.Decision.DowngradeBlocked -> InstallOutcome.Failure(null, "downgrade blocked")
                is VersionPolicy.Decision.Skip -> InstallOutcome.Skipped("already installed")
            }
        override suspend fun uninstall(): InstallOutcome {
            removals++
            if (failRemoval) return InstallOutcome.Failure(null, "uninstall failed")
            version = null
            return InstallOutcome.Success
        }
        override suspend fun command(command: HelperClient.Command): Bundle {
            commands++
            if (command == HelperClient.Command.ENABLE) enabled = true
            if (command == HelperClient.Command.DISABLE) enabled = false
            return Bundle().apply {
                putBoolean("enabled", enabled)
                putBoolean("service_running", enabled)
                putBoolean("policy_access", access)
                putInt("interruption_filter", filter)
                putString("error", helperError)
            }
        }
    }
}
