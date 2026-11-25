# Product specification — draft 0.1

## Scope

Personal, self-hosted backups of owner-selected files on Android. GrapheneOS-first, universal APK (supported Android versions and ABIs to be confirmed), no Google Play Services. Windows server runs Node.js/TypeScript. Minimal monochrome UI; accessibility and readable status indicators are required.

## Functional requirements

| ID | Requirement | Acceptance criterion |
|---|---|---|
| F01 | Explicit file/folder selection | Android's system picker grants only user-selected access; revoke removes future access. |
| F02 | Enrolment | User confirms server identity and enrols a single gateway per device; no default passwords or silent re-enrolment. |
| F03 | Backups | Manual and user-configured scheduled jobs; visible status, pause/cancel, configurable network conditions and retry. |
| F04 | Incremental/resumable | Changed files only within an owner-controlled namespace; interrupted transfers resume without nonce reuse or plaintext exposure. |
| F05 | Restore | User selects a snapshot on the phone, verifies authenticity and restores to a user-selected destination. |
| F06 | Device isolation | Each device has its own authenticated namespace; server rejects cross-device reads/writes. |
| F07 | Consent | Any optional export from phone to local Windows UI is initiated or explicitly approved on the phone, specific to selected files and time; deny by default. |
| F08 | Deletion | Clear confirmation, retention policy, soft-delete/recovery where configured; no claim that host administrator cannot delete disk data. |
| F09 | Local admin | Loopback-only administration interface, separate from remote backup API; show storage quota, health and encrypted object counts. |
| F10 | Updates | Check signed release metadata; verify artifact and package identity; user explicitly approves Android installation; same package/signing identity for in-place update. |
| F11 | Recovery | Owner-held recovery material supports new-device restore; server alone cannot recover keys. Test loss and invalid recovery cases. |

## Nonfunctional requirements

Encrypt file contents, paths and manifests on Android before upload. AES-256-GCM is the agreed authenticated cipher; nonce strategy, key lifecycle and serialization require review. HTTPS authenticates the enrolled endpoint, including direct-IP use with valid identity verification. Never ignore TLS errors. Reject malformed/oversized requests, enforce quotas, redact logs, use safe generated object names and atomic publication of completed backups.

No hidden collection, root, accessibility-based file harvesting, remote discovery, public admin site, automatic third-party disclosures or decryption service on the Windows host. Device owners may stop jobs and revoke enrolment. Offline recovery must not depend on a hosted service.

## Open decisions

Minimum Android version, supported Windows editions, certificate provisioning, recovery and key management, object format, metadata leakage/padding trade-offs, database/storage layout, retention defaults, Loof provider API and update trust anchor. No production data until decisions and security tests are complete.
