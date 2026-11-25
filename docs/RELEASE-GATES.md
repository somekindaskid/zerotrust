# Remaining release gates

Development builds only; no sensitive data. Passing CI is necessary, not a production security review.

| Gate | Required evidence |
|---|---|
| Reliable backups | Device interruption/restart tests, resume reconciliation, incremental tracking, explicit scheduling and cancellation, safe orphan cleanup. |
| Restore | Missing/tampered chunk rejection, sufficient disk handling, safe destination publication, recovery on a clean installation with owner-held key. |
| Device/storage | Quotas including trash and incomplete data, safe retention, revocation, local administration tests, dedicated disk and filesystem permissions. |
| UX | Accessible Android screens, user-visible backup state, Windows dashboard testing, explicit consent for any optional export. |
| Transport | Reviewed enrollment and certificate validation; no cleartext remote connections or disabled certificate checks. |
| Cryptography | Independent review of key hierarchy, authenticated manifests, nonce lifecycle, rollback detection and recovery. |
| Updates | Protected signing keys, persistent APK package signature, signed metadata trust root, monotonic versions, explicit owner-approved installation, tampered/rollback negative tests. |
| Operations | Dependency locking and provenance, scoped CI credentials, incident/restore drills, documentation of remaining risks. |

Until these gates pass, keep the server loopback-only, use synthetic data, and do not promote development artifacts to a production release.

## Evidence checklist for next-gates milestone

- Synthetic incremental test: unchanged source yields reused authenticated chunks; corrupt baseline must reject.
- Synthetic scratch cleanup test: dry run, exact temporary-name filter, age gate and preservation of committed/trash objects.
- Device test: enrol with valid TLS endpoint, reject wrong certificate/hostname and invalid token, verify endpoint change clears credentials, verify origin-bound queue rejection.
- Device test: choose synthetic files, prepare/pause, restart, resume, compare restored ZIP bytes, repeat unchanged with incremental mode, then change a source and restore both versions.
- Device test: enable/disable reminders, confirm notifications never read files, and check behavior after reboot.
- Release test: provision an owner-managed development keystore, build two increasing versions, confirm identical certificate fingerprints, verify package continuity and system installer behavior. Do not use production or real backup data.
- Independent review: assess key/nonce lifecycle, rollback protection, encrypted-reference garbage collection, transport enrolment, Android lifecycle, release trust and restore atomicity. This evidence must come from real device testing and an independent reviewer; CI alone is insufficient.

Current milestone does not close these gates.
