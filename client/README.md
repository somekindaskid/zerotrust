# Android development client

Settings → Screenshot icon layout provides a live preview and size/horizontal/vertical sliders. Size is48–96dp; normalized position persists across display-size changes and clamps to the available display bounds. Drag the floating shutter to reposition; movement beyond touch slop suppresses capture and long-press, while a normal tap still captures. Reset restores56dp at the lower right. Physical drag/system-inset/orientation/large-font testing remains required.

The floating screenshot shutter is not a secure overlay window, so it can be mirrored by scrcpy without a protected black region. It is still removed before shutter capture. Main/QR screen privacy remains controlled by Settings → Hide screen (on by default); turn that preference off explicitly when mirroring zerotrust itself. Other apps' protected screens remain protected.

## Optional floating screenshot shutter (Android 11+)

Settings → Floating screenshot shutter explains scope then opens Android Accessibility settings. Owner must explicitly enable zerotrust screenshot shutter there. In-app toggle and system service must both be enabled. A branded bottom-right Accessibility overlay is the shutter (no additional draw-over-apps permission). Tap once to capture; long-press switches it off. No event subscription/window-content retrieval, monitoring loop, automatic screenshots or permission automation. Android protected windows are refused; this does not bypass FLAG_SECURE or guarantee capture is undetectable by other apps.

After capture, zerotrust opens locked for normal app authentication, then previews Save encrypted / Discard. Saving requires recovery unlock and uploads/reads back the image through existing encrypted chunks, then attempts Screenshots membership in the encrypted remote catalogue. Capture deleted after verified upload; catalogue conflict reports uploaded but unfiled. Failed upload retains private pending capture for explicit retry/discard. Only one pending screenshot exists, stored as plaintext PNG under noBackupFilesDir, not gallery/public storage; stale captures older than10minutes are removed when next checked. Process/OS deletion is not secure erase. Interrupted review/background dismisses the preview; Settings → Review pending screenshot resumes it. Never silently uploads captures, exports to other apps, or deletes unrelated images. Full-resolution pixels bounded24million; no cloud preview service. Accessibility/privacy/locked-screen/multiple-display behavior and overlay positioning require physical-device testing. No new dependencies.

Status feedback now uses a small top-of-content popup banner lasting three seconds. New feedback replaces it and restarts that timeout; it does not shift the page or use system-wide toast windows. Lock/background/revocation clears it without replay. Transfer progress remains visible separately while work runs. Detailed security/consent messages remain dialogs/Help, not only transient feedback.

## Directional navigation motion

Tab changes slide/fade horizontally: moving toward later tabs enters from the right, returning enters from the left (220ms outgoing/260ms incoming, Material-style easing). Setup/subpage transitions use forward/back depth. A clear horizontal swipe across main-tab content moves to the adjacent tab, no wraparound. It rejects short/diagonal/vertical gestures and excludes text editors/horizontal scroll controls; locked/revoked/busy/auth/picker/dialog states disable tab swipes. This is swipe-to-switch on release, not an interactive drag-following ViewPager. Page scroll/view state is retained. Material cards use a subtle98% press/release scale alongside existing ripples; system/app disabled motion remains respected. Direction/swipe policy tests pass; physical gesture/IME/TalkBack/rapid-tab rendering still needs device verification.

## Online explorer list/grid and deletion

Your files has a saved List/Grid toggle. Both layouts share Open securely / Restore a copy / Move to folder / Delete permanently actions. Deletion requires explicit confirmation, uses the existing authenticated legacy-object or chunked-file DELETE route, and removes the row only after server success. Encrypted folder-assignment cleanup is a separate conditional catalogue transaction; failure does not undo file deletion. No trash/undo, no deletion of the phone's original. Local explorer navigation and its creation/browsing screens have been removed; Android system file/folder pickers remain for selecting backup sources. The online encrypted text-file creator is unchanged.

This revision passed Android debug build/lint/instrumentation compilation using /tmp build directories. Physical list/grid layout and delete-confirm/cancel/catalogue-conflict UI checks remain unrun.

## Server-persisted encrypted folders

The current folder catalogue supersedes phone-only category storage. Folder names and file membership serialize inside an authenticated Vault object encrypted with the ORIGINAL recovery key before upload. Windows stores only the bounded opaque `catalogue` ciphertext in the device namespace, accounts for its quota, and never receives plaintext folder names. These are logical folders organizing existing backups, not plaintext NTFS folders or nested directory snapshots. Current bounds remain30 folders/10000 memberships.

