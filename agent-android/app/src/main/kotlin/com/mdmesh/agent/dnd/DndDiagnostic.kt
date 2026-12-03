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
    private val gate = DndAttemptGate()
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED) return
            val before = manager.currentInterruptionFilter
            val access = manager.isNotificationPolicyAccessGranted
            Log.i(TAG, "broadcast: filter=${name(before)} ($before), policyAccess=$access")
            if (!gate.observe(before, access)) return
            Log.i(TAG, "attempt: before=${name(before)} ($before), requesting ALL")
            try {
                manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                val after = manager.currentInterruptionFilter
                Log.i(TAG, "attempt: immediate after=${name(after)} ($after)")
                handler.postDelayed({
                    val settled = manager.currentInterruptionFilter
                    Log.i(TAG, "attempt: after 1s=${name(settled)} ($settled)")
                }, SETTLE_DELAY_MS)
            } catch (e: SecurityException) {
                Log.e(TAG, "attempt failed: policy access denied", e)
            } catch (@Suppress("TooGenericExceptionCaught") e: RuntimeException) {
                Log.e(TAG, "attempt failed", e)
            }
        }
    }

    fun start() {
        ContextCompat.registerReceiver(context, receiver,
            IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        val initial = manager.currentInterruptionFilter
        gate.initialize(initial)
        val access = manager.isNotificationPolicyAccessGranted
        Log.i(TAG, "started: initial=${name(initial)} ($initial), policyAccess=$access")
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        context.unregisterReceiver(receiver)
        Log.i(TAG, "stopped")
    }

    companion object {
        const val TAG = "DIGIPARTS_DND_TEST"
        private const val SETTLE_DELAY_MS = 1000L
        // Set false to disable this temporary experiment in every build.
        private const val TEST_ENABLED = true
        val enabled: Boolean get() = TEST_ENABLED

        private fun name(filter: Int): String = when (filter) {
            NotificationManager.INTERRUPTION_FILTER_ALL -> "ALL"
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "PRIORITY"
            NotificationManager.INTERRUPTION_FILTER_NONE -> "NONE"
            NotificationManager.INTERRUPTION_FILTER_ALARMS -> "ALARMS"
            else -> "UNKNOWN"
        }
    }
}

/** One attempt per active period, including when a call fails or broadcasts repeat. */
internal class DndAttemptGate {
    private var attempted = false

    fun initialize(filter: Int) {
        attempted = filter != NotificationManager.INTERRUPTION_FILTER_ALL
    }

    @Suppress("ReturnCount")
    fun observe(filter: Int, access: Boolean): Boolean {
        if (filter == NotificationManager.INTERRUPTION_FILTER_ALL) {
            attempted = false
            return false
        }
        if (filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN || attempted || !access) return false
        attempted = true
        return true
    }
}
