# Project status — 2026-11-25

## Windows GUI storage selection — 2026-12-28

- Added stopped-only folder picker, visible absolute storage root and local path preference under LocalApplicationData. Every GUI child operation explicitly receives the displayed root as ZT_DATA_DIR; inherited environment overrides the saved default at launch. New selection clears the old in-memory QR to avoid namespace confusion. Confirmation explains that storage includes enrolments/objects and no data is migrated or deleted. Full-root offline copy guidance in server README. No dependency added.
- Verification: PowerShell 7.4.6 syntax parser PASS, `npm test` PASS all 6 tests on Linux Node22.16, `python3 server/package-windows.py` PASS archive generation/integrity and secret/config exclusion assertions, `git diff --check` PASS. Windows FolderBrowserDialog/runtime and NTFS permission testing require the user's Windows machine. No claim of automatic migration.

## Material 3 guided Android UI — 2026-12-28

- Replaced the all-in-one dashboard with mockup-inspired dark/lavender Material 3 screens: welcome, connection/QR, recovery and completion, plus Home/Backups/Restore/Settings bottom navigation. Material buttons, outlined password-toggle fields, dialogs, progress indicator, rounded text cards and bundled vector navigation/shield icons. Centered scrollable 680 dp page cap replaces the prior two-column dashboard while retaining input views through page switches/handled configuration changes.
- Current-session successful connection and acknowledged valid recovery key gate setup. Saved pairing on reopen is labelled saved, not live-connected. Missing key redirects to recovery with a specific error instead of generic server URL guidance. Key still session-only, with separate existing-key warning/new-key consent. QR pairing, TLS, encryption and SAF consent operations remain the existing implementations.
- Animated fade/slide screen transitions and staggered card entrance respect disabled system animators. Indeterminate operation indicator and actual file-number updates, no fake percentages/ETA/speed. Live opaque object list bounded to first 100 rendered controls with full selection still available in Restore; no fabricated snapshot names/dates. Session-only last-confirmed-backup text. Scheduling, incremental and resume limitations stated in the interface.
- Dependency: Material Components 1.12.0 Apache-2.0 with updated locked AndroidX transitive tree. Added SetupFlow unit check and compiled instrumentation launch/Material-button/connection-gate check. See client README/DEPENDENCIES.md.
- Initial build found a Kotlin background-property ambiguity, fixed; initial lint found API27 navigation-bar style in min26 values, removed rather than suppressing. Final `gradle --no-daemon --console=plain :app:assembleDebug :app:lintDebug :app:assembleDebugAndroidTest` PASS with lockfile (0 errors, 45 warnings; localization, backup extraction rules, legacy layout/API items). SetupFlow standalone compile/run PASS. Existing TransportTest standalone compile/run PASS and `node --experimental-strip-types server/transport-test.ts /tmp/maticcode/transport-test.jar` PASS real Kotlin/Node encrypted round-trip and revocation. `git diff --check` PASS.
- No connected emulator/device (`adb devices` empty). Instrumentation compiled NOT executed; mockup fidelity, Material theme launch, TalkBack, animations/reduced motion, large-font/IME/window rotation and full QR/backup/restore UI behavior remain unverified on hardware. No screenshot or physical end-to-end pass claimed. Next: install APK over existing debug install; verify saved pairing, recovery guidance, navigation, QR scan and synthetic upload/restore; test a clean unpaired install for all setup gates. Production readiness unchanged.

## Scanner crash correction — 2026-12-28

- User reported crash on scanning. No attached device (`adb devices` empty), so exact device stack trace/reproduction unavailable. Inspection found JourneyApps CaptureManager directly references AndroidX ContextCompat/ActivityCompat, but its Maven POM and previous resolved lockfile omitted AndroidX Core. Decoder-only tests and compile/lint did not detect the missing runtime dependency. This is a concrete runtime defect and likely cause, not a device-confirmed diagnosis.
- Added explicit AndroidX Core 1.13.1 (Apache-2.0) and regenerated locked transitive versions. No TLS/pairing permission bypass or catch-all error suppression. Added instrumentation scanner-view initialization, helper class loading and permission-query regression check; compiled, NOT executed.
- `gradle --no-daemon --console=plain --write-locks :app:assembleDebug :app:lintDebug :app:assembleDebugAndroidTest` PASS on Linux/JDK17/Gradle8.9/SDK35. Replacement APK DEX inspection confirms scanner and ContextCompat/ActivityCompat descriptors bundled. APK rebuilt; physical camera permission/scanner lifecycle still UNRUN. Re-test on the affected device; if still failing, collect only redacted crash stack, never decoded QR/credentials.

