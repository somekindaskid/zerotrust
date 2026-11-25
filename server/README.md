# Windows server

Planned self-hosted Node.js/TypeScript ciphertext storage API and separate local-only administration UI. Enforce authenticated per-device namespaces, bounded requests, generated storage IDs, quotas, atomic publication and explicit retention policies. No plaintext file contents, filenames, folder paths or decryption keys. Run as a dedicated least-privilege account.

Initial development binds only to loopback and uses synthetic data. Decide TLS enrolment and certificate validation before any network exposure. Do not automate port forwarding, disable security controls or add a public admin site. See ../docs/ARCHITECTURE.md and ../docs/THREAT-MODEL.md. No source code or deployment instructions yet.
