# Roadmap

Work in small changes with acceptance tests. Do not start production deployment before gates pass.

| Phase | Deliverable | Exit gate |
|---|---|---|
| 0 | Project documentation | Requirements and open decisions captured; owner reviews. |
| 1 | Design and development scaffold | Crypto/recovery/enrolment proposals reviewed; Kotlin and TypeScript scaffolds build locally with locked dependencies and synthetic fixtures. |
| 2 | Local backup proof of concept | Explicit picker; client encrypts; server stores ciphertext; verified round-trip restore on loopback. |
| 3 | Reliable backup | Snapshot manifests, resumable upload, incremental tracking, cancellation, restart and network failure tests. |
| 4 | Device and storage management | Authentication, isolation, revocation, quotas, retention, deletion confirmation, recovery drills. |
| 5 | User interface | Minimal accessible Android UI; loopback-only admin; optional scoped export after separate consent review. |
| 6 | Release engineering | CI test/build, signed artifacts and manifests, Loof API verification, Android user-approved update, Windows update documentation. |
| 7 | Security and readiness | Threat review, independent protocol review, end-to-end negative tests, backup/restore and incident drills, documented residual risks. |

Start with a Phase 1 design review: decide minimum OS support, key/recovery model, nonce strategy, endpoint trust and storage metadata. Write an architecture decision record for each accepted choice. Use reviewable PRs for application code.
