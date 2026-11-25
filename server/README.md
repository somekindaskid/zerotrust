# Windows development server

Node.js 22.16+ with native TypeScript stripping; no third-party server dependencies. This prototype is loopback-only, with no production HTTPS or Windows GUI. Never expose port 8787 to the LAN or internet.

From server/ run npm test, then npm run device:add to create a development device ID and random access token. Keep the displayed token private; it is not the Android encryption key. Run npm start. Stop the server before using npm run stats or npm run device:revoke -- DEVICE_ID. Revocation retains ciphertext. Store files in the default ignored storage/ directory or set ZT_DATA_DIR to a private directory. Use a dedicated restricted Windows account and appropriate NTFS permissions. If a crash leaves operator.lock, confirm no server or operator is running before removing it.

Only synthetic files: no snapshots, retention, production authentication, HTTPS or independent review. See ../docs/DEV-PROTOCOL.md. Tested server core on Linux; Windows and CLI integration remain untested at initial commit.

## Recovery branch

Deletion moves ciphertext into device-scoped trash; trash counts toward quota. Android can recover a selected object. Permanent purging and retention are not implemented yet. Stop the server and use `npm run device:rotate -- DEVICE_ID` to rotate an active device access token without changing its namespace or content key. Store the new token privately. A revoked device is not automatically reactivated.

## Streaming storage quota

The development server started through the CLI defaults to 1,024 MiB per enrolled device. Before starting, a local operator can set ZT_DEVICE_QUOTA_MIB (integer 16–102400); for example in PowerShell set `$env:ZT_DEVICE_QUOTA_MIB = '10240'` for a 10 GiB limit. Use only a dedicated test storage volume with adequate capacity. This is a quota, not reserved disk space. Existing 10,000 objects/device cap remains. Active and trashed ciphertext, including chunks from abandoned uploads, counts against quota. Snapshot trash moves the manifest only; chunks are retained, and safe garbage collection is pending. No permanent purge, global disk quota or production exposure is supported.
