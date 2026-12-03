package com.mdmesh.agent.dnd

import android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS
import android.app.NotificationManager.INTERRUPTION_FILTER_ALL
import android.app.NotificationManager.INTERRUPTION_FILTER_NONE
import android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
import android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DndAttemptGateTest {
    @Test fun `attempt once per active period even after repeated broadcasts or failure`() {
        val gate = DndAttemptGate()
        gate.initialize(INTERRUPTION_FILTER_ALL)
        assertTrue(gate.observe(INTERRUPTION_FILTER_PRIORITY, true))
        assertFalse(gate.observe(INTERRUPTION_FILTER_NONE, true))
        assertFalse(gate.observe(INTERRUPTION_FILTER_ALL, true))
        assertTrue(gate.observe(INTERRUPTION_FILTER_ALARMS, true))
    }

    @Test fun `initial active state is logged but not changed and unknown is ignored`() {
        val gate = DndAttemptGate()
        gate.initialize(INTERRUPTION_FILTER_PRIORITY)
        assertFalse(gate.observe(INTERRUPTION_FILTER_PRIORITY, true))
        gate.observe(INTERRUPTION_FILTER_ALL, true)
        assertFalse(gate.observe(INTERRUPTION_FILTER_UNKNOWN, true))
        assertFalse(gate.observe(INTERRUPTION_FILTER_PRIORITY, false))
        assertTrue(gate.observe(INTERRUPTION_FILTER_PRIORITY, true))
    }
}
