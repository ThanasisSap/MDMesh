# DigiParts RustDesk remote support

Agent 614 and Server/Web use `0.6.4-digiparts.3`; upstream `CURRENT_VERSION` remains `0.6.4`.
Management requires `com.mdmesh.agent`, the existing DigiParts signature and RustDesk v3 (155003).
RustDesk repositories, enrollment, kiosk, Settings Mesh, DND, Audio Status and EPC are unchanged.

## Server setup and data

Upgrade Server/Web first. The plugin's additive Liquibase migration creates
`plugin_digiparts_rustdesk_operations`, a plugin row, permission
`plugin_digiparts_rustdesk_manage` and grants only to roles 1 and 2. Existing data is retained.
Development tests do not connect to or migrate the installed database.

Configure the external `base.url` with HTTPS. The existing trusted reverse proxy terminates TLS;
keep Tomcat inaccessible to untrusted clients. The plugin refuses HTTP-configured installations,
and the Agent's dedicated client refuses HTTP and redirects.

Provision a cryptographically random 32-byte key encoded as one Base64 line in a file outside the
source tree and database. Set server environment variable `DIGIPARTS_RUSTDESK_KEY_FILE` to its absolute
path. Restrict permissions to the server account. For Docker, mount it read-only in an operator-owned
Compose override and use its container path. Never put the key itself in Compose, SQL, source or APKs.
Back it up separately from the database. This implementation creates no real key or password.

A missing/wrong key prevents encrypted delivery without spending attempts. Revocation needs no
decryption. Before replacing a key, finish/revoke outstanding operations or re-enter their passwords
afterwards. A database restore needs the key corresponding to its outstanding ciphertext.

## Administrator workflow

The RustDesk fleet page provides authorized-device search, filters, counters, pagination and explicit selection;
the existing Settings → RustDesk permanent password section remains available. The fleet view uses stored telemetry
for the last confirmed state and reports its check time separately from the password operation state. Offline and
stale are displayed independently; older agents or APKs without password-state support report Unknown. Unknown is
never counted or displayed as Not set. Password actions require confirmation and use the same existing encrypted
operation endpoint as Settings.

The existing Settings → RustDesk permanent password section provides device search, explicit selection and set/change/revoke.
Selections persist across searches and are displayed before submission. Only enrolled, accessible,
non-wiped devices are accepted, up to 500. Any inaccessible selection refuses the whole operation
before writes. Re-enter the desired password to retry a terminal failure or add devices later.
Passwords use 8–256 UTF-16 units without trimming; ill-formed Unicode is refused instead of changed.

The Web and backend both enforce the new permission and plugin availability. Backend device access uses
existing customer/group scope checks. No admin/status endpoint returns passwords. The password input
is cleared on submission; no browser storage or telemetry receives it.

The existing device RustDesk section adds Request Remote Support, request state and password action,
outcome, attempts and time. Telemetry capture time is separate. Readings older than two minutes or with
implausible future timestamps are explicitly labelled as last reported. Launch status never proves sharing.

## Security and retries

The fork plugin owns `/rest/plugins/digiparts-rustdesk` and a dedicated table. Passwords never enter
general commands, shared configuration, telemetry, audit payloads or command results. The existing audit
route inventory does not capture these bodies. Errors are constant and never echo input. Do not enable
proxy/APM body capture for these endpoints.

Each selected device gets separate AES-256-GCM ciphertext with a fresh 96-bit nonce. Authenticated
associated data binds it to customer ID, device ID and operation revision. This model supports future
individual passwords without migrating a global shared-secret configuration. There is no retained global
template: additional selections require re-entering the desired password. Confirmed application deletes
the delivery ciphertext and retains outcome metadata. Older backups can still contain ciphertext.

Only the selected enrolled Agent's per-device Bearer credential can fetch its operation. The sole response
containing the secret is the necessary authenticated HTTPS **device delivery**, never an admin/status
response. Responses use no-store. Agent delivery uses a separate client without debug BODY logging.
Plaintext strings remain transient in JVM/Android memory and are subject to garbage collection; MDMesh
does not persist them. RustDesk manages its own protected destination password storage.

The Agent calls exactly the management URI and methods in the v3 IPC contract. Set extras contain only
String `password`; clear uses null extras; arguments are null. Only Boolean `applied=true` confirms success.
False/missing/malformed results and runtime IPC failures retry; missing permission/unsupported versions
do not apply. No exception diagnostics containing provider input are forwarded.

Revisions and per-attempt lease IDs reject stale acknowledgements. Database locks serialize changes,
delivery and acknowledgements per device. Temporary failures or lost acknowledgements retry after at
least 1, 2, 4 and 8 minutes, with five total attempts. Delivery is usable for at most 60 seconds including
network transit. Check-in scheduling determines actual arrival, so sleeping/offline devices take longer.
A crash after application before acknowledgement may repeat the idempotent set/clear. Replacing a setting
supersedes prior acknowledgements; already-delivered IPC may briefly finish before the new revision arrives.

## Employee consent and compatibility

A support request is valid for three minutes. The existing WebSocket wake nudges connected devices to
check in immediately after a password change or support request, carrying only the usual sync signal.
Offline devices pick it up at their next check-in, provided it has not expired. Only one request
can remain open per device. There is no new push transport or heartbeat change. Blocked notifications or
channels report `unavailable`. Expired requests are never delivered.

Notification Accept/Decline actions open a non-exported Agent Activity through immutable pending intents.
Only metadata is stored privately. Acceptance checks revision, elapsed-realtime deadline and boot count,
then consumes the decision once. Reboot invalidates old notifications. Declined/expired requests cannot launch.

Acceptance uses `startActivityForResult(intent, 614)` and explicit component
`com.digiparts.rustdesk/com.carriez.flutter_hbb.ManagedSupportActivity`, without extras or NEW_TASK.
RustDesk owns MediaProjection consent and foreground services. `launched` means only successful Activity
launch. The result triggers a check-in; the existing `/status` IPC reports actual readiness/capture.

Old Agents never call this plugin. Agent 614 with RustDesk v2 waits for compatibility without spending
password attempts, and resumes after upgrade. Missing telemetry defaults to unsupported/unknown in the Web.
Debug package suffixes cannot use production-only IPC.

## Real-device and isolated-database validation

- On a DigiParts-signed production-package device, set/change/revoke and verify RustDesk authentication.
- Repeat after reboot with RustDesk closed; test missing signature/permission, v2 and absent RustDesk.
- Background the Agent, request support, accept/decline, deny MediaProjection, expire offline and reboot
  before tapping. Test blocked notifications, launch failures and taps close to expiry.
- Validate OEM foreground-service/task behavior and deployed kiosk restrictions without bypassing them.
- Confirm `/status` and Web timestamps after start/stop sharing, delayed check-ins and device clock skew.
- On an isolated PostgreSQL copy, validate migration, overlapping selections, delivery/ack restarts and
  database restore/key recovery. Do not use production for this validation.
- With a temporary test password, inspect Android/server/proxy logs and command/configuration/telemetry/audit
  rows. Only the dedicated ciphertext should exist before acknowledgement; no MDMesh plaintext should persist.

No APK build, signing, commit, push or deployment is included.
