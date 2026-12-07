# Google setup (maintainer only)
End users simply authorize their Google account and paste a spreadsheet link. A single maintainer-owned Google Cloud project serves all users; never ask each athlete to create one.
1. Enable Sheets API, set up consent/audience and register Android OAuth client for com.grizzlylog.app + stable signer SHA-1. Add test users during testing; public distribution may require verification.
2. Install stable-signed APK and authorize with an account having sheet access.
3. No web secret or access token in repository or APK. ChatGPT Drive connection is separate.
4. Read-only preview; verify layout, hidden rows, grouped sets, exercise links and test copy before any writes.
See SIGNING.md. Reference: https://developer.android.com/identity/authorization and https://developers.google.com/workspace/sheets/api/reference/rest/v4/spreadsheets/get.

## Current setup sequence
The user has created the Google Cloud project. Enable Google Sheets API, complete Google Auth Platform Branding, choose External audience (for a personal account), add the user's Google account as a test user, add spreadsheets.readonly under Data Access. Do not request Drive scopes. Create Android OAuth client using the pinned SHA-1 in config/signing-cert.json (format with colons). Phone-only provisioning is described in SIGNING.md; no local PC is needed. This AuthorizationClient flow identifies the app by its package and certificate; no client secret or google-services.json required for this implementation. Live authentication remains unverified until the stable APK is tested. For eventual public distribution review OAuth verification requirements; testing does not establish public approval.

## First write test (build 18)
Normal plan connection requests spreadsheets.readonly as before. On explicit write-test confirmation only, request https://www.googleapis.com/auth/spreadsheets via separate authorization result. Maintainer may need to add this scope under Google Auth Platform > Data Access, retaining test audience/users and existing Android OAuth client/cert. Do not add Drive scope or embed secrets. This broader Google scope is not itself restricted to the test copy; app checks the connected copy URL and confirmation before its narrow single-cell operation. Use only a disposable copy. Device OAuth and live API readback still need verification.
