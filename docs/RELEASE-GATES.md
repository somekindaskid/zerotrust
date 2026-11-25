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
