# Experimental HTTPS backup endpoint on Windows

This adds transport security to the existing prototype, not production protocol approval. Use synthetic files until the outstanding recovery, rollback, resource-abuse and independent-review gates pass. No automatic router changes, certificate issuance or background renewal are performed.

## Trust and certificate requirements

Android verifies the public endpoint using its system CA trust and the URL hostname/IP. The server requires a PEM leaf certificate plus intermediates (`fullchain.pem`) and matching PEM private key. The leaf must be currently valid and have a subject alternative name covering the public IPv4 or hostname. Startup checks identity, dates, key match and TLS compatibility; it cannot establish that Android trusts the issuer or that the full chain is valid for every client. A self-signed certificate will not work with the normal APK. Do not disable client TLS verification.

Obtain the certificate from a publicly trusted certificate authority with support for your chosen identity. Numeric IPv4 requires an IP-address SAN, not a DNS certificate with an IP in its common name. Certificate availability, validation challenges and renewal depend on the CA. A hostname with an A record pointing to your public IPv4 is also supported. Arrange renewal before expiry; after replacing certificate files, stop and restart the server to load them. Issuance may require additional temporary validation access depending on the provider; the running backup service itself uses TCP 443 only.

The TLS private key authenticates this server; it is unrelated to Android recovery/content keys. The Windows process sees bearer tokens, connection metadata and encrypted objects, but receives no content decryption keys. Transfer the offline-generated device token privately to the owner, and explicitly pair with the final HTTPS URL. The app requires forgetting the old pairing before changing endpoints. Revocation still requires stopping the server, revoking through the local GUI/CLI, and restarting.

## Windows configuration

1. Use the updated server folder containing `https-config.ts`. Keep ports closed while preparing the certificate.
2. Put your CA-issued full chain and key in `server\secrets\fullchain.pem` and `server\secrets\private.key`. Restrict this folder to the Windows account running the server and administrators using NTFS permissions. Never share the key or put it in chat. The folder and PEM/key files are ignored by Git.
3. Copy the example locally from PowerShell in `server`:

   ```powershell
   Copy-Item .\https.example.json .\https.local.json
   notepad .\https.local.json
   ```

4. Replace `192.0.2.10` with the public IPv4 covered by your certificate (or its DNS hostname). Keep `port` at `443`. Set `host` to the Windows PC's reserved LAN IPv4 for a specific interface, or explicitly use `0.0.0.0` to listen on all IPv4 interfaces. The public router address is normally NOT assigned to the Windows network adapter; do not put it in `host`. File paths are resolved relative to this JSON file. The configuration contains paths, not key bytes or tokens.
5. In that PowerShell window, select HTTPS explicitly and start the existing GUI:

   ```powershell
   $env:ZT_HTTPS_CONFIG = (Resolve-Path .\https.local.json).Path
   .\zerotrust-gui.cmd
   ```

   Enrol a device while stopped if needed, then Start server. The private console must show `https://YOUR_IDENTITY:443`, not the local HTTP API. The GUI inherits the setting only when launched from this window. Alternatively run `npm start` in the same window. Invalid settings cause startup failure, never an HTTP fallback. In HTTPS mode there is no listener on 8787; dashboard remains strictly `127.0.0.1:8788`.
6. Confirm the endpoint on a machine which can route to the certificate identity:

   ```powershell
   curl.exe --connect-timeout 10 https://YOUR_IDENTITY/
   ```

   A `404` is expected at `/`; certificate errors are not. Do not use `-k`. This check alone does not test device authentication or Android trust. If your router lacks NAT loopback, use an external connection after configuring the rule below.

## Router and Windows Firewall (operator-controlled)

After local TLS checks, reserve the Windows PC's LAN IPv4 in your router. Compare the router's WAN IPv4 with your externally observed IPv4. If they differ, resolve upstream NAT/CGNAT with your router operator or ISP first.

Create a router rule forwarding **TCP external 443 to the Windows PC's LAN IPv4, TCP internal 443**. Add a Windows Firewall inbound rule for the Node server's TCP 443 on the intended network profile. Never forward 8787 or 8788; no UDP rule is required by this listener. This software does not create these rules. Disable the forwarding/firewall rule when stopping experimental access.

With Wi-Fi disabled on your phone, enter `https://YOUR_PUBLIC_IPV4` (or the certified hostname), your device ID and token. Test connection and explicitly remember the pairing, then upload a synthetic file and restore/compare it. Verify unknown/revoked tokens are rejected, and that dashboard port 8788 is unreachable externally. Do not enter credentials until certificate validation succeeds. Public IP changes invalidate direct-IP pairing/certificates until the certificate and endpoint are deliberately updated.

## Diagnostics and limits

- No connection: check public vs WAN IPv4, router rule, Windows firewall, bind address, ISP port restrictions and server status.
- Certificate failure: check SAN identity, system time, expiry and the intermediate chain. The app trusts system CAs only. Fix the certificate; there is no insecure override.
- Server fails to start: check JSON fields, certificate paths/key permissions, matching PEM key, and whether TCP 443 or dashboard 8788 is occupied. No listener should remain after startup failure.
- This mode does not make the prototype resistant to internet-scale resource exhaustion. It retains existing per-device quota, 16 connections, bounded request bodies, TLS handshake/request/header timeouts, but has no global storage cap or comprehensive rate limiting. No unattended production deployment is approved.
- Returning to local USB: stop the server, run `Remove-Item Env:ZT_HTTPS_CONFIG` in the launching PowerShell, reopen the GUI, and use the documented USB tunnel. Forget/re-pair in Android for the changed endpoint.

## Automated transport checks

With Node 22.16+ and OpenSSL on PATH, run `npm test` and `npm run test:https` from `server`. The HTTPS check generates temporary synthetic certificates, tests certificate identity/config rejection, untrusted-client rejection, token rejection, encrypted-object upload/read-back and absence of admin routes. It binds loopback on a random port and deletes its synthetic material. It does not issue a public certificate or validate your router, Android device or Windows runtime.
