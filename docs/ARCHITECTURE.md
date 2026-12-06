# Architecture

Kotlin, Compose Material 3, Room, WorkManager, Google Sheets v4 with OAuth user authorization, Android Photo Picker. No server needed. Separate pure domain logic, Sheets adapter, local repository, UI. Read-only preview implements Google Identity AuthorizationClient and Sheets GET requests, metadata and visible-week projection. OAuth configuration and live import validation pending. No writes or persistent training data yet.

Data model: remote sheet identity + layout snapshot -> published plan; immutable local workout/session/set UUIDs -> logs, notes, attachments, share state. Plan refresh must not cascade-delete local data. Pending changes reference baseline and exact athlete cell, grouped by cell. Read current structure and raw cell before write; reject ambiguity, protection, formula, rich text, hidden row, changed baseline, moved target. Re-read after write. No CAS in Sheets: concurrent edits can still race. Test copy and explicit enablement required.

Storage: transactionally persist set edits and outbox, session completion and RPE; backup export/import with version and validation, no credentials. Videos via persisted URI or explicit app-owned copy; backup UI states whether videos included. No hidden-sheet storage by default. Local storage alone cannot protect against device loss/uninstall; backups are necessary.

Google OAuth setup requires Android package and signing certificate SHA-1, OAuth consent/test users, appropriate scopes. No secrets in APK. Read-only initial connection; separate authorization for writes. Current package chosen com.grizzlylog.app.
