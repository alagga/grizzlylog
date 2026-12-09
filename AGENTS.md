# Development rules
- Read README and docs before changes. Approved product decisions are in docs/PRODUCT.md.
- Keep main stable; feature branches target integration/feature-testing. Build and test each integration commit; publish direct APK artifacts when verified. No main merge or release without explicit approval.
- Small reviewable commits and issues with acceptance criteria and honest test results.
- Never commit actual spreadsheets, IDs, personal notes, videos, tokens, local.properties or keystores. Synthetic fixtures only.
- Read-only first. Writes only to verified athlete cells; never change formulas, coach prescriptions, formatting or hidden rows. Test against a disposable copy.
- Preflight fresh read, compare value/type and identity, explicit conflicts, readback. Sheets has no atomic compare-and-swap.
- Local logs and feedback must survive plan refresh, hiding or removal; immutable snapshots, no cascading deletes; explicit backup/restore.
- No automatic WhatsApp send. Handoff is not confirmed delivery.
- German and English resources, accessible UI, dark/light modes. No invented results or builds.

- Maintain docs/HANDOFF.md after every milestone: exact branch/commit, verification, limitations, user-approved decisions, next steps. A new chat must be able to resume without relying on chat history.
- Preserve completed exercise label snapshots; different variants and replacements are distinct exercises, never group in graphs or merge PRs. Coordinates are not stable identity. Maintain docs/LOGGING.md, privacy-safe diagnostics, and docs/SIGNING.md. Never commit signing material.

- Replacement context is a previous-week UI-only exception; never use it for exercise matching, charts, PRs or suggested weight. Tests must cover old→new→new and missing/hidden/ambiguous weeks.

- APK delivery: after implementation, monitor CI within the active session until completion whenever possible, verify successful tests/build, integrate the approved feature branch, download the exact artifact and extract the standalone APK. Attach the APK directly in the same chat response, not a ZIP or merely an Actions link. If CI cannot finish within the session, explicitly report the blocker; never claim an unverified APK or promise background delivery.

- During iterative device testing, retain the current user-visible versionName until the user approves a new milestone/version. Increment Android versionCode for each installable test build; identify artifacts by versionCode and commit, not by bumping semantic version on every commit.

- Maintain docs/BACKLOG.md for every new deferred feature request; link from roadmap, preserve stable IDs and acceptance criteria, mark implemented only with honest verification. For APK delivery, prioritize completing CI verification, merging integration and attaching the latest standalone APK in the same response, rather than stopping immediately after starting CI; docs-only backlog updates do not require a new binary when the verified code is unchanged.

- Before each new feature or major refactor, consult docs/IMPORT_AND_STATISTICS.md and docs/ROADMAP.md. Explicitly remind the user whenever a request or proposed work deviates from P0–P3, including historical data cleanup without a concrete feature benefit. State the reason and tradeoff; intentional user-approved deviations are allowed. Do not silently reprioritize. Keep the agreed sequence visible in milestone handoff. Small correctness/usability fixes that support the current phase are not deviations.

- UI changes must follow the binding layout and interaction rules in docs/DESIGN_SYSTEM.md. Reuse shared GrizzlyTopBar/GrizzlyChipStrip/GrizzlyLayout; compare equivalent screens before adding a component. Screen-level horizontal scrollers use full-width viewport and internal content padding, not a padded outer viewport. Developer-facing parser guidance belongs in docs, not user cards. Keep contextual Help updated. Explicitly record device/design checks not yet performed.

- Contextual Help is required for every user-visible destination (root, child, settings and feature dialog) per docs/HELP_AND_ONBOARDING.md. Explain all relevant user-facing functions, parameters/units/defaults/statuses, icons, gestures, effects and recovery in DE/EN. Update Help in the same change as behavior; no obsolete or developer-only instructions. Maintain the route/topic registry and audit it. First-use tours must share a polished, safe, skippable/replayable, accessible system, never mutate real data or interrupt an active workout; no improvised placeholders. Follow GL-008 and the roadmap.
- Quality audits are mandatory per docs/AUDIT_PLAYBOOK.md: focused checks on every change, near-term foundation audit GL-009 after current training/safe test-copy sync stabilization, full audit before public/beta release or substantive milestone. Cover design, functionality, performance, robustness, data integrity, security/privacy, Help and onboarding, localization, CI and device acceptance. Record reproducible measurements and actual evidence, open defects and untested checks in dated reports. Resolve blockers/high core/safety issues before release; never claim an audit passed from CI alone. No main merge or publication without explicit approval.
