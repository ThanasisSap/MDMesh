package com.mdmesh.core.telemetry

import com.mdmesh.proto.DynamicState
import com.mdmesh.proto.SecurityPosture
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TelemetryAssemblerTest {
    private fun dyn() = DynamicState(
        batteryPct = 50, batteryHealth = "good", batteryTempC = 25.0, batteryVoltageMv = 4000,
        chargingSource = "none", freeStorageBytes = 1, freeRamBytes = 1, networkType = "wifi",
        screenOn = true, locked = false, kioskActive = false, uptimeMs = 1, lastBootAt = 1,
    )

    @Test fun dynamicAlwaysPresent_failingCollectorsOmitted() = runTest {
        val a = TelemetryAssembler(
            hardware = { error("no perm") },
            identity = { error("no perm") },
            dynamic = { dyn() },
            security = { error("boom") },
        )
        val snap = a.snapshot()
        assertNotNull(snap)
        assertEquals(50, snap.dynamic.batteryPct)
        assertNull(snap.hardware)
        assertNull(snap.identity)
        assertNull(snap.security)
    }

    @Test fun includesSecurityWhenAvailable() = runTest {
        val sec = SecurityPosture(true, true, false, false, false, 10, true)
        val a = TelemetryAssembler({ error("x") }, { error("x") }, { dyn() }, { sec })
        assertEquals(sec, a.snapshot().security)
    }

    @Test fun includesTheVerifiedConfigurationSnapshot() = runTest {
        val result = com.mdmesh.proto.ConfigApplyResult("r", mapOf("dndProtection" to "deferred: access_required"))
        val assembler = TelemetryAssembler({ error("x") }, { error("x") }, { dyn() }, { error("x") },
            configOutcomes = { result })
        assertEquals(result, assembler.snapshot().configOutcomes)
    }

    @Test fun audioKeepsCaptureTimeAndOlderSnapshotsStillDecode() = runTest {
        val status = com.mdmesh.proto.AudioStatus(
            capturedAt = 1234,
            ring = com.mdmesh.proto.AudioVolume(current = 0, max = 7, min = 0, percent = 0, muted = false),
            ringerMode = "silent",
        )
        val assembler = TelemetryAssembler(
            { error("x") }, { error("x") }, { dyn() }, { error("x") }, audio = { status },
        )
        val json = com.mdmesh.proto.ProtocolJson.json
        val encoded = json.encodeToString(com.mdmesh.proto.TelemetrySnapshot.serializer(), assembler.snapshot())
        assertEquals(status, json.decodeFromString(com.mdmesh.proto.TelemetrySnapshot.serializer(), encoded).audio)
        val legacy = json.encodeToString(
            com.mdmesh.proto.TelemetrySnapshot.serializer(), com.mdmesh.proto.TelemetrySnapshot(dyn()),
        )
        assertNull(json.decodeFromString(com.mdmesh.proto.TelemetrySnapshot.serializer(), legacy).audio)
    }

    @Test fun audioFailureDoesNotDropDynamicOrConfigurationTelemetry() = runTest {
        val assembler = TelemetryAssembler({ error("x") }, { error("x") }, { dyn() }, { error("x") },
            audio = { error("unsupported audio service") })
        assertEquals(50, assembler.snapshot().dynamic.batteryPct)
        assertNull(assembler.snapshot().audio)
    }
}
