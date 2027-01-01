# Experimental HTTPS listener decision — 2026-12-27

Scope: explicit operator-requested public IPv4 transport for synthetic development backups, using established Node HTTPS/TLS. This is separate from pending production backup protocol, recovery and release approval.

Use an opt-in `ZT_HTTPS_CONFIG` local file with explicit bind IPv4, port, public identity and certificate/key paths. Require a currently valid matching leaf with SAN identity and a usable matching private key before any listener starts. Client trust remains Android system CA/hostname validation; no self-signed bypass, custom trust store or automatic enrolment. Certificates are operator-provisioned and renewed; process restart loads renewal. No certificate keys/content keys are generated for deployment by the application.

HTTPS replaces the development backup listener; administration always remains on loopback. Existing manually generated device credentials and per-device authorization apply to every request. TLS authenticates server identity; device bearer tokens authenticate API access. Local operator and OS are trusted; they can read TLS keys and bearer tokens but not Android content keys. Certificate chain acceptance must be validated on the actual Android client, not inferred from server-side leaf inspection.

No router/firewall automation or production release. Residual blockers include internet resource-abuse controls/global quotas, Android/Windows/public-network tests, certificate lifecycle operation, reviewed production enrolment/recovery/nonce lifecycle, rollback and independent review. Default remains local-only. Reversal: stop, remove the opt-in environment variable, restart; client explicitly forgets/re-pairs for a different endpoint.
