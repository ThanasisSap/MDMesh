package com.mdmesh.core.telemetry

import com.mdmesh.proto.DynamicState
import com.mdmesh.proto.HardwareInfo
import com.mdmesh.proto.IdentityInfo
import com.mdmesh.proto.SecurityPosture
import com.mdmesh.proto.TelemetrySnapshot
import com.mdmesh.proto.DndHelperStatus
import com.mdmesh.proto.ConfigApplyResult
import com.mdmesh.proto.AudioStatus
import com.mdmesh.proto.RustDeskStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

/**
 * Composes the census from per-category producers. [dynamic] always succeeds; optional categories are
 * wrapped in runCatching so a missing permission / failure contributes null (graceful degradation).
 * Producers are lambdas so this is unit-testable without Android.
 */
@Suppress("LongParameterList") // One named producer per census category; optional categories stay defaulted.
class TelemetryAssembler(
    private val hardware: () -> HardwareInfo,
    private val identity: () -> IdentityInfo,
    private val dynamic: () -> DynamicState,
    private val security: () -> SecurityPosture,
    private val dndHelper: suspend () -> DndHelperStatus? = { null },
    private val configOutcomes: () -> ConfigApplyResult? = { null },
    private val audio: () -> AudioStatus? = { null },
	private val rustDesk: () -> RustDeskStatus? = { null },
) : TelemetrySource {
    // A GPS fix can take seconds: collect off the caller's thread (the check-in service calls from Main).
    override suspend fun snapshot(): TelemetrySnapshot = withContext(Dispatchers.IO) {
        TelemetrySnapshot(
            dynamic = dynamic(),
            hardware = runCatching { hardware() }.getOrNull(),
            identity = runCatching { identity() }.getOrNull(),
            security = runCatching { security() }.getOrNull(),
            dndHelper = try { dndHelper() } catch (e: CancellationException) { throw e } catch (_: Exception) { null },
            configOutcomes = runCatching { configOutcomes() }.getOrNull(),
            audio = runCatching { audio() }.getOrNull(),
	rustDesk = runCatching { rustDesk() }.getOrNull(),
        )
    }
}
