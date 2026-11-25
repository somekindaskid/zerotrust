# Android development client

Kotlin Android app (min SDK 26, compile/target SDK 35), no Google Play Services. Explicit system file and folder pickers; individual files up to 8 MiB, manual snapshots up to 32 files and 7 MiB of source data. The app encrypts filename and contents before upload and restores only after authentication, to an owner-selected destination. Keys and credentials are session-only. Do not use real files.

Build requirements: JDK 17, Android SDK 35 and Gradle 8.9. From this directory run gradle :app:assembleDebug. A Gradle wrapper and dependency verification remain pending. Debug APK output: app/build/outputs/apk/debug/app-debug.apk. No release build/signing configured; the main manifest disallows cleartext. Android SDK build and device testing are pending.

Start Windows development server, then use a developer-owned Android test device with USB debugging and adb reverse tcp:8787 tcp:8787 (or a test emulator). Install the debug APK via Android Studio or adb install app/build/outputs/apk/debug/app-debug.apk. Manually enter generated device ID and token, create and privately retain a separate recovery key, select a synthetic file and explicitly back it up. Use object list and restore to a chosen destination, then compare to the synthetic source.

Test the pure Kotlin encryption core with kotlinc app/src/main/java/life/zerotrust/dev/Vault.kt tests/VaultTest.kt -include-runtime -d vault-test.jar then java -jar vault-test.jar. See ../docs/DEV-PROTOCOL.md for limitations. Disable USB debugging when finished.

## Recovery and storage branch

Use the explicit Save credentials, Load saved credentials and Clear local credentials actions to opt in to local Android Keystore-protected storage. Nothing is saved automatically; the recovery key must still be backed up independently. This is local encryption at rest, not a guarantee against an unlocked compromised device, and hardware-backed storage has not been verified. Deletion now moves an object into trash; list trash and recover a chosen ID to restore it. Trash counts toward the server quota. Automatic expiry and permanent purge are not implemented. 

Run the JVM test through Gradle with `gradle :app:testDebugUnitTest`. Keystore and UI tests require an Android device or emulator and are pending.

## Manual snapshots and folder selection

Select one or several files using **Choose files**, or select a folder using **Choose a folder**. Folder contents are not enumerated until the owner presses **Create encrypted snapshot of selection** and confirms. Each snapshot is one ZIP archive encrypted with AES-256-GCM before upload. Bounds: 32 files, 7 MiB of original data, 8 folder levels and 128 total folder entries. The ZIP contains numbered, sanitized paths and an encrypted-with-the-archive manifest of original UTF-8/base64url names/relative paths. Restore a selected snapshot as a verified ZIP; automatic folder reconstruction is not implemented. No persistent file permissions or background collection.

Use **Browse snapshot history** to list opaque snapshot IDs, then **Restore selected object** to save a verified archive. IDs are server-provided, not a trusted complete history. Snapshot creation time is inside the encrypted archive/name; the server learns that an object is a snapshot, but not its contents, filenames or manifest. Ordinary single-file objects remain backward compatible.

## Streaming snapshot development update

Create encrypted snapshot now streams ZIP data through 4 MiB encrypted chunks. Limits: 256 selected files, 8 GiB source data and 8 GiB compressed archive data, up to 8 folder levels and 1,024 folder entries. The actual maximum can be lower because ZIP overhead, encryption overhead, server quota and the server-wide per-device object limit count too. The older single-file button is unchanged (8 MiB); use the snapshot button even for a single large file. The client keeps the original bytes and paths on-device, and sends only encrypted chunks and an encrypted ordered manifest. The manifest is sent last. Transfer errors classified as I/O or transient 5xx are retried at most twice with the same ciphertext/ID; no restart-persistent job journal or incremental deduplication yet. Progress is compressed bytes, not source bytes. Restores verify each chunk before writing to the selected ZIP destination. An interrupted restore can leave a partial output if the document provider cannot delete it. No automatic extraction. No persistent URI grants or automatic collection. Older ZT01/ZT02 backups remain readable in the new client. Use matching client and server versions and synthetic data only.
