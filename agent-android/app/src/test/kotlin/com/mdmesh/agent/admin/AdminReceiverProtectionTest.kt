package com.mdmesh.agent.admin

import org.junit.Assert.assertEquals
import org.junit.Test
import android.app.Application
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implements
import org.robolectric.annotation.Implementation
import org.robolectric.shadows.ShadowDevicePolicyManager

class AdminReceiverProtectionTest {
    @Test fun `protecting agent preserves other protected packages and is idempotent`() {
        val existing = listOf("com.example.other", "com.mdmesh.dndhelper")
        val once = withAgentProtected(existing, "com.mdmesh.agent")
        assertEquals(existing + "com.mdmesh.agent", once)
        assertEquals(once, withAgentProtected(once, "com.mdmesh.agent"))
    }
    @Test fun `helper protection preserves other packages when enabled and released`() {
        val existing = listOf("com.example.other", "com.mdmesh.agent")
        val protected = helperProtectedPackages(existing, true)
        assertEquals(existing + HelperProtection.PACKAGE, protected)
        assertEquals(protected, helperProtectedPackages(protected, true))
        assertEquals(existing, helperProtectedPackages(protected, false))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [UserControlShadow::class])
class HelperProtectionTest {
    @Test fun `restore without policy does not enable helper protection`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        context.getSharedPreferences("helper_protection", 0).edit().clear().commit()
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val admin = AdminReceiver.componentName(context)
        shadowOf(dpm).setDeviceOwner(admin)
        HelperProtection.restore(context)
        assertFalse(dpm.isUninstallBlocked(admin, HelperProtection.PACKAGE))
        assertFalse(HelperProtection.PACKAGE in dpm.getUserControlDisabledPackages(admin))
    }

    @Test fun `enabled protection preserves other packages and can be released`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        context.getSharedPreferences("helper_protection", 0).edit().clear().commit()
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val admin = AdminReceiver.componentName(context)
        shadowOf(dpm).setDeviceOwner(admin)
        dpm.setUserControlDisabledPackages(admin, listOf("com.example.other"))
        HelperProtection.set(context, true)
        assertTrue(dpm.isUninstallBlocked(admin, HelperProtection.PACKAGE))
        assertTrue(HelperProtection.PACKAGE in dpm.getUserControlDisabledPackages(admin))
        HelperProtection.set(context, false)
        assertFalse(dpm.isUninstallBlocked(admin, HelperProtection.PACKAGE))
        assertTrue("com.example.other" in dpm.getUserControlDisabledPackages(admin))
    }
}

@Implements(DevicePolicyManager::class)
class UserControlShadow : ShadowDevicePolicyManager() {
    private var packages = emptyList<String>()
    @Implementation fun setUserControlDisabledPackages(admin: ComponentName, value: List<String>) { packages = value.toList() }
    @Implementation fun getUserControlDisabledPackages(admin: ComponentName): List<String> = packages
}
