import { defineMessages, type MessageDescriptor } from 'react-intl';

export const activityMessages: Record<string, MessageDescriptor> = defineMessages({
  "activity.events.filter": {
    "id": "activity.events.filter",
    "defaultMessage": "Filter events"
  },
  "activity.events.type": {
    "id": "activity.events.type",
    "defaultMessage": "Type"
  },
  "activity.events.allTypes": {
    "id": "activity.events.allTypes",
    "defaultMessage": "All types"
  },
  "activity.events.from": {
    "id": "activity.events.from",
    "defaultMessage": "From"
  },
  "activity.events.to": {
    "id": "activity.events.to",
    "defaultMessage": "To"
  },
  "activity.events.deviceEvents": {
    "id": "activity.events.deviceEvents",
    "defaultMessage": "Device events"
  },
  "activity.events.loadingOlder": {
    "id": "activity.events.loadingOlder",
    "defaultMessage": "Loading…"
  },
  "activity.events.loadOlder": {
    "id": "activity.events.loadOlder",
    "defaultMessage": "Load older events"
  },
  "activity.event.airplane.enabled": {
    "id": "activity.event.airplane.enabled",
    "defaultMessage": "Airplane mode state: enabled"
  },
  "activity.event.airplane.disabled": {
    "id": "activity.event.airplane.disabled",
    "defaultMessage": "Airplane mode state: disabled"
  },
  "activity.event.dnd.enabled": {
    "id": "activity.event.dnd.enabled",
    "defaultMessage": "DND state: enabled"
  },
  "activity.event.dnd.disabled": {
    "id": "activity.event.dnd.disabled",
    "defaultMessage": "DND state: disabled"
  },
  "activity.event.dnd.policyEnforced": {
    "id": "activity.event.dnd.policyEnforced",
    "defaultMessage": "DND policy enforced"
  },
  "activity.event.dndHelper.accessGranted": {
    "id": "activity.event.dndHelper.accessGranted",
    "defaultMessage": "DND Helper access state: granted"
  },
  "activity.event.dndHelper.accessRevoked": {
    "id": "activity.event.dndHelper.accessRevoked",
    "defaultMessage": "DND Helper access state: revoked"
  },
  "activity.event.wifi.enabled": {
    "id": "activity.event.wifi.enabled",
    "defaultMessage": "Wi-Fi state: enabled"
  },
  "activity.event.wifi.disabled": {
    "id": "activity.event.wifi.disabled",
    "defaultMessage": "Wi-Fi state: disabled"
  },
  "activity.event.bluetooth.enabled": {
    "id": "activity.event.bluetooth.enabled",
    "defaultMessage": "Bluetooth state: enabled"
  },
  "activity.event.bluetooth.disabled": {
    "id": "activity.event.bluetooth.disabled",
    "defaultMessage": "Bluetooth state: disabled"
  },
  "activity.event.location.enabled": {
    "id": "activity.event.location.enabled",
    "defaultMessage": "Location services state: enabled"
  },
  "activity.event.location.disabled": {
    "id": "activity.event.location.disabled",
    "defaultMessage": "Location services state: disabled"
  },
  "activity.event.mobileData.enabled": {
    "id": "activity.event.mobileData.enabled",
    "defaultMessage": "Mobile data state: enabled"
  },
  "activity.event.mobileData.disabled": {
    "id": "activity.event.mobileData.disabled",
    "defaultMessage": "Mobile data state: disabled"
  },
  "activity.event.app.blocked": {
    "id": "activity.event.app.blocked",
    "defaultMessage": "Agent blocked app"
  },
  "activity.event.app.unblocked": {
    "id": "activity.event.app.unblocked",
    "defaultMessage": "Agent unblocked app"
  },
  "activity.event.app.hidden": {
    "id": "activity.event.app.hidden",
    "defaultMessage": "Agent hid app"
  },
  "activity.event.app.unhidden": {
    "id": "activity.event.app.unhidden",
    "defaultMessage": "Agent unhid app"
  },
  "activity.event.verb.airplane.enabled": {
    "id": "activity.event.verb.airplane.enabled",
    "defaultMessage": "enabled Airplane mode"
  },
  "activity.event.verb.airplane.disabled": {
    "id": "activity.event.verb.airplane.disabled",
    "defaultMessage": "disabled Airplane mode"
  },
  "activity.event.verb.dnd.enabled": {
    "id": "activity.event.verb.dnd.enabled",
    "defaultMessage": "enabled Do Not Disturb"
  },
  "activity.event.verb.dnd.disabled": {
    "id": "activity.event.verb.dnd.disabled",
    "defaultMessage": "disabled Do Not Disturb"
  },
  "activity.event.verb.dnd.policyEnforced": {
    "id": "activity.event.verb.dnd.policyEnforced",
    "defaultMessage": "enforced the DND policy"
  },
  "activity.event.verb.dndHelper.accessGranted": {
    "id": "activity.event.verb.dndHelper.accessGranted",
    "defaultMessage": "granted DND Helper access"
  },
  "activity.event.verb.dndHelper.accessRevoked": {
    "id": "activity.event.verb.dndHelper.accessRevoked",
    "defaultMessage": "revoked DND Helper access"
  },
  "activity.event.verb.wifi.enabled": {
    "id": "activity.event.verb.wifi.enabled",
    "defaultMessage": "enabled Wi-Fi"
  },
  "activity.event.verb.wifi.disabled": {
    "id": "activity.event.verb.wifi.disabled",
    "defaultMessage": "disabled Wi-Fi"
  },
  "activity.event.verb.bluetooth.enabled": {
    "id": "activity.event.verb.bluetooth.enabled",
    "defaultMessage": "enabled Bluetooth"
  },
  "activity.event.verb.bluetooth.disabled": {
    "id": "activity.event.verb.bluetooth.disabled",
    "defaultMessage": "disabled Bluetooth"
  },
  "activity.event.verb.location.enabled": {
    "id": "activity.event.verb.location.enabled",
    "defaultMessage": "enabled location services"
  },
  "activity.event.verb.location.disabled": {
    "id": "activity.event.verb.location.disabled",
    "defaultMessage": "disabled location services"
  },
  "activity.event.verb.mobileData.enabled": {
    "id": "activity.event.verb.mobileData.enabled",
    "defaultMessage": "enabled mobile data"
  },
  "activity.event.verb.mobileData.disabled": {
    "id": "activity.event.verb.mobileData.disabled",
    "defaultMessage": "disabled mobile data"
  },
  "activity.event.verb.app.blocked": {
    "id": "activity.event.verb.app.blocked",
    "defaultMessage": "blocked an app"
  },
  "activity.event.verb.app.unblocked": {
    "id": "activity.event.verb.app.unblocked",
    "defaultMessage": "unblocked an app"
  },
  "activity.event.verb.app.hidden": {
    "id": "activity.event.verb.app.hidden",
    "defaultMessage": "hid an app"
  },
  "activity.event.verb.app.unhidden": {
    "id": "activity.event.verb.app.unhidden",
    "defaultMessage": "unhid an app"
  }
});
