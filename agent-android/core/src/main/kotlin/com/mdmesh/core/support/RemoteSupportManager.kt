package com.mdmesh.core.support

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mdmesh.core.di.ApiHttpClient
import com.mdmesh.proto.ProtocolJson
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.logging.HttpLoggingInterceptor
import okio.ByteString.Companion.encodeUtf8
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteSupportManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val management: RustDeskManagement,
    @ApiHttpClient client: OkHttpClient,
) : RemoteSupportSync {
    // A separate client excludes BODY logging in debug builds too, and refuses HTTP and redirects.
    private val api = Retrofit.Builder().baseUrl("https://mdm.invalid/")
        .client(secureClient(client))
        .addConverterFactory(ProtocolJson.json.asConverterFactory("application/json".toMediaType()))
        .build().create(SupportApi::class.java)
    private val prefs = context.getSharedPreferences("rustdesk_remote_support", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    override suspend fun sync(deviceId: String, authorization: String) = mutex.withLock {
        try {
            // Metadata only; a server/enrollment change must never replay another identity's acknowledgements.
            val binding = "$deviceId:$authorization".encodeUtf8().sha256().hex()
            if (prefs.getString("identity", null) != binding) {
                prefs.edit().clear().putString("identity", binding).commit()
            }
            val started = SystemClock.elapsedRealtime()
            val response = api.sync(authorization, SupportSyncRequest(
                deviceId, management.supported(), ack("password"), ack("support"),
            ))
            if (!response.isOk) return@withLock
            val data = response.data ?: return@withLock
            data.password?.let { delivery ->
                if (delivery.validForMs in 1..PASSWORD_TTL_MS &&
                    SystemClock.elapsedRealtime() - started < delivery.validForMs
                ) {
                    // The secret exists only in this response and in the protected provider call.
                    saveAck("password", SupportAck(delivery.revision, delivery.lease, management.apply(delivery)))
                }
            }
            data.support?.let { delivery -> receiveSupport(delivery, started) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Next normal check-in retries. No exception text or network payload reaches telemetry/logs.
        }
    }

    private fun ack(kind: String): SupportAck? {
        val revision = prefs.getString("${kind}_revision", null) ?: return null
        val state = prefs.getString("${kind}_state", null)
        return state?.let { SupportAck(revision, prefs.getString("${kind}_lease", null), it) }
    }
    private fun saveAck(kind: String, ack: SupportAck): Boolean =
        prefs.edit().putString("${kind}_revision", ack.revision).putString("${kind}_lease", ack.lease)
            .putString("${kind}_state", ack.state).commit()
    @Synchronized private fun receiveSupport(delivery: SupportDelivery, started: Long) {
        if (delivery.validForMs !in 1..SUPPORT_TTL_MS ||
            SystemClock.elapsedRealtime() - started >= delivery.validForMs ||
            prefs.getString("support_revision", null) == delivery.revision
        ) return
        val deadline = started + delivery.validForMs
        prefs.edit().putLong("deadline", deadline).putInt("boot", boot()).commit()
        saveAck("support", SupportAck(delivery.revision, state = "notified"))
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Remote support requests", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val channelBlocked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            manager.getNotificationChannel(CHANNEL).importance == NotificationManager.IMPORTANCE_NONE
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled() || channelBlocked) {
            saveAck("support", SupportAck(delivery.revision, state = "unavailable"))
            return
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Request Remote Support")
            .setContentText("Your administrator requests screen sharing. Accept or decline.")
            .setContentIntent(action(delivery.revision, "review"))
            .addAction(0, "Accept", action(delivery.revision, "accept"))
            .addAction(0, "Decline", action(delivery.revision, "decline"))
            .setTimeoutAfter((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(1))
            .setAutoCancel(true).build()
        try { manager.notify(NOTIFICATION, notification) }
        catch (_: SecurityException) { saveAck("support", SupportAck(delivery.revision, state = "unavailable")) }
    }
    private fun action(revision: String, action: String): PendingIntent {
        val intent = Intent().setClassName(context.packageName, "com.mdmesh.agent.RemoteSupportActivity")
            .setData(android.net.Uri.parse("mdmesh-support:$revision/$action"))
            .putExtra("revision", revision).putExtra("action", action)
        return PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
    private fun boot(): Int = android.provider.Settings.Global.getInt(context.contentResolver, "boot_count", -1)

    @Synchronized fun decide(revision: String, accept: Boolean): Boolean {
        if (prefs.getString("support_revision", null) != revision ||
            prefs.getString("support_state", null) != "notified"
        ) return false
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
        val valid = boot() >= 0 && prefs.getInt("boot", UNKNOWN_BOOT) == boot() &&
            SystemClock.elapsedRealtime() < prefs.getLong("deadline", 0)
        val available = !accept || management.supported()
        val state = when {
            !valid -> "expired"
            !available -> "unavailable"
            accept -> "accepted"
            else -> "declined"
        }
        val saved = saveAck("support", SupportAck(revision, state = state))
        return valid && available && accept && saved
    }
    @Synchronized fun launched(revision: String, success: Boolean) {
        if (prefs.getString("support_revision", null) == revision &&
            prefs.getString("support_state", null) == "accepted"
        ) {
            saveAck("support", SupportAck(revision, state = if (success) "launched" else "launch_failed"))
        }
    }
    companion object {
        private const val CHANNEL = "rustdesk_support"
        private const val NOTIFICATION = 614
        private const val PASSWORD_TTL_MS = 60_000L
        private const val SUPPORT_TTL_MS = 180_000L
        private const val UNKNOWN_BOOT = -2
        internal fun secureClient(client: OkHttpClient): OkHttpClient = client.newBuilder().apply {
            interceptors().removeAll { it is HttpLoggingInterceptor }
            networkInterceptors().clear()
            addInterceptor { chain ->
                if (!chain.request().url.isHttps) throw java.io.IOException("HTTPS required")
                chain.proceed(chain.request())
            }
            followRedirects(false)
            followSslRedirects(false)
        }.build()
    }
}
