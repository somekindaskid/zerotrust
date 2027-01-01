# Local QR credential transfer — 2026-12-28

Scope: user-requested UI convenience around the existing offline operator enrolment. This is not approval of a new production enrolment protocol. No network enrolment endpoint, recovery-key transfer, certificate pinning or crypto primitive is introduced.

QR text is four exact LF-separated printable ASCII lines, no final newline:

1. `zerotrust-pair-v1`
2. Canonical HTTPS origin, or the exact existing USB origin `http://127.0.0.1:8787`
3. 32-character lowercase hex device ID
4. 43-character base64url bearer token

Android bounds input to 640 characters and accepts only this exact version/shape. URL credentials, paths, query strings, fragments, off-loopback HTTP and malformed IDs/tokens are refused. User checks the destination and consents before the first API call. API authentication, platform certificate trust and object-list validation precede Keystore save. Recovery keys never enter this format. A QR cannot replace an existing saved pairing.

The local GUI is trusted to display the intended endpoint and protect the bearer credential. A hostile QR can point at an attacker's valid HTTPS endpoint; the owner must compare the destination with Windows. A copied QR grants the same device namespace access until explicit server revocation, with no expiry or single-use claim. It is not hardware identity binding. Server still stores only the token hash. QR generation/decoding is local; no hosted QR service or browser URI is used. GUI process-stream matrix data is credential-equivalent; never log/capture it. Memory clearing limits persistence but does not guarantee erasure from OS paging/crash dumps.

Cloudflare proxy deployments continue to trust Cloudflare with API tokens and ciphertext; QR pairing does not change this boundary. Control panel remains local-only. Check Windows enrol/start/QR/stop/revoke flow, Android camera permission denial/cancel, wrong QR, saved-pairing refusal, TLS failure and successful persistence across app restart on actual hardware. Automated parser/interop tests are not proof of camera or Keystore runtime behavior.
