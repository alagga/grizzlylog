
## Build 92 · per-file authorization trial (#115)

Only drive.file is requested, excluding previously granted scopes. Use the Android Google Picker for exactly one native Sheet. The optional link filters choices and never grants access. Reselect the connected file before switching or exporting. Keep the same account. Existing grants are not revoked by updating. Enable Google Picker API, Sheets API and Drive API in the same project. Keep the production beta unchanged pending acceptance. Test cancellation, existing connection, cold restart, read, guarded write and export with a disposable copy. No fallback to broad scopes.

Source review: authorization for sync, import, refresh, recheck and export shares one builder. Picker result and optional filter must match before refresh. No real data or tokens logged. Device, consent and account tests pending.
