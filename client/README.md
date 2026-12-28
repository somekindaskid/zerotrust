# Android development client

## Large individual files

Individual files now use 4 MiB encrypted chunks with read-back verification and a final encrypted file manifest. The old 8 MiB file cap no longer applies to this path; configured server quota and bounded chunk counts still apply. Upgrade Windows server first. Keep legacy backups and recovery keys: old objects still restore. New file IDs appear as `file:ID` in listings. Full-file restore authenticates all parts into private temporary disk storage before asking for the destination. It requires sufficient phone disk space. Folder ZIP backups still have their 8 MiB/100-entry limit. Phone-restart resume is not available. Failed uploads retain space until explicitly discarded; see [chunked-file format and limits](../docs/CHUNKED-FILES.md).

## Protected recovery copy, explorer and themes

In Recovery, enter the existing content key (or generate for first backup), keep a separate private copy and acknowledge it, then choose **Save key securely on this device**. Android requires device authentication, encrypts under an authentication-required AES-256-GCM Keystore key, and saves ciphertext only in `noBackupFilesDir`. **Unlock saved recovery key** prompts again; **Lock recovery key now** clears the field. Leaving the app clears the UI key except while Android authentication is in progress; an already running job retains its temporary byte copy until completion. Android 11+ offers strong biometric/device credential; Android 8–10 uses the platform device-credential prompt. Keystore authorization lasts up to 30 seconds; this is not a per-use CryptoObject policy. No hardware-backed/StrongBox guarantee is claimed.

Stored ciphertext is authenticated against the saved server endpoint/device. Pairing must be saved first; removing pairing also removes this convenience copy. Existing stored key cannot be silently replaced: explicitly remove it first. Screen-lock changes, biometric changes, Keystore invalidation, uninstall/reset and phone loss can make it unavailable. Authentication failure/cancel or corrupt/binding-mismatched ciphertext does not silently reset keys. Manual recovery entry remains available. Cloud/device-transfer extraction is explicitly excluded; this does not replace your separate recovery material or solve compromised unlocked clients. Save/unlock/cancel and invalidation still require physical-device testing.

**Browse a selected folder** opens Android's system folder picker. Explorer lists only immediate children inside that explicit temporary SAF grant (500 entries per directory, maximum 32 navigation levels), showing folders/files and reported size. Tap folders to navigate, Parent to return, tap a file to select it for manual backup, or select the current folder then review its bounded archive backup. No broad storage permission, hidden scanning, persistent grant, background collection, remote file browsing or automatic upload. Virtual documents are omitted. An unavailable/revoked provider fails access; choose again. Existing archive safety/size limits still apply.

Settings → **Appearance and animated themes** offers Lavender dusk, Mint aurora, Ocean blue and Rose ember accent palettes, with a saved animation toggle. Primary buttons, progress and navigation tint animate between colors; surfaces remain dark. Static Material dialog/field theme colors remain lavender. System disabled animations override app motion. No background looping animation or additional dependency.

## Material 3 guided interface

Dark Material 3 surfaces, lavender controls, outlined credential fields/password toggles, rounded information cards and line icons follow the supplied mockup. New users see Welcome → Connect (manual or QR) → Recovery key → Setup complete. Continuing requires a successful current-session connection check and a valid key with explicit private-save acknowledgement. Remembered pairing opens Home without claiming the server was checked on app restart; re-enter the session-only recovery key before backup/restore.

Bottom navigation provides Home, Backups, Restore and Settings. Encrypted-object history is a live opaque-ID listing, not invented file names/dates or incremental snapshot history. Last-backup information is explicitly session-only. An indeterminate Material progress indicator and actual per-file counts accompany real operations; no simulated throughput, ETA or percentage. Scheduling/incremental/resume remain unavailable and are labelled accordingly. Missing recovery key routes directly to its dedicated screen with a specific explanation.

Screen fade/vertical transitions and staggered content entrances respect system animator disabling. Existing view instances/inputs are retained during page switches and handled window-size/orientation changes. Pages are scrollable and centered with a 680 dp maximum content width on larger windows, replacing the earlier two-column dashboard. Back buttons and system Back navigate setup/subpages; navigation is blocked during active operations/save consent. Touch controls remain keyboard focusable, status changes use an accessibility live region. Secret fields disable saved/autofill state; no recovery-key persistence was added.

