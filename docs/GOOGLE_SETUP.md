# Google Sheets test setup
Current preview uses Google Play services AuthorizationClient with scope spreadsheets.readonly and direct Sheets REST GET. No server, no credential stored in repository. Paste the test-copy link in app; do not commit it. The selected Google account must have access. ChatGPT's Drive connection is separate.

1. In Google Cloud Console create/select a project and enable Google Sheets API.
2. Configure Google Auth Platform consent/branding/audience; for external testing add the athlete's own Google account as test user, configure spreadsheets.readonly data access.
3. Create an Android OAuth client for package com.grizzlylog.app and the SHA-1 of the APK (shown in app, also by apksigner or signingReport). A web client secret is NOT needed. Google configuration cannot be supplied by this repository.
4. Install the exact signed APK, paste the link, authorize and choose a block. Report errors (no tokens, URLs or personal data in public issue). If signing changes, register the new SHA-1. A stable privately managed signing key is needed for update-compatible APKs; no signing private key should be committed.
5. Verify imported visible days, weeks, targets, actual values and red indicators against the disposable copy. No writes exist in this build.

Current CI uses disposable debug signing; uninstall/reinstall may be required across builds. Never uninstall a future version with real training logs without backup. Test copy access and OAuth configuration must be verified by the user; no claim of end-to-end live success yet. Reference: https://developer.android.com/identity/authorization and https://developers.google.com/workspace/sheets/api/reference/rest/v4/spreadsheets/get.
