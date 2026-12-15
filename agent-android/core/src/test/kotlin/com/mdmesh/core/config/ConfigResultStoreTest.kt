package com.mdmesh.core.config

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mdmesh.proto.ConfigApplyResult
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConfigResultStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun `package refresh keeps kiosk and DND outcomes and rejects an older revision`() {
        val store = ConfigResultStore(context)
        val key = "appPermissions.com.example.android.permission.CAMERA"
        val original = ConfigApplyResult("new", mapOf(
            "kiosk" to "applied", "dndProtection" to "deferred: access_required",
            key to "deferred: app not installed",
        ))
        store.save(original)
        store.updatePackage(ConfigApplyResult("old", mapOf(key to "applied")))
        assertEquals(original, store.read())
        store.updatePackage(ConfigApplyResult("new", mapOf(key to "applied")))
        assertEquals(original.copy(outcomes = original.outcomes + (key to "applied")), store.read())
    }
}
