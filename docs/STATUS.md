# Project status — 2026-11-25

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
