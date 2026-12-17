package com.mdmesh.core.support

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class RemoteSupportTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private var permission = PackageManager.PERMISSION_GRANTED
    private val context = object : ContextWrapper(app) {
        override fun getPackageName() = "com.mdmesh.agent"
        override fun checkSelfPermission(name: String): Int = permission
    }
    private val management = RustDeskManagement(context)
    private val provider = ManagementProvider()

    class ManagementProvider : ContentProvider() {
        var method: String? = null
        var extras: Bundle? = null
        var arg: String? = null
        var applied = true
        var state: String? = "not_set"
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
            this.method = method; this.arg = arg; this.extras = extras?.let { Bundle(it) }
            return Bundle().apply {
                putBoolean("applied", applied)
                state?.let { putString("state", it) }
            }
        }
        override fun onCreate() = true
        override fun query(
            uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?
        ): Cursor? = null
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
    }
    @Before fun setup() {
        context.getSharedPreferences("rustdesk_remote_support", 0).edit().clear().commit()
        shadowOf(app.packageManager).installPackage(PackageInfo().apply {
            packageName = RustDeskManagement.PACKAGE; versionCode = 155003
        })
        ShadowContentResolver.registerProviderInternal("com.digiparts.rustdesk.management", provider)
    }
    @Test fun ipcSetChangeClearUseExactContractAndRespectApplied() {
        for (password in listOf("test-password-one", "test-password-two", "😀😀😀😀")) {
            assertEquals("applied", management.apply(SupportDelivery("rev", action = "set", password = password)))
            assertEquals("setPermanentPassword", provider.method); assertNull(provider.arg)
            assertEquals(setOf("password"), provider.extras!!.keySet())
            assertEquals(password, provider.extras!!.getString("password"))
        }
        provider.applied = false
        assertEquals("retry", management.apply(SupportDelivery("rev", action = "set", password = "test-password")))
        provider.applied = true
        assertEquals("applied", management.apply(SupportDelivery("rev", action = "clear")))
        assertEquals("clearPermanentPassword", provider.method); assertNull(provider.extras); assertNull(provider.arg)
    }
    @Test fun readsOnlyNormalizedPermanentPasswordStateAndHandlesLegacyProvider() {
        assertEquals("not_set", management.permanentPasswordState())
        assertEquals("getPermanentPasswordState", provider.method)
        assertNull(provider.extras); assertNull(provider.arg)
        provider.state = "set"
        assertEquals("set", management.permanentPasswordState())
        provider.state = "secret-or-unknown"
        assertEquals("unknown", management.permanentPasswordState())
        provider.state = null
        assertEquals("unknown", management.permanentPasswordState())
        permission = PackageManager.PERMISSION_DENIED
        assertEquals("unknown", management.permanentPasswordState())
    }
    @Test fun rejectsInvalidPasswordsMissingPermissionAndV2() {
        assertEquals("unsupported", management.apply(SupportDelivery("rev", action = "set", password = "short")))
        assertEquals("unsupported", management.apply(
            SupportDelivery("rev", action = "set", password = "x".repeat(257))
        ))
        permission = PackageManager.PERMISSION_DENIED; assertFalse(management.supported())
        permission = PackageManager.PERMISSION_GRANTED
        shadowOf(app.packageManager).installPackage(PackageInfo().apply {
            packageName = RustDeskManagement.PACKAGE
            versionCode = 155002
        })
        assertFalse(management.supported()); assertNull(provider.method)
    }
    @Test fun supportIntentHasExactComponentNoExtrasAndNoFlags() {
        val intent = RustDeskManagement.supportIntent()
        assertEquals(
            "com.digiparts.rustdesk/com.carriez.flutter_hbb.ManagedSupportActivity",
            intent.component!!.flattenToString()
        )
        assertNull(intent.extras); assertEquals(0, intent.flags)
    }
    @Test fun secureChannelRemovesLoggingAndRefusesCleartextAndRedirects() {
        val client = RemoteSupportManager.secureClient(
            OkHttpClient.Builder().addInterceptor(HttpLoggingInterceptor()).build()
        )
        assertFalse(client.interceptors.any { it is HttpLoggingInterceptor })
        assertFalse(client.followRedirects); assertFalse(client.followSslRedirects)
        try { client.newCall(Request.Builder().url("http://mdm.invalid/").build()).execute(); fail() }
        catch (expected: java.io.IOException) { assertEquals("HTTPS required", expected.message) }
    }
    private fun manager(body: String, sent: MutableList<String> = mutableListOf()): RemoteSupportManager {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val buffer = okio.Buffer(); chain.request().body!!.writeTo(buffer); sent.add(buffer.readUtf8())
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody()).build()
        }.build()
        return RemoteSupportManager(context, management, client)
    }
    @Test fun passwordIsAppliedWithoutPersistentPlaintextAndOnlyAckIsSent() = runTest {
        val sent = mutableListOf<String>()
        val manager = manager("""{"status":"OK","data":{"password":{
            "revision":"rev","lease":"lease","action":"set","validForMs":60000,"password":"test-secret-value"
        }}}""", sent)
        manager.sync("device", "Bearer test")
        val prefs = context.getSharedPreferences("rustdesk_remote_support", 0)
        assertEquals("applied", prefs.getString("password_state", null))
        assertFalse(prefs.all.toString().contains("test-secret-value"))
        manager.sync("device", "Bearer test")
        assertFalse(sent.joinToString().contains("test-secret-value")); assertTrue(sent[1].contains("applied"))
    }
    @Test fun notificationDecisionIsOneShotRejectsExpiredAndRebootedRequests() = runTest {
        android.provider.Settings.Global.putInt(context.contentResolver, "boot_count", 3)
        val body = """{"status":"OK","data":{"support":{"revision":"support-1","validForMs":180000}}}"""
        val manager = manager(body)
        manager.sync("device", "Bearer test")
        assertTrue(manager.decide("support-1", true)); assertFalse(manager.decide("support-1", true))
        val prefs = context.getSharedPreferences("rustdesk_remote_support", 0)
        prefs.edit().remove("support_revision").commit(); manager.sync("device", "Bearer test")
        assertFalse(manager.decide("support-1", false))
        assertEquals("declined", prefs.getString("support_state", null))
        prefs.edit().remove("support_revision").commit(); manager.sync("device", "Bearer test")
        prefs.edit().putLong("deadline", 0).commit()
        assertFalse(manager.decide("support-1", true)); assertEquals("expired", prefs.getString("support_state", null))
        prefs.edit().remove("support_revision").commit(); manager.sync("device", "Bearer test")
        android.provider.Settings.Global.putInt(context.contentResolver, "boot_count", 4)
        assertFalse(manager.decide("support-1", true))
    }
    @Test fun alreadyExpiredDeliveriesNeverApplyOrNotify() = runTest {
        val manager = manager("""{"status":"OK","data":{
            "password":{"revision":"rev","action":"set","validForMs":0,"password":"test-secret"},
            "support":{"revision":"old","validForMs":0}
        }}""")
        manager.sync("device", "Bearer test")
        assertNull(provider.method); assertFalse(manager.decide("old", true))
    }
}
