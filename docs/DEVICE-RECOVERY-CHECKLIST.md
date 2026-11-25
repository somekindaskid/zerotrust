# Device recovery and security acceptance checklist

Status: unexecuted on physical devices. Use only synthetic files, an owner-controlled test phone, and a local test server. Record device model, OS build, APK hash, server commit, results and reproducible errors. Never record keys or tokens.

- Enrol a test device with a separately retained recovery key; reject incorrect credentials.
- Back up a synthetic file and folder, restore them, and compare SHA-256 values to the originals.
- Back up a synthetic file larger than 8 MiB; interrupt connectivity and reopen the app; explicitly resume.
- Repeat an unchanged incremental snapshot and compare uploaded object counts; alter a file and verify its new content.
- Pause and discard a queued snapshot; verify that existing snapshots remain recoverable.
- Test wrong recovery key, missing chunks and tampered ciphertext. Verify that failed restores are not reported as successful.
- Test fresh installation on an owner-controlled spare device or emulator; restore using saved recovery material and authorised device credentials.
- Confirm invalid TLS certificates and incorrect hostnames fail without fallback. Confirm changing server clears entered credentials and cannot redirect a pending queue.
- Opt in and out of reminders; confirm reminders do not access files or transmit data.
- Check Windows dashboard counts, dry-run cleanup and cleanup of only stale uncommitted scratch files while server is stopped.
- Verify persistent APK signer continuity and increasing version, using an owner-managed test signing key. Reject a different signer and non-increasing version.

Independent review must cover nonce/key lifecycle, manifest authentication and rollback, storage consistency, consent and permissions, TLS enrolment, signing and update provenance, dependency risks, and failure handling. Document findings and remediation before any production deployment. An automated test run is not independent review.
