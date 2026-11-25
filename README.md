# zerotrust

A self-hosted, zero-knowledge backup system for Android, designed for GrapheneOS first and a Windows storage host.

**Status: Phase 0 — design only. Not ready for real data.** No application, cryptographic implementation, or production release exists yet.

## Goals

- A Google-free universal Android APK that backs up files explicitly selected by their owner.
- A self-hosted Windows Node.js/TypeScript server that stores ciphertext, not plaintext, filenames, folder structures or decryption keys.
- Separate authenticated device namespaces and one enrolled gateway per device.
- Resumable, incremental and scheduled backups, subject to Android permissions and background execution limits.
- On-device restoration and recovery, with explicit, scoped, temporary consent for any voluntary export to Windows.
- A local-only Windows administration panel; no public administrative website.
- Signed, verified releases built by GitHub Actions, with separate Android and Windows distribution via Loof (integration pending validation).

## Documentation

- [Requirements](docs/SPEC.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Threat model](docs/THREAT-MODEL.md)
- [Protocol design](docs/PROTOCOL.md)
- [Roadmap](docs/ROADMAP.md)
- [Status](docs/STATUS.md)
- [Agent instructions](AGENTS.md)
- [Android client](client/README.md)
- [Windows server](server/README.md)
- [Optional website](website/README.md)

## Security boundaries

Only back up data the device owner has explicitly chosen and is authorised to copy. No hidden collection, broad permission bypasses, remote file discovery or silent exports. The server cannot guarantee availability against a malicious administrator or disk failure. Zero-knowledge content protection does not imply anonymity or hide all traffic metadata.

Do not put live credentials, backup content, recovery material or signing keys in this repository. Rotate any release credentials previously pasted into chat or source. Do not deploy until the threat model, recovery design and protocol have been reviewed and tested.

## Development

Read AGENTS.md and docs/STATUS.md before starting. The next step is design review, then small independently testable changes. This repository is private; no distribution licence has been selected.
