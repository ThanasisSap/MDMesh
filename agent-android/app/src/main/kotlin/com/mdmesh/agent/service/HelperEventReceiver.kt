package com.mdmesh.agent.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mdmesh.core.telemetry.EventLog
import com.mdmesh.proto.EventType

/** Receives signed, explicit state reports from the separately installed DND Helper. */
class HelperEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val prefs = context.getSharedPreferences("mdm_observed_event_state", Context.MODE_PRIVATE)
        val events = EventLog(context)
        if (intent.action != ACTION_STATE) return
        when (intent.getStringExtra(EXTRA_KIND)) {
            KIND_DND -> {
                val filter = intent.getIntExtra(EXTRA_VALUE, NotificationManager.INTERRUPTION_FILTER_UNKNOWN)
                if (filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
                    val enabled = filter != NotificationManager.INTERRUPTION_FILTER_ALL
                    DeviceEvents.recordTransition(prefs, "dnd", enabled) {
                        events.recordAt(if (enabled) EventType.DND_ENABLED else EventType.DND_DISABLED,
                            intent.getLongExtra(EXTRA_TS, System.currentTimeMillis()))
                    }
                }
            }
            KIND_LISTENER -> {
                // The signed Helper sends this only after checking isNotificationListenerAccessGranted on its own
                // NotificationListenerService component; a plain onListenerDisconnected is never sent as revoked.
                val enabled = intent.getIntExtra(EXTRA_VALUE, 0) != 0
                DeviceEvents.recordTransition(prefs, "dndHelperAccess", enabled) {
                    events.recordAt(if (enabled) EventType.DND_ACCESS_GRANTED else EventType.DND_ACCESS_REVOKED,
                        intent.getLongExtra(EXTRA_TS, System.currentTimeMillis()))
                }
            }
            KIND_POLICY_ENFORCED -> {
                // The Helper reports only after its request completed; independently confirm the current state.
                if (manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                    events.recordAt(EventType.DND_POLICY_ENFORCED,
                        intent.getLongExtra(EXTRA_TS, System.currentTimeMillis()))
                }
            }
        }
    }

    companion object {
        const val ACTION_STATE = "com.mdmesh.agent.action.HELPER_EVENT"
        const val EXTRA_KIND = "kind"
        const val EXTRA_VALUE = "value"
        const val EXTRA_TS = "ts"
        const val KIND_DND = "dnd"
        const val KIND_LISTENER = "listener"
        const val KIND_POLICY_ENFORCED = "policyEnforced"
        const val HELPER_PACKAGE = "com.mdmesh.dndhelper"
    }
}
