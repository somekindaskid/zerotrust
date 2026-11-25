# Protocol — design contract, not implementation

Version 0.1 draft. No interoperable wire format approved. Do not implement a new cryptographic construction based only on this document.

## Cryptographic requirements

AES-256-GCM authenticated encryption through maintained libraries. Ensure uniqueness of nonces per key across concurrency, retries, process restart, snapshots and recovery; reject unsafe state. Specify key separation, randomness, authenticated context, encoding, size limits and version handling in a reviewed design before implementation. Never derive keys from a short PIN alone. Device authentication secrets and encryption keys have separate roles. Keep recovery material under owner control, never on the server in recoverable plaintext. Test wrong-key and corrupted-tag failures without releasing plaintext.

## Logical entities

Device identity and enrolment credential; opaque backup object; encrypted snapshot manifest; upload session; retention state; signed release manifest. IDs must not contain original file paths, names or hashes of plaintext that permit cross-user equality tests. No cross-device deduplication. Metadata retained on the server must be documented.

## Candidate API families

- Enrol/revoke: owner-approved enrolment, explicit gateway identity, scoped credentials, revocation.
- Upload: create authenticated session, send bounded ciphertext chunks, query status, complete idempotently.
- Snapshot: publish completed encrypted manifest, list opaque snapshot references, retrieve authenticated ciphertext.
- Delete: owner-authorised requests, retention rules and explicit confirmation.
- Health: minimal unauthenticated information, if any; detailed administration only via loopback interface.

Exact methods, paths, request schemas, error codes and storage transactions remain pending. Every operation must validate credentials, namespace, bounds and state. Never trust a caller-supplied filesystem path. Retrying an upload may reuse identical stored ciphertext, never re-encrypt different data under the same key/nonce pair.

## Restore and recovery

Authenticate manifests and referenced objects before publishing data to the selected destination. Define rollback detection, atomic publication, filename collision handling and limits. Recovery must work after reinstall/factory reset with a separately saved recovery secret and authenticated access to ciphertext. If no valid key exists, restore must fail safely; server cannot reset content encryption.

## Update protocol

Design a signed, canonical release manifest with version, platform, URL, artifact digest, size and signing identity; verify signature with trusted public key and reject invalid, incompatible or rollback releases. Android package manager additionally verifies package/signature continuity; installation requires user consent. Windows updates require explicit operator approval. Provider integration and key rotation procedures remain pending.

## Acceptance

Protocol review, known-answer and tamper tests, nonce/restart tests, namespace authorization, interrupted uploads, corrupted manifests, recovery and signed-update negative tests must pass before deployment.
