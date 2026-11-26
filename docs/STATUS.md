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

## Recovery and storage branch

Added device-scoped recoverable trash, quota accounting for trash, Android trash selection and recovery, and offline rotation of active device access tokens. Added integration assertions for trash listing, isolation, rejected reuse of trashed IDs and restoration. These branch changes have not yet been built or executed in CI; earlier test claims are historical and have not been independently reproduced in this turn. No production readiness claim. Full build, Loof endpoint validation, platform/device tests, persistent keys and reviewed production protocol remain outstanding.

### Local credential storage and build gate

Implemented explicit opt-in Android Keystore-backed credential save/load/clear and added Gradle JVM encryption test integration to CI. The branch adds JUnit 4.13.2 (EPL-1.0); dependency verification/locking still needs review. No new production endpoint, automatic backups or unattended collection. The JVM test is configured but not yet executed in this turn; device Keystore behavior, full APK, Windows tests and Loof upload are unverified. Loof API documentation could not be independently retrieved; verify provider endpoint and authentication before relying on uploads.

## Manual snapshot milestone

The previous development build (CI run #6) passed Android compilation, Android JVM tests, Windows server integration tests and packaging. The owner subsequently confirmed both Loof uploads. Snapshot changes are new and not yet verified by CI.

Added explicit multi-file and folder selection, confirmation before folder traversal, bounded one-archive snapshots, versioned authenticated snapshot envelopes, snapshot ID listing, verified ZIP restore, and server/JVM test cases for snapshot handling, tampering and limits. No new third-party runtime dependencies. Folder hierarchy is recorded as relative paths in the encrypted manifest; archive output is flattened to safe unique names. The server can see the snapshot format marker and opaque ID, not the names or contents. No unattended collection, automatic scheduling, production network exposure or remote disclosure. Incremental/resumable uploads, rollback-resistant history and device UI tests remain pending.

## Streaming snapshot milestone

Added 4 MiB streaming ZIP chunks, authenticated ordered manifests published last, per-request retries without re-encryption, bounded source/manifest parsing, manual restore with per-chunk verification, progress display, and operator-configurable device quotas. Development targets are up to 8 GiB and 256 files (subject to quota, archive overhead and object limits). Server CLI default quota changed to 1 GiB. Added JVM test using a 9 MiB synthetic incompressible file, tampered/missing chunk and invalid manifest checks, failed-upload publication test, plus server test assertions for chunk storage and listing. New tests and APK have not yet been run; no claim that 8 GiB has been exercised. Existing old-format compatibility is intended and covered by earlier tests, pending CI. No new runtime dependencies. Persistent resume, incremental backups, safe orphan/retention cleanup, complete restore publication, device testing and production protocol review remain pending. Current scope is explicitly local, manual and synthetic.

## Reliability, management and release tooling

CI run #12 on the previous streaming commit c44dd83 passed Android encryption tests and APK compilation and Windows tests/packaging; Loof was skipped on the observed PR run. New changes: encrypted local queue with explicit restart resume, pause and discard; read-only Windows dashboard with storage counts and quota; protected individual chunks from ordinary deletion; offline Ed25519 artifact metadata signing and verification; CI packaging and test integration. No new runtime dependencies. Added synthetic restart/negative tests, storage-report tests, release signature tests, chunk-deletion tests and a Windows PowerShell parser check. New tests have not yet run. Dashboard interaction and Android queue behavior on-device remain unverified. Partial preparation cannot resume. Incremental backups, scheduling, safe orphan cleanup, trusted HTTPS, production key/nonce review, signed APKs, rollback-resistant update checks, end-to-end device recovery and independent review remain open. No production readiness claim.

## Next-gates development milestone

CI run #14 (previous reliability commit 0c3a6c2) passed Android and Windows jobs; the observed pull-request run skipped Loof. New work: explicit incremental archive-chunk reuse from an authenticated baseline, opt-in daily/weekly reminders, four-tab Android interface, strict HTTPS endpoint selection and access verification, optional loopback TLS listener, origin-bound settings and pending queues, operator-locked cleanup of uncommitted scratch files, optional isolated persistent APK signing job and preliminary local APK identity/version checking. Added incremental, endpoint and scratch cleanup tests. New CI results, real device interaction, certificate deployment and actual signing with owner-controlled secrets are not yet verified.

Limitations: incremental mode reads all selected source data and downloads baseline chunks to compare and authenticate them. It can avoid uploads of unchanged same-position archive chunks, not arbitrary changed-file-only upload. Reminder jobs never access files or upload data. Scratch cleanup cannot safely identify committed orphan chunks because the manifest references are encrypted. No automatic install, online update trust root, verified production enrolment, full autonomous scheduling, production remote listener or independent audit. New features remain development-only. Use synthetic data.

## Incremental backup and interface milestone

The preceding reliability build (CI run #14, commit 0c3a6c2) passed Android and Windows jobs. The observed PR run skipped Loof. This new milestone has not yet passed CI.

- Explicit incremental snapshots reuse same-position, identical authenticated compressed ZIP chunks from an owner-selected baseline. The client downloads and authenticates baseline ciphertext, and confirms equality before skipping a new upload. This is chunk reuse, not a complete per-file incremental catalogue. Local disk space is still required for the pending archive, and older timestamped archives may not deduplicate efficiently.
- Opt-in daily/weekly Android reminder jobs only notify. They do not read files or initiate transfers; unattended scheduled backups remain unimplemented.
- Four-tab Android interface, confirmed HTTPS origin, OS certificate/hostname validation, and endpoint-bound encrypted settings and pending queues. Server supports an optional certificate and key while retaining loopback-only binding. Secure production enrolment, trusted certificate provisioning and real network/device verification remain outstanding.
- Offline cleanup supports dry-run and explicit apply for stale uncommitted server scratch files only. Referenced and orphaned published chunks are retained because encrypted manifests prevent the server from proving reachability. Do not run blind chunk garbage collection.
- Optional manually dispatched persistent development APK signing uses an owner-managed signing environment and key, not committed credentials. Local APK metadata checks compare package, signing identity and increasing version; they do not install updates or replace Android package verification. A trusted online update channel and actual signing configuration remain pending.
- UI insets and endpoint-change handling corrected; endpoint validation and incremental reuse tests included. Device recovery and independent review remain required. No production release.

## GrapheneOS-inspired UI pass

Added charcoal/lavender native Android controls, bottom navigation, Home dashboard, first-run welcome, simplified backup actions, loading indicator and authenticated snapshot history (bounded to 50 entries). Snapshot labels and sizes derive from decrypted manifests; no fabricated statistics. Existing encryption and explicitly selected file flow retained. This is a native Views implementation inspired by Material 3, not the full Compose Material 3 library. Multi-step onboarding, paginated history, exact progress percentages and physical-device visual/accessibility testing remain pending. New build not yet verified. No new dependencies.

## Guided onboarding

Added three-step server verification, recovery-key entry/generation with separate-copy acknowledgement, and optional Keystore-backed credential save. First-run and repeat setup supported. Server credentials are not committed to the main UI until setup finishes. Existing backup protocol unchanged. CI and device validation pending; no claim of successful physical-device testing. Persistent APK signing remains optional and requires operator-provisioned secrets; signed online update trust anchor remains undecided.

## Windows dashboard visual refresh

Restyled the existing local read-only Windows Forms dashboard to match the Android charcoal/lavender design, with a responsive grid, enrolled/revoked counts and scan timestamp. No remote listener, credential display or new dependencies. Windows visual/runtime validation pending; installer and interactive device management remain outstanding. Existing CLI remains the operator interface.

## Operator tools and development update verification

Local Windows dashboard now invokes existing locked CLI for confirmed enrolment, access-token rotation and revocation. Credential output is displayed only in a local dialog; no content keys are requested. Installer copies an explicit allowlist into a new per-user directory without overwriting existing installations or migrating backups. Launcher retains loopback-only server and requires explicit invocation. CI parses scripts and exercises install/refusal to overwrite.

Optional persistently signed APK job now requires the expected signing-certificate SHA-256 in the protected environment and checks the actual APK signer. No key has been provisioned by this change. Android Settings now offers explicit selection of an independently trusted Ed25519 public key, signed release manifest and local APK, then verifies manifest signature, digest, size, package and increasing version. Ed25519 platform support is required and fails closed when unavailable. Synthetic JVM rejection tests added. This is local verification only, not a trusted online channel or an installer handoff. No automatic backup, remote listener, or protocol change. New builds and physical Windows/Android testing are unverified at commit time.

## Build repair and resume reconciliation (2026-11-26)

CI run #26 passed Android compilation and JVM tests plus four Windows Node integration tests, but failed PowerShell parsing because a source-edit replacement expanded the regex terminator into trailing script text. Fixed the malformed guard; new CI still required. Upload resume now revalidates all acknowledged chunks using exact ciphertext equality, retransmits identical missing chunks before manifest publication, and fails on conflicts. Added a synthetic missing-chunk regression test. Progress uses authenticated archive byte totals during upload/resume/restore, with indeterminate preparation. Progress represents processed archive bytes, not actual network traffic; it can reach 100% before final manifest publication. No production rollback-proof protocol, file-level incremental catalogue, interrupted restore continuation, or unattended transfers claimed. No signing secrets provisioned, no remote exposure, no real data. New tests remain unverified until CI completes.
