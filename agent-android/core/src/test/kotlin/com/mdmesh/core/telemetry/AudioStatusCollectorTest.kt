// Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
package com.mdmesh.core.telemetry

import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioStatusCollectorTest {
    @Test fun percentagesUseEachDevicesMaximumAndKeepZero() {
        for (maximum in listOf(7, 15, 25, 100)) {
            assertEquals(0, volume(0, maximum).percent)
            assertEquals(100, volume(maximum, maximum).percent)
        }
        assertEquals(33, volume(1, 3).percent)
        assertEquals(60, volume(9, 15).percent)
        assertEquals(20, volume(1, 5, minimum = 1).percent)
        assertEquals(1, volume(1, 5, minimum = 1).min)
    }

    @Test fun unknownAndInvalidReadingsNeverBecomeZero() {
        val unknown = readAudioVolume({ throw UnsupportedOperationException() }, { 15 }, { null }, { null })
        assertNull(unknown.current)
        assertEquals(15, unknown.max)
        assertNull(unknown.min)
        assertNull(unknown.muted)
        assertNull(unknown.percent)
        assertNull(volume(0, 0).percent)
        assertNull(volume(-1, 15).current)
        assertNull(volume(2, 1).percent)
    }

    @Test fun failedMaximumOrMinimumDoNotEraseOtherReadings() {
        val denied = readAudioVolume(
            { 0 }, { throw SecurityException() }, { throw IllegalArgumentException() }, { false },
        )
        assertEquals(0, denied.current)
        assertNull(denied.max)
        assertNull(denied.min)
        assertNull(denied.percent)
        assertEquals(false, denied.muted)
    }

    @Test fun muteAndRingerModeAreIndependentOfTheVolume() {
        assertTrue(volume(5, 15, muted = true).muted!!)
        assertFalse(volume(0, 15, muted = false).muted!!)
        assertEquals("normal", ringerModeName(AudioManager.RINGER_MODE_NORMAL))
        assertEquals("vibrate", ringerModeName(AudioManager.RINGER_MODE_VIBRATE))
        assertEquals("silent", ringerModeName(AudioManager.RINGER_MODE_SILENT))
        assertNull(ringerModeName(-1))
    }

    private fun volume(current: Int, maximum: Int, minimum: Int? = null, muted: Boolean? = null) =
        readAudioVolume({ current }, { maximum }, { minimum }, { muted })
}
