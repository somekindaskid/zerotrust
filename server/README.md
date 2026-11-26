# Windows development server

Node.js 22.16+ with native TypeScript stripping; no third-party server dependencies. This prototype is loopback-only, with no production HTTPS or Windows GUI. Never expose port 8787 to the LAN or internet.

From server/ run npm test, then npm run device:add to create a development device ID and random access token. Keep the displayed token private; it is not the Android encryption key. Run npm start. Stop the server before using npm run stats or npm run device:revoke -- DEVICE_ID. Revocation retains ciphertext. Store files in the default ignored storage/ directory or set ZT_DATA_DIR to a private directory. Use a dedicated restricted Windows account and appropriate NTFS permissions. If a crash leaves operator.lock, confirm no server or operator is running before removing it.

Only synthetic files: no snapshots, retention, production authentication, HTTPS or independent review. See ../docs/DEV-PROTOCOL.md. Tested server core on Linux; Windows and CLI integration remain untested at initial commit.

## Recovery branch

Deletion moves ciphertext into device-scoped trash; trash counts toward quota. Android can recover a selected object. Permanent purging and retention are not implemented yet. Stop the server and use `npm run device:rotate -- DEVICE_ID` to rotate an active device access token without changing its namespace or content key. Store the new token privately. A revoked device is not automatically reactivated.

## Streaming storage quota

The development server started through the CLI defaults to 1,024 MiB per enrolled device. Before starting, a local operator can set ZT_DEVICE_QUOTA_MIB (integer 16–102400); for example in PowerShell set `$env:ZT_DEVICE_QUOTA_MIB = '10240'` for a 10 GiB limit. Use only a dedicated test storage volume with adequate capacity. This is a quota, not reserved disk space. Existing 10,000 objects/device cap remains. Active and trashed ciphertext, including chunks from abandoned uploads, counts against quota. Snapshot trash moves the manifest only; chunks are retained, and safe garbage collection is pending. No permanent purge, global disk quota or production exposure is supported.

## Local Windows dashboard

From the extracted server folder on Windows, open the PowerShell script `admin.ps1` in a trusted local PowerShell session. It displays encrypted object counts, active/trash bytes, enrolled and retained/revoked device IDs, configured per-device quota and available disk space when available. Refresh manually. The script runs a read-only Node storage report (also available as `npm run report`) and opens no network listener. Set ZT_DATA_DIR and ZT_DEVICE_QUOTA_MIB in the same local environment as the server. Counts are estimates if writes are concurrent. Existing offline CLI remains the device-management interface; stop the server before registry changes. Individual chunk deletion is blocked because the server cannot determine authenticated encrypted manifest references. Safe orphan cleanup requires a separately reviewed design.

## Offline release metadata

`npm run release -- sign PLATFORM ARTIFACT MANIFEST PRIVATE_KEY_PEM VERSION COMMIT` creates an Ed25519-signed manifest for a local artifact; `npm run release -- verify PLATFORM ARTIFACT MANIFEST TRUSTED_PUBLIC_KEY_PEM` verifies platform, signature, SHA-256 and size. PLATFORM is android or windows. Use separately protected keys and a public key obtained through a trusted channel, not downloaded alongside an untrusted artifact. Keep private keys out of the repository and CI logs. This does not sign the APK, install updates, enforce version monotonicity or establish a production trust root. CI continues to distribute unsigned-metadata development artifacts only.

## Local HTTPS and scratch maintenance

The CLI accepts ZT_TLS_CERT_FILE and ZT_TLS_KEY_FILE together to create a TLS 1.2+ listener; the listener remains bound to 127.0.0.1:8787. Use a certificate and hostname trusted by the Android client; never disable certificate validation. Without these settings the existing local USB-only HTTP test listener is unchanged. Production exposure, gateway identity provisioning, certificate renewal and independent review remain pending. Device enrolment still uses the existing offline operator CLI and explicit client confirmation.

Stop the server, then run `npm run cleanup:scratch` for a dry run of uncommitted scratch files older than 24 hours. After reviewing, `npm run cleanup:scratch -- --apply` removes only those temporary files under the operator lock. It never deletes committed objects or trash. Committed but unreferenced ciphertext chunks require authenticated reference tracking and a separate reviewed cleanup design. Do not use disk age as proof of abandonment.
