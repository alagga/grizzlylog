# Approved product requirements (2026-12-06)

Name GrizzlyLog, original geometric bear icon, black/graphite/gold palette, red filming indicator, light and dark modes. Native Android, not a WebView. User-facing README separate from engineering docs.

## Training
- Week-by-week and sometimes day-by-day publication; hidden rows/columns are not active prescriptions. Preserve previous completed records when rows disappear. Display actual released weeks/days; planned block length is metadata, can change.
- Main lifts: usually one row per set, prescribed reps; write kg@RPE to Ist-Kg, add actual reps x kg when reps differ. Accessories: grouped sets in one cell, always explicit reps x kg @ RPE per set. Parse legacy abbreviated entries conservatively; never silently normalize historical cells.
- Fixed weight + RPE: enter actual reps in a verified athlete field, with actual RPE if different; uncertain destinations read-only.
- Coach prescription immutable. Actual deviations allowed; optional local-only override UX to be reviewed, never overwrite coach data.
- Display previous week's values by matching exercise variant, session and set role. For accessories suggest weight when previous prescribed reps and RPE match (set count irrelevant). No automatic logging or write; no guessing if ambiguous.
- Require Session RPE when finishing; allow save draft without finishing. Write only verified Session RPE input cell.
- Rest timer, history, e1RM, PRs, SBD graphs, plate calculator, optional camera and warm-up calculator later. Countdown and previous-set copy not priorities.

## Feedback
- Per-set and per-exercise feedback plus general day notes and optional additional messages. Draft independently of spreadsheet.
- Day packet starts "Tag 1 Training:" plus general feedback (before or after individual videos by user choice); each video caption "Übungsname Satz X/Y RepsxGewicht@RPE: Feedback". Keep actual historical values and original set numbering snapshot.
- Red font/markings request filming; ambiguous grouped marks ask which set. Video picker, share one by one to WhatsApp, optional copy caption fallback. User sends and manually marks sent.
- Local durable records survive changed/hidden/deleted plan rows, with export/import backup. No feedback stored in arbitrary unused cells. Optional explicit backup to separate user-controlled storage later; coach sheet metadata only after approval.

## Exercise history (revised and approved)
- Distinct exercise names/variants are independent exercises, even if they replace one another in the same spreadsheet row. No movement-family grouping or cross-variant graph. Only unambiguous spelling/translation aliases share identity.
- Preserve previously observed completed-week names when a common label cell is renamed. First import cannot infer prior names; later offer non-destructive local corrections. Never suggest weights across different exercises. Do not use a coordinate as a permanent exercise identity. Initial preview records first observed completed cell labels keyed by position and exact raw actual; ambiguous moves/edits need future reconciliation, not silent matching.
- Hyperlinks in exercise cells, rich text and notes can be opened via explicit web intent; warm-up links must be visible if the associated day is published and row not hidden.
- End users must never need individual Google Cloud projects. Maintainer configures OAuth once for stable signing certificate.
- Settings > Diagnostics, following GoneSmart: five-minute export, optional recording, export recording, adjustable app buffer, inspect Android Logcat sizes, explicit root-only main buffer increase/restore. Do not capture other apps or private data. No automatic uploads.

- Exception for the training view only: show the immediately preceding week's replaced exercise name and logged values in a distinctly labeled previous-week reference during the first new exercise week. Do not mix exercise history, records, e1RM or suggestions. From the second consecutive week of the new exercise, show only its own previous-week reference; never search older weeks for the replaced exercise. No guess if previous label was not observed, placement is ambiguous or week unavailable. This is a per-week display, not a dismiss-on-first-view notification.

## Notes and entry UI (2026-12-06)
- Always display current sheet notes, and previous week notes for the same exercise if distinct; duplicate copied notes shown once. No inheritance from replaced exercise. Personal notes are separate from coach feedback, persist by spreadsheet and canonical exercise name across weeks/blocks, can be edited/cleared, included in local backups. Existing coach sheet notes remain read-only pending separately authorized safe write mapping.
- Direct numeric fields for kg, reps and RPE, coach target underneath. Prefill numeric coach RPE only for an unrecorded set; preserve actual RPE (including unknown). Plus/minus in 0.5 steps, bounded 1–10. User explicitly saves each set; no autosave as completed. Bottom navigation Plan/Training/Feedback/History. Video caption unchanged.