## GUI HTTPS controls and QR pairing — 2026-12-28

- Windows GUI now explicitly selects HTTPS and its JSON file, passes the setting directly to Node, fills/editably displays the pairing endpoint, and uses structured private-process `ready` events instead of matching console prose. It launches node.exe directly, not the policy-blocked npm.ps1 launcher. Existing .cmd script policy/unsigned restrictions still follow Windows policy; no bypass added.
- Offline GUI enrolment generates the existing device credentials, stores only their hash and returns a QR matrix on the private child stream. GUI renders locally in memory, retains the latest QR across server start, and clears on explicit Clear/new enrolment/exit. Matrix is never appended to console. Start server before confirming pairing on phone. QR is reusable until revoked, not single-use/expiring/hardware binding; no recovery key involved. Details in PAIRING-QR.md.
- Android bundles a QR-only camera scanner, optional camera permission, secure scanner window, strict bounded versioned parser and explicit endpoint/device confirmation before requests. API/TLS/object-list verification must pass before existing server-bound Keystore persistence. Saved pairing cannot be silently replaced; manual entry remains available. No Play Services/remote scanner.
- Dependencies added: Node qrcode 1.5.4 (MIT, npm transitive integrity lockfile); JourneyApps 4.3.0 and ZXing core 3.5.3 (Apache-2.0, Gradle debug/test/lint lockfile). Licences/trust assumptions in DEPENDENCIES.md and PAIRING-QR.md. Build supports current Activity via deprecated IntentIntegrator; release configurations/dependency verification remain pending.
- Observed Linux Node 22.16.0/JDK 17/Kotlin 2.0.21/Gradle 8.9: `npm test` PASS all 6 tests, including private GUI enrolment/invalid endpoint/no device creation/hash persistence/revocation and structured readiness/graceful shutdown; `npm run test:https` PASS 1 integration test. `gradle --no-daemon :app:assembleDebug :app:lintDebug :app:assembleDebugAndroidTest` PASS both with initial `--write-locks` and subsequent locked build; lint 0 errors/27 warnings. PowerShell 7.4.6 GUI parser PASS.
- Standalone `kotlinc .../{Vault,ServerEndpoint,PairingCode}.kt client/tests/PairingCodeTest.kt -include-runtime -d /tmp/maticcode/pairing-test.jar` plus `java -jar ...` PASS. `QrInteropTest.kt` compiled against ZXing core, then `node --experimental-strip-types server/qr-interop-test.ts /tmp/maticcode/qr-test.jar CORE_JAR` PASS: actual Node QR matrix decoded by Android's exact ZXing core and strict Kotlin parser. CI includes both. Added Android instrumentation QR encode/decode check; compiled, NOT executed. No remote CI run claimed.
- `adb devices`: no attached hardware/emulator. Windows WinForms drawing/control runtime, camera permission denial/cancel, physical scanning, scan-to-server verification/Keystore after restart and actual Windows/cloud network path remain UNRUN. Manual check: select HTTPS config, enrol while stopped, start, display QR; Android Scan, inspect endpoint, Verify and pair, restart and test access; stop/revoke/restart and verify rejection. Test cancel/permission denial/malformed QR and refusal to replace saved pairing. GUI packaging excludes local config, certificate keys and storage. Public/production security limitations remain unchanged.

## Experimental HTTPS transport — 2026-12-27

