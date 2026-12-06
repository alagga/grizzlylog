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

## Exercise history (approved 2026-12-06)
- Track original exercise label, normalized variant, movement family and position within a session separately. Aliases (Lowbar Kniebeuge / Low Bar Squat) may match; Low Bar vs High Bar is a variant change, not identical performance. Preserve all qualifiers. Compare family with variant labels and discontinuity; separate PR/e1RM by variant. Never suggest loads across variants automatically. Historical local snapshots keep their old label even if a shared exercise cell is renamed for all weeks; first import cannot recover overwritten labels. Manual correction/alias mapping later, non-destructive.
