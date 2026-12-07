# Architecture

Kotlin, Compose Material 3, Room, WorkManager, Google Sheets v4 with OAuth user authorization, Android Photo Picker. No server needed. Separate pure domain logic, Sheets adapter, local repository, UI. Read-only preview implements Google Identity AuthorizationClient and Sheets GET requests, metadata and visible-week projection. OAuth configuration and live import validation pending. No writes or persistent training data yet.

Data model: remote sheet identity + layout snapshot -> published plan; immutable local workout/session/set UUIDs -> logs, notes, attachments, share state. Plan refresh must not cascade-delete local data. Pending changes reference baseline and exact athlete cell, grouped by cell. Read current structure and raw cell before write; reject ambiguity, protection, formula, rich text, hidden row, changed baseline, moved target. Re-read after write. No CAS in Sheets: concurrent edits can still race. Test copy and explicit enablement required.

Storage: transactionally persist set edits and outbox, session completion and RPE; backup export/import with version and validation, no credentials. Videos via persisted URI or explicit app-owned copy; backup UI states whether videos included. No hidden-sheet storage by default. Local storage alone cannot protect against device loss/uninstall; backups are necessary.

Google OAuth setup requires Android package and signing certificate SHA-1, OAuth consent/test users, appropriate scopes. No secrets in APK. Read-only initial connection; separate authorization for writes. Current package chosen com.grizzlylog.app.

Build 20: independent atomic per-block files in block-archive/<SHA-256 workbook scope>/<sheet id>.json, preserving original selected-plan cache. Selected grid is projected off UI thread. Historical executor loads cache and sequentially fetches due recognized visible blocks, using existing read-only token; only current sheet scope is published, cancel old jobs on new scope/destroy. Local workout saves remain on the existing executor. Older snapshot retained on fetch failure. History exercise grouping computed on Dispatchers.Default; expanded records are lazy list rows. No Room/WorkManager migration yet.

Build 21: same-catalog in-flight archive jobs survive active-block changes and ordinary refresh; repeated explicit full-sync action disabled while archive is busy. Cache format adds optional confirmedNonDates array, older cache files remain readable and obtain metadata on refresh. Modern plan fingerprint still uses original date-format flags to preserve local session identity.
