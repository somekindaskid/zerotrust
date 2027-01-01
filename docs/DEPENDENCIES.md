# QR dependencies

Material 3 UI: `com.google.android.material:material:1.12.0`, Apache-2.0, plus its locked AndroidX support dependencies. Uses local Android Views/components, no service dependency. Resolved debug/build/test/lint configurations are recorded in `client/app/gradle.lockfile`.

- Android: `com.journeyapps:zxing-android-embedded:4.3.0`, Apache-2.0; `com.google.zxing:core:3.5.3`, Apache-2.0. Exact resolved configurations are in `client/app/gradle.lockfile`. Both are bundled local camera/barcode code, with no Play Services or remote processing.
- Windows/Node: `qrcode@1.5.4`, MIT, for in-memory QR matrix creation. Exact transitive versions/integrity are locked in `server/package-lock.json`. `pngjs` and `dijkstrajs` are MIT; `yargs` and its normal argument-parsing tree are MIT/ISC, and `get-caller-file` is ISC. Installed packages retain their upstream licence files in the distributed `node_modules` directory. Only matrix creation is used; there is no hosted rendering service or QR image file.
- Existing Kotlin/JDK/Android build tools are unchanged. CI's standalone ZXing test JAR is checksum-pinned. No content-encryption or TLS provider was replaced.

Scanner runtime correction: explicitly include `androidx.core:core:1.13.1` (Apache-2.0) and its locked AndroidX/lifecycle support dependencies. JourneyApps invokes ContextCompat/ActivityCompat at runtime but omits them from its published Maven POM. Enabling AndroidX mode alone does not bundle these classes. These are local platform compatibility helpers, not Google Play Services.

Install Node dependencies with `npm ci --ignore-scripts`; do not regenerate lockfiles during normal installation. Gradle's app lockfile covers the debug build/test/lint configurations resolved for this milestone. Release signing/build hardening and dependency verification metadata remain separate pending work.
