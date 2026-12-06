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
- Preserve exercise label snapshots and distinguish variant aliases from movement-family relationships and slot continuity. Never rewrite historical exercise labels or merge variant PRs.