GET/PUT catalogue is authenticated per device. Writes require If-None-Match for first creation or If-Match of the downloaded ciphertext SHA256 ETag for updates; conflicts fail rather than merge/overwrite. Every save is read-back verified. Fresh random Vault IDs/nonces are used for each new encrypted revision. Existing local categories migrate only when no server catalogue exists; upload failure leaves the local index intact. Upgrade server before Android. A404 on old servers is not proof of empty supported catalogue: first write will fail visibly. Same namespace credentials + original recovery key can load organization on another authorized install; new enrolment creates another namespace, not access to the old one. A malicious host can still roll back/delete ciphertext; no independent reviewed rollback protection is claimed.

## Categories and new online text files

The online **Your files** library now uses category chips, file rows and a compact **Create** menu. Create a category (up to30, names1–40characters), filter by category/All files/Uncategorized, or select a file → Move to category. Removing a category only clears local assignments and never deletes server backups. Categories/assignments are encrypted using a separate Android Keystore AES-GCM key, AtomicFile under noBackupFilesDir, and endpoint/device-bound context. They organize this phone only: no server directory/sync, cross-phone recovery or persistent plaintext names. Clear pairing removes the local category index; explorer exit/background/revocation clears visible names/category metadata from memory.

Create → Text file explicitly confirms **Create & upload**: enter a unique .txt/.md name and up to64KiB UTF-8 text. The existing recovery unlock, chunk encryption, upload and read-back verification path creates a NEW backup, never overwriting an existing file or silently uploading drafts. The category assignment is local and its failure is reported separately from upload success. Duplicate-name checking covers the first100 files shown in the explorer, not the complete server catalogue. Existing file Open still requires fresh recovery authentication. Local SAF text-file creation remains a separate phone-local action.

Verification for this revision: pure CategoryIndex test roundtrip/bounds/duplicate names/invalid assignment/remove/malformed records passed; Android compile/lint/instrumentation compilation passed using a temporary build directory because root disk exhaustion corrupted generated lint state. Category Keystore persistence, popup/chip rendering and create-to-upload interaction still need physical-device testing. No new dependencies or server changes.

## Online explorer and per-file viewers

Home/Backups → Online explorer decrypts the first100 backup names/sizes locally after recovery unlock. Chunked-file names come from small encrypted manifests. Legacy object names require downloading/authenticating their entire bounded object because that format combines names/content; content bytes are immediately discarded. Names remain in UI memory only, cleared when leaving the explorer, locking/backgrounding or revocation. This is a per-device backup listing, not arbitrary server filesystem browsing or a new remote directory format.

Each Open action requires a fresh biometric recovery Cipher operation, even if the name-listing/session key is already in memory. Without a protected copy, the user must manually re-enter the original key for each file. Selected contents download/authenticate into private temporary cache only after this action, bounded to2GiB preview; unsupported/larger files use existing Restore. Temp previews are removed on dismiss/lock/revocation/destroy and next startup for leftovers; not secure erase. Sufficient phone disk required. No external viewer intents/WebView/remote content loads.

Built-ins: UTF-8 scratch text editor up to1MiB (edits NOT saved/uploaded), read-only ZIP contents list up to1000 entries with unsafe paths rejected (no extraction or editing entries), sampled image preview up to2048pixels/side, VideoView playback with local media controls (Android codec-dependent). ZIPs appear as archive objects, not a fully navigable snapshot tree. Physical viewer/video/biometric/background cleanup tests remain required; compile/parser tests are not proof of those runtimes. Server files/formats unchanged by this client work.

## Returning users: unlock without repeating setup

If setup was completed and a protected recovery copy exists, Create backup / Restore now opens a focused **Unlock your recovery key** dialog when the in-memory key is empty. **Use fingerprint** unlocks the same saved key and resumes the requested action only after successful biometric decryption. Cancellation leaves the action unstarted. **Set new key** first explains that a replacement cannot restore previous backups and does not overwrite the saved copy; opening key setup is explicit. Old installs with saved pairing+protected key use this returning-user flow too. First-time/no-saved-copy cases still need key setup. Backgrounding clears pending action continuation as well as key input.

