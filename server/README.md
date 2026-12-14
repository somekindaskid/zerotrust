# Windows development server

Node.js 22.16+ with native TypeScript stripping; no third-party server dependencies. This prototype is loopback-only, with no production HTTPS or native Windows GUI. Never expose port 8787 to the LAN or internet.

From server/ run npm test, then npm run device:add to create a development device ID and random access token. Keep the displayed token private; it is not the Android encryption key. Run npm start. Stop the server before using npm run stats or npm run device:revoke -- DEVICE_ID. Revocation retains ciphertext. Store files in the default ignored storage/ directory or set ZT_DATA_DIR to a private directory. Use a dedicated restricted Windows account and appropriate NTFS permissions. If a crash leaves operator.lock, confirm no server or operator is running before removing it.

Only synthetic files: no snapshots, retention, production authentication, HTTPS or independent review. See ../docs/DEV-PROTOCOL.md. Tested server core on Linux; Windows and CLI integration remain untested at initial commit.

## Local operator dashboard

With the development server running, open http://127.0.0.1:8788/ on the server PC only. The browser prompts for username operator and the random session password displayed in the private local terminal at startup. Do not share or log this password. It changes each time the server starts. The dashboard is read-only: it shows backup listener state, enrolled device IDs, encrypted object counts, ciphertext storage and quota use. Refresh the page for current counts. Enrolled is not the same as connected; revoked namespaces are excluded. Stop the server before running enrolment or revocation commands as above. Never forward either port or expose the dashboard to the network. The dashboard does not use or display encryption keys, object contents or authentication token hashes. Synthetic test data only.
