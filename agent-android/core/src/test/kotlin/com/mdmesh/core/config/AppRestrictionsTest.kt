package com.mdmesh.core.config

import android.app.Application
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import com.mdmesh.policy.wifi.DpmHandle
import com.mdmesh.core.telemetry.EventSink
import com.mdmesh.proto.TelemetryEventDto
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppRestrictionsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val admin = ComponentName(context, "AdminReceiver")
    private val handle = DpmHandle(dpm, admin, context.getSystemService(android.os.UserManager::class.java))
    private val restrictions = AppRestrictions(context, handle)

    @Before fun setup() {
        context.getSharedPreferences("mdm_app_restrictions", 0).edit().clear().commit()
        shadowOf(dpm).setDeviceOwner(admin)
    }

    @Test fun `restriction action events report only confirmed state transitions`() {
        val pkg = "com.google.android.youtube"
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        })
        val recorded = mutableListOf<String>()
        val sink = object : EventSink {
            override fun record(type: String, detail: String?) { recorded += "$type:$detail" }
            override fun drain(max: Int) = emptyList<TelemetryEventDto>()
            override fun restore(events: List<TelemetryEventDto>) = Unit
        }
        val controller = AppRestrictions(context, handle, events = sink)
        controller.apply(mapOf(pkg to "block"))
        controller.apply(mapOf(pkg to "block"))
        controller.apply(mapOf(pkg to "hide"))
        controller.apply(emptyMap())
        assertEquals(listOf(
            "app.blocked:$pkg", "app.unblocked:$pkg", "app.hidden:$pkg", "app.unhidden:$pkg",
        ), recorded)
    }

    @Test fun `agent and system UI cannot be restricted`() {
        val result = restrictions.apply(mapOf(context.packageName to "hide", "com.android.systemui" to "block"))
        assertTrue(result.getValue("appRestrictions.${context.packageName}").startsWith("failed"))
        assertTrue(result.getValue("appRestrictions.com.android.systemui").startsWith("failed"))
        val journal = context.getSharedPreferences("mdm_app_restrictions", 0)
        assertTrue(journal.getStringSet("packages", emptySet())!!.isEmpty())
    }

    @Test fun `hide is reported and released after recreating controller`() {
        val pkg = "com.google.android.youtube"
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        })
        val first = restrictions.apply(mapOf(pkg to "hide"))
        assertEquals("applied", first["appRestrictions.$pkg"])
        val restored = AppRestrictions(context, handle)
        assertEquals("applied", restored.apply(emptyMap())["appRestrictions.$pkg"])
    }

    @Test fun `missing packages are deferred until installed for block and hide`() {
        for ((pkg, mode) in listOf("com.example.missingblock" to "block", "com.example.missinghide" to "hide")) {
            assertEquals("deferred: Not installed", restrictions.apply(mapOf(pkg to mode))["appRestrictions.$pkg"])
            shadowOf(context.packageManager).installPackage(PackageInfo().apply {
                packageName = pkg
                applicationInfo = ApplicationInfo().apply { packageName = pkg }
            })
            assertEquals("applied", restrictions.apply(mapOf(pkg to mode))["appRestrictions.$pkg"])
        }
    }

    @Test fun `block can be changed to hide and then released`() {
        val pkg = "com.google.android.youtube"
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        })
        assertEquals("applied", restrictions.apply(mapOf(pkg to "block"))["appRestrictions.$pkg"])
        assertEquals("applied", restrictions.apply(mapOf(pkg to "hide"))["appRestrictions.$pkg"])
        assertEquals("applied", restrictions.apply(mapOf(pkg to "block"))["appRestrictions.$pkg"])
        assertEquals("applied", restrictions.apply(emptyMap())["appRestrictions.$pkg"])
    }

    @Test fun `a newly protected package is released and reported`() {
        val pkg = "com.google.android.youtube"
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        })
        var protected = false
        val control = AppRestrictions(context, handle) { protected }
        assertEquals("applied", control.apply(mapOf(pkg to "block"))["appRestrictions.$pkg"])
        protected = true
        assertTrue(control.apply(mapOf(pkg to "block")).getValue("appRestrictions.$pkg").startsWith("failed"))
        assertFalse(dpm.isPackageSuspended(admin, pkg))
        val journal = context.getSharedPreferences("mdm_app_restrictions", 0)
        assertFalse(journal.getStringSet("blocks", emptySet())!!.contains(pkg))
    }

    @Test fun `protecting helper releases its existing block without changing other packages`() {
        val helper = "com.mdmesh.dndhelper"
        val other = "com.example.other"
        for (pkg in listOf(helper, other)) shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        })
        restrictions.apply(mapOf(helper to "block", other to "block"))
        val result = restrictions.apply(mapOf(helper to "block", other to "block"), setOf(helper))
        assertTrue(result.getValue("appRestrictions.$helper").startsWith("failed"))
        assertFalse(dpm.isPackageSuspended(admin, helper))
        assertTrue(dpm.isPackageSuspended(admin, other))
    }

    @Test fun `protecting helper releases its existing hide`() {
        val helper = "com.mdmesh.dndhelper"
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = helper
            applicationInfo = ApplicationInfo().apply { packageName = helper }
        })
        restrictions.apply(mapOf(helper to "hide"))
        restrictions.apply(mapOf(helper to "hide"), setOf(helper))
        assertFalse(dpm.isApplicationHidden(admin, helper))
    }

    @Test fun `helper-only release leaves unrelated journaled policies alone`() {
        val helper = "com.mdmesh.dndhelper"
        val other = "com.example.other"
        for (pkg in listOf(helper, other)) shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        })
        restrictions.apply(mapOf(helper to "hide", other to "block"))
        restrictions.apply(emptyMap(), setOf(helper), setOf(helper))
        assertFalse(dpm.isApplicationHidden(admin, helper))
        assertTrue(dpm.isPackageSuspended(admin, other))
    }

    @Test fun `an externally hidden package is not released by a block policy`() {
        val pkg = "com.google.android.youtube"
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        })
        dpm.setApplicationHidden(admin, pkg, true)
        restrictions.apply(mapOf(pkg to "block"))
        restrictions.apply(emptyMap())
        assertTrue(dpm.isApplicationHidden(admin, pkg))
    }

    @Test fun `ambiguous legacy journal is retained without guessing`() {
        val pkg = "com.google.android.youtube"
        val prefs = context.getSharedPreferences("mdm_app_restrictions", 0)
        prefs.edit().putStringSet("packages", setOf(pkg)).commit()
        assertTrue(restrictions.apply(emptyMap()).getValue("appRestrictions.$pkg").startsWith("failed"))
        assertTrue(prefs.getStringSet("packages", emptySet())!!.contains(pkg))
    }

    @Test fun `failed release retains journal across controller recreation`() {
        val pkg = "com.example.missing"
        val prefs = context.getSharedPreferences("mdm_app_restrictions", 0)
        prefs.edit().putStringSet("blocks", setOf(pkg)).commit()
        val result = restrictions.apply(emptyMap())
        assertTrue(result.getValue("appRestrictions.$pkg").startsWith("failed"))
        assertTrue(prefs.getStringSet("blocks", emptySet())!!.contains(pkg))
        val restored = AppRestrictions(context, handle)
        assertTrue(restored.apply(emptyMap()).getValue("appRestrictions.$pkg").startsWith("failed"))
        assertTrue(prefs.getStringSet("blocks", emptySet())!!.contains(pkg))
    }

    @Test fun `protected package release failure is reported and retained`() {
        val pkg = "com.example.missing"
        val prefs = context.getSharedPreferences("mdm_app_restrictions", 0)
        prefs.edit().putStringSet("blocks", setOf(pkg)).commit()
        val control = AppRestrictions(context, handle) { true }
        val result = control.apply(mapOf(pkg to "block"))
        assertTrue(result.getValue("appRestrictions.$pkg").startsWith("failed"))
        assertTrue(prefs.getStringSet("blocks", emptySet())!!.contains(pkg))
    }

    @Test fun `interrupted application is retried from its journal`() {
        val pkg = "com.google.android.youtube"
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        })
        val prefs = context.getSharedPreferences("mdm_app_restrictions", 0)
        prefs.edit().putStringSet("blocks", setOf(pkg)).commit()
        val restored = AppRestrictions(context, handle)
        assertEquals("applied", restored.apply(mapOf(pkg to "block"))["appRestrictions.$pkg"])
        assertTrue(dpm.isPackageSuspended(admin, pkg))
        assertEquals("applied", restored.apply(emptyMap())["appRestrictions.$pkg"])
        assertFalse(dpm.isPackageSuspended(admin, pkg))
    }
}
