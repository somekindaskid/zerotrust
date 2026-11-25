# Android development client

Kotlin Android app (min SDK 26, compile/target SDK 35), no Google Play Services. Explicit system file picker; one file at a time up to 8 MiB. The app encrypts filename and contents before upload and restores only after authentication, to an owner-selected destination. Keys and credentials are session-only. Do not use real files.

Build requirements: JDK 17, Android SDK 35 and Gradle 8.9. From this directory run gradle :app:assembleDebug. A Gradle wrapper and dependency verification remain pending. Debug APK output: app/build/outputs/apk/debug/app-debug.apk. No release build/signing configured; the main manifest disallows cleartext. Android SDK build and device testing are pending.

Start Windows development server, then use a developer-owned Android test device with USB debugging and adb reverse tcp:8787 tcp:8787 (or a test emulator). Install the debug APK via Android Studio or adb install app/build/outputs/apk/debug/app-debug.apk. Manually enter generated device ID and token, create and privately retain a separate recovery key, select a synthetic file and explicitly back it up. Use object list and restore to a chosen destination, then compare to the synthetic source.

Test the pure Kotlin encryption core with kotlinc app/src/main/java/life/zerotrust/dev/Vault.kt tests/VaultTest.kt -include-runtime -d vault-test.jar then java -jar vault-test.jar. See ../docs/DEV-PROTOCOL.md for limitations. Disable USB debugging when finished.

## Recovery and storage branch

Use the explicit Save credentials, Load saved credentials and Clear local credentials actions to opt in to local Android Keystore-protected storage. Nothing is saved automatically; the recovery key must still be backed up independently. This is local encryption at rest, not a guarantee against an unlocked compromised device, and hardware-backed storage has not been verified. Deletion now moves an object into trash; list trash and recover a chosen ID to restore it. Trash counts toward the server quota. Automatic expiry and permanent purge are not implemented. 

Run the JVM test through Gradle with `gradle :app:testDebugUnitTest`. Keystore and UI tests require an Android device or emulator and are pending.
