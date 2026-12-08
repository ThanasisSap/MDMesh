// Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
package com.mdmesh.core.telemetry

import android.content.Context
import android.media.AudioManager
import android.os.Build
import com.mdmesh.proto.AudioStatus
import com.mdmesh.proto.AudioVolume
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

private const val MAX_PERCENT = 100

/** Public, permission-free reads only; collected by the existing check-in, without listeners or timers. */
@Singleton
class AudioStatusCollector @Inject constructor(@ApplicationContext private val context: Context) {
    fun collect(): AudioStatus? {
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        val capturedAt = System.currentTimeMillis()
        fun stream(type: Int) = readAudioVolume(
            current = { manager.getStreamVolume(type) },
            maximum = { manager.getStreamMaxVolume(type) },
            minimum = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) manager.getStreamMinVolume(type) else null
            },
            muted = { manager.isStreamMute(type) }, // API 23; the agent's minimum is 24
        )
        return AudioStatus(
            capturedAt = capturedAt,
            ring = stream(AudioManager.STREAM_RING),
            notification = stream(AudioManager.STREAM_NOTIFICATION),
            media = stream(AudioManager.STREAM_MUSIC),
            alarm = stream(AudioManager.STREAM_ALARM),
            call = stream(AudioManager.STREAM_VOICE_CALL),
            ringerMode = readAudioValue { ringerModeName(manager.ringerMode) },
        )
    }
}

/** Isolate OEM/API failures per reading, so one unsupported stream never drops the other readings. */
internal fun readAudioVolume(
    current: () -> Int,
    maximum: () -> Int,
    minimum: () -> Int?,
    muted: () -> Boolean?,
): AudioVolume {
    val index = readAudioValue(current)?.takeIf { it >= 0 }
    val max = readAudioValue(maximum)?.takeIf { it >= 0 }
    val percent = if (index == null || max == null || max <= 0) null
        else (index.toDouble() * MAX_PERCENT / max).takeIf { it <= MAX_PERCENT }?.roundToInt()
    return AudioVolume(
        current = index,
        max = max,
        min = readAudioValue(minimum)?.takeIf { it >= 0 },
        percent = percent,
        muted = readAudioValue(muted),
    )
}

private fun <T> readAudioValue(read: () -> T): T? = try { read() } catch (_: RuntimeException) { null }

internal fun ringerModeName(mode: Int): String? = when (mode) {
    AudioManager.RINGER_MODE_NORMAL -> "normal"
    AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
    AudioManager.RINGER_MODE_SILENT -> "silent"
    else -> null
}
