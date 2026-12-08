package com.mdmesh.agent.service

import android.content.Intent
import com.mdmesh.proto.EventType
import com.mdmesh.core.telemetry.EventLog
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@RunWith(RobolectricTestRunner::class)
class DeviceEventsTest {

    @Suppress("DEPRECATION")
    private val connectivity = android.net.ConnectivityManager.CONNECTIVITY_ACTION

    @Test
    fun `the sticky broadcast delivered on registration is not an event`() {
        // Registering for CONNECTIVITY_ACTION replays the current state at once: that is not a change.
        assertNull(DeviceEvents.eventFor(connectivity, initialSticky = true))
        assertNull(DeviceEvents.eventFor(Intent.ACTION_BATTERY_LOW, initialSticky = true))
    }

    @Test
    fun `telemetry broadcasts do not reevaluate the socket`() {
        assertEquals(false, DeviceEvents.reevaluatesSocket(Intent.ACTION_AIRPLANE_MODE_CHANGED))
        assertEquals(false, DeviceEvents.reevaluatesSocket(android.net.wifi.WifiManager.WIFI_STATE_CHANGED_ACTION))
        assertEquals(false, DeviceEvents.reevaluatesSocket(android.app.NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED))
        assertEquals(true, DeviceEvents.reevaluatesSocket(Intent.ACTION_SCREEN_ON))
    }

    @Test
    fun `agent observes revoked access without helper and deduplicates helper reports`() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("mdm_observed_event_state", 0).edit().clear().commit()
        context.getSharedPreferences("mdm_events", 0).edit().clear().commit()
        val events = EventLog(context)
        android.provider.Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners",
            "com.mdmesh.dndhelper/com.mdmesh.dndhelper.DndAccessListener")
        DeviceEvents.observeHelperAccess(context, events)
        android.provider.Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "")
        DeviceEvents.observeHelperAccess(context, events)
        HelperEventReceiver().onReceive(context, Intent(HelperEventReceiver.ACTION_STATE)
            .putExtra(HelperEventReceiver.EXTRA_KIND, HelperEventReceiver.KIND_LISTENER)
            .putExtra(HelperEventReceiver.EXTRA_VALUE, 0))
        assertEquals(listOf(EventType.DND_ACCESS_REVOKED), events.buffered().map { it.type })
    }

    @Test
    fun `real changes are events`() {
        assertEquals(EventType.CONNECTIVITY, DeviceEvents.eventFor(connectivity, initialSticky = false))
        assertEquals(EventType.LOW_BATTERY, DeviceEvents.eventFor(Intent.ACTION_BATTERY_LOW, initialSticky = false))
        assertNull(DeviceEvents.eventFor(Intent.ACTION_SCREEN_ON, initialSticky = false))
    }

    @Test
    fun `airplane telemetry records state transitions once and keeps them offline`() {
        val context = RuntimeEnvironment.getApplication()
        val state = context.getSharedPreferences("mdm_observed_event_state", 0)
        state.edit().putBoolean("airplane", false).commit()
        context.getSharedPreferences("mdm_events", 0).edit().clear().commit()
        val events = EventLog(context)
        val intent = Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED).putExtra("state", true)
        DeviceEvents.observe(context, intent, false, events)
        DeviceEvents.observe(context, intent, false, events)
        val buffered = events.buffered()
        assertEquals(listOf(EventType.AIRPLANE_ENABLED), buffered.map { it.type })
        assertEquals(true, buffered.single().eventId != null)
    }
}
