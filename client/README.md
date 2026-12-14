# Android development client

Kotlin Android app (min SDK 26, compile/target SDK 35), no Google Play Services. Explicit system file picker; up to 20 explicitly selected files per manual batch, each up to 8 MiB, processed sequentially. Transport failures retry the identical encrypted object up to twice; unconfirmed results should be reconciled against the object list before retrying. No restart-resume or snapshot guarantee. The app encrypts filename and contents before upload and restores only after authentication, to an owner-selected destination. Keys and credentials are session-only. Do not use real files.

Build requirements: JDK 17, Android SDK 35 and Gradle 8.9. From this directory run gradle :app:assembleDebug. A Gradle wrapper and dependency verification remain pending. Debug APK output: app/build/outputs/apk/debug/app-debug.apk. No release build/signing configured; the main manifest disallows cleartext. Android SDK build and device testing are pending.

Start Windows development server, then use a developer-owned Android test device with USB debugging and adb reverse tcp:8787 tcp:8787 (or a test emulator). Install the debug APK via Android Studio or adb install app/build/outputs/apk/debug/app-debug.apk. Manually enter generated device ID and token, create and privately retain a separate recovery key, select a synthetic file and explicitly back it up. Use object list and restore to a chosen destination, then compare to the synthetic source.

Test the pure Kotlin encryption core with kotlinc app/src/main/java/life/zerotrust/dev/Vault.kt tests/VaultTest.kt -include-runtime -d vault-test.jar then java -jar vault-test.jar. See ../docs/DEV-PROTOCOL.md for limitations. Disable USB debugging when finished.

The review branch groups the Android screen into Connection, Recovery, Backup and Restore & manage, with a visible operation status and disabled inputs during work. Visual and accessibility checks on a real device remain pending.
