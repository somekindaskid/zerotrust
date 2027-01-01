# Development builds

Pushes to `development-reliability-2026-12-14`, pushes to main, pull requests and manual dispatch run **Development CI**.

Open https://github.com/somekindaskid/zerotrust/actions , select the run and download:
- `zerotrust-development-apk`: debug APK + SHA256.
- `zerotrust-development-windows`: Windows GUI ZIP + SHA256 (Node22.16+ required).
- `zerotrust-development-android-checks`: compiled instrumentation APK, not proof device tests ran.

APK and Windows artifacts retained30days. Sign in to GitHub for artifact downloads. They are development builds, not production releases; CI debug signing may differ between runs/from your local installation, preventing in-place updates. Do not uninstall/delete user data just to bypass a signing mismatch. No signing secrets or user backup/config/certificates are included. Windows package uses explicit allowlist in server/package-windows.py.

Successful development-branch pushes/manual runs also create a uniquely tagged **GitHub pre-release** after all three build/test jobs pass. Download APK, Windows ZIP and checksums from https://github.com/somekindaskid/zerotrust/releases . Publication verifies artifact checksums and uses a job-scoped contents-write token; PRs/main do not run this pre-release job. These are explicitly experimental builds, not production release approval. Source binaries are not committed and main is not merged. Existing main-only protected Loof configuration is separate.
