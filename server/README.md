# zerotrust native Windows server

Node.js22.16+ required. Use **zerotrust-gui.cmd**. Administration is native-only: no browser panel, Edge launcher, administration HTTP route or port8788 listener. Old web launchers copied from a previous installation should not be used. The Android backup API is unchanged; existing devices.json, objects/, quota.json and device-settings.json remain supported.

## Update and open

Stop previous operators normally (Ctrl+C in old web/terminal console, or Stop in the old GUI). Closing a browser does not stop Node. Extract the current server package over the program directory, keeping `storage`, `secrets` and `https.local.json`. Start zerotrust-gui.cmd. Package includes locked QR dependencies; source checkouts run `npm.cmd ci --ignore-scripts`. If Windows blocks unsigned PowerShell, inspect/unblock the downloaded script according to your local policy; no system-wide policy bypass is required.

Main window: Start/Stop, Enrol device, Devices / usage, Pairing QR, Connection help and operator-lock diagnostics. HTTPS/configuration selection is remembered under LocalApplicationData. Storage defaults to server/storage or the previously selected private root. Set HTTPS deliberately; certificate validation fails closed. Storage-root or HTTPS binding changes require stopping the server, because active transfers must not switch disks/endpoints underneath them. Selecting a new root does not move/merge/delete data; offline migration requires copying the COMPLETE old root, retaining the original until restore verification succeeds.

## Live enrolment and device management

Start works with zero devices; enrol at any time using **Enrol device**. When the server is ONLINE, the GUI sends a bounded JSON command on its own child's private stdin instead of launching a competing operator. New credentials become usable immediately; **Pairing QR** opens a locally generated QR, then Android scans/confirms/verifies the endpoint. No content/recovery key enters this channel. QR is reusable access until revoked; do not share screenshots. Clear output removes the in-memory QR, not the enrolment. Existing token hashes cannot regenerate a lost QR.

**Devices / usage** opens the separate native device manager, automatically refreshing every5seconds while visible/ONLINE. Refresh also works offline. Displays device ID, local display name, enrolled/revoked access, completed object count, stored MiB (includes incomplete uploads), per-device quota, last authenticated request observed THIS process run and active request-handler count. Last request is NOT a persistent connection or phone-online claim. No arbitrary phone/device discovery, remote file access, OS model/architecture guess or fabricated backup timestamp.

Select a device:
- Save its display name and individual MiB quota while running. Limits persist in device-settings.json and apply immediately after already-admitted requests drain for that device. Other devices keep working.
- Revoke access without deleting ciphertext. In-flight admitted requests finish before revocation completes; subsequent requests fail authentication.
- Permanently delete access and namespace after typing the full device ID. This deletes selected encrypted backups and incomplete uploads, no trash/undo. The target temporarily refuses new requests with423 while admitted work drains, then revokes and removes data. Other devices are not paused. If disk deletion fails after revocation, refresh/retry retained data explicitly.
- Default quota sets the limit for future enrolments; existing individual quotas are retained. Current root default50GiB/device when no quota.json exists; old configured defaults remain. Individual maximum16TiB/device, subject to physical disk and existing format/chunk bounds. Not a global disk cap or reserved capacity. Lowering quotas never deletes data.

GUI private-stream commands are serialized and never exposed on LAN/public listeners. Operator lock stays owned by the one server process; concurrent external CLI operators remain blocked intentionally. This is why live GUI actions no longer generate “another operator” errors. Lost stdin/normal window exit gracefully stops listeners and releases lock; crashes can still leave locks.

## Stop / close and conflicts

Stop drains active request handlers then closes the backup listener and releases operator.lock. Closing the main window asks whether to stop safely and waits for shutdown. Device window can hide independently. Inspect lock shows absent/active/stale/unknown and PID. Recover lock only removes a verified nonexistent local PID owner, refusing active/unknown/malformed/foreign-host owners; PID reuse conservatively refuses recovery. No arbitrary process killing or automatic lock deletion. Close previous processes normally rather than deleting live locks.

Native mode uses only the configured backup port, no8788 dependency. EADDRINUSE means another process already owns that port; the private console reports the failure and ONLINE is not claimed. A previous web/GUI process on a different root can still own443 even if this root has no lock conflict.

## HTTPS / Cloudflare522

See [HTTPS setup](HTTPS.md). Server validates certificate SAN/dates/key match; Android validates its trusted endpoint. Cloudflare proxy deployments require Full(strict) and trust Cloudflare with bearer tokens/ciphertext. Never expose local HTTP8787 or old administration8788.

522 means Cloudflare did not receive a timely origin response. First confirm ONLINE shows expected HTTPS identity/port. On Windows check `Get-NetTCPConnection -State Listen -LocalPort 443`. Then Windows Firewall TCP443, router external443→router-facing Windows LAN IPv4:443, Cloudflare A record, WAN IPv4/CGNAT and ISP restrictions. ICS192.168.137.1 might not be the router-facing adapter. Strict mode does not start Node or create firewall/router rules. GUI Connection help repeats these checks; no automatic firewall/router changes or TLS bypass.

## Tests and limits

```sh
npm test
npm run test:live
npm run test:https
```

Linux tests cover existing encrypted storage, chunks, isolation, operator lock, live enrolment/stats/settings/revocation/deletion and admission blocking. PowerShell syntax can be parsed independently. These do not prove WinForms rendering/high-DPI, Windows disk ACL behavior or actual home-network/device round trips. Test on Windows: start empty, enrol while ONLINE, scan, upload/restore synthetic file; change quota; revoke during transfer and check subsequent denial; confirmed deletion; normal close/lock cleanup. UI/runtime/platform checks remain required.

Prototype only; synthetic data until independent review/security gates. No content decryption on server. Backups can still be destroyed by host admin/disk failure. No automatic release/deployment.
