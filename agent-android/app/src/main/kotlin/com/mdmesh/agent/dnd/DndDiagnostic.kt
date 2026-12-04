package com.mdmesh.agent.dnd

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat

/** Temporary experiment, active only while the agent foreground service is alive. */
class DndDiagnostic(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var registered = false
    private var closed = false
    private val cycle = DndRetryCycle(
        readFilter = { manager.currentInterruptionFilter },
        hasAccess = { manager.isNotificationPolicyAccessGranted },
        requestAll = { manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL) },
        schedule = { task -> handler.postDelayed(task, SETTLE_DELAY_MS) },
        cancel = { task -> handler.removeCallbacks(task) },
        log = { message -> Log.i(TAG, message) },
    )
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED) {
                cycle.observe(manager.currentInterruptionFilter, "broadcast")
            }
        }
    }

    fun start() {
        if (registered || closed) return
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED),
            ContextCompat.RECEIVER_EXPORTED,
        )
        registered = true
        cycle.observe(manager.currentInterruptionFilter, "startup")
    }

    fun stop() {
        closed = true
        cycle.stop()
        if (registered) {
            registered = false
            context.unregisterReceiver(receiver)
        }
        Log.i(TAG, "stopped")
    }

    companion object {
        const val TAG = "DIGIPARTS_DND_TEST"
        private const val SETTLE_DELAY_MS = 1000L
        private const val TEST_ENABLED = false
        val enabled: Boolean get() = TEST_ENABLED
    }
}
