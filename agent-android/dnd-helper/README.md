# DigiParts DND Helper

Version 1.0.7 (versionCode 8) changes only the displayed app, notification and listener name to Settings Mesh.
The package, component names, permissions and behavior remain those of 1.0.6; target SDK stays 34.

The Helper targets Android 14 (API 34). Install it with the same signing certificate as the Agent and grant Notification Policy Access in system settings. The Helper starts disabled; its signature-protected explicit command receiver accepts Enable, Disable and GetStatus from apps signed with the same key. The Agent's HelperClient checks the Helper's signing certificate before sending a command. Both APKs must use the existing release key for upgrades.

The enabled state survives reboot and app upgrades. When enabled, the Helper starts a special-use foreground service and retries DND changes using the 1.0.1 retry cycle, including the five-second safety check. Status includes version, policy access, running service, enabled state, actual interruption filter, last observed successful DND deactivation and last error. Android may refuse a background foreground-service start; the resulting error is reported and the enabled policy remains stored. Opening the Helper does not change policy.

The Agent's HelperProtection preserves other protected packages and exposes an administrator operation to release only the Helper's uninstall and user-control restrictions. User-control protection requires Android 11 or later. These APIs require Device Owner.

Validate installation, upgrade, boot and foreground-service restrictions on the target firmware. Notification Policy Access and DND behavior depend on Android and OEM rules.

From agent-android run `./gradlew :dnd-helper:testDebugUnitTest :dnd-helper:assembleDebug`.

The Agent's `HelperReconciler` is the integration point for a future configuration adapter. It accepts an approved
enabled, disabled or removal policy; enabled and disabled policies require the APK URL, exact version code and SHA-256.
It stores the last policy locally, rechecks it when the Agent service starts and when connectivity returns, and reports
`access_required` when Notification Policy Access is missing. No configuration source is connected yet. APK signing
must match the Agent's current signer; mismatches are reported without removing the installed app. Installation uses
the existing installer and has at most three download attempts per unchanged policy, including across restarts. A new
policy resets that limit. Uninstall failures restore the Helper's app protections.

Version 1.0.6 (versionCode 7) sends explicit signature-protected state events to the Agent. Agent 610 also reads the Android listener grant registry every 15 seconds while its foreground service runs, independently of Helper execution. The first observation establishes a baseline; later grant/revoke transitions enter the existing offline queue and leave through normal check-ins.