## Workout lifecycle
Training tab starts on a week overview, default first available unfinished week (not assumed calendar mapping); manual selection. Start persists before opening, resume retains original time, one running workout at a time, finish freezes elapsed duration and saves mandatory Session RPE, returns to overview. Time includes rest and app background, persisted wall timestamps; old backups without timing show unknown. Editing completed records preserves duration. Plan changes never silently attach running data to a new fingerprint; detached workout can be finished locally. Diagnostics explicit start/stop/share; app-only event recording, previous recording replacement confirmed.

## Plan navigation and refresh (2026-12-06)
- Empty state connects a spreadsheet; existing plans hide the connection field behind the three-dot Plan menu. Automatic read-only refresh on app foreground/resume and once per minute while foregrounded. No auto consent UI; manual reconnect if needed. Retain cached plan on network or auth failure. While a workout is open/running, refresh block metadata but defer grid replacement until safe, avoiding detached sessions and lost entries. User-selected historic block is retained for this app session; startup defaults to highest numbered visible block, and new IDs trigger persistent Plan-tab badge until acknowledged. Current week defaults to latest released (not oldest incomplete); manual week choice persists in the current view until block changes. Weeks sorted descending, full-width scrolling with edge content padding, completed weeks marked only when all released days completed and no unreleased/ambiguous days. Tapping day opens read-only detail, explicit start inside detail starts timing. No sheet writes. Keep versionName at 0.2.2-workout-preview during this testing round.

## Plan hierarchy and week status
Plan opens selected block's week list (descending); up to block picker, tap week to view days, tap day for detail. Explicit block selection persists across app launches; auto newest remains available. Training retains direct latest released week and colored horizontal selector. Green requires local confirmed completion of every released day and no missing/unreleased/ambiguous days; imported full data alone is unknown, older historical weeks with no local progress unknown, current partial or locally started weeks orange, upcoming neutral. Active is latest released, distinct from selected and completion. No changes written to Sheets.

## Revised feedback and refresh rules (2026-12-06)
Supersedes earlier one-minute polling and combined feedback/archive. No periodic foreground polling. Refresh on initial open/resume with five-minute cooldown, manual refresh and deferred refresh after workout. Read-only until safe write-sync milestone; future event-driven outgoing queue on explicit saved changes, retry on connectivity and preflight/readback. Training status independent from feedback; see [FEEDBACK.md](FEEDBACK.md) for workflow, examples and FAQ. History is exercise/session view, with local sets and currently loaded block parsed values; global imported history remains pending. Active week indicated by border and bold text, no Active label. Compact block/back controls.

## Cross-tab week navigation
Supersedes nested week/day navigation in Plan. Plan ends at the selected block's week cards. Selecting a week switches to Training and selects that exact week (including historical/unreleased weeks), preserving the block and any persisted running session. Day details and explicit workout start are exclusively in Training. Returning to Plan shows the block's week cards, not a duplicate week view.

## Forgotten video exception and clean header
Required filming is not an absolute send blocker: with recorded actuals and nonempty set feedback, show a confirmation before text-only sharing or manual sent mark. Retain the filming requirement and content-bound receipt; changing/adding media reopens the item. Missing set feedback remains blocking. Header shows GrizzlyLog only in normal state; offline/error information retained. GL-004 appearance customization deferred.

## Navigation refinement
Supersedes earlier shared brand header and active-week chip styling: small destination app bar, consistent overflow, Up on nested views, root-only bottom navigation, settings categories. Selected week alone has selection styling, independent of latest week and status. Plan block cards still show current-week outline. All existing training, feedback, diagnostics and backup data flows unchanged.

Workout cancellation returns running session to a draft, resets timer, retains all saved actuals, checks, notes, videos and receipts. Restart begins new timing. Warm-up and sets with no weight/RPE prescription and no film request can be checked without inventing actuals. Shared numeric grouped cell weight is suggested only when fixed reps and no targets; explicit save required. Checklist persisted separately and excluded from measured history/feedback. Pull-to-refresh read-only on Plan/Training overview.

