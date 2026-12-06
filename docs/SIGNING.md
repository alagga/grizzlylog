# Stable app signing (one-time maintainer setup)
CI supports a stable private signer via repository Actions secrets. Until they exist the build is labeled a disposable debug preview, not update-compatible. Do not commit keys, passwords or base64. Existing debug APK cannot be migrated in-place to another certificate; uninstall only if there are no real records, otherwise export backup first.
Generate a dedicated JKS offline:
```sh
keytool -genkeypair -v -keystore grizzlylog-signing.jks -storetype JKS -alias grizzlylog -keyalg RSA -keysize 3072 -validity 10000
```
Keep an encrypted backup. In repository Settings > Secrets and variables > Actions, add GRIZZLYLOG_KEYSTORE_B64 (base64 of JKS), GRIZZLYLOG_STORE_PASSWORD, GRIZZLYLOG_KEY_ALIAS (grizzlylog), GRIZZLYLOG_KEY_PASSWORD. Use strong single-line passwords. With GitHub CLI authenticated locally, use gh secret set with stdin rather than exposing values in terminal history. No connector secret-write endpoint is available in this chat. A maintainer must supply secrets securely, never paste them in chat. CI verifies the resulting certificate with apksigner. Register its SHA-1 once in Google Cloud. Every subsequent preview built with those secrets will share the signature. For release builds later configure release signing with same key or explicit migration strategy.
