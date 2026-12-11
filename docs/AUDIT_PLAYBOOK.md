# GrizzlyLog quality audit and release playbook

Binding process (2026-12-09). Inspired by the cross-feature audit approach used for GoneSmart; independently adapted to GrizzlyLog's Google Sheets and workout safety requirements. A successful CI build is not a full audit. Record verified evidence, actual failures and untested areas. No claim of release readiness from documentation alone.

## When
- Continuous: every change, inspect affected functionality, design consistency, regressions, help/translation, safety and tests. Update the docs and route/topic inventory concurrently.
- Near-term foundation audit (GL-009): after current local training and test-copy sync are sufficiently stable, before expanding complex analytics/feature work; review all currently available flows and establish a reproducible performance/robustness baseline. Findings that threaten current data integrity or usability are P0/P1 and can be fixed immediately.
- Before any public/beta release or substantive milestone: full audit against the exact release candidate, rerun affected checks after fixes. Never merge main/publish without explicit user approval; iterative integration APKs require CI and focused verification, not a full audit every commit.
- After release: use evidence from device logs/issues to refine tests; avoid speculative historical cleanup. Keep roadmap priorities and disclose deviations.

## Evidence and coverage
Create a dated report under docs/audits/ (new report per milestone), record branch, commit, versionName/code, APK SHA256 and signing certificate verification, environment/device/OS/theme/font size, dataset description (synthetic or authorized disposable copy, no personal data committed), exact commands/test results, screenshots or privacy-safe evidence, measured performance and open defects. For each check mark PASS/FAIL/NOT TESTED/NOT APPLICABLE with reason and evidence. Severity: blocker (data loss/unsafe write/privacy/crash/core flow), high (major incorrect result/blocked feature), medium, low. Track owner/next step, affected feature, regression test and retest result. Use baseline and later compare; do not invent pass thresholds or timings. Missing evidence is not pass.

## Audit matrix
| Area | Required checks / evidence |
| --- | --- |
| Design / UX | Inventory every root/child screen, feature dialog and state; compare shared Material components, spacing, headers, strip edges, typography, semantic colors/icons, dark/light/true-black if supported, compact widths, font scale, empty/loading/error states, touch targets, accessibility labels, keyboard, Back/Up, scroll, tap/long press/swipe/undo, rotation; screenshots and real-device interaction. No clipped interior scroll viewport, duplicate actions or developer instructions in user UI. |
| Help / tours | All destinations and parameters mapped to contextual Help; menu reachable, actual behavior/units/defaults/status/gestures/recovery match, both languages current, no obsolete claims, readable with large font. Test first-use, skip/back/next/replay, versioning, missing anchor, reduced motion and no side effects. Follow HELP_AND_ONBOARDING.md. |
| Core functionality | Connect/switch account/block/week/day; import all allowed blocks; released/hidden/legacy/modern cases, exact variant identity and partial data; local sets/reps/kg/RPE, warm-ups, suggestions, notes, timers/pause/resume/end/abort, videos, feedback/share, sessions/PRs/analytics only if shipped, backup and restore. Test current workflows end-to-end including restart. |
| Data integrity / sync | Only disposable authorized copy for writes; read-only by default; fresh preflight, exact identity/value/type/coordinates, conflicts and readback, retries/idempotence, no writes to coach targets/formulas/format/hidden rows/unapproved workbook. Preserve completed snapshots, drafts, videos, notes and backup/restore; no historical fabricated values or duplicate observations. Verify no source changes beyond expected allowlist by before/after comparison. |
| Robustness / recovery | Offline/slow connection, 429/5xx/timeouts, auth expiry/cancel/revoke, large or malformed sheets, missing cells/merges, hidden/deleted/moved rows, incomplete import, cached state and fallback, process death/rotation, app background/foreground, simultaneous sync and training, low storage and errors. Test failure retention and recovery, not just happy path. No ANR/OOM/crashes or silent loss accepted. |
| Performance | Measure cold/warm startup, initial plan, all-block sync, single-block and sparse recheck, navigation/render/filter/scroll, workout input/save, history/analytics, backup/restore; network calls/cells/bytes where measurable, fallback frequency, elapsed time, memory, frame jank and UI blocking. Reproducible test-copy/synthetic dataset; report device, connection, cache state, sample count, median/tail and worst cases, compare baseline and investigate regressions. Use signed non-debuggable preview and appropriate profiling; CI success is not a speed test. |
| Privacy / security | OAuth least privilege, token/signing secret handling, no personal data in source/logs/fixtures, diagnostics and backup disclosures, permission scopes, no accidental sending or external data exposure. Dependency/config review and signing checks. |
| Engineering / release | Review AGENTS, architecture, backlog and roadmap; code health, redundant code/obsolete strings, deterministic tests, Android lint/build, dependency risks, versioning/signature/APK integrity, installation/update with preserved data, docs/HANDOFF/release notes and user acceptance. |

## Release decision
Block public release on unresolved blockers/high-severity core or safety defects, failed required CI, unverified write safety when shipping write functionality, incomplete contextual Help for shipped features, or missing essential device acceptance. Tours must meet the approved UX scope before public beta; don't ship broken or unfinished overlays. Lower-severity deviations or intentionally unavailable features may be deferred with explicit scope, rationale and user approval, no unsupported success claims. Never treat historical optional warnings as a release blocker just because they exist. Record release recommendation, remaining limitations and exact retest scope. Keep main untouched pending explicit approval.

## Report template
- Candidate and exact environment:
- Scope and excluded features:
- Route/feature checklist with status/evidence:
- Reproducible test commands and CI IDs:
- Performance measurements and comparison:
- Defects (severity, reproduction, expected/actual, fix, regression, retest):
- Help/tour inventory and screenshot/device results:
- Data/permissions/privacy/signing evidence:
- Unverified checks and risks:
- Release decision and user acceptance:

Efficiency gate (GL-017): enumerate every timer, callback, repeated import/scan and retry; justify periodic work vs events; prove idle/offline stops unneeded work, reconnect resumes pending durable changes, lifecycle unregisters, batching/targeted reads preserve safety, and report actual API request counts and device measurements (including battery/wakeups when measurable). Explicitly distinguish write-sync event triggers from justified coach-plan polling. User's next acceptance sequence: normal trainings then flight-mode workout next week.
