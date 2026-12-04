# DND Helper configuration API

`GET /rest/private/configurations/{id}` returns `dndProtectionEnabled` and `dndHelperApplicationId`.
Protection defaults to false. To enable it, `PUT /rest/private/configurations` with
`dndProtectionEnabled: true` and the ID of an accessible Library application whose package is
`com.mdmesh.dndhelper`. Its latest version must be a single APK with an HTTP(S) URL and a positive version code.
The server hashes a locally hosted APK or uses the version's stored SHA-256 for an external URL.

Set `dndProtectionEnabled` to false to stop enforcement. Omitting either field on an update keeps its stored value,
so older API clients do not change the policy. To clear the selection, disable protection and send
`dndHelperClearSelection: true` without an application ID. A selected application cannot be deleted from the Library
until the selection is cleared. A copied configuration retains the policy and selection.

The server sends the policy only to agents advertising `app.dndProtection`. Older agents receive the rest of the
configuration and cannot apply the Helper policy. An enabled policy stays out of sync on such devices. The Agent
advertises this capability while it is Device Owner. If the hash cannot be
resolved, the server omits the Helper section, keeps the configuration out of sync and sends the other sections;
it never asks the agent to install unverified bytes.

When enabled, the Agent verifies uninstall protection and, on Android 11 or later, user-control protection against
Force Stop and Clear Data. Android versions before 11 cannot provide the latter protection through this API and report
an error. MDMesh releases its own recorded Block/Hide restriction on the Helper while protection is enabled; it does
not remove an unknown restriction created elsewhere. Notification Policy Access is special access: Android does not
expose a Device Owner API here to lock it against revocation. The Agent reports `access_required` when access is
missing. On a signature mismatch, disable the policy before an administrator removes the incompatible Helper; the
Agent does not send it commands or uninstall it. Temporary installation failures retry with backoff and on network
recovery; certificate or APK integrity failures wait for a corrected policy.