## Automatic plan refresh (supersedes pull-to-refresh)
Read automatically on open/resume subject to a five-minute cooldown and every five minutes while the activity is resumed. No manual refresh menu item or pull gesture. No periodic OS background job while the app is closed; no new OAuth scope. Fetch tab metadata and the selected grid, compare the complete imported projection and skip parse/cache/UI replacement if unchanged. During an open/running workout defer grid replacement, still check metadata and refresh on finish/cancel if deferred. Preserve cached plan offline and allow explicit reconnection in Plan connection settings. Incoming read sync only; outgoing athlete edits remain a separate milestone.

## Manual refresh fallback
Automatic five-minute checks and initial/resume checks remain. Restore Refresh now in Plan/Training overflow; bypass the automatic cooldown, use explicit authorization recovery if needed, disable duplicate requests and defer grid replacement during an open/running workout. No pull gesture. No periodic closed-app scheduler.

## Running workout continuity and historical import (build 16)
Leaving a workout/tab/app does not pause it. Explicit pause/resume excludes paused time. In-app bar under top bar shows active day, elapsed time and known set/checklist progress; tap reopens exact matching workout, detached sessions remain finishable. Ongoing silent notification uses system chronometer; Pause/Resume modifies persisted timing, Finish opens confirmation with mandatory Session RPE, never automatically completes. Permission denial does not block training. Older layouts (separate exercise/schema/actual and target weight/RPE columns) are read-only, with actuals available to history. Partial grouped decoding preserves positional slots and raw text; fractional reps and uncertain RPE are never rounded/invented. Current-format fingerprints unchanged. UI labels distinguish targets, recorded values, unsaved edits and checkmarks.

## Build 17: pull-to-refresh and truthful offline status
User opted to keep all three refresh methods: initial/resume and five-minute foreground polling, manual overflow, and native Material pull-to-refresh on Plan/Training root overviews. No gesture in active workout editor, detail views, settings, history or feedback. Cached startup is not inherently offline; offline status reflects network availability, and successful metadata-only checks clear stale offline state. During a running workout the grid stays frozen; manual requests explain deferral and completion triggers the pending refresh. No Sheets writes.

## Build 18: branded block subtitle and first explicit write tests
Root app bar displays the selected block under GrizzlyLog; offline label only on network loss, no generic last-plan subtitle. First experimental write test in Plan/Training overflow. Select a saved actual candidate, preview target cell and value, enter the connected test-copy URL and confirm it is disposable. Separate incremental Sheets write authorization; no writes from routine refresh, save or finish. Only empty modern-layout actual cells with exact local session/plan match. Individual set or complete grouped cell; no overwrite, clear, legacy writes, notes, formulas, targets, RPE label or checkmarks. No active workout. Two fresh layout/raw checks and exact value readback. Uncertain outcomes never auto-retry. No automated sync/outbox yet.

## Build 20: all-block read-only archive
Read all recognized visible training blocks, all released day/week groups, and retain per-block snapshots on device. Selected block remains on normal five-minute foreground refresh. Missing or older-than-24-hour historical blocks refresh on a separate executor after the selected block; explicit Sync all blocks bypasses historical cooldown. Cached blocks open offline. Plan and History offer import overview with cached count, per-block parse/count/layout warnings and failed refresh status. Exercise history combines connected workbook blocks and matching local sets; exact context/fingerprint/slot match prefers the local actual, no duplicate imported slot, no inferred historical dates or completion. All local sessions remain in workouts view. No new write authorization or historical writes. Hidden tabs and unpublished days stay excluded. Not an OS periodic background job.

Build 22: the archive progress label reflects actual cached blocks, missing count shown after incomplete import. Sync all blocks when incomplete retries missing/failed or due blocks first without downloading fresh successes again; complete archive manual sync still forces historical refresh. No automated outgoing changes.

Build 23: retry quota-limited reads rather than repeatedly exhaust quota, cached successes retained; UI localized singular/plural for missing or stale blocks and missing actual weights.

