# Roadmap
- [x] Concept approved and requirements recorded.
- [ ] 0.1.0: domain codec (first implementation), grid parser with synthetic fixtures, read-only OAuth import, hidden rows, day/week release detection, ambiguous mapping diagnostics. Acceptance: compare real plan read-only and no writes.
- [ ] 0.2.0: native plan/training UI, previous-week matching and suggestions, Room persistence, mandatory session RPE, rest timer. Acceptance: offline restart and local history tests.
- [ ] 0.3.0: safe synchronization against disposable copy, conflicts, retry/recovery, backup/restore. Acceptance: no changes outside explicit allowlist; hidden/moved/changed cells blocked.
- [ ] 0.4.0: day feedback packet, videos, captions, share flow, archive and backup. Acceptance: notes survive refresh and process restart; test WhatsApp caption on actual phone.
- [ ] 0.5.0: stable beta, integration tests, APK, user acceptance.
- [ ] Later: exercise history, e1RM, PRs, SBD graphs, plate calculator, optional camera/warm-up.

No live writes until test-copy acceptance. No main merge without approval. Current foundation is not a release.

0.2.0 local preview implementation: parser, adaptive icon, local training/navigation, cached last plan, feedback and backup UI. Device acceptance, Room migration, robust history matching and sync remain outstanding. Use test copy; no write authorization requested yet.

## Requested feature backlog
See [BACKLOG.md](BACKLOG.md) for tracked feature requests with stable IDs and acceptance criteria: GL-001 ongoing workout notification and pause/resume/end actions; GL-002 preferred WhatsApp coach recipient; GL-003 optional workout DND. All pending implementation.

## Revised feedback workflow and sync
See [FEEDBACK.md](FEEDBACK.md). Separate training/feedback completion, required film snapshot, delayed editing, ordered individual share and reversible content-bound receipts. Global imported history and charting remain pending. Outbound synchronization must be event-driven after explicit local changes with connectivity/retry and safe cell preflight; currently read-only. No minute polling.

GL-004 selectable light/dark/true-black theme and custom accent color: see [BACKLOG.md](BACKLOG.md), deferred.

GL-005 import review and separate technique labels: build 25 candidate; see [BACKLOG.md](BACKLOG.md), device acceptance pending.

GL-006: [Import and statistics concept](IMPORT_AND_STATISTICS.md), priority after reliable current training and safe test-copy synchronization. Historical completeness is not a release gate; implement main-lift analytics with metric-specific coverage first. Build 28 candidate implements review categorization, not full analytics.

GL-007 targeted revalidation of import findings: see [BACKLOG.md](BACKLOG.md). Small usability correction, not a change to P0–P3. Review roadmap before each new feature and explicitly call out deviations to user.

GL-008: [Help and onboarding](HELP_AND_ONBOARDING.md). Maintain Help in every feature change from now on; complete destination coverage and shared polished first-use tours after core flows stabilize, before public beta. No placeholder tours. GL-009: [Audit playbook](AUDIT_PLAYBOOK.md). Foundation audit after P0/P1 stability before expanded analytics; full release-candidate audit before public beta and substantive milestone releases. See BACKLOG.md. The roadmap priority remains current training and safe test-copy sync, then analytics; raise deviations explicitly. Audits are release gates, not already completed work.

2026-12-10 explicit user-approved exception: build 34 implements only the GL-008 import-review onboarding prototype early for design evaluation. Broader rollout remains after stable flows; no change to P0/P1 safety or foundation audit sequence.

GL-010 build 37 candidate is current-training P0 refinement plus bounded GL-008 wording. After device acceptance return to P1 safe test-copy sync, then GL-009 foundation audit and P2 analytics.

GL-011 and GL-012: [BACKLOG.md](BACKLOG.md), user-requested check-only completion marker and contextual exercise history. Read/parser and contextual history fit P0, outbound completion marker fits P1 safe test-copy synchronization. Marker notation proposed, pending approval. No priority deviation or implementation yet.

GL-011 marker contract refined: ✓ and independent partial actual measurements, verified athlete cells only; see backlog. No new semicolon convention for check markers. P0/P1 unchanged.

Build 38 candidate implements P0 GL-011/012 read/progress/history and P1 explicit test-copy check writes only. User-approved marker contract. No automatic writes or priority deviation; actual test copy and device acceptance remain.

GL-013 note distribution/round-trip and conflict-safe writes belong to P1 after basic test-copy sync; GL-014 compact training design and mutually exclusive first-use timer prompt belong to P0. See BACKLOG. No priority deviation.

Build 39 candidate: GL-014 compact training/timer P0 and GL-013 explicit copy note transport P1 implemented, user approved. No auto/live sync. Test device and disposable copy before proceeding to GL-009 then P2.

Build 40 completes bounded P0 picker/target presentation refinement. Next P1 real disposable-copy manual write acceptance: actuals, grouped values, check-only/warmup, notes and conflict/readback; then durable local-change outbox and recovery, GL-009 audit before expanded analytics. No automatic live sync or reprioritization.