- Added explicit opt-in `ZT_HTTPS_CONFIG` for the backup API: IPv4 bind/port, public IP or hostname identity, PEM certificate chain/private-key file paths. Validate configuration, leaf SAN/dates and matching key before opening listeners. TLS uses Node platform APIs, minimum TLS 1.2; failures do not downgrade to HTTP. No new dependencies. Default USB/loopback behavior is preserved.
- Administration remains `127.0.0.1:8788`; HTTPS serves only the existing authenticated object API. GUI inherits the setting and now labels HTTPS mode correctly. CI packages configuration/docs and runs the new TLS check on Linux.
- Added `docs/ADR-HTTPS.md` and `server/HTTPS.md` with trust boundaries, manual Windows setup, certificate/renewal requirements, router TCP 443 guidance and rollback to local mode. No firewall/router changes, certificate issuance, remote deployment or release performed.
- Observed on Linux Node 22.16.0: `npm test` PASS (4 tests); `npm run test:https` PASS (1 integration test, ephemeral synthetic cert): config/identity/mismatched key rejection, untrusted-client certificate rejection, token rejection, HTTPS object upload/read-back and no admin route. PowerShell 7.4.6 GUI parser PASS; `git diff --check` PASS. No Android changes; APK not rebuilt for this milestone.
- NOT tested: Windows HTTPS startup/GUI runtime, actual Android CA-chain acceptance, public IPv4/router/CGNAT path, public certificate provisioning/renewal. Test uses explicit synthetic CA trust, never an insecure TLS override. Production gates remain: global quota/rate limiting, reviewed recovery/nonce/snapshot/rollback/enrolment design and independent review. TLS alone does not make this a production-ready public backup service.
- Next: obtain operator choice of numeric IPv4 versus DNS identity, provision a trusted matching certificate, validate local Windows TLS, then deliberately configure TCP 443 forwarding and test on mobile data with synthetic files. Never expose 8787/8788.

Phase 1 / early Phase 2: development-only manual backup prototype. Source added; production design remains unapproved.

Implemented in source:
- Kotlin Android file picker, explicit manual backup, opaque object listing, authenticated restore to a chosen destination, confirmed permanent deletion, temporary credentials and recovery key.
- Platform AES-256-GCM encryption of names and file bytes; random object IDs and nonces; no server-side content keys.
- Node.js/TypeScript local ciphertext API, device-token isolation, quota, atomic writes, identical retry handling; offline operator CLI for enrolment/revocation/stats.
- Android Gradle project and debug-only local network configuration.

Test record:
- Local Linux Node 22.16.0: node --experimental-strip-types --test test.ts passed (one integration test covering authentication, isolation, malformed data, upload, identical and conflicting retries, read/list and deletion).
- Local JVM Kotlin: kotlinc Vault.kt VaultTest.kt -include-runtime -d vault-test.jar and java -jar vault-test.jar passed (round trip, randomized ciphertext, wrong key/ID, tampering and filename sanitization).
- Full Android build, device UI, Windows runtime, CLI integration, Android-to-server end-to-end and independent review NOT run at time of this commit.

Remaining: reviewed production crypto/recovery/TLS, Keystore storage, snapshots, folder support, resumable/incremental and scheduled jobs, admin UI, retention, consent-based export (no unattended disclosure), signed updates, release pipeline/Loof, dependency locking, full platform and adversarial tests.

No production release, signing credentials or real backup data. Use only synthetic files in local development. See DEV-PROTOCOL.md for exact prototype limits.

## Development reliability update — 2026-12-14 (review branch)

- CI: explicitly initialize the Android SDK command-line tools, install platform/build tools 35 and run debug lint with the APK build. This addresses the previous sdkmanager-not-found failure; build outcome is pending.
- Android: explicit multi-file picker (up to 20 files, 8 MiB each), sequential manual upload, confirmed/unconfirmed result counts; individual object restore remains unchanged.
- Android: up to two retries after initial upload on transport exceptions, retaining the exact encrypted payload and object ID in memory. HTTP rejection is not retried. No restart-resume, incremental tracking or background collection.
- Server: added synthetic integration tests for concurrent identical retries, quota enforcement/reclamation, two enrolled device isolation and storage persistence across restart.
- Testing: new tests and Android build/lint have not yet been observed passing. Previous Windows CI passed on 2026-11-25; Android failed before Gradle build; Loof upload skipped. Physical device test and independent security review remain outstanding.

This branch does not alter production protocol assumptions, storage exposure, key persistence or release signing. Remains a loopback-only synthetic-file development prototype. Do not treat partial batch results as a committed snapshot or use with real data.

## UI and local operator update — 2026-12-14 (review branch)

