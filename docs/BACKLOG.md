# Feature backlog

This is the canonical backlog for newly requested features. Keep stable IDs, acceptance criteria, implementation status and verification evidence here. Entries are proposals until implemented and tested. Do not remove pending requests during unrelated iterations.

## GL-001 — Ongoing workout notification
- [ ] Persistent Android notification whenever a workout is started but not ended. Silent, low importance, shows current training day and elapsed active training time with a chronometer. Tapping opens the correct workout.
- [ ] Expandable actions: Pause, Resume (depending on state), End workout. End opens the existing completion flow with mandatory Session RPE, rather than silently finishing or discarding data.
- [ ] Persist pause/resume state and accumulated pause duration; exclude explicit pauses from measured training duration, preserve existing timing/backup compatibility. Ordinary rest periods still count.
- [ ] Keep notification and session state coherent across backgrounding, process recreation and reopening. Remove notification only after confirmed completion or explicit cancellation. Avoid duplicate notifications/timers. Assess supported Android foreground-service/notification APIs, permissions and OS restrictions; handle denied notification permission without blocking training.
- Acceptance: on Samsung/Android 13 and newer supported Android versions, notification appears after start, updates correctly, pause freezes elapsed time, resume continues it, end requests Session RPE, and completion removes notification. Test process recreation, notification denial and stale action/session IDs.
- Priority: high (prevents forgotten training completion).

## GL-002 — Preferred WhatsApp coach recipient
- [ ] Optional settings entry to choose/save a preferred coach recipient (or phone number) for feedback and video handoff. Preserve current captions and explicit user-controlled send.
- [ ] Investigate documented WhatsApp/Android sharing mechanisms for prefilling a specific chat, separately for text and video with caption, including WhatsApp Business if feasible. Do not assume recipient targeting is supported for media.
- [ ] If reliable direct recipient selection is unavailable, retain normal share chooser and offer a supported text-to-chat shortcut where possible. No unofficial automation, accessibility-based clicking, silent send or claimed delivery. Never log recipient/contact details; allow changing/removing preference.
- Acceptance: chosen coach opens/preselects where supported, correct content/caption, user confirms send, fallback works on unsupported installs, no wrong-recipient delivery.
- Priority: normal; feasibility investigation required.

## GL-003 — Optional Do Not Disturb during workout
- [ ] Settings toggle, off by default, to enable Android Do Not Disturb automatically at explicit workout start. Request notification-policy access only when enabled.
- [ ] Use a supported app-owned DND rule or compatible policy API as appropriate for Android version; preserve prior system/user state and avoid overwriting manual changes or unrelated rules. End/cancel releases only this app's change. Explicit pauses keep DND active by default unless user configures otherwise later.
- [ ] Handle permission revoked/denied, process recreation, device reboot and abandoned sessions safely. Never block training or leave DND enabled indefinitely because of app failure; provide clear recovery and visible status.
- Acceptance: opt-in starts DND with workout, completion restores prior behavior, pre-existing DND remains intact, manual user override and permission denial work, no unrelated notification policy changes.
- Priority: normal.

Added 2026-12-06 at user request. All three are TODO only; build 9 does not implement these features.

## GL-004 — App appearance and accent color
- [ ] Settings: system default, light, dark graphite and true black (AMOLED) themes; independently select accent color, reset to default gold, persist choice.
- [ ] Apply through central Material 3 color scheme throughout app, including system bars, dialogs and widgets. Preserve semantic red filming, green completion, orange pending and gray unknown; readable contrast for custom accent.
- Acceptance: instant preview/change without losing drafts or navigation; theme survives restart; all screens legible in each theme; default/current appearance unchanged until selected.
- Priority: later. Requested 2026-12-06; TODO only.

### GL-001 implementation (build 16)
Implemented in-app running workout bar, OS chronometer notification with Pause/Resume and Finish, permission handling, persisted explicit pause timing, session/attempt-bound actions and progress snapshot. No foreground service needed for system chronometer. Android 14+ can dismiss ongoing notifications; force-stop/reboot can remove them until app reopens. Device acceptance still pending. GL-002/003/004 remain deferred.

