# Development release setup

## Signing

Provision a development-only APK signing key outside GitHub and retain an encrypted backup offline. Keep the existing package identity and key for each update; a differently signed APK cannot update an installed app. In the protected `android-signing` environment configure secrets `ZT_KEYSTORE_B64`, `ZT_SIGNING_STORE_PASSWORD`, `ZT_SIGNING_KEY_ALIAS`, `ZT_SIGNING_KEY_PASSWORD` and variable `ZT_SIGNING_CERT_SHA256` (the 64-hex SHA-256 certificate digest verified independently). Do not paste keys or passwords into chat, commits, logs or issue comments. Dispatch Development CI on the development branch with `signed_android` enabled. The job verifies the APK and compares its signing identity, and version code uses the run number. A normal debug artifact is not the persistently signed channel. No production release is authorized.

## Offline update verification

An operator uses the existing server release-manifest CLI to sign an APK with a separate Ed25519 release key. Provide the public key through an independently trusted channel, not alongside an untrusted download as the sole trust source. In Android Settings choose Verify signed update, the trusted public key, signed manifest, then exact APK. A compatible platform must support Ed25519. The app checks the signed envelope and file digest/size, package identity, signer metadata and increasing version code. This does not install or download the APK; Android package verification remains mandatory. The production trust anchor and online transport, rotation and publication policy remain open review gates.

## Windows local installer

Extract the development Windows archive. From an authorized local PowerShell session invoke `./install.ps1` with an optional new `-Destination` directory. It refuses existing destinations and does not modify services, firewall or startup. Open `admin.ps1` in the installed directory, enrol a test device, then invoke `start-server.ps1` to start the loopback API. Stop the server before device changes. Do not delete an existing storage directory to reinstall. Existing backups and configuration are not migrated automatically. Use synthetic test files only.