Build 41 P0 small picker refinement and P1 reduced manual copy-test friction. Continue real copy tests, then durable outbox and GL-009; no priority change or production write permission.

Build 42 GL-015 fixes P1 manual copy test responsiveness after first confirmed write. Continue actual copy acceptance including grouped/markers/notes/conflict, then durable outbox and GL-009. No deviation.

Build 43 continues GL-015 P1 performance: bounded batched write preflight and destination-only readback. User plans two weeks of local workout comparison and feedback checks. Next real copy acceptance (including markers, groups, notes, conflicts and exact roundtrip), then durable outbox and GL-009. No deviation or auto sync.

Build 44 GL-016: user explicitly requests automatic test-copy sync before finishing manual-copy acceptance to test full workouts. This advances the P1 outbox phase by user approval, not production release. Implement selected-block automatic writes with durable local desired state, receipt/in-flight journal, guarded batching, consent, retry and status. Remaining P1 actual copy round-trip, OAuth, lifecycle/offline/uncertain/conflict acceptance, session RPE field verification and durable OS background worker if needed; then GL-009 and P2. No main merge.

GL-016 Build 44 refinement removes periodic 30s write eligibility checks in favor of validated network events and pending-only retries. GL-017 makes efficiency binding for all features and GL-009 audit, including remaining external coach-plan polling. No P1 scope deviation. User plans flight-mode workout next week after normal training tests.

Build 45 GL-018 user-requested P0 feedback usability refinement during P1 full-workout acceptance. Separate day detail, focused queue and reversible archive. Continue normal training/feedback then flight-mode and roundtrip comparison; no priority deviation.

Build 46 GL-019 P0/P1 acceptance fixes from first complete training: explicit date-target-independent writes, video/link and feedback improvements, BW and rep flags. Continue full workout and flight-mode comparison. GL-020 Garmin bodyweight import deferred P2; Health Connect first with optional official API evaluation. No priority deviation.

Build 48 GL-006/GL-021: user explicitly requests P2 stats before remaining P1 full copy/offline acceptance. Implement bounded first statistics view and isolated Google Sheets archive snapshot import; current synchronization unchanged. GL-020 and advanced statistics/file formats deferred. Continue P1 verification, then complete device and metric audit; no main release.

Build 49 GL-022: user requests calendar and meet tracking as a second explicit early P2 slice. Preserve training/Sheet write isolation, no new periodic reads. Continue P1 full normal and offline acceptance and GL-009 focused foundation audit; later competition statistics, historical actual date assignment and GL-020 only after core validation.

Build49 integrated, CI verified and standalone APK extracted; see [focused audit](audits/2026-12-12-build49.md). Keep GL-022 device acceptance and GL-021 coverage comparison open, then P1 normal/offline acceptance and GL-009. No main release.

Build 50 GL-023: consolidate statistics/history and move detached plan management to Settings. Small usability refinement of GL-021, no additional P0–P3 deviation. Continue actual data and device acceptance, P1 and GL-009.

Build50 integrated with CI verification; device/source acceptance remains open. See [focused audit](audits/2026-12-12-build50.md).

Build 51 GL-024: user explicitly approves default-on active-plan automatic sync after one normal workout test, before remaining P1 normal/offline acceptance. Continue daily logs and database/backup comparison on test copy. User-requested SBD-first visual refinement of GL-006 in parallel. No permission to release production APK or change workflow. GL-009 remains mandatory.

Build51 integrated with successful push CI and verified APK; continue normal/offline copy and statistics device acceptance. See [focused audit](audits/2026-12-13-build51.md).