## GL-005 — Import review and separate technique labels
Implemented in build 25 candidate: local review with source location, category, expected pattern and copy; no automatic fix or Sheets mutation. Separate visible exercise title and execution detail while preserving variant identity. Acceptance: full sync, inspect and copy findings from multiple blocks, distinguish actual missing data from parser pattern, verify no changed session fingerprint or merged variants. Device acceptance pending.

GL-005 refinement (build 26 candidate): retain tempo in title; group only proven redundant standard-style labels and matching Spoto explanation in history. Regression tests require different tempos, stance, variants and contradictory/missing tempo to remain distinct; device acceptance pending.

GL-005 refinement (build 28 candidate): prioritized review, conservative confirmed notation rules, optional findings deferred. GL-006 — metric-specific main-lift statistics and data coverage, deferred implementation; see [IMPORT_AND_STATISTICS.md](IMPORT_AND_STATISTICS.md). Acceptance: charts/PRs use exact variant, valid fields only, missing observations displayed as gaps, explicit zero distinct, no historical correction requirement. Current training and write safety first.

## GL-007 — Targeted review revalidation
Requested 2026-12-09. After external edit from review link, recheck affected block on return; offer manual recheck; update findings from fresh full block projection only. Report still open or no longer detected; never treat failure, hidden/deleted cells or ignored status as verified correction. No permanent resolved history required, existing raw snapshot and workout backup unchanged. Acceptance: edit in disposable copy, return, only target block read, updated findings and stats projection; failure retains prior findings; no writes, no selection changes or interruption of active workout. Supports P0/P1 by reducing review friction; not a new historical cleanup phase.

GL-007 refinement (build 30 candidate): guarded partial modern historical actual-cell recheck with full-block fallback, no fresh timestamp for unverified rows, transient confirmation only for verified correction; six compact filters and explicit review entry. Acceptance: compare before/after source, unrelated changed context triggers full read, hide/delete never reports fixed, network failure retains old evidence. Device acceptance pending.

GL-007 bugfix build 31 candidate: targeted modern active/count correction, more robust confirmation, sync icons and card gestures; no expansion of historical repair scope. Device acceptance: correct a count in selected block, confirm range read and timing, see animated confirmation, verify long press copy and tap direct cell; fallback only when required. Legacy remains full read.

GL-007 UI refinement: color-coded short severity chips and swipe to ignore/restore with undo; preserve acknowledgement keys and Plan protection. Device verification includes tap, long press, horizontal swipe, vertical scroll and undo without modifying source.

GL-007 refinement build 32 candidate: replace day-sized fetch with sparse identity/header/exercise ranges batched in one rich read. Verify unrelated cells outside guards do not trigger fallback, preserve cached data and freshness; unsafe context and legacy remain full fallback. No new historical parsing rules. Device acceptance pending.

GL-007 / design consistency: build 33 candidate moves operating instructions and recurring-notation reporting to contextual Help; removes technical parser guidance from cards; unifies full-width chip strip and codifies layout rules. Acceptance: compare WeekStrip and review filter edge behavior, fully reveal first/last chip, check Help in both entry points, preserve gestures and concrete correction, test compact width and both themes. No new historical data cleanup.

## GL-008 — Complete contextual Help and polished first-use tours
Requested 2026-12-09. [Help and onboarding contract](HELP_AND_ONBOARDING.md): all destinations and parameters covered, DE/EN contextual Help updated with each feature; shared guided-tour engine with themed spotlights, safe synthetic gestures, skip/back/next, replay, per-view/version state and accessibility/reduced motion. Import-review first prototype, approve design, then extend stable flows. No live changes, no workout interruption. Continuous Help maintenance effective now; full coverage and tour implementation pending, scheduled after P0/P1 foundational stability and before public beta. Acceptance: route/topic inventory, actual device/visual tests and safe first-use/replay behavior. Do not claim build 33 provides full coverage.

## GL-009 — Foundation and pre-release quality audits
Requested 2026-12-09. [Audit playbook](AUDIT_PLAYBOOK.md) binding: focused verification each change; near-term foundation audit after current training and safe test-copy sync stabilize; comprehensive release-candidate audit before public beta/milestones. Test all available views, design, functionality, speed, robustness, privacy, safety, Help/tours and actual devices; document reproducible measurements, evidence, defects, retests and open limitations. No release without gates and explicit user approval. Audit execution pending, not a completed audit.

