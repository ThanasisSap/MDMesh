package com.mdmesh.agent.dnd

import com.mdmesh.proto.DndHelperStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class DndStatusMonitorTest {
    @Test fun `grant and revoke both reapply and report, unchanged state does not`() = runTest {
        var current = DndHelperStatus("access_required", policyAccess = false, enabled = true, serviceRunning = true)
        var applies = 0
        var reports = 0
        val monitor = DndStatusMonitor({ true }, { current }, { applies++ }, { reports++ })
        monitor.check()
        monitor.check()
        current = current.copy(state = "enabled", policyAccess = true)
        monitor.check()
        current = current.copy(state = "access_required", policyAccess = false)
        monitor.check()
        assertEquals(3, applies)
        assertEquals(3, reports)
    }

    @Test fun `failed reapply is retried and never reported as applied`() = runTest {
        var attempts = 0
        var reports = 0
        val monitor = DndStatusMonitor({ true }, { DndHelperStatus("enabled") },
            { attempts++; if (attempts == 1) error("unavailable") }, { reports++ })
        try { monitor.check() } catch (_: IllegalStateException) { }
        assertEquals(0, reports)
        monitor.check()
        assertEquals(2, attempts)
        assertEquals(1, reports)
    }
}