Build 52 (GL-024 follow-up, issue #58): user requests removal of the obsolete manual Sheets write-test option. Remove Plan/Training overflow entry, dialog state and invocation; no user-accessible manual test route remains. Keep internal test helpers, automated regression tests, normal auto-sync, Sync now, pause, warning and write safety unchanged. DE/EN exercise-note help now describes automatic sync. No new network calls or dependencies. Device/CI and ongoing normal/offline disposable-copy acceptance pending; no priority deviation or main release.

Build52 verified, manual write test removed. Build53 GL-024 follow-up #60 logging-only refinement supports P1 daily normal/offline test-copy acceptance; no priority change or write format change. GL-009 remains outstanding.

Build53 GL-024 follow-up #60 integrated, CI verified and APK delivered; real-copy device verification pending. See [focused audit](audits/2026-12-13-build53.md).

Build 54 (GL-024 follow-up #62): user requests quiet main-screen header. Remove background refresh/status text and nested offline banner; retain identical progress-indicator conditions and pull-to-refresh. Root compact Offline subtitle stays; nested offline or connection/read failure uses accessible on-demand warning icon with localized details. Existing actionable write warnings, workout timer, new-block indicators in plan content, local-save/explicit-action feedback, logs and safety unchanged. No new network calls or dependencies. Device/CI and ongoing copy acceptance pending; no priority deviation or main release.

Build 55 (GL-025, issue #64, user-requested P2 stats UX refinement ahead of remaining P1 acceptance): lock MainActivity portrait and handle orientation/screenSize/keyboardHidden configuration changes in-place. Explicit full-screen chart sets landscape and restores portrait on close/back/disposal; existing chart state and controls stay in same composition, compact landscape plot plus axis selector. Default Block axis labels B<number>/actual block names, spacing by observed week indices and thin weekly grids (not assumed calendar durations); unnumbered/unknown-week fallback remains ordered. Time axis uses local completed-session end date in device zone only, weekly earliest real date only when all contributing sessions dated. No dates inferred for imported historical plans. Chronological date mode excludes/counts undated points and separates gaps; actual day spacing, month/year labels and adaptive grids. Range applies after axis selection. Existing stats metrics, identities, source scope, safety/write sync, data, and network behavior unchanged. DE/EN help updated. Unit tests for geometry/date eligibility. Device portrait/rotation/landscape fit, selection and CI pending; no main release.

Build 56 (GL-026 #66, user-requested P2 statistics UX follow-up before remaining P1 acceptance): replace persistent coverage icon/empty header row with first incomplete-data dialog once per retained screen state, persistent opt-out in app-private preferences; manual Data coverage overflow opens details and allows changing opt-out. Explain Plan > Import review or Settings > Archived plans, correct in Sheets then recheck; no new warning space. Replace 12/30/all detail point filters with block count (last N distinct observed blocks or all) and calendar year or all in compact axis-adjacent dropdowns in portrait/landscape. Read explicit labeled header date in first 12 rows/8 columns from already fetched grid. Actual completed local dates win; plan start + week offset is approximate, not exact session date. Missing/duplicate/reversed numbered anchors inferred only across consecutive numbers with known released week counts and compatible forward/backward estimates; no bridging gaps or guessing undated isolated sources. Date quality shown only on time charts; approximate values marked. Stats-only metadata and dates, no cache schema, identity, source write, metric, calendar or network changes. Read-only inspection verified labeled dates in modern and older templates, duplicate anchors and older missing dates; no personal data copied into repository. Core tests added. CI and device tests pending, no main release.

Build 57 candidate (GL-027, #68; user-approved change to sequence: prioritize backup/plan preservation before continued P1 roundtrip acceptance and remaining P2 polish): unify plan management with current locked-in plan, actual workbook title from existing metadata request, per-archive review and persisted visibility (stats/history/calendar; pending feedback deliberately remains accessible). Active plan connection moved from overflow to settings/plan name. Before switching, retain available cached blocks and local sessions; archive persistence failure prevents switch. Include detached local sessions in chart projection. Full bounded JSON backup v2 of training, competitions, selected settings, visibility, all retained cached plan snapshots, active source and block. Existing v1 lightweight export/restore remains. Restore validates, adds missing IDs/blocks without overwriting existing connection, only restores active source on empty installation, always pauses writes; no OAuth, journal, diagnostics or video content. Restore is additive, not a fully atomic multi-store transaction; partial I/O failure may leave additional retained records, never delete existing data. Native XLSX originals, local Excel import/edit/export and destructive reset are expressly deferred to GL-028 #69 until full backup/restore device roundtrip is verified. Current snapshots are formatted grids with parser metadata, not lossless native workbooks. Cached blocks may be incomplete. No new scopes, API calls or workflow changes. CI/device tests pending; no main release.

Build 58 candidate (GL-028 #69, user specifically approves advancing workbook and backup features before P1 device acceptance): native XLSX input via Android document picker, exact original bytes in app-private original/ directory, atomic edited/ working file created on first successful correction; no macro execution, formulas read from cached values, no formula evaluation/external requests. Bounded ZIP/UTF-8 XML parser rejects DTDs, duplicate/traversal entries, unsupported workbook types/oversized grids. Preserve common shared/inline strings, merged/hidden metadata, date styles, red font and safe hyperlinks. Local per-plan review opens a cell editor, guards stale value, formula, protected sheet, hidden row/column and merge continuation, writes only working XLSX and rebuilds projection, statistics and findings. Recheck offline. Native original and edited downloads; Google Sheets archives/active plan use values-only XLSX generated from locally available imported blocks, NOT full Drive workbook/formula export. Unavailable or unsupported sheet features/large files may fail; no silent cloud export claims. Original native file unmodified; working OOXML rewrites only changed sheet/workbook and necessary styles, keeps other package parts, no recalculation until opened in Excel. Current connected plan remains sole remote write target; native IDs rejected by cloud connection. Full v3 ZIP backup contains manifest, actual workbook pairs, available active snapshot, all local session content incl feedback/receipts, history observations, ignored findings, guided-tour and plan settings; older JSON v1/v2 imports retained. Rebind sent receipts only when portable text and ID exactly match after removing device-local video URIs; distinguish restored media status. Actual external video files excluded, reselect as needed. Lightweight training JSON export moved to Diagnostics. Additive restore validates ZIP and manifests, no delete, sync paused, not atomic across stores. No reset until real restore roundtrip accepted. No new dependencies/permissions/workflow changes. Synthetic tests for XLSX and receipt invariants; CI and device testing pending.
