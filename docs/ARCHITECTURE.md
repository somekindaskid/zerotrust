# Architecture — proposed

```mermaid
flowchart TD
  U[Device owner] --> P[Android UI and system picker]
  P --> B[Backup job and local catalogue]
  B --> E[On-device authenticated encryption]
  K[Owner-held recovery material / Android Keystore] --> E
  E -->|HTTPS ciphertext and opaque IDs| A[Windows backup API]
  A --> S[Per-device ciphertext storage]
  A --> M[Minimal operational metadata]
  L[Local loopback admin] --> M
  S -->|Authenticated ciphertext download| D[Android verification and restore]
  K --> D
```

## Client

Proposed Kotlin Android app with platform file picker, durable job state and WorkManager subject to OS limits. Use Android Keystore to protect local secrets where supported; separately design a portable, owner-controlled recovery mechanism. Keep private catalogue encrypted at rest. Never require root or Google Play Services.

## Server

Proposed TypeScript/Node.js service with two separate listeners: authenticated backup API reachable only as configured by the owner; administration bound to loopback. Store opaque random identifiers and ciphertext on a dedicated directory with least-privilege OS account, quotas and filesystem protections. Keep only operational data needed to authenticate and manage storage. Never store plaintext names, contents or decryption keys.

Direct-IP HTTPS is a requirement, not permission to bypass certificate verification. Decide certificate issuance and initial trust establishment before exposure. Do not automate firewall or router changes. Local test configuration uses loopback, synthetic data and clearly labelled development credentials.

## Backup lifecycle

Owner selects files and policy; client checks source availability, encrypts, uploads resumable objects, then commits an authenticated encrypted snapshot manifest. Restore verifies the manifest and every required object on the phone before publishing restored files. A partial upload must not appear as a valid snapshot. Preserve last verified snapshots according to the owner-set retention policy.

## Disclosure

Default Windows interface cannot open backup contents. Optional voluntary export is a distinct user action: display exact selections, destination and scope on Android, obtain fresh consent, and transmit only that export. No release of a master key, unattended export or persistent unlock. Revocation prevents future export, but cannot recall files already copied to a recipient. Treat all exported files as outside zero-knowledge protection.

## Release

CI builds separate APK and Windows artifacts; tests precede signing and publication. Loof is the planned distribution host, pending confirmation of APIs and constraints. Build provenance and signed update manifest are required; use isolated CI secrets with minimum scopes. Website is optional static documentation only.
