# Agent instructions

Read README.md, docs/SPEC.md, docs/ARCHITECTURE.md, docs/THREAT-MODEL.md, docs/PROTOCOL.md, docs/ROADMAP.md and docs/STATUS.md before changes. Treat requirements as binding; protocol design decisions marked pending are not approved implementations.

Work one roadmap milestone at a time. Before coding, inspect the existing files and tests; state the intended scope. Keep changes reviewable, document assumptions, add tests and update STATUS.md with actual results, unresolved issues and next steps. Never mark an unrun test as passed. Do not silently change the trust model or enable public access to the control panel.

Use maintained libraries and platform security APIs; do not implement cryptographic primitives. Never introduce remote collection, permission bypass, covert background behavior, unattended disclosure or access to another person's data. Only process files explicitly selected and authorised by the owner. Default to denying requests without authentication, permission or consent.

Keep private keys, tokens, recovery material and user data out of source, build logs and test fixtures. Use synthetic data and placeholders. No automatic release or production deployment until security gates pass. Keep dependency versions locked; report new dependencies and licences. No secrets in prompts.

For each milestone: plan → implement → test → review diff → update status → commit. Stop at unresolved security assumptions rather than inventing them.
