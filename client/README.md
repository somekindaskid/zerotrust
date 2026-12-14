# Android development client

Kotlin Android app (min SDK 26, compile/target SDK 35), no Google Play Services. Explicit system file picker; up to 20 explicitly selected files per manual batch, each up to 8 MiB, processed sequentially. Transport failures retry the identical encrypted object up to twice; unconfirmed results should be reconciled against the object list before retrying. No restart-resume or snapshot guarantee. The app encrypts filename and contents before upload and restores only after authentication, to an owner-selected destination. Keys and credentials are session-only. Do not use real files.

Build requirements: JDK 17, Android SDK 35 and Gradle 8.9. From this directory run gradle :app:assembleDebug. A Gradle wrapper and dependency verification remain pending. Debug APK output: app/build/outputs/apk/debug/app-debug.apk. No release build/signing configured; the main manifest disallows cleartext. Android SDK build and device testing are pending.

Start Windows development server, then use a developer-owned Android test device with USB debugging and adb reverse tcp:8787 tcp:8787 (or a test emulator). Install the debug APK via Android Studio or adb install app/build/outputs/apk/debug/app-debug.apk. Manually enter generated device ID and token, create and privately retain a separate recovery key, select a synthetic file and explicitly back it up. Use object list and restore to a chosen destination, then compare to the synthetic source.

Test the pure Kotlin encryption core with kotlinc app/src/main/java/life/zerotrust/dev/Vault.kt tests/VaultTest.kt -include-runtime -d vault-test.jar then java -jar vault-test.jar. See ../docs/DEV-PROTOCOL.md for limitations. Disable USB debugging when finished.

The review branch groups the Android screen into Connection, Recovery, Backup and Restore & manage, with a visible operation status and disabled inputs during work. Visual and accessibility checks on a real device remain pending.

### Local pairing and folders (review branch)

Enter the operator-provided local device ID and token, then choose Verify and remember local pairing and confirm. Credentials are checked against the development API and encrypted locally using Android Keystore; recovery key is never saved. Saved credentials are locked until Forget local pairing. Forgetting does not revoke server access; revoke separately on the stopped server. App removal/reset may lose saved credentials; use a separately retained recovery key and authorised enrolment. This is local credential persistence, not production gateway identity verification.

Choose folder using the system picker, select Review and back up chosen folder, then confirm the file/subfolder count. The archive preserves relative paths, is limited to 100 entries, depth 12 and 8 MiB of raw and ZIP data. Restore the object to a chosen location as a ZIP; the app never automatically extracts. No persistent access grant, background scheduling or folder snapshot support. Use synthetic data only.

### Device development checks

CI compiles the instrumentation APK as well as the app. To run the checks use a disposable unpaired debug test installation on an owned device or emulator. Build with gradle :app:assembleDebug :app:assembleDebugAndroidTest; install the debug and androidTest APKs; run adb shell am instrument -w life.zerotrust.dev.debug.test/life.zerotrust.dev.LocalDevelopmentChecks. Do not run against an existing saved pairing. The tests check persistence across store instances, explicit forget and bounded ZIP handling, not hardware-backed key attestation or a full picker-to-server round trip. These device checks have not yet been observed passing.

### Tablet and desktop windows

The same APK uses a stacked layout below 720 dp of available panel width and two columns above that; at 1200 dp it labels the window Desktop and centers the panels with a 1280 dp width cap. Use Android's supported split-screen, freeform/desktop windowing or landscape mode; the app does not force a platform desktop environment. Keyboard and mouse use standard Android controls. The layout responds to window size, not ABI or device model. No additional APK or native Windows client is required for Android desktop mode. Test compact and expanded sizes, rotation during an operation, keyboard navigation, system insets and restore picker handling on a disposable development device or emulator. The automated layout checks are included in the instrumentation package; real-device/Waydroid validation remains pending.

### Server URL and connection diagnostics

The connection screen accepts a complete HTTPS server URL, optionally with a port, or the existing local development tunnel http://127.0.0.1:8787. Plain HTTP to other endpoints is rejected. Test connection checks the credentials without requiring a recovery key. HTTPS uses Android's standard certificate and hostname verification with no insecure fallback. The debug network policy allows cleartext only to 127.0.0.1. When remembering a pairing, its address is encrypted together with the device ID and token; old pairings retain their local tunnel address. Forget a pairing before changing the endpoint. The bundled Windows server remains loopback-only and does not yet supply a network TLS gateway; a bare LAN IP alone will not connect. Use synthetic test files only.
