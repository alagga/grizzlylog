# Architecture

Kotlin, Compose Material 3, Room, WorkManager, Google Sheets v4 with OAuth user authorization, Android Photo Picker. No server needed. Separate pure domain logic, Sheets adapter, local repository, UI. Read-only preview implements Google Identity AuthorizationClient and Sheets GET requests, metadata and visible-week projection. OAuth configuration and live import validation pending. No writes or persistent training data yet.

Data model: remote sheet identity + layout snapshot -> published plan; immutable local workout/session/set UUIDs -> logs, notes, attachments, share state. Plan refresh must not cascade-delete local data. Pending changes reference baseline and exact athlete cell, grouped by cell. Read current structure and raw cell before write; reject ambiguity, protection, formula, rich text, hidden row, changed baseline, moved target. Re-read after write. No CAS in Sheets: concurrent edits can still race. Test copy and explicit enablement required.

Storage: transactionally persist set edits and outbox, session completion and RPE; backup export/import with version and validation, no credentials. Videos via persisted URI or explicit app-owned copy; backup UI states whether videos included. No hidden-sheet storage by default. Local storage alone cannot protect against device loss/uninstall; backups are necessary.

Google OAuth setup requires Android package and signing certificate SHA-1, OAuth consent/test users, appropriate scopes. No secrets in APK. Read-only initial connection; separate authorization for writes. Current package chosen com.grizzlylog.app.

Build 20: independent atomic per-block files in block-archive/<SHA-256 workbook scope>/<sheet id>.json, preserving original selected-plan cache. Selected grid is projected off UI thread. Historical executor loads cache and sequentially fetches due recognized visible blocks, using existing read-only token; only current sheet scope is published, cancel old jobs on new scope/destroy. Local workout saves remain on the existing executor. Older snapshot retained on fetch failure. History exercise grouping computed on Dispatchers.Default; expanded records are lazy list rows. No Room/WorkManager migration yet.

Build 21: same-catalog in-flight archive jobs survive active-block changes and ordinary refresh; repeated explicit full-sync action disabled while archive is busy. Cache format adds optional confirmedNonDates array, older cache files remain readable and obtain metadata on refresh. Modern plan fingerprint still uses original date-format flags to preserve local session identity.

Build 22: SheetsReader reads grid dimensions and merges separately, then bounded rich cell windows of at most 6000 cells. Archive-only read discovers occupied row prefix via values endpoint (recheck growth at end), extends for merges, covers all columns; selected and write preflight retain full-grid coverage. Cancellation checked between windows. Bounded transient network/429/5xx retry. Historical snapshots remain atomic; only cache timestamp is streamed for replacement comparison; no duplicate disk reconstruction when projection retained. Archive outcome state distinguishes cached/complete/incomplete/aborted; per-block failures including OOM are contained where possible. No stronger snapshot atomicity across API calls is claimed.

Build 23: process-wide monotonic read quota gate shared across SheetsReader instances (minimum 1250ms between starts, >=60s global 429 cooldown; honors longer Retry-After within bounded policy); auto selected refresh skips active network archive. No network calls on UI thread. Cache aggregate audit off UI. Archive executor uses background Android thread priority.

Build 25: ImportReview.collect runs with PlanProjection off UI thread, retains compact local source findings only; no extra network requests, no additional persistence or external transmission. Review UI filters on demand. Existing cached grids reproject on startup.

Build 26: separate immutable source identity (key/sameExercise) from historyKey for narrow user-approved equivalences; no migration of persisted records, coordinates, fingerprints or write preflight. Future PR/chart grouping must use historyKey rather than title alone.

Build 28: movement family relevance is separate from exact history comparison and write identity. Review priority determined from finding role and newest numbered cached block; acknowledgement keyed by exact evidence. Future metric coverage contracts in IMPORT_AND_STATISTICS.md; not a new database or chart engine.