Home and Settings use icon-and-description Material cards, grouping connection/security, appearance and support instead of a wall of equally prominent buttons. Backups has file/folder/explorer selection rows with one primary **Create encrypted backup** action; Restore has one primary restore action with destructive actions visually secondary. Existing permissions, authentication, backup format and revocation screen remain unchanged. Device visual/accessibility and biometric resume behavior need physical verification.

Kotlin / Material Components, Android 8+ (min SDK 26, target 35), no Google Play Services. Development prototype: use synthetic test files. See [actual status](../docs/STATUS.md) and [threat model](../docs/THREAT-MODEL.md); a polished interface is not production readiness.

## Two independent authentication boundaries

**Whole-app lock:** always locked on launch. Tap **Unlock app**. Android 11+ uses the platform BiometricPrompt with `BIOMETRIC_STRONG | DEVICE_CREDENTIAL`; Android 8–10 uses the platform device-lock confirmation screen. A secure system PIN/password/pattern is required; without one the app stays locked and explains how to retry. Cancellation leaves an explicit retry button, not a prompt loop. App authentication does not unwrap content keys.

**Recovery-key unlock:** opt-in local copy of the SAME original 32-byte recovery key. First save/verify server pairing, enter your original key (generate only for a first backup), save a private external recovery copy, acknowledge it, then choose **Save key securely on this device**. Android Keystore generates a biometric-only AES-256-GCM wrapping key with per-operation authentication; BiometricPrompt receives the actual Cipher CryptoObject. Android 11+ explicitly requires `AUTH_BIOMETRIC_STRONG`; Android 9–10 uses auth-per-use biometric Keystore. Android 8 supports manual entry only. Device credentials used for app unlock never authorize this key's cryptographic operations. Strong biometric enrollment and suitable platform/Keystore support are required; no insecure fallback or hardware-backed/StrongBox guarantee.

Wrapped bytes are versioned (`ZTRK`, version 2, 12-byte IV, 48-byte ciphertext/tag; exact total 65 bytes), stored in AtomicFile under `noBackupFilesDir`, with authenticated version + endpoint/device context. Malformed/legacy records, unavailable aliases, invalidated keys or failed authentication fail closed. Existing copies are never silently overwritten or keys regenerated. Old 30-second convenience records are intentionally not auto-migrated: unlock the app, explicitly remove the old local copy and re-enter your separately saved ORIGINAL recovery key, then save anew with biometrics. Backup encryption/wire formats are unchanged. Removing local pairing also removes its local recovery copy only after app authentication.

Settings has separate **Unlock saved recovery key** and **Remove unavailable local recovery copy** actions. Uninstall, biometric enrollment changes, Keystore loss and device loss can invalidate the saved copy. Removing it does not decrypt, delete or recover server backups. The server cannot reset encryption. Preserve the SAME original key externally; a new key cannot restore earlier backups.

## Backgrounding, system pickers and privacy

Leaving the foreground hides content immediately, clears the recovery-key field, dismisses app dialogs, cancels pending biometric operations and invalidates their generation tickets. App authentication and recovery decryption use different callbacks and scopes. Returning from a picker/QR scanner requires **Unlock app** again; results wait until authentication succeeds. Worker completions are similarly deferred. On destruction their key/data buffers or temporary restore files are discarded rather than displayed.

Already-started transfers may finish while the interface is locked using their temporary key bytes, cleared on completion. Hiding/locking is NOT transfer cancellation. Android may still stop the process; phone-restart resume is unavailable. Returned restored-data buffers and verified temporary files remain private until app unlock and explicit destination consent, and are cleaned on normal completion/cancel/error or next-start crash cleanup. Deletion is not secure erase; compromised unlocked clients and OS memory inspection are outside this model.

**Hide screen** is a persistent Material switch in Settings, on by default. It applies FLAG_SECURE to Main and QR scanner. Turning it off permits normal Android screenshots/recording and may expose recent-app views. It never disables app authentication. Help documents this distinction. Backup/device-transfer extraction is excluded; no key is put into view saved state, autofill, logs or ordinary settings.

## Guided UI and palettes

Welcome → connection/QR → recovery → setup complete, followed by Home/Backups/Restore/Settings. Current-session verification gates setup; saved pairing is not reported as a live connection. Object history is a live opaque-ID listing rather than fabricated named snapshots. Status and file counts come from actual operations; there is no simulated throughput/ETA.

