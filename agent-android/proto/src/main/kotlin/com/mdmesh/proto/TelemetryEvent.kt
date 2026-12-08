package com.mdmesh.proto

import kotlinx.serialization.Serializable

/** A device lifecycle event, buffered offline and flushed to the server on the next check-in. */
@Serializable
data class TelemetryEventDto(
    val type: String,
    val ts: Long,
    val detail: String? = null,
    /** Optional for wire compatibility with Agents predating idempotent event ingestion. */
    val eventId: String? = null,
)

/** Open registry of event types. */
object EventType {
    const val BOOT = "boot"
    const val APP_INSTALLED = "appInstalled"
    const val APP_UNINSTALLED = "appUninstalled"
    const val COMMAND_RESULT = "commandResult"
    const val CONNECTIVITY = "connectivityChange"
    const val LOW_BATTERY = "lowBattery"
    const val ENROLLED = "enrolled"

    /**
     * A store the storage damaged was recovered; detail "<store> from <mirror|configuration|lock task|empty>" (#220).
     */
    const val STORAGE_RECOVERED = "storageRecovered"

    /** The boot/update re-apply of the newest delivered configuration failed in part; detail names what failed. */
    const val CONFIG_REAPPLY_FAILED = "configReapplyFailed"

    /** An accepted factory reset did not reboot the device in time; the agent resumed and restores its policies. */
    const val WIPE_NOT_STARTED = "wipeNotStarted"

    /** The buffer was full, so older events were dropped; the detail starts with how many. */
    const val EVENTS_DROPPED = "eventsDropped"
    const val AIRPLANE_ENABLED = "airplane.enabled"
    const val AIRPLANE_DISABLED = "airplane.disabled"
    const val DND_ENABLED = "dnd.enabled"
    const val DND_DISABLED = "dnd.disabled"
    const val DND_POLICY_ENFORCED = "dnd.policyEnforced"
    const val DND_ACCESS_GRANTED = "dndHelper.accessGranted"
    const val DND_ACCESS_REVOKED = "dndHelper.accessRevoked"
    const val WIFI_ENABLED = "wifi.enabled"
    const val WIFI_DISABLED = "wifi.disabled"
    const val BLUETOOTH_ENABLED = "bluetooth.enabled"
    const val BLUETOOTH_DISABLED = "bluetooth.disabled"
    const val LOCATION_ENABLED = "location.enabled"
    const val LOCATION_DISABLED = "location.disabled"
    const val MOBILE_DATA_ENABLED = "mobileData.enabled"
    const val MOBILE_DATA_DISABLED = "mobileData.disabled"
    const val APP_BLOCKED = "app.blocked"
    const val APP_UNBLOCKED = "app.unblocked"
    const val APP_HIDDEN = "app.hidden"
    const val APP_UNHIDDEN = "app.unhidden"
}
