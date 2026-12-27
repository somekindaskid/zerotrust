# zerotrust

A self-hosted, zero-knowledge backup system for Android, designed for GrapheneOS first and a Windows storage host.

**Status: local development prototype only. Not ready for real data.** The manual Android backup/restore source and local Windows-compatible ciphertext API are available; full device/Windows integration and independent security review are pending.

## Start developing

- [Android client build and local test](client/README.md)
- [Windows server development instructions](server/README.md)
- [Development wire format and limitations](docs/DEV-PROTOCOL.md)
- [Current progress and actual test record](docs/STATUS.md)

Use synthetic test files only. Loopback/USB remains the default. An opt-in [experimental HTTPS endpoint](server/HTTPS.md) requires an operator-provided certificate and explicit configuration; it is not a production release. No automatic collection.

## Planned goals

- Google-free universal Android APK for files explicitly selected by their owner.
- Windows Node.js/TypeScript server stores ciphertext, not plaintext names, contents or decryption keys.
- Separate authenticated device namespaces; one enrolled gateway per device.
- Resumable, incremental and scheduled backups, subject to Android permissions and background limits.
- On-device restoration and recovery; explicit scoped consent for any voluntary export.
- Local-only Windows administration panel; no public admin site.
- Signed, verified releases built by GitHub Actions, with separate Android and Windows distribution via Loof (integration pending validation).

## Documentation

- [Requirements](docs/SPEC.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Threat model](docs/THREAT-MODEL.md)
- [Production protocol design contract](docs/PROTOCOL.md)
- [Roadmap](docs/ROADMAP.md)
- [Agent instructions](AGENTS.md)

## Security

Only back up data the device owner explicitly selects and is authorised to copy. No hidden collection, permission bypasses, remote file discovery or silent exports. The server cannot guarantee availability against a malicious administrator or disk failure. Zero-knowledge content protection does not hide all traffic metadata. Do not commit real credentials, backup content, recovery material or signing keys; rotate credentials previously shared in chat. No production use until the design and implementation receive independent review.
