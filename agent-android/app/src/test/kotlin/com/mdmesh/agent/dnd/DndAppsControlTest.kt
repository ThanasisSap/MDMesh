package com.mdmesh.agent.dnd

import android.app.Application
import android.app.admin.DevicePolicyManager
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import com.mdmesh.agent.admin.AdminReceiver
import com.mdmesh.agent.stress.AdminRestrictionsShadow
import com.mdmesh.core.kiosk.KioskGuard
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, shadows = [AdminRestrictionsShadow::class])
class DndAppsControlTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val dpm = app.getSystemService(DevicePolicyManager::class.java)
    private val admin = AdminReceiver.componentName(app)
    private val key = UserManager.DISALLOW_APPS_CONTROL
    private var kiosk = false
    private val policy by lazy { DndAppsControl(app, KioskGuard.none()) { kiosk } }
    private fun restricted() = dpm.getUserRestrictions(admin).getBoolean(key)

    @Before fun setup() {
        shadowOf(dpm).setDeviceOwner(admin)
        app.getSharedPreferences("dnd_apps_control", 0).edit().clear().commit()
        app.getSharedPreferences("apps_control_test", 0).edit().clear().commit()
    }

    @Test fun `on reasserts and off releases its own restriction`() {
        policy.apply(true)
        assertTrue(restricted())
        dpm.clearUserRestriction(admin, key)
        policy.apply(true)
        assertTrue(restricted())
        policy.apply(false)
        assertFalse(restricted())
    }

    @Test fun `off retains kiosk restriction`() {
        policy.apply(true)
        kiosk = true
        policy.apply(false)
        assertTrue(restricted())
        assertFalse(DndAppsControl.held(app))
    }

    @Test fun `preexisting restriction is preserved outside kiosk`() {
        dpm.addUserRestriction(admin, key)
        policy.apply(true)
        policy.apply(false)
        assertTrue(restricted())
        assertTrue(DndAppsControl.held(app))
    }

    @Test fun `temporary test marker is migrated and can be disabled`() {
        app.getSharedPreferences("apps_control_test", 0).edit().putBoolean("held", true).commit()
        dpm.addUserRestriction(admin, key)
        policy.apply(true)
        assertFalse(app.getSharedPreferences("apps_control_test", 0).getBoolean("held", false))
        policy.apply(false)
        assertFalse(restricted())
    }
}