Material Components 1.12.0 (Apache-2.0) and its AndroidX transitive tree are pinned by the updated app lockfile. Physical-device visual, TalkBack, keyboard/IME, rotation, QR and full picker-to-server regression checks remain necessary; compilation is not visual verification.

Kotlin Android app (min SDK 26, compile/target SDK 35), no Google Play Services. Explicit system file picker; up to 20 explicitly selected files per manual batch, each up to 8 MiB, processed sequentially. Transport failures retry the identical encrypted object up to twice; unconfirmed results should be reconciled against the object list before retrying. No restart-resume or snapshot guarantee. The app encrypts filename and contents before upload and restores only after authentication, to an owner-selected destination. Recovery keys are session-only; explicitly remembered pairing credentials use Android Keystore. Do not use real files.

Build requirements: JDK 17, Android SDK 35 and Gradle 8.9. From this directory run gradle :app:assembleDebug. A Gradle wrapper and dependency verification remain pending. Debug APK output: app/build/outputs/apk/debug/app-debug.apk. No release build/signing configured; the main manifest disallows cleartext. Debug build, lint and instrumentation compilation passed on Linux on 2026-12-27; device execution remains pending.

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

### Verified uploads and repeatable JVM integration checks

An upload is confirmed only after downloading the object and comparing its complete ciphertext to the original encrypted payload. This adds one download per upload; it proves immediate read-back, not future availability or snapshot/rollback protection. Failed verification leaves the result unconfirmed and never automatically deletes the server object. Transport retries preserve the exact ciphertext and ID. Redirects, HTTP rejections, wrong response types, oversized responses and corrupt read-back are not retried. Connection testing and pairing also validate the object-list JSON and identifiers before reporting success.

With JDK 17, Kotlin compiler 2.0.21 and Node 22.16+ on PATH, run from the repository root (port 8787 must be free):

```sh
kotlinc client/app/src/main/java/life/zerotrust/dev/{Vault,ServerEndpoint,BackupTransport}.kt client/tests/TransportTest.kt -include-runtime -d /tmp/maticcode/transport-test.jar
java -jar /tmp/maticcode/transport-test.jar
node --experimental-strip-types server/transport-test.ts /tmp/maticcode/transport-test.jar
```

Create the temporary output directory first when running outside this coding environment. The first run tests response faults and identical retry with a local synthetic HTTP server. The second uses the real Node storage implementation, verifies encrypted disk content and authenticated restore, then removes the synthetic device from the active authorization map and confirms rejection. It does not exercise CLI enrolment/revocation, Android Keystore, SAF, Android TLS, or Windows. CI runs both checks using a checksum-pinned test compiler (Apache-2.0); no application dependency was added.

### Camera QR pairing

The Connection section now has **Scan pairing QR code**. Use **Enrol device** in the stopped Windows GUI, then start the server and open **Pairing QR**. Scan within the app; the scanner is bundled, performs local decoding and needs no Google Play Services or external scanner app. Camera permission is requested only when scanning; cancellation/denial leaves pairing unchanged. Cameras are optional, so manual credential entry remains available.

After scanning, explicitly confirm the server URL and device ID. No request is sent to the scanned destination before confirmation. Normal TLS and API verification then run; only successful verification saves credentials to Keystore, bound to that endpoint. Saved pairing cannot be silently replaced. Recovery/content keys remain separate and session-only. QR and scanner windows block Android screenshots/recents; code text is never shown or logged by this application. QR screenshots on Windows must still be kept private.

Strict bounded `zerotrust-pair-v1` codes transfer the existing reusable credential; they do not prove physical-device ownership, prevent copying/replay, expire, or become single-use. Revoke compromised credentials on the stopped server. There is no new cryptographic enrolment construction.

Dependencies: JourneyApps ZXing Android Embedded 4.3.0, ZXing core 3.5.3 and AndroidX Core 1.13.1 (Apache-2.0), locked in `app/gradle.lockfile`. ZXing's `com.google.zxing` package is a bundled open-source barcode library, not a Google service. AndroidX Core explicitly supplies scanner permission helpers missing from JourneyApps's Maven dependency declaration. The existing Activity uses the library's deprecated `IntentIntegrator` API to preserve its current Activity/result workflow. See `docs/DEPENDENCIES.md` for licences.