- Prior CI run 49263824601: Windows integration and packaging passed, including the new reliability tests; Android setup failed while trying to install obsolete SDK package tools; Loof skipped.
- Android CI now locates the existing runner sdkmanager directly and installs only the required SDK platform and build tools. New build result pending.
- Android: monochrome dashboard, distinct connection/recovery/backup/restore sections, density-aware spacing, accessible status updates and disabled controls while an operation runs. No change to encryption, consent or storage access.
- Windows: separate loopback-only read-only dashboard on 127.0.0.1:8788, per-start random operator password, host/origin checks, no-store and restrictive CSP. Displays backup listener state and enrolled device storage counts; never reads ciphertext contents or exposes token hashes. Enrolment and revocation remain offline CLI operations.
- Added dashboard auth and metadata-only response tests, updated Windows packaging. New tests and Android visual/device checks not yet verified. Production protocol approval, folder backups and secure persistent pairing remain pending.

## Local pairing and folder archives — 2026-12-14 (review branch)

- CI run 49279465205 passed Android debug APK and lint, Windows integration tests (including dashboard) and packaging at commit 236559ea. Both development artifacts available in GitHub Actions; Loof skipped on PR.
- Optional explicitly confirmed local pairing: verify the existing local device credentials against the backup API, save device ID and token encrypted under an Android Keystore AES-GCM key, reload on app reopen, and explicitly forget before replacing. No content/recovery key persistence, no silent re-enrolment, no remote identity verification, no factory-reset persistence. Server revocation remains separate.
- User-selected SAF folder, manual review and confirmation, bounded recursive archive (100 entries, depth 12, raw and ZIP size 8 MiB maximum). File names and archive contents encrypted via the existing dev Vault format. Restore saves one authenticated ZIP; automatic extraction, snapshots, large-folder chunking and incremental backup remain pending. No persistent folder permission or background scanning.
- Added dependency-free Android instrumentation checks for credential persistence/forget, ZIP contents, unsafe names and size bounds, configured CI compilation. New revision build and physical device checks not yet verified. Remain loopback-only, synthetic data only; production protocol and security review remain open.

## Adaptive Android windows — 2026-12-14 (review branch)

- Single APK adapts to available content width: compact below 720 dp, two-column tablet at 720–1199 dp, centered two-column desktop at 1200 dp and above, maximum panel content width 1280 dp. Breakpoints are content width after surrounding padding/insets, not physical display size.
- Activity explicitly supports resizing, split-screen and orientation/screen-size configuration changes. The responsive container keeps the same child views rather than recreating the form during reflow; session input, selection and active operations remain in memory across these handled changes. Process death or other activity recreation is not covered.
- API 30+ system-bar, cutout and keyboard insets; keyboard-focusable buttons and existing touch controls. Added instrumentation checks for layout breakpoints, child position and identity across resize. No extra dependencies, permissions or backup protocol changes.
- Prior CI run 49280421592: server tests and packaging passed; Android was still building when checked. New responsive revision and actual tablet, Android desktop mode, rotation and Waydroid/device tests remain unverified. Development-only loopback restrictions unchanged.

## Connection settings and native Windows GUI — 2026-12-14 (review branch)

- Prior CI run 49280940219 passed Android compilation/lint and Windows integration tests; responsive APK and Windows ZIP published as development artifacts. Physical-device tests still outstanding.
- Android: editable server URL, HTTPS using platform trust/hostname verification, loopback-only cleartext, connection test, more specific errors, endpoint-bound Keystore pairing with backwards-compatible local address. Redirects refused. The development server itself remains loopback-only; direct LAN HTTPS gateway is not implemented.
- Windows: native WinForms control window and double-click launcher for local start/stop, enrolment, revocation, stats and existing web dashboard. Graceful stop uses private stdin; operator lock retained until normal shutdown. No new listeners, firewall changes or production access. Package includes GUI scripts; CI checks PowerShell syntax, server lifecycle test and Android instrumentation compilation. New CI and GUI/device runtime tests not yet verified.

## Verified local transport milestone — 2026-12-27

Inspected the clean `development-reliability-2026-12-14` branch at f67fdf9. Earlier branch work already supplied endpoint settings, endpoint-bound Keystore credentials, bounded SAF folder ZIPs, adaptive panels and a native WinForms controller. Those source features do not establish device or Windows runtime verification.

