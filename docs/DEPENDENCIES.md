# QR dependencies

- Android: `com.journeyapps:zxing-android-embedded:4.3.0`, Apache-2.0; `com.google.zxing:core:3.5.3`, Apache-2.0. Exact resolved configurations are in `client/app/gradle.lockfile`. Both are bundled local camera/barcode code, with no Play Services or remote processing.
- Windows/Node: `qrcode@1.5.4`, MIT, for in-memory QR matrix creation. Exact transitive versions/integrity are locked in `server/package-lock.json`. `pngjs` and `dijkstrajs` are MIT; `yargs` and its normal argument-parsing tree are MIT/ISC, and `get-caller-file` is ISC. Installed packages retain their upstream licence files in the distributed `node_modules` directory. Only matrix creation is used; there is no hosted rendering service or QR image file.
- Existing Kotlin/JDK/Android build tools are unchanged. CI's standalone ZXing test JAR is checksum-pinned. No content-encryption or TLS provider was replaced.

Install Node dependencies with `npm ci --ignore-scripts`; do not regenerate lockfiles during normal installation. Gradle's app lockfile covers the debug build/test/lint configurations resolved for this milestone. Release signing/build hardening and dependency verification metadata remain separate pending work.
