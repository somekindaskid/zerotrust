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
