// Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
package com.mdmesh.core.telemetry

import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 28, 35])
class AudioStatusPlatformTest {
    @Test fun publicReadsKeepVolumesAndRingerModeUnchanged() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val streams = listOf(AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_MUSIC,
            AudioManager.STREAM_ALARM, AudioManager.STREAM_VOICE_CALL)
        val before = streams.map { manager.getStreamVolume(it) }
        val mode = manager.ringerMode
        val started = System.currentTimeMillis()
        val snapshot = requireNotNull(AudioStatusCollector(context).collect())
        assertTrue(snapshot.capturedAt in started..System.currentTimeMillis())
        assertEquals(before, streams.map { manager.getStreamVolume(it) })
        assertEquals(mode, manager.ringerMode)
        assertEquals(ringerModeName(mode), snapshot.ringerMode)
        for (volume in listOf(snapshot.ring, snapshot.notification, snapshot.media, snapshot.alarm, snapshot.call)) {
            assertNotNull(volume)
            if (Build.VERSION.SDK_INT < 28) assertNull(volume?.min) else assertNotNull(volume?.min)
        }
    }
}
