# Internal planning archive · 2026-12-27

This is a historical cross-reference for all 36 project planning tickets reviewed at [Beta 2](https://github.com/alagga/grizzlylog/releases/tag/v0.3.0-beta.2). The active work list is in [BACKLOG.md](BACKLOG.md). Build evidence is in [HANDOFF.md](HANDOFF.md). A shipped change does not imply every device scenario has been tested. The archived scope below records earlier decisions, including ones later replaced.

| Former ticket | Build or workstream | Outcome and remaining checks |
| --- | --- | --- |
| [#2](https://github.com/alagga/grizzlylog/issues/2) | 16–28, 92–94 | Import grouped and individual sets, hidden rows and film markers. Owner confirmed import and renewed Drive access. Historical layouts can still require review. |
| [#3](https://github.com/alagga/grizzlylog/issues/3) | Training, GL-012 | Local sessions, previous week, rest timer and Session RPE shipped. Preserve variant history. Room was a design proposal. See GL-030 for the outstanding correction and restart checks. |
| [#4](https://github.com/alagga/grizzlylog/issues/4) | GL-024, GL-027 | Guarded writes, conflict handling and backups shipped. Retest recovery and restore under GL-031. The later explicit note and target-weight rules take precedence. |
| [#5](https://github.com/alagga/grizzlylog/issues/5) | GL-018, 80–88 | Drafts, set and day feedback and clip sharing shipped. Keep manual sending. Verify the receiving app under GL-032. |
| [#52](https://github.com/alagga/grizzlylog/issues/52) | 49 · GL-022 | Calendar and attempts use real completion dates. Retain multiple sessions per day and exclude undated imports from dated views. |
| [#54](https://github.com/alagga/grizzlylog/issues/54) | 50 · GL-023 | History lives under Statistics. Archived sources and review live in Settings. Check navigation on compact screens under GL-033. |
| [#56](https://github.com/alagga/grizzlylog/issues/56) | 51 · GL-024 | Automatic sync with pause, actionable warnings and SBD-first charts. Continue offline regression checks under GL-031. |
| [#58](https://github.com/alagga/grizzlylog/issues/58) | 52 | Removed the manual write-test route. Normal sync and retry remain available. |
| [#60](https://github.com/alagga/grizzlylog/issues/60) | 53 | Diagnostic events distinguish authorization, guard and readback failures without logging values or identifiers. |
| [#62](https://github.com/alagga/grizzlylog/issues/62) | 54 | Routine sync banners removed. Keep progress and actionable errors visible. |
| [#64](https://github.com/alagga/grizzlylog/issues/64) | 55, 63 · GL-025 | Portrait app with a separate landscape chart and block or date axis. Check return state under GL-033. |
| [#66](https://github.com/alagga/grizzlylog/issues/66) | 56 · GL-026 | Dismissible coverage notice, block and year filters, estimated dates. Actual completion dates take priority. |
| [#68](https://github.com/alagga/grizzlylog/issues/68) | 57–58 · GL-027 | Plan visibility and portable backup with additive restore. Restore must keep writes paused. See GL-031. |
| [#69](https://github.com/alagga/grizzlylog/issues/69) | 58 · GL-028 | Preserve original XLSX bytes and separate local corrections. Destructive reset remains deferred pending recovery tests under GL-031. |
| [#72](https://github.com/alagga/grizzlylog/issues/72) | 59–60, 92 | Preserve outgoing originals and reject duplicate sources. Later decisions limit automatic export to a plan switch and use per-file access. |
| [#74](https://github.com/alagga/grizzlylog/issues/74) | 60 | One active Google plan. Additional historical plans come from local XLSX files. Keep source identities separate. |
| [#76](https://github.com/alagga/grizzlylog/issues/76) | 61–62, 84 | Shared scalar suggestions and measured values are distinct. Later fixed-weight rules govern deviations. Keep stale or partial groups protected. |
| [#78](https://github.com/alagga/grizzlylog/issues/78) | 62 | Plain coach loads are targets. Never count them as completed sets or mix them into statistics. |
| [#80](https://github.com/alagga/grizzlylog/issues/80) | 63, 93 | Isolated chart rotation and recoverable export errors. The obsolete link field and its clear action are removed. |
| [#82](https://github.com/alagga/grizzlylog/issues/82) | 64 | Reuse snapshots, retain original workbook bytes, show progress and avoid redundant parsing. |
| [#84](https://github.com/alagga/grizzlylog/issues/84) | 65 | Confirmed local archive removal preserves independent sessions and the source sheet. Help uses short steps. |
| [#86](https://github.com/alagga/grizzlylog/issues/86) | 66 | Connected and archived copies use the same review priorities. Device parity was reported in the following build. |
| [#88](https://github.com/alagga/grizzlylog/issues/88) | 67 | Versioned projection and statistics caches, archive actions and chart selection. Measure cold starts under GL-033. |
| [#90](https://github.com/alagga/grizzlylog/issues/90) | 68–70 | Shared plan review navigation and accessible repetition modifiers. Subsequent owner decision makes rough and half modifiers mutually exclusive. |
| [#100](https://github.com/alagga/grizzlylog/issues/100) | 80 | Set feedback, trim zoom and repetition wheel. Check the full sharing path under GL-032. |
| [#102](https://github.com/alagga/grizzlylog/issues/102) | 81 → 83 | Superseded. Replay moved to Help. Do not revive the date-formatted RPE write exception or write into the coach RPE column. |
| [#104](https://github.com/alagga/grizzlylog/issues/104) | 83 | Help groups replay and notice reset. Ignore choices, training data and sync settings must survive reset. |
| [#106](https://github.com/alagga/grizzlylog/issues/106) | 83 | Write athlete RPE alongside actual weight. Preserve the coach RPE column. Never bulk-correct historical cells. |
| [#107](https://github.com/alagga/grizzlylog/issues/107) | 84 | Preserve a differing fixed load in a verified empty target cell with guarded paired writes and readback. Retest on a copy under GL-031. |
| [#109](https://github.com/alagga/grizzlylog/issues/109) | 85 | Trim cursor, previous-week defaults, required feedback and week-change markers. See GL-032 and GL-033. |
| [#111](https://github.com/alagga/grizzlylog/issues/111) | 86 | Separate preview seeking from trim handles and retain playback position. |
| [#112](https://github.com/alagga/grizzlylog/issues/112) | 87 | Restore the original through the draft reset action. Apply confirms the change. |
| [#113](https://github.com/alagga/grizzlylog/issues/113) | 88 | Snapping RPE and repetition wheels with direct row gestures. |
| [#114](https://github.com/alagga/grizzlylog/issues/114) | 91 | Public Beta 1 audit, FAQ and reuse of historical blocks. See the dated release audit. |
| [#115](https://github.com/alagga/grizzlylog/issues/115) | 92–94 | Drive picker and drive.file only. Owner confirmed reauthorization. Recheck cancellation and switching under GL-031. |
| [#116](https://github.com/alagga/grizzlylog/issues/116) | 93–94 | Removed the link filter. Show the affected range when known. Owner resolved an existing plan conflict through the cell link. |

## Original acceptance criteria

These excerpts are historical. The current [product decisions](PRODUCT.md) and [sheet contract](SHEET_CONTRACT.md) take precedence. The early version numbers were planning labels.

### 2 · 0.1.0 – Trainingsplan sicher aus Google Sheets importieren

> - Google OAuth read-only, file selection and permissions
> - Map day/week groups, merged main-lift rows, grouped accessories, red film markers and hidden rows/columns
> - Detect count mismatches, fixed-weight input cases and ambiguous legacy entries without guessing
> - Compare against actual shared sheet without writing
> - Successful build and user import acceptance

### 3 · 0.2.0 – Training, Vorwoche und Session RPE

> - Native plan and training UI in approved design
> - Show coach targets and last-week sets; suggested accessory weight only for same reps/RPE and confirmed match
> - Room persistence with immutable local session/set IDs; offline restart
> - Required session RPE on finish, rest timer
> - Test partial publication, plan refresh and retained feedback

### 4 · 0.3.0 – Konfliktsichere Synchronisation und Datensicherung

> - Verify writable fields against disposable copy, include session RPE
> - Fresh structural and raw-value checks, explicit conflict UI, readback and retry without blind overwrite
> - Never change hidden cells, coach targets, formulas, notes or formatting
> - Export/restore backups and protect against plan refresh deleting records
> - User approval before production writes

### 5 · 0.4.0 – Coach-Feedback und WhatsApp

> - Day packet header and general notes, exercise and set feedback, extra messages
> - Persist drafts independently of remote plan and retain actual historical numbering/values
> - Video picker and caption share one by one, copy fallback, explicit sent status
> - Test on Android with WhatsApp; no automatic sending

### 52 · GL-022: workout calendar and planned/recorded competitions

> User requested monthly calendar and competition attempts. Acceptance: month navigation, finished local workouts on actual completion date only, direct read-only saved workout detail even if source hidden/deleted, multiple workouts per day, undated imports never assigned a date, local planned/past meets with S/B/D three attempts each and pending/good/no-lift status, best successful attempts and valid total, nearest future meet days-out, edit/delete, backup/restore, DE/EN accessible Help, no sheet writes or new idle polling. Tests cover dates/time zone, leap month, countdown, unsuccessful attempts and missing totals. P2 explicitly advanced; P1 device/offline acceptance and GL-009 remain pending.

### 54 · GL-023: consolidate History into Statistics navigation

> User requests one statistics root, not separate History and Stats tabs. Acceptance: five main items Plan/Training/Feedback/Stats/Calendar with permanently visible compact labels at normal font scale; accessible labels and no overflow beyond bounds, test on device pending. Statistics contains charts plus raw exercise/workout history and existing archive review; retain data, source scopes, import behavior, calendar navigation, saved state and DE/EN contextual help. No changes to metrics, workout logs or Sheets writes. Small UX refinement, no priority deviation.

### 56 · GL-024: quiet default synchronization and SBD-first statistics

> Default automatic write synchronization for connected active plan; hide routine sync status, retain actionable errors/retry and optional pause in settings. Keep all existing verified cell/identity/conflict/readback protections and detached archive read-only. User continues disposable-copy normal/offline acceptance. Redesign statistics: competition lifts first, optional other exercises, one expanded metric chart with readable axes and real block/week ordering, range/source filters, coverage, session RPE and raw history. Localized help, CI and device acceptance. No production release.

### 58 · GL-024 follow-up: remove obsolete manual write-test menu

> Remove manual Sheets write-test entry and dialog route from Plan/Training overflow. Keep normal automatic synchronization, explicit Sync now, pause, actionable warnings, internal write safety and tests unchanged. Update obsolete note help in DE/EN. Increment versionCode, verify CI; continue disposable-copy acceptance. No main release.

### 60 · GL-024 follow-up: classify automatic write failures in diagnostics

> User requests sufficient diagnostics for daily disposable-copy testing. Add fixed-code phase, HTTP/exception category, guard rejection, target safety and readback mismatch events; no raw values, IDs, exception messages or personal data. Add missing journal/projection/authorization diagnostics. Preserve write behavior, canonical grouped semicolon format, no new calls/polling. Verify CI, test copy remains required.

### 62 · GL-024 follow-up: quiet top-bar status

> Remove routine synchronization/refresh text banners from main screen header; show only a progress indicator while loading. Keep actionable read/write errors accessible through compact warning icon and message dialog; offline compact, no duplicate line. Preserve logging, synchronization, pull-to-refresh, workout timer and safety. Localized help and CI, no production release.

### 64 · GL-025: portrait app, landscape chart and selectable block/calendar axis

> Lock normal app to portrait, add explicit landscape full-screen chart and return to portrait on close/back. Preserve metric, range, aggregation, source and selection. Default block axis labels blocks only, weekly grid; selectable compact axis dropdown for actual calendar dates, adaptive month/year ticks, explicit undated exclusion and no fabricated dates. Read-only stats, no changes to sync. Verify unit/CI and phone layout/rotation; no main release.

### 66 · GL-026: dismissible statistics data coverage, block/year filters and plan-date reconstruction

> User requests removal of persistent coverage warning; show first-use information with correction guidance, acknowledgment and persistent opt-out; retain details on demand via overflow. Replace point count filter with block count and calendar year selection. Read bounded labeled block-start metadata from cached grid, derive approximate training weeks, infer missing starts only along consecutive numbered blocks with observed week lengths and compatible anchors; actual local completion dates take precedence. Explicit estimate labels, no source writes, no fabricated exact dates, no new requests. CI/core tests and device acceptance.

### 68 · GL-027: durable plan library, source visibility and complete backup

> User-approved expansion: unify active plan and archived plans in Settings; active always visible, per-archive inclusion toggle and review; snapshot old plan before switching, preserve local sessions, read-only archives. Portable full backup of settings, active link, local sessions/meets and all retained structured plan snapshots, safe additive restore with no automatic writes to restored connection. Continue P1 real-copy acceptance. Separate follow-up GL-028 for native XLSX import/export, local cell correction and confirmed reset preserving original archive files; do not claim faithful XLSX from formatted cached grid.

### 69 · GL-028: portable Excel originals, offline archive editing and safe reset

> User requests original workbook preservation (Google Sheets export / native XLSX import), offline corrections via per-plan import review persisted into local workbook, export corrected copy, and reset retaining recoverable archive files. Requires explicit format/provenance handling, safe bounded OOXML parsing, local-only edits, lossless original preservation, reset with verified recovery and test fixtures. No destructive reset until restore roundtrip verified. Depends on GL-027.

### 72 · GL-028 follow-up: exact Google Drive XLSX originals and duplicate prevention

> Use official read-only Drive files.export for Google Sheets XLSX on explicit archive import, active connection/switch and explicit original download; preserve exact returned bytes and local edits, distinguish legacy generated workbooks from actual cloud exports, include exact bytes in portable backup. Reject duplicate source IDs and identical XLSX bytes irrespective of name, preserve edits and visibility. Request Drive read-only only at explicit actions; no routine refresh expansion. Device OAuth/Drive API and restore acceptance pending; no main release.

### 74 · GL-028 follow-up: local XLSX-only archive imports

> User approved clear separation: one active Google Sheets plan; new historical imports exclusively via local XLSX. Keep automatic outgoing official export, manual active export, legacy archive migration only for already retained sources, offline local review, original/edited copies and dedup. Remove direct arbitrary Google archive import and remote detached recheck. Keep test-copy feedback and sessions isolated by source; hide archived copies instead of deleting or auto-merging writes. P1 acceptance remains pending.

### 76 · GL-024: explicitly resolve grouped shared-weight sync conflicts

> P1 disposable-copy acceptance: offline local persistence and guarded reconnect write/readback succeeded, but two prefilled grouped scalar weights remained conflicts. A scalar shared-weight suggestion is not a measured set. Keep ordinary external actuals protected; offer explicit exact old/new preview only for full locally confirmed numeric grouped sets, reject stale approval, retain two raw guards/readback/journal. Test numeric/string raw types, changed values, partial groups, measured values and unsafe cells. No real data, production release, workflow change or APK delivery requested.

### 78 · Distinguish scalar coach loads from recorded sets in modern plans

> Modern Ist-Kg can hold a coach's initial scalar weight, both individual and grouped. Pure scalar without explicit performed evidence must not count as completion/statistics. Prefill/display the effective target, including blank/variable reps and separate RPE. Preserve explicit historical reps@RPE + shared load and canonical actuals, existing fingerprints and local data. Apply existing explicit scalar replacement preview to individual fully confirmed sets; keep all safety guards and no automatic overwrite. Add synthetic regression coverage, DE/EN help and CI.

### 80 · Isolate landscape chart and recover outgoing XLSX export failures

> Build 62 device acceptance: chart fails to scale in landscape and portrait app remains landscape; move fullscreen action to chart card and isolate rotation in a non-exported landscape-only Activity. Preserve chart selection/filter state and back navigation. Add clear button in plan replacement link. Incoming plan read succeeds, outgoing archival HTTP 403 blocks switch; distinguish stages, privacy-safe Drive reason codes and actionable recovery, keep old connection until validated original retained. Preserve backup data and no silent generated-original fallback. Synthetic checks, DE/EN help, CI and device acceptance.

### 82 · Reuse verified plan snapshots, avoid repeated XLSX parsing, and expose long-operation progress

> Build 63 device acceptance: switch completed but local archival took 107s after network download; XLSX reinterpretation changed existing integer/date-range representations and review findings. Preserve canonical Sheets snapshots and review state, migrate compatible old archive caches without remote writes, parse XLSX only when needed, local edits update affected block only, remove archived original/edited export buttons (retain full backup), show real stage/block progress for plan switch, archive load/import and full backup. Synthetic tests only; preserve exact originals and local sessions. No main release.

### 84 · Remove archived plans safely and simplify user-facing help

> Build 64 device evidence: two complete archives, canonical migration verified against previous snapshot; plan switch 32.4s vs 120s. Add explicit confirmed local archive removal, exclude removed plan from stats/history/calendar while preserving independently recorded sessions and feedback. Never remove active plan or touch Google Sheets. Short action-first backup/import UI and structured DE/EN help with headings and compact steps. Binding AGENTS.md rule; synthetic regression tests. No main release.

### 86 · Keep import review priorities identical for connected and archived copies

> Build 65 owner report: identical copied workbook shows current-plan count mismatches as red Plan errors but archived copy fewer errors. Root cause: historicalOnly sets current reference block to null in ImportReviewDialog. Separate offline interaction from classification; latest numbered block of each source uses same priority and ignore rules, earlier blocks remain historical. Log actual deduplicated visible category counts, ignored counts and bounded numeric mismatch coordinates for connected and archived review without identifiers or source values. Synthetic parity tests, localized help, no sheet writes or main release.

### 88 · Persist derived plan and statistics cache across cold starts; compact chart selection and archive actions

> Build 66 device parity accepted. Persist disposable source-content and parser-version keyed projections and imported statistics. Reuse unchanged blocks on cold startup and refresh; no write guard or backup changes. Direct trash icon with confirmation for archived plan, compact portrait chart and contrasting blue selection line. Synthetic codec and invalidation tests, device timing pending. No main release.

### 90 · Centralize plan review navigation and expose repetition modifiers

> Build 68 P0/P1 UX refinement: one shared plan library/review entry, direct return to Plan when opened from Plan, settings return when opened from Settings. Repetition picker shows ~ / whole / ,5 in the row, swipes toward visible modifier, tap accessible modifier actions, retain independent half and rough notation and existing explicit set-save. Compact layout and localized Help. No parser or sync changes.

### 100 · Training: per-set coach feedback, precision trim zoom and rep wheel

> Build 80 P0 refinement. Acceptance: Coach Feedback subtitle and no redundant personal-note paragraph; optional individual text fields for required/attached sets plus overall feedback once with last required set; keep draft notes and existing receipt safety, no invented actuals. Auto zoom short trim selection on release, full timeline without reset. Fixed middle rep wheel with persistent left/right modifiers and reps/kg/RPE order. DE/EN help, synthetic tests, CI and physical device follow-up. No main release or sync changes.

### 102 · Settings: intro entry and guarded date-formatted empty set-RPE result

> Build 81 P0/P1. Put replay in General as shared settings destination with existing safe gating. Daily read-only comparison identified blank date-formatted set-RPE destinations blocked before writes. Permit only verified SET_RPE empty cells or exact owned literal text; both raw guards, effective-value checks, exact typed readback, preserved number format, all other write protections. Synthetic tests, CI and physical device follow-up. No main release, developer sheet writes or private data.

### 104 · Settings Help category and reset hidden notices

> Build 82: move interactive introduction into Settings > Help and relocate the guided-tour reset there. Extend reset to statistics coverage suppression, including retained screen acknowledgement. Keep ordinary settings, training data, ignored import findings, sync and safe tour gating unchanged. Use shared list rows, DE/EN contextual Help, regression coverage, CI and device acceptance. No main release.

### 106 · Reserve coach RPE column; write individual RPE after Ist-Kg

> Owner correction for modern prescribed-rep sets: record weight@RPE with an explicit reps prefix only when differing/modified, not in the coach RPE slot. Remove previous SET_RPE fallback and date exception. Guard prefilled Ist-Kg scalar conversion, preserve other targets, exact data and write ownership/readback. No auto-clear of existing source values until explicit approval. Include in combined Build 83 with Help settings.

### 107 · Preserve prefilled fixed load in target column on confirmed weight deviation

> Owner-approved P1 fix. Acceptance: a modern fixed-rep scalar Ist-Kg that differs from confirmed actual is copied to verified empty Ziel-Kg and replaced by actual in one batch; no overwrite of existing target, no set-RPE writes, no migration of historical RPE values. Guard both cells, preserve native numeric type, verify readback, maintain local identity and note baselines. Synthetic tests, stable preview CI, integration only.

### 109 · Build 85: playback cursor, previous-week picker starts, film prompts and change indicators

> Track the visible trim timeline, preserve manual entry and plan targets, collect required-set feedback before final review and mark week changes in preview and training. Synthetic tests plus DE/EN help. Device acceptance pending.

### 111 · Resume clip preview and separate playhead gestures from trim handles

> Build 86. Centre a plain play/pause icon below the timeline. Pause must preserve position. Tap or drag in the upper lane to seek within the visible clip and restore prior playback on release. Show tenths and a white pointer. Left handle tap or edit and playback completion return to clip start. Preserve zoom and trim export. Verify zoom mapping, bounds, CI and device behaviour.

### 112 · Fit video trim controls in the dialog and simplify restoring the original

> Build 87. Drop the direct original action. Use a labelled reset icon alongside centred playback. Reset changes only the draft, Apply confirms the original and Later preserves the old trim. Size preview from available space and retain scrolling for unusually short screens.

### 113 · Use the snapping wheel for RPE and slide each rep row independently

> Build 88. Share vertical snapping for set and session RPE, retaining decimal options. Drag any visible rep row to move number and modifiers together. Left centres half, right centres rough, opposite steps back through whole. Keep staged selection visible until tap. Preserve existing storage and previous-week defaults. Test edges, reversal and UI build.

### 114 · Audit the public beta, improve help and stop redundant historical reads

> Verify existing Android functionality, FAQ, contextual help, guided onboarding, cache invalidation, signing and OAuth documentation. Exercise unchanged, missing, failed and forced archives, preserve current plan and write checks. Prepare public main release with documented verification and limitations.

### 115 · Use per-file Drive access for Sheets and workbook exports

> Test native Android Google Picker with a single selected Sheet, strict drive.file access, no automatic broad scope fallback, cancellation safety, existing export and sync guards, and updated help.

### 116 · Use Drive picker only and identify blocked sync targets in the warning dialog

> Acceptance: remove optional link filter, retain drive.file only. Show block, week, day, exercise and A1 location when known, explain safe next steps in DE/EN. Do not invent targets or weaken guards. Cover conflict location with synthetic tests. Verify CI, then check on a copy.
