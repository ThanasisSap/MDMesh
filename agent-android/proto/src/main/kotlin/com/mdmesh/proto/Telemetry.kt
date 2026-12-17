package com.mdmesh.proto

import kotlinx.serialization.Serializable

/** Full device census reported on check-in. All sub-objects except [dynamic] are nullable: a
 *  collector that lacks its permission (or fails) contributes null, so the snapshot is always valid. */
@Serializable
data class TelemetrySnapshot(
    val dynamic: DynamicState,
    val hardware: HardwareInfo? = null,
    val identity: IdentityInfo? = null,
    val security: SecurityPosture? = null,
    val dndHelper: DndHelperStatus? = null,
    val configOutcomes: ConfigApplyResult? = null,
    val audio: AudioStatus? = null,
    val rustDesk: RustDeskStatus? = null,
)
@Serializable
data class RustDeskStatus(
    val capturedAt: Long,
    val installed: Boolean,
    val id: String? = null,
    val isReady: Boolean? = null,
    val isCapturing: Boolean? = null,
    val managementSupported: Boolean? = null,
    val versionName: String? = null,
    val versionCode: Long? = null,
    val permanentPasswordState: String? = null,
)
/** Read-only AudioManager snapshot. [capturedAt] is device capture time, in epoch milliseconds. */
@Serializable
data class AudioStatus(
    val capturedAt: Long,
    val ring: AudioVolume? = null,
    val notification: AudioVolume? = null,
    val media: AudioVolume? = null,
    val alarm: AudioVolume? = null,
    val call: AudioVolume? = null,
    val ringerMode: String? = null, // normal | vibrate | silent; null if unavailable
)

/** Percentage of the maximum index, not acoustic loudness. Missing readings remain null. */
@Serializable
data class AudioVolume(
    val current: Int? = null,
    val max: Int? = null,
    val min: Int? = null,
    val percent: Int? = null,
    val muted: Boolean? = null,
)

@Serializable
data class DndHelperStatus(
    val state: String,
    val version: String? = null,
    val versionCode: Long? = null,
    val policyAccess: Boolean? = null,
    val serviceRunning: Boolean? = null,
    val enabled: Boolean? = null,
    val error: String? = null,
    val interruptionFilter: Int? = null,
)

@Serializable
data class HardwareInfo(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val osRelease: String,
    val sdkInt: Int,
    val securityPatch: String?,
    val buildFingerprint: String,
    val abis: List<String>,
    val totalRamBytes: Long,
    val totalStorageBytes: Long,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val densityDpi: Int,
)

/** Sensitive: identity ATTRIBUTES only — the device identity remains the server-issued id. */
@Serializable
data class IdentityInfo(
    val serial: String? = null,
    val imei: List<String> = emptyList(),
    val imsi: List<String> = emptyList(),
    val iccid: List<String> = emptyList(),
    val phoneNumber: List<String> = emptyList(),
)

@Serializable
data class DynamicState(
    val batteryPct: Int,
    val batteryHealth: String,
    val batteryTempC: Double,
    val batteryVoltageMv: Int,
    val chargingSource: String, // none | ac | usb | wireless
    val freeStorageBytes: Long,
    val freeRamBytes: Long,
    val networkType: String, // wifi | cellular | none
    val wifiSsid: String? = null,
    val wifiBssid: String? = null,
    val ipAddress: String? = null,
    val wifiRssi: Int? = null,
    val wifiLinkSpeedMbps: Int? = null,
    val cellularOperator: String? = null,
    val cellularSignalLevel: Int? = null,
    val roaming: Boolean = false,
    val screenOn: Boolean,
    val locked: Boolean,
    val kioskActive: Boolean,
    val foregroundApp: String? = null,
    val uptimeMs: Long,
    val lastBootAt: Long,
    /** Last-known (or freshly-fixed, in active mode) device location; null without permission/fix. */
    val location: LocationDto? = null,
    /** What a configured kiosk that isn't running waits for: `"setupWizard"`, or absent (protocol 1.13). */
    val kioskWaitsFor: String? = null,
)

/** A device location fix. [capturedAt] is the fix's own timestamp (epoch millis), not report time. */
@Serializable
data class LocationDto(
    val lat: Double,
    val lon: Double,
    val accuracyM: Float? = null,
    val provider: String? = null,
    val capturedAt: Long,
)

@Serializable
data class SecurityPosture(
    val storageEncrypted: Boolean,
    val deviceSecure: Boolean,
    val adbEnabled: Boolean,
    val devOptionsEnabled: Boolean,
    val unknownSourcesAllowed: Boolean,
    val patchAgeDays: Int?,
    val isDeviceOwner: Boolean,
)
