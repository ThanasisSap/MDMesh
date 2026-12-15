# DigiParts upstream integration review

Review date: 2026-12-15. This records the integration prepared before the final merge commit.

- Original DigiParts commit: `7b8215d1908a3fbace1671f75eb7c84d4515225b` (Agent 614).
- Backup: `backup/digiparts-agent614-7b8215d1-20261214`.
- Integration branch: `integration/digiparts-upstream-f1fae8de-20261214`.
- Incoming upstream commit: `f1fae8de00030f89c2aa522e2fbc3aba94664491`.
- Original divergence: 16 DigiParts commits and 66 upstream commits. The merge remains uncommitted.

## Conflict review and preservation

The 24 conflicted files were resolved by combining their changes, then reviewed against the original DigiParts
tree and upstream. No whole-file ours/theirs resolution was used.

| Area | Resolution |
| --- | --- |
| Agent application and dependency injection | Keep DND reconciliation, remote support and periodic restriction reapplication alongside upstream kiosk workers, overlay monitoring and pending-install tracking. |
| Configuration application | Use upstream sections and package-scoped permission refresh, with a DigiParts adapter for DND/Block/Hide. Preserve complete configuration outcomes when a package refresh updates only some keys. |
| Kiosk and launcher | Combine upstream HOME/setup-wizard, overlay, install-wait and Factory reset race fixes with DND app-control ownership and protected-package handling. |
| Protocol and tests | Retain DigiParts protocol 1.16 and optional fork fields; include upstream optional `dynamic.kioskWaitsFor`. Adapt tests and fakes to the new signatures and event overloads. |
| Server configuration | Keep upstream snapshot reads, configuration-name validation and permission capability reporting, together with fork DND validation and restriction-only app handling. Retain both sets of migrations. |
| Console | Keep enrollment, audio, activity, restrictions and live outcomes while incorporating upstream command attribution, status and UI changes. Use shared SDK translation exports and extracted messages without relaxing import/i18n guards. |
| Installer checks and docs | Keep upstream signature-test improvements and both sets of upgrade instructions. Move the fork's Unreleased notes into fragments. Two identical entries already present upstream were not duplicated. |

The source audit found no missing path from the original DigiParts tree among the files touched by its custom
commits. The historical `DndAttemptGateTest.kt` deletion belongs to the earlier DigiParts commit `cfe12bc4`, not
this integration.

The RustDesk fork plugin, password-delivery/support core, RustDesk console extension, DND Helper module, Agent
version/signing configuration and `docker-compose.digiparts.yml` retain their original DigiParts content. The
RustDesk consent activity now uses the Agent's shared dialog lifecycle; Accept/Decline and expiry decisions remain
with the existing support manager. No automatic RustDesk installation fix was added.

Managed enrollment, secure password transport/storage boundaries, DND/Settings Mesh, kiosk/launcher protection,
Block/Hide, permissions, read-only audio, offline activity/event IDs and deployment isolation remain represented
in the merged code and their relevant tests. Real-device validation has not been performed.

One deliberate upstream status change is retained: permission rules wait while an app is being installed, but
fail when the app is genuinely missing until it arrives. Block/Hide for a missing app remains protected/deferred.
See [UPGRADING.md](UPGRADING.md) for this distinction and the new configuration-name uniqueness requirement.

## Existing validation results

These are results already obtained during integration; the final review did not rerun successful builds/tests.

| Plane/check | Recorded result |
| --- | --- |
| Server | Maven 3.9.9 `-B -pl server,plugins/fork/digiparts-rustdesk -am package` succeeded on the merged working-tree snapshot in Linux. 207 suites, 1,613 tests, zero failures/errors, 47 existing skips. The skipped integration cases require PostgreSQL/Docker. |
| Server Windows failures | Symlink creation was refused on Windows. The corresponding tests passed in the full Linux run without exclusions. Old test doubles were updated for snapshot reads and event overloads; these were actual test integration errors, not symlink limitations. |
| Web | `npm run build` succeeded. The full Vitest run passed 114 files: 1,570 passed tests, two existing expected failures and one skip. SDK snapshots were updated for additive translation exports. |
| Android builds | Agent and DND Helper `assembleDebug` and `assembleRelease` succeeded. Release signing configuration was not changed; the Agent release artifact is unsigned. |
| Android tests | Full core run: 912 tests, one failure and one skip. Full app run: 693 tests, one failure subsequently corrected in the consent-dialog test and confirmed by targeted rerun. Other requested proto/devicepolicy/policy/kiosk/helper suites completed without reported failures. |
| Android targeted rerun | Core configuration/reporting tests passed. The core rerun had 104 tests with only the same DataStore failure. All four selected app dialog tests passed. |
| Other completed checks | Upstream licence headers passed for 506 files. Syntax checks passed for the three conflicted shell scripts. |

The WAR is available locally at `server/target/launcher.war`; APK outputs remain under the Android modules'
normal `build/outputs/apk/` directories. No artifact was installed, published or deployed.

## Pre-existing detekt findings

Detekt remains **failed**, with 58 findings. Running the same check against an isolated copy of the original
Agent 614 produced 67 findings. Comparison by rule, relative file path and message, including multiplicity, found
**zero new findings** in the final integration. The upstream `config/detekt/baseline.xml` was retained unchanged;
no baseline entries were added and no checks were disabled to obtain a successful result.

| Rule | Remaining findings |
| --- | ---: |
| MaxLineLength | 29 |
| MagicNumber | 6 |
| CyclomaticComplexMethod | 4 |
| TooGenericExceptionCaught | 4 |
| WildcardImport | 4 |
| ReturnCount | 3 |
| LongMethod | 2 |
| UnusedParameter | 2 |
| ComplexCondition | 1 |
| LongParameterList | 1 |
| NestedBlockDepth | 1 |
| TooManyFunctions | 1 |

Most remaining findings are in `HelperReconciler.kt` (21), `AppRestrictions.kt` (5), `InstallManager.kt` (4) and
`CheckInService.kt` (4). The local Gradle report at `agent-android/build/reports/detekt/detekt.html` contains the
individual locations and messages. Addressing these inherited findings remains separate work; the integration
is not an all-green quality result.

## Pending DataStore test

`com.mdmesh.core.store.AgentDataStoresTest` / `a reader during writes never takes a write in progress for damage`
failed in both the full Windows run and the targeted rerun. The write fails with `MirrorUnwritable`, caused by
`java.nio.file.AccessDeniedException` while atomically replacing
`mdm_identity_mirror.preferences_pb.tmp` with `mdm_identity_mirror.preferences_pb` through
`okio.NioSystemFileSystem.atomicMove` / `Files.move`.

This is the only remaining observed Android test failure. It is observed on Windows; a Linux execution of the
same JUnit class was not completed, so a platform-specific cause is not yet confirmed. Exporting the existing
test classpath succeeded, but that is not a test result. No DataStore implementation change, test exclusion or
weakened assertion was made to hide the failure.

The pending items are this test, the inherited detekt debt, the skipped database/container cases and real-device
validation. The final merge commit remains for manual review. There has been no commit, push or deployment.
