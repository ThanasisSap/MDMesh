package com.mdmesh.agent.dnd

import android.app.NotificationManager

/** One bounded cycle per active period; callbacks run on the receiver's main thread. */
internal class DndRetryCycle(
    private val readFilter: () -> Int,
    private val hasAccess: () -> Boolean,
    private val requestAll: () -> Unit,
    private val schedule: (Runnable) -> Unit,
    private val cancel: (Runnable) -> Unit,
    private val log: (String) -> Unit,
) {
    private var running = false
    private var spent = false
    private var stopped = false
    private var attempts = 0
    private val check = Runnable { checkResult() }

    fun observe(filter: Int, source: String) {
        if (stopped) return
        log("$source: filter=${name(filter)}, running=$running, attempts=$attempts")
        when {
            filter == NotificationManager.INTERRUPTION_FILTER_ALL -> {
                if (running) finish("confirmed ALL", filter)
                spent = false
            }
            active(filter) && !running && !spent -> {
                running = true
                attempts = 0
                attempt(filter)
            }
        }
    }

    private fun attempt(before: Int) {
        if (!hasAccess()) {
            finish("notification policy access missing", before)
            return
        }
        attempts++
        val result = runCatching { requestAll() }
        log("attempt $attempts/$MAX_ATTEMPTS: before=${name(before)}, request=" +
            (result.exceptionOrNull()?.let { "failed: ${it.javaClass.simpleName}" } ?: "sent"))
        schedule(check)
    }

    private fun checkResult() {
        if (!running || stopped) return
        val filter = readFilter()
        log("attempt $attempts/$MAX_ATTEMPTS: after 1000ms=${name(filter)}")
        when {
            filter == NotificationManager.INTERRUPTION_FILTER_ALL -> {
                finish("confirmed ALL", filter)
                spent = false
            }
            !active(filter) -> finish("unconfirmed filter", filter)
            attempts >= MAX_ATTEMPTS -> finish("attempts exhausted", filter)
            else -> attempt(filter)
        }
    }

    fun stop() {
        if (running) finish("cancelled", null)
        cancel(check)
        stopped = true
    }

    private fun finish(reason: String, filter: Int?) {
        cancel(check)
        running = false
        spent = true
        log("cycle finished: $reason, attempts=$attempts, final=${filter?.let(::name) ?: "unread"}")
    }

    private fun active(filter: Int): Boolean = filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY ||
        filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
        filter == NotificationManager.INTERRUPTION_FILTER_ALARMS

    private fun name(filter: Int): String = when (filter) {
        NotificationManager.INTERRUPTION_FILTER_ALL -> "ALL ($filter)"
        NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "PRIORITY ($filter)"
        NotificationManager.INTERRUPTION_FILTER_NONE -> "NONE ($filter)"
        NotificationManager.INTERRUPTION_FILTER_ALARMS -> "ALARMS ($filter)"
        else -> "UNKNOWN ($filter)"
    }

    private companion object { const val MAX_ATTEMPTS = 5 }
}
