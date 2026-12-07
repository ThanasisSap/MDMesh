package com.mdmesh.agent.dnd

import com.mdmesh.proto.DndHelperStatus

/** Observes the trusted helper: Android delivers policy-access broadcasts only to that package. */
internal class DndStatusMonitor(
    private val enabled: () -> Boolean,
    private val inspect: suspend () -> DndHelperStatus,
    private val reapply: suspend () -> Unit,
    private val report: () -> Unit,
) {
    private var previous: DndHelperStatus? = null

    suspend fun check() {
        if (!enabled()) { previous = null; return }
        val current = inspect()
        if (current != previous) {
            reapply()
            report()
            previous = current
        }
    }
}