Settings → Help contains detailed limits/security guidance. Buttons size to content for larger text and remain keyboard focusable. Scrollable centered pages cap at 680 dp. Shared page motion is a 240 ms fade/12 dp translation with PathInterpolator(.2,0,0,1), no control staggering. Lavender/Ocean/Grove palettes persist locally and animate accent/surface/background over 360 ms, tinting navigation, buttons, cards, fields, progress and lock screen; dialogs use corresponding Material theme overlays. Android's disabled animation setting overrides motion. Superseded animations are cancelled and lifecycle teardown stops them.

Original adaptive launcher artwork uses a layered dark background, lavender shield/keyhole foreground and Android13 monochrome vector. `icon` and `roundIcon` use the adaptive resource; artwork stays centered in the safe region. No new dependency was needed.

## Client-only file explorer

Open from Home or Backups → **Browse a selected folder**. ACTION_OPEN_DOCUMENT_TREE requests explicit read/write grant; no broad storage permission, hidden scanning or persistent permission retention. DocumentsContract browses only that tree, maximum 500 entries per directory and 32 navigation levels. Up/Refresh and selecting an existing file or nested folder for manual backup are supported. Virtual documents are omitted from display.

**New text file** asks for a safe filename and text. UTF-8 output is bounded to 64 KiB, rejecting traversal, control/invalid/reserved names and case-insensitive duplicates. Read-only providers or revoked access produce errors. A failed write attempts deletion only of the document it just created, and reports when a partial may remain. Concurrent provider changes can still cause creation failure/auto-renaming; this is not a transactional filesystem. These files are local PLAINTEXT until explicitly selected for encrypted backup. No automatic upload.

## Backups and connections

Individual files stream in 4 MiB authenticated encrypted chunks with read-back and encrypted manifest commit; old 8 MiB per-file cap removed, but configured quota, chunk-count and disk limits remain. Existing legacy objects still restore. Restore authenticates all parts to private temporary disk before destination selection. Folder ZIPs retain 8 MiB/100-entry limits and restore as ZIPs. See [chunk format](../docs/CHUNKED-FILES.md). No snapshots/incremental/scheduling/phone-restart resume. Failed uploads reserve quota until explicitly discarded.

HTTPS uses Android platform CA trust/hostname verification, no fallback, redirects refused. Debug-only HTTP is restricted to `http://127.0.0.1:8787` for a USB tunnel. Pairing is endpoint-bound in Keystore and must be explicitly forgotten before replacement. QR transfers reusable access credentials, not recovery keys or expiring invitations; don't share screenshots. See [QR trust limits](../docs/PAIRING-QR.md) and [server HTTPS setup](../server/HTTPS.md).

## Build and verification

Requires JDK17, Android SDK35 and Gradle8.9 (no wrapper yet). From `client/`:

```sh
gradle --no-daemon :app:assembleDebug :app:lintDebug :app:assembleDebugAndroidTest
```

Output: `app/build/outputs/apk/debug/app-debug.apk`. Dependencies remain the existing locked Material1.12.0, AndroidX Core1.13.1 and ZXing stack; no new dependencies. Debug signing keys must match for in-place updates. Do not uninstall a user's app to work around a signature mismatch without protecting recovery material/data first.

Pure policy checks from repository root with Kotlin2.0.21:

```sh
kotlinc client/app/src/main/java/life/zerotrust/dev/{AppLockState,RecoveryRecord,ClientPreferences,ThemePalette,LocalTextRules}.kt client/tests/LocalPolicyTest.kt -include-runtime -d /tmp/maticcode/local-policy.jar
java -jar /tmp/maticcode/local-policy.jar
```

Create the temporary directory first outside this environment. Policy tests cover malformed/versioned records, generation rejection, independent app lock, privacy defaults/persistence, palette persistence and UTF-8/name boundaries. They do NOT prove Android authentication behavior. Instrumentation is compiled with the app; the existing suite must only run on a disposable unpaired install because pairing tests clear synthetic state:

```sh
adb shell am instrument -w life.zerotrust.dev.debug.test/life.zerotrust.dev.LocalDevelopmentChecks
```

Manual device gate: app launch/cancel/no-lock setup, device credential app unlock vs biometric-only key save/unlock/cancel, backgrounding mid-prompt/mid-transfer, stale callbacks, QR/picker return, local-copy invalidation/explicit removal/original-key re-entry, Hide screen on/off, large text/TalkBack, nested writable/read-only/revoked SAF providers and partial-document cleanup. Never claim these passed from compilation alone.
