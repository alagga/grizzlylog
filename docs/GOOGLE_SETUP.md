# Google setup (maintainer only)
End users simply authorize their Google account and paste a spreadsheet link. A single maintainer-owned Google Cloud project serves all users; never ask each athlete to create one.
1. Enable Sheets API, set up consent/audience and register Android OAuth client for com.grizzlylog.app + stable signer SHA-1. Add test users during testing; public distribution may require verification.
2. Install stable-signed APK and authorize with an account having sheet access.
3. No web secret or access token in repository or APK. ChatGPT Drive connection is separate.
4. Read-only preview; verify layout, hidden rows, grouped sets, exercise links and test copy before any writes.
See SIGNING.md. Reference: https://developer.android.com/identity/authorization and https://developers.google.com/workspace/sheets/api/reference/rest/v4/spreadsheets/get.
