# CI and release planning

Workflows will be added in Phase 6 after build/test scaffolds are available (ordinary CI may be added earlier). Separate Android and Windows release artifacts, lock dependencies, test before signing and validate provider integration before publishing. Use GitHub Actions secrets or protected environments for scoped Loof credentials and signing material. Never commit or print secrets. Rotate any credential shared in chat. No workflow, secret configuration or publication has been performed.
