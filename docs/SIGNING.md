# Stable app signing — one-time maintainer setup
The stable certificate has been generated at the maintainer's explicit request for a phone-only setup. Only its public SHA-1 and SHA-256 pins are committed in config/signing-cert.json. The private key, password and bundle must never enter source control, issues, ordinary messages or CI artifacts. The initial bundle was delivered privately as a chat attachment; it contains the signing key AND password and must be treated as an unencrypted private key. Keep it securely in an encrypted password manager/vault; remove unsecured local copies after backup, clear clipboard, do not forward. For a public production release, review the security implications of cloud-generated key material and decide whether to use a separate production signer before real data accumulates.

## Phone setup (replaces previous four-secret instructions)
1. Open the repository https://github.com/alagga/grizzlylog/settings/secrets/actions/new as repository owner in a browser (desktop mode if needed).
2. Name: GRIZZLYLOG_SIGNING_BUNDLE. Secret value: the entire contents of the ORIGINAL private signing bundle, unchanged. Save as repository secret (not variable).
3. Confirm completion only. No secret values in chat. GitHub Actions decodes and verifies the certificate before compiling and checks the resulting APK against both public pins. Missing/invalid bundle or wrong certificate fails closed; no disposable fallback.
4. Register only the public SHA-1 and package com.grizzlylog.app in Google Cloud; see GOOGLE_SETUP.md. An installed older debug APK cannot be updated in place because its certificate is different. Uninstall only if no real records, otherwise export backup first.

Optional later PC recovery: python scripts/setup_signing.py PATH_TO_ORIGINAL_PRIVATE_BUNDLE.txt (Python, JDK and authenticated GitHub CLI). This uploads only the verified original bundle; no new key generation. If lost, do not generate a replacement or change the public pin casually. A new signer requires explicit migration and OAuth re-registration.

CI uses only the single secret. Prior four-secret and variable setup is superseded. No repository administrative secret-write tool is available to this chat; owner must create the secret through GitHub. Future release builds should use same signer or explicit migration; current builds are signed debug previews.

Build 23: CI stable-signed debug-variant preview sets debuggable=false to test normal ART behavior without debugger overhead. Local unsigned/developer debug builds unchanged. No minification, package/signing/versionName unchanged; diagnostics remain available.

## Public repository (2026-12-13)
The repository is public; the stable signing bundle must remain a secret. The existing CI workflow is intentionally unchanged. Keep fork pull-request permissions read-only, never forward secrets to untrusted fork PRs, and never approve unreviewed code for secret-bearing runs. Fork PRs without the signing secret will fail the existing signed-build gate; this is intentional until a separate unsigned check is approved. Verify Actions settings as repository owner.