Changes:
- Extracted the actual Android HTTP path into dependency-free `BackupTransport.kt`, shared by file/folder uploads and restore. Require expected status and media type, bound response sizes, refuse redirects, preserve TLS verification/timeouts and retain identical ciphertext for transport retries.
- Confirm upload only after immediate authenticated API read-back matches the complete original ciphertext. Verification failures remain unconfirmed; no automatic deletion. Additional bandwidth is one full object download per upload. This is not a durability or snapshot guarantee.
- Connection testing and remembered pairing now require a well-formed object-list response with valid unique IDs, rather than accepting an arbitrary 2xx page.
- Added JVM fault tests and real Kotlin-to-Node integration, plus a separate CI job with checksum-pinned Kotlin 2.0.21 test compiler (Apache-2.0). No new application dependencies or cryptographic format changes.

Observed checks on Linux x86_64, Node 22.16.0, JDK 17.0.21.1, Kotlin 2.0.21, Gradle 8.9, Android SDK 35:
- `npm test` in `server/`: PASS, all four integration tests (storage/auth/isolation/retry/deletion, quota/restart, admin isolation, CLI GUI-mode shutdown/lock cleanup).
- `kotlinc client/app/src/main/java/life/zerotrust/dev/Vault.kt client/tests/VaultTest.kt -include-runtime -d /tmp/maticcode/vault-test.jar` and `java -jar /tmp/maticcode/vault-test.jar`: PASS.
- `kotlinc client/app/src/main/java/life/zerotrust/dev/{Vault,ServerEndpoint,BackupTransport}.kt client/tests/TransportTest.kt -include-runtime -d /tmp/maticcode/transport-test.jar` and `java -jar /tmp/maticcode/transport-test.jar`: PASS. Valid read-back, endpoint rejection, corruption, oversized/wrong-type/204 responses, HTTP rejection, redirect refusal and dropped-acknowledgement identical retry.
- `node --experimental-strip-types server/transport-test.ts /tmp/maticcode/transport-test.jar`: PASS. Actual Kotlin Vault/transport to Node storage; encrypted disk object excludes synthetic name/content; authenticated restore equals source; removing device authorization rejects subsequent access. Does not test CLI revocation or a physical phone.
- From `client/`, `gradle --no-daemon :app:assembleDebug :app:lintDebug :app:assembleDebugAndroidTest`: PASS. Debug APK and instrumentation APK compiled; lint 0 errors, 24 warnings (backup extraction rules, layout allocations, missing icon and localization). Compiler also reports existing deprecated window APIs.
- PowerShell 7.4.6 `System.Management.Automation.Language.Parser::ParseFile` on `server/zerotrust-gui.ps1`: PASS syntax on Linux. No WinForms runtime execution.
- `adb devices`: no attached emulator or physical device. No Android instrumentation runtime, Android-to-Windows, LAN/TLS or Windows GUI/runtime result is claimed. New GitHub Actions job has not run remotely in this session.

Remaining gates: production server TLS/certificate provisioning and enrolment remain pending reviewed design decisions. Existing server remains loopback-only. Recovery key is not persisted; loss prevents restore. Folder restore still writes one authenticated ZIP, not a restored directory tree. No restart-resume, incremental snapshots, cancellation UI, scheduled jobs, rollback protection or independent protocol review. GUI readiness still matches console text. Android extraction-rule warning needs follow-up for paired credential transfer behavior.

Next steps: review endpoint trust/recovery design before network exposure; replace GUI readiness text matching with a private structured lifecycle channel; run the documented disposable-device tests and Windows UI checks. For actual device validation: build/install both APKs, run `adb shell am instrument -w life.zerotrust.dev.debug.test/life.zerotrust.dev.LocalDevelopmentChecks`, then use `adb reverse tcp:8787 tcp:8787`, explicitly pair, restart the app, select a synthetic folder, upload, restore the ZIP to a different destination, compare its entries/content, stop server, revoke via CLI, restart and verify rejection. On Windows run `npm test`, launch `zerotrust-gui.cmd`, enrol/start/stop/stats/revoke and check lock cleanup after normal and failed startup. These remain unrun manual checks.
