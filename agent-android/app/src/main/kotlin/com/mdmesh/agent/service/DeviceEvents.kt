package com.mdmesh.agent.service

import android.content.Intent
import androidx.core.location.LocationManagerCompat
import android.content.Context
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.provider.Settings
import com.mdmesh.proto.EventType
import com.mdmesh.core.telemetry.EventLog

/** Which timeline event, if any, a broadcast the check-in service listens to stands for. */
internal object DeviceEvents {
    @Suppress("DEPRECATION")
    fun eventFor(action: String?, initialSticky: Boolean): String? {
        // A sticky broadcast is replayed as soon as the receiver registers (every service start): current state, not
        // a change, so it is not logged.
        if (initialSticky) return null
        return when (action) {
            android.net.ConnectivityManager.CONNECTIVITY_ACTION -> EventType.CONNECTIVITY
            Intent.ACTION_BATTERY_LOW -> EventType.LOW_BATTERY
            else -> null
        }
    }

    /** Records state transitions only; startup snapshots establish/reconcile the last-known baseline. */
    fun observe(context: Context, intent: Intent?, initialSticky: Boolean, events: EventLog) {
        if (initialSticky || intent == null) return
        val action = intent.action
        val prefs = context.getSharedPreferences("mdm_observed_event_state", Context.MODE_PRIVATE)
        val key = REPORTS[action]
        val value = readValue(context, intent)
        if (key == null || value == null) return
        if (key == "bluetooth" && !prefs.contains(key)) {
            when (intent?.getIntExtra(BluetoothAdapter.EXTRA_PREVIOUS_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_ON -> prefs.edit().putBoolean(key, true).apply()
                BluetoothAdapter.STATE_OFF -> prefs.edit().putBoolean(key, false).apply()
            }
        }
        recordTransition(prefs, key, value) { enabled ->
            val type = "$key.${if (enabled) "enabled" else "disabled"}"
            events.record(type)
        }
    }

    private fun readValue(context: Context, intent: Intent): Boolean? {
        return when (intent.action) {
            Intent.ACTION_AIRPLANE_MODE_CHANGED -> intent.getBooleanExtra("state", false)
            WifiManager.WIFI_STATE_CHANGED_ACTION -> {
                val state = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN)
                when (state) {
                    WifiManager.WIFI_STATE_ENABLED -> true
                    WifiManager.WIFI_STATE_DISABLED -> false
                    else -> null
                }
            }
            BluetoothAdapter.ACTION_STATE_CHANGED -> {
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    BluetoothAdapter.STATE_ON -> true; BluetoothAdapter.STATE_OFF -> false; else -> null
                }
            }
            LocationManager.MODE_CHANGED_ACTION -> intent.getBooleanExtra(LocationManager.EXTRA_LOCATION_ENABLED,
                LocationManagerCompat.isLocationEnabled(
                    context.getSystemService(LocationManager::class.java),
                ))
            NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                val filter = context.getSystemService(NotificationManager::class.java).currentInterruptionFilter
                if (filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) null
                else filter != NotificationManager.INTERRUPTION_FILTER_ALL
            }
            else -> null
        }
    }

    fun observeMobileData(context: Context, enabled: Boolean, events: EventLog) {
        val prefs = context.getSharedPreferences("mdm_observed_event_state", Context.MODE_PRIVATE)
        recordTransition(prefs, "mobileData", enabled) {
            events.record(if (enabled) EventType.MOBILE_DATA_ENABLED else EventType.MOBILE_DATA_DISABLED)
        }
    }

    fun seed(context: Context) {
        val prefs = context.getSharedPreferences("mdm_observed_event_state", Context.MODE_PRIVATE)
        val wifi = context.getSystemService(WifiManager::class.java).wifiState
        val location = LocationManagerCompat.isLocationEnabled(
                    context.getSystemService(LocationManager::class.java),
                )
        val dnd = context.getSystemService(NotificationManager::class.java).currentInterruptionFilter
            .takeIf { it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN }
            ?.let { it != NotificationManager.INTERRUPTION_FILTER_ALL }
        synchronized(STATE_LOCK) {
            prefs.edit().apply {
                if (!prefs.contains("airplane")) {
                    putBoolean("airplane", Settings.Global.getInt(
                        context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0,
                    ) != 0)
                }
                if (!prefs.contains("wifi")) putBoolean("wifi", wifi == WifiManager.WIFI_STATE_ENABLED)
                if (!prefs.contains("location")) putBoolean("location", location)
                if (!prefs.contains("dnd") && dnd != null) putBoolean("dnd", dnd)
            }.apply()
        }
    }

    fun observeHelperAccess(context: Context, events: EventLog) {
        // Read Android's grant registry directly: no Helper process or callback is needed.
        val raw = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        val granted = raw.orEmpty().split(':').any {
            android.content.ComponentName.unflattenFromString(it) == android.content.ComponentName(
                HelperEventReceiver.HELPER_PACKAGE, "com.mdmesh.dndhelper.DndAccessListener")
        }
        observeHelperAccess(context, granted, events)
    }

    fun observeHelperAccess(context: Context, granted: Boolean, events: EventLog) {
        recordTransition(context.getSharedPreferences("mdm_observed_event_state", Context.MODE_PRIVATE),
            "dndHelperAccess", granted) {
            events.record(if (it) EventType.DND_ACCESS_GRANTED else EventType.DND_ACCESS_REVOKED)
        }
    }

    fun reevaluatesSocket(action: String?): Boolean = action in setOf(
        Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF, Intent.ACTION_POWER_CONNECTED,
        Intent.ACTION_POWER_DISCONNECTED, "android.net.conn.CONNECTIVITY_CHANGE", Intent.ACTION_BATTERY_LOW,
    )

    internal fun recordTransition(
        prefs: android.content.SharedPreferences, key: String, value: Boolean, emit: (Boolean) -> Unit,
    ) {
        synchronized(STATE_LOCK) {
            if (!prefs.contains(key)) {
                prefs.edit().putBoolean(key, value).apply()
            } else if (prefs.getBoolean(key, value) != value) {
                prefs.edit().putBoolean(key, value).apply()
                emit(value)
            }
        }
    }

    private val REPORTS = mapOf(
        Intent.ACTION_AIRPLANE_MODE_CHANGED to "airplane",
        WifiManager.WIFI_STATE_CHANGED_ACTION to "wifi",
        BluetoothAdapter.ACTION_STATE_CHANGED to "bluetooth",
        LocationManager.MODE_CHANGED_ACTION to "location",
        NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED to "dnd",
    )

    private val STATE_LOCK = Any()
}
