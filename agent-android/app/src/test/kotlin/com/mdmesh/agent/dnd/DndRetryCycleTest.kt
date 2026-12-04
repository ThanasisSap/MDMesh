package com.mdmesh.agent.dnd

import android.app.NotificationManager.INTERRUPTION_FILTER_ALL as ALL
import android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY as PRIORITY
import android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN as UNKNOWN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DndRetryCycleTest {
    private class Device {
        var filter = PRIORITY
        var access = true
        var calls = 0
        var pending: Runnable? = null
        val logs = mutableListOf<String>()
        val cycle = DndRetryCycle(
            readFilter = { filter }, hasAccess = { access }, requestAll = { calls++ },
            schedule = { check(pending == null); pending = it },
            cancel = { if (pending === it) pending = null }, log = logs::add,
        )
        fun tick() { val task = checkNotNull(pending); pending = null; task.run() }
    }

    @Test fun `already active on startup succeeds on first check`() {
        val d = Device()
        d.cycle.observe(d.filter, "startup")
        assertEquals(1, d.calls)
        d.filter = ALL
        d.tick()
        assertEquals(1, d.calls)
        assertEquals(null, d.pending)
        assertTrue(d.logs.any { it.contains("confirmed ALL") })
    }

    @Test fun `retries until success`() {
        val d = Device()
        d.cycle.observe(PRIORITY, "startup")
        d.tick()
        assertEquals(2, d.calls)
        d.filter = ALL
        d.tick()
        assertEquals(2, d.calls)
        assertEquals(null, d.pending)
    }

    @Test fun `exhaustion cannot restart from duplicate active broadcasts`() {
        val d = Device()
        d.cycle.observe(PRIORITY, "startup")
        repeat(5) { d.tick() }
        assertEquals(5, d.calls)
        assertEquals(null, d.pending)
        assertTrue(d.logs.any { it.contains("attempts exhausted") })
        d.cycle.observe(PRIORITY, "broadcast")
        assertEquals(5, d.calls)
        d.cycle.observe(ALL, "broadcast")
        d.cycle.observe(PRIORITY, "broadcast")
        assertEquals(6, d.calls)
    }

    @Test fun `duplicate broadcasts do not create concurrent cycles`() {
        val d = Device()
        d.cycle.observe(PRIORITY, "startup")
        repeat(3) { d.cycle.observe(PRIORITY, "broadcast") }
        assertEquals(1, d.calls)
        d.tick()
        assertEquals(2, d.calls)
        d.cycle.observe(ALL, "broadcast")
        assertEquals(null, d.pending)
    }

    @Test fun `permission loss stops before next request`() {
        val d = Device()
        d.cycle.observe(PRIORITY, "startup")
        d.access = false
        d.tick()
        assertEquals(1, d.calls)
        assertEquals(null, d.pending)
        assertTrue(d.logs.any { it.contains("access missing") })
    }

    @Test fun `stop cancels pending work and ignores broadcasts`() {
        val d = Device()
        d.cycle.observe(PRIORITY, "startup")
        val stale = checkNotNull(d.pending)
        d.cycle.stop()
        assertEquals(null, d.pending)
        stale.run()
        d.cycle.observe(PRIORITY, "broadcast")
        assertEquals(1, d.calls)
    }

    @Test fun `unknown is never treated as active or as success`() {
        val d = Device()
        d.cycle.observe(UNKNOWN, "startup")
        assertEquals(0, d.calls)
        d.cycle.observe(PRIORITY, "broadcast")
        d.filter = UNKNOWN
        d.tick()
        assertEquals(1, d.calls)
        assertEquals(null, d.pending)
        assertFalse(d.logs.any { it.contains("confirmed ALL") })
    }
}
