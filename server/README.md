# Windows development server

Node.js 22.16+ with native TypeScript stripping. QR enrolment uses the locked `qrcode` dependency; install source dependencies with `npm.cmd ci --ignore-scripts` on Windows (`npm ci --ignore-scripts` on Linux). The packaged ZIP includes them. This prototype defaults to loopback-only. Optional experimental HTTPS is described below; production readiness remains pending. Never expose port 8787 to the LAN or internet.

From server/ run npm test, then npm run device:add to create a development device ID and random access token. Keep the displayed token private; it is not the Android encryption key. Run npm start. Stop the server before using npm run stats or npm run device:revoke -- DEVICE_ID. Revocation retains ciphertext. Store files in the default ignored storage/ directory or set ZT_DATA_DIR to a private directory. Use a dedicated restricted Windows account and appropriate NTFS permissions. If a crash leaves operator.lock, confirm no server or operator is running before removing it.

Only synthetic files: no snapshots, retention, production authentication, HTTPS or independent review. See ../docs/DEV-PROTOCOL.md. Tested server core on Linux; Windows and CLI integration remain untested at initial commit.

## Local operator dashboard

With the development server running, open http://127.0.0.1:8788/ on the server PC only. The browser prompts for username operator and the random session password displayed in the private local terminal at startup. Do not share or log this password. It changes each time the server starts. The dashboard is read-only: it shows backup listener state, enrolled device IDs, encrypted object counts, ciphertext storage and quota use. Refresh the page for current counts. Enrolled is not the same as connected; revoked namespaces are excluded. Stop the server before running enrolment or revocation commands as above. Never forward either port or expose the dashboard to the network. The dashboard does not use or display encryption keys, object contents or authentication token hashes. Synthetic test data only.

## Native Windows control window

Install Node.js 22.16 or newer, extract the Windows development package, and double-click zerotrust-gui.cmd. The WinForms window has Start server, Stop server, Enrol device, Storage stats, Revoke device ID and Web dashboard controls. Enrolment, statistics and revocation use the existing offline CLI while stopped. Stop uses a private child-process input channel and allows active requests to finish. The console displays session credentials privately in memory; clear it after use and never share screenshots containing secrets. No credentials are written by the GUI to log files. If Windows blocks an unsigned downloaded PowerShell script, inspect its source and follow your local policy; do not disable system-wide execution policy.

The default server listens only on loopback. An optional, explicitly configured experimental HTTPS backup listener is available: see [HTTPS setup](HTTPS.md). It requires a matching, valid certificate for your endpoint; Android must trust its issuer. Administration remains loopback-only. No firewall or router modifications are performed. Production protocol/security review is still pending.

## GUI HTTPS and QR pairing

### Choose the storage location

While stopped, use **Storage folder → Choose folder…**, select a private directory on the desired drive, and confirm. The GUI remembers the absolute path in `%LOCALAPPDATA%\zerotrust\storage-location.txt` (path only, no credentials). `ZT_DATA_DIR`, if explicitly inherited when opening the GUI, takes precedence over that preference. Otherwise the initial default remains `server\storage`. Every child operation uses the displayed root: server, enrolment, revocation and stats. The picker is disabled while any GUI command is running; stop other independently launched servers before changing roots too.

This selects the entire data root: `devices.json`, `operator.lock` and `objects\`. It does not move, merge, delete or re-encrypt anything. An empty root has no enrolled devices; either enrol anew or, with all servers stopped, copy the COMPLETE previous storage folder contents into the destination before selecting it. Keep the original until restore verification succeeds. Selecting the original location again restores access to its unchanged enrolments/backups. HTTPS configuration/certificates stay in their existing locations. Protect the selected root with private NTFS permissions; don't select a broadly shared folder.

Launch `zerotrust-gui.cmd` (no npm PowerShell launcher is involved). Select **HTTPS**, select your existing `https.local.json` using **Config...**, and check the public URL field. It is filled from the certificate identity/port, but can be deliberately edited for the client's final endpoint. This checkbox is explicit on each launch unless `ZT_HTTPS_CONFIG` was inherited; configuration files alone never enable public listening.

Stop any server you started in a separate terminal first. While the GUI is stopped, choose **Enrol device**. This creates a fresh device namespace and an in-memory QR for its credentials. Then **Start server**, wait for **ONLINE**, and choose **Pairing QR**. On Android choose **Scan pairing QR code**, grant camera permission, scan, verify the displayed URL/device against Windows, and select **Verify and pair**. TLS/authentication and object-list validation must succeed before Keystore persistence. An existing pairing must be explicitly forgotten before scanning another.

The QR is a reusable bearer credential, not an expiring or single-use invitation. Anyone with a copy can access that device's encrypted objects until revoked (including deletion); do not photograph/share it. It contains no recovery key. Only the newly enrolled device's QR remains in GUI memory, survives starting the process, and is destroyed by **Clear output**, new enrolment, or closing the GUI. Lost QR cannot be recovered from stored token hashes: revoke the unused device then enrol another. Clearing the QR does not revoke the device. Existing manual enrolment remains available in the CLI.

The GUI talks directly to Node using private child-process streams, with structured `ready`/`enrolled` events. QR matrix data is not appended to the console or written to disk. Windows GUI runtime/high-DPI and physical-camera scanning must still be checked on actual devices.
