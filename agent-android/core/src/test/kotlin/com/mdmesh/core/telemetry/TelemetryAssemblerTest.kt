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
    @Test fun rustDeskAndAudioCoexist() = runTest {
        val rustDeskStatus = com.mdmesh.proto.RustDeskStatus(
            capturedAt = 1234L,
            installed = true,
            id = "123456789",
            isReady = true,
            isCapturing = false,
            versionName = "1.5.5-digiparts.6",
            versionCode = 155006,
            permanentPasswordState = "set",
        )

        val audioStatus = com.mdmesh.proto.AudioStatus(
            capturedAt = 1234L,
            ringerMode = "normal",
        )

        val assembler = TelemetryAssembler(
            { error("x") },
            { error("x") },
            { dyn() },
            { error("x") },
            audio = { audioStatus },
            rustDesk = { rustDeskStatus },
        )

        val json = com.mdmesh.proto.ProtocolJson.json
        val serializer =
            com.mdmesh.proto.TelemetrySnapshot.serializer()

        val encoded = json.encodeToString(
            serializer, assembler.snapshot()
        )

        val decoded = json.decodeFromString(
            serializer, encoded
        )

        assertEquals(rustDeskStatus, decoded.rustDesk)
        assertEquals(audioStatus, decoded.audio)
        assertEquals(50, decoded.dynamic.batteryPct)
    }

    @Test fun rustDeskFailureDoesNotDropTelemetry() = runTest {
        val assembler = TelemetryAssembler(
            { error("x") },
            { error("x") },
            { dyn() },
            { error("x") },
            rustDesk = { error("IPC unavailable") },
        )

        val snapshot = assembler.snapshot()

        assertNull(snapshot.rustDesk)
        assertEquals(50, snapshot.dynamic.batteryPct)
    }

    @Test fun olderSnapshotsNeedNoRustDeskFields() = runTest {
        val json = com.mdmesh.proto.ProtocolJson.json
        val serializer =
            com.mdmesh.proto.TelemetrySnapshot.serializer()

        val legacy = json.encodeToString(
            serializer,
            com.mdmesh.proto.TelemetrySnapshot(dyn()),
        )

        val decoded = json.decodeFromString(
            serializer, legacy
        )

        assertNull(decoded.rustDesk)
        assertEquals(50, decoded.dynamic.batteryPct)
    }
}
