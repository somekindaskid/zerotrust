# Threat model — draft

## Assets and trust

Protect file contents, names, directory trees, encrypted manifests, device credentials, recovery secrets, signing keys and restore integrity. The device owner is trusted to choose data and destinations. Android and its cryptographic implementation are trusted while uncompromised. Treat network, storage server and update hosting as potentially hostile to confidentiality and integrity.

| Threat | Required mitigation / limit |
|---|---|
| Stolen server disk or curious administrator | Encrypt contents and catalogue on Android; no server-side keys. |
| Network interception or fake endpoint | Verified HTTPS and explicit enrolment; reject certificate mismatch. |
| Cross-device access | Authenticated namespace authorization on every object and manifest operation; isolation tests. |
| Tampering, truncation, replay or rollback | Authenticated encryption, validated formats, manifest consistency and rollback detection policy; fail closed. |
| Interrupted uploads or corruption | Resumable idempotent transfer, atomic publication, verified restore. |
| Stolen phone or lost phone | OS-protected key storage, owner recovery flow, revoke device credentials; evaluate unlocked-device compromise. |
| Malicious update / leaked CI credential | Signed manifests and packages, protected signing keys, scoped secrets, dependency review and rotation procedure. |
| Accidental deletion or ransomware | Retention, confirmation, backups of ciphertext, tested recovery; no guarantee against host administrator destruction. |
| Unauthorised export | Explicit, scoped phone consent; no master-key export; acknowledge copies cannot be revoked. |
| Resource exhaustion / path traversal | Quotas, bounds, rate limits, generated IDs, least privilege, test malformed inputs. |

## Explicit limits

Server sees connection timing, IP addresses, storage volume, opaque device/object identifiers and ciphertext sizes unless mitigated. This system is not anonymity software. An unlocked compromised client can access data it can decrypt; malware, physical coercion and host denial of service are not solved by encryption. Android sandbox boundaries must not be bypassed. Server deletion prevention cannot override a host administrator. No claim of formal security or independent audit.

## Release gate

Review key lifecycle, nonce uniqueness, authenticated metadata, enrolment, recovery, consent, rollback, parser bounds and supply chain. Use synthetic fixtures and adversarial tests. Require independent review of cryptographic protocol before any sensitive real-world use.