Build 24: historical source observations (fractional reps, missing or signed weights and uncertain RPE) visible in exercise history without treating them as canonical completed sets or weight records. Text prescriptions with unspecified set count visible in historical day detail. Retain raw cell text and known fields; no changes to local write format or stored session identity.

Build 25: local Import-Prüfung accessible from archive summary in Plan and History, filter categories/search block/week/exercise/cell, original source, expected pattern and check hint, explicit copy. No automatic changes or invented replacement values. Separate exercise title and technique subtitle in overview, day detail, workout and history; full identity remains variant-specific.

Build 26: user-defined comparison semantics supersede blanket separation of all label variants. Numeric tempo stays in exercise title and history/PR comparison key; meaningful variants stay distinct. Standard bare bench press/squat/deadlift and their WK-style aliases may share history; no inference of bar position or deadlift stance. Exact redundant Spoto pause explanation may share history with identical explicit tempo only. Info separately displayed, per-record source name and write identity untouched. No broader automatic grouping.

Build 26 refinement: the verified redundant bench press pause description (e.g. 0-3-0 + 3 Sek pausiert) also becomes info and shares history only when the explicit middle duration exactly matches. Location-specific or conflicting pauses remain distinct.

Build 28: [Import and statistics concept](IMPORT_AND_STATISTICS.md) is the authoritative prioritization policy. Reliable current workouts precede perfect historical parsing; historical main-lift families are prioritized but optional, other issues may be deferred, known missing data are warnings. Metric-specific missingness and exact variant identity are mandatory for future charts. No source mutations.

Product quality requirements (2026-12-09): [Help and onboarding](HELP_AND_ONBOARDING.md) and [Audit playbook](AUDIT_PLAYBOOK.md) define continuous context-specific DE/EN help for every destination, polished optional first-use tours and mandatory evidence-based foundation/release audits. GL-008/009 tracked; implementation/audit pending. No change to current feature order or write-safety requirements.

## Build 37 approved training refinement
Preview compact prescriptions, same-line film icon. Explicit set confirm/reopen with locked fields; checklist completion without fabricated actuals. Reopen preserves last actual and blocks test writes until reconfirmed. Rest timer global opt-in/disable and per-attempt swipe hide/Undo. External links default; optional Custom Tabs. Exercise-level feedback draft/review/later/decline independent of video, review again after completing film-required exercise even when draft exists; before sharing prompt unresolved exercises. Cached prior-week actuals (prefer exact local prior session) and on-demand earlier exact-variant history. Unified editable local note plus source-note acknowledgement and historical snapshots; no Sheets mutation. Full statistics remain P2.

Build 38: GL-011/012 approved; check-only import/progress and safe explicit empty-cell copy write candidates, modern actual cell only; contextual history defaults to same day/block, entire history toggle. No automatic live synchronization. Local partial editing remains existing full-actual or check-only behavior; imported partials preserved. Device and copy verification pending.

User-approved GL-013: synchronize unified exercise notes separately from coach feedback, one complete cell for single-row exercise or distribute across verified physical note rows at logical text boundaries; overflow in final cell. Import back into one editable note; preserve formatting, history, source edits and explicit conflict/readback. No note writer enabled until safe-copy tests. GL-014: first-use rest question replaces timer, never simultaneously shown or automatically started before consent. Compact workout layout requested; exact visual design pending approval.

Build 39 approved GL-013/014: compact exercise rows with fallback, no rest timer before explicit Yes, and reversible exercise note distribution with explicit copy-only old/new-cell preview and conflict-safe test writer. Notes remain local, separate from feedback; never automatic production writes. Capture baseline at edit, re-read exact matching values and structure, all-cell verification. User device and disposable-copy acceptance pending.

Build 40: compact target captions within fields, neutral compact selection dialog, prior-week line retained; user asks to start actual write testing next. No change to write permissions or automatic synchronization.

Build 41 approved: narrow picker opens near prescription, actual selection unchanged; remove redundant link entry for manual write tests on connected disposable plan. Retain explicit preview and confirmation, identity and conflict safeguards. No new automatic writes.