GL-008 prototype build 34: user approves bounded early import-review tour to validate design. Five steps, live anchors plus safe synthetic animation, skip/replay/reset, isolated versioned seen state and safety gating. Core policy tests, actual device acceptance pending. Do not extend to other screens until prototype feedback and core priorities reviewed.

GL-008 build 35 refinement: implement requested full-card spotlight and inline sample tap/hold/swipe in real review list. Actual evidence remains read-only, simulated ignore/undo never touches preferences. Device acceptance includes full card outline, no panel overlap, animation and narrow/large-font fallback, scroll restoration and unchanged findings. Same tour version; explicit replay for testing. Bounded prototype only.

## GL-010 — Current training refinement (P0)
Build 37 candidate implements approved compact preview, locked/reopenable sets, timer controls, external/Custom Tabs, exercise feedback review/deferral/decline, local and imported history and unified notes. Acceptance: offline/start during background refresh, durable set lock/reopen/check-only and old backups, timer session hide and preference, feedback prompt with existing draft and before sending, exact prior values, earlier history/source notes, explicit note revisions, no Sheets changes. CI and device tests pending. No P2 statistics expansion.

## GL-011 — Explicit check-only completion in Sheets (P0/P1)
Requested and refined 2026-12-10. Canonical check marker `✓` (supersedes proposed done); retain compatible existing exact done/erledigt imports. Use one check per completed set; for grouped check-only slots use space-separated checks (`✓ ✓ ✓`), not semicolons as the new marker convention. Preserve slot positions for nonconsecutive completion, e.g. `✓ – ✓`; validate against set count and reject ambiguous mixed representations rather than guessing. Whole warm-up without prescribed set count uses one check. Do not silently change existing numeric group codec. 
Prefer verified free athlete actual-weight cell, then verified free actual-reps cell, then verified free actual-RPE cell. Never write into a coach target even if blank; if no verified writable location, keep local-only completion. A check in any supported actual field independently establishes completion for that slot; parse all other available actual measurements (including partial observations) in that slot, without treating the check as a numeric value or discarding valid numeric evidence. Never convert targets into actuals. Each metric has independent eligibility: known valid actual weight can contribute to weight history, volume requires actual reps and weight, e1RM requires its model's inputs. A check alone contributes only to completion. Use a partial-measurement representation rather than synthesizing Actual or numeric defaults. Preserve existing numeric values and film requirements. Parser, progress, day/week state, review and history/metric eligibility must agree. Synthetic round-trip tests: blank, marker in each eligible field, partial numeric values alongside check, grouped positions, mixed numeric/check data, warm-up, legacy aliases, unexpected token, hidden/ambiguous targets. Reopen preserves evidence and cannot erase remote source without explicit safe sync under conflict/readback contract. Outgoing marker writes P1 disposable-copy verification; parser/read path P0. No implementation or binary yet.

## GL-012 — Contextual exercise history (P0)
Requested 2026-12-10. Inline prior-week actuals must match same block, previous published week, same training day, same unambiguous exercise occurrence/variant and set slot; no substitution from another training day containing the same exercise. Preserve one-time explicitly labeled replacement reference per existing rule, never use as same-exercise history. Prefer exact matching confirmed local actual over source import; missing/ambiguous references remain empty. History bottom sheet defaults to earlier weeks of current block and same training-day occurrence. Toggle to Entire history for all earlier available occurrences of same exercise variant across cached blocks and other training days (including earlier same-week sessions when chronology is established); exclude current/future observations, preserve provenance and separate variants. Group by block/week/day/occurrence and show actual reps/weight/RPE, local/imported deduplication. No network request required. Acceptance: synthetic twice-weekly Lowbar squat with distinct weights, same-day duplicate ambiguity, replacements, block boundary, missing/hidden weeks, reopened records, local/imported dedup, offline and toggle. No broad statistics expansion. Implementation pending.

GL-011/012 build 38 candidate: parser, progress, warm-up/set lock, grouped check slots, independent partial imported values, explicit empty-only write test and history scope implemented with synthetic core tests. Modern only verified Ist-Kg writable; legacy read-only, no fallback to target fields. Group writes require all slots; arbitrary overwrite, automatic sync and local partial-value editor persistence not implemented. Device/copy/CI verification pending.
