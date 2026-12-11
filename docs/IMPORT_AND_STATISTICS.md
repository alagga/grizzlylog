# Import, data quality and statistics concept (approved direction, 2026-12-09)

## Objectives and boundaries
Reliable current training is the primary product goal. Historical data is useful but optional. Do not require a zero-warning archive before shipping another feature. Prefer correct incomplete data over plausible invented data. Preserve raw evidence, source coordinates, original exercise variants, local session identities and write safeguards. Nothing in this policy authorizes editing source cells, formatting, formulas or coach targets. The import review is advisory and does not globally block training.

## Data layers and quality
1. Source snapshot: cell text, coordinates, layout, visibility, merge metadata, source version; immutable local workout observations are not replaced by a later sheet change.
2. Interpretation: exercise identity, variant key, movement-family relevance tag, planned targets, known performed values (independent optional reps, load, intensity), original spelling, derived values and uncertainty. Unknown is null, never zero. Explicit zero-rep attempts and RPE zero are distinct from missing.
3. Metric eligibility: each metric accepts only the fields and semantics it actually needs. Source text stays available even if no metric can use it. Exclude ambiguous exercise/set attribution from every affected metric; never shift known subsequent set positions.
4. UI: history can display partial data with its source context; quality badges or coverage counts appear in analytics rather than red warnings between workout sets.

Source conventions: exact decimals, fractional repetitions, tilde quality marker (ignore for numeric count but preserve original), explicit left/right RPE pair (arithmetic mean, original pair retained), established in-cell shared load, known text annotations. Do not infer cross-row or cross-week missing performed weights. In the modern single-set kg@RPE convention the prescribed integer repetition count represents performed reps unless explicitly overridden; keep its provenance distinct. Do not generalize this convention to older layouts or incomplete cells.
Conservative normalization: repeated half notation such as 8,5,5 becomes 8.5, keeping raw text, not 9; dangling decimal separator on otherwise integer load before @ can be read as that integer. Never strip arbitrary punctuation, concatenate numbers, guess the role of bare lists or infer an exercise variant. Double-@ numeric triple can offer reps x kg @ RPE correction only, not silently convert the unknown first set. User may edit the actual source cell and reimport. Preserve independently decoded later slots. Reversible acknowledgement suppresses review presentation, never changes values, confidence, metric eligibility or sheet contents.

## Relevance and review
Relevance families (not comparison identities): squat, bench, deadlift including close grip, Spoto, Larsen, paused, tempo, high/low bar, safety bar, sumo, deficit and recognized barbell variants. Machine variations and uncertain labels are not forced into these families. Exact history comparison identity continues to follow build 26 rules. No pooled PRs or e1RM across variants.
Review categories:
- Plan: unknown layout, missing/misassigned exercise anchor, orphan qualifier; prescription ambiguity and count discrepancy in newest imported numbered block. Verify these first, even for accessories. Older structural attribution findings remain visible, not evidence of an unusable entire block.
- Main lifts: actionable unrecognized historical pattern/date value with recognized family. Optional, highest historical value.
- Other: actionable unrecognized pattern/date on other exercises; optional.
- Warnings: known missing/uncertain source fields and historical count differences. Never require reconstruction, even on main lifts.
- Ignored: reversible acknowledgement of non-Plan items, scoped by workbook/tab/coordinate/value. New value reopens the finding. Plan issues cannot be silently dismissed. Block filter and direct cell links remain. Default selects the first nonempty actionable priority. Current means newest numbered cached block, not a calendar date; incomplete archive status must be visible. No formatting writes.

## Metric contract (future analytics, not implemented wholesale by this import change)
| Feature | Required | If missing |
| --- | --- | --- |
| Current training / write preflight | released day/week, unambiguous exercise and set mapping, valid coach targets as applicable | display unaffected content; block only unsafe individual write; preserve draft |
| Workout / feedback | local explicit actual or checklist, identity, requested film mapping | checklist remains non-measurement; no made-up actuals |
| Previous values / suggestions | exact comparable variant/context, known load, applicable recent plan targets | omit suggestion; never backfill actual history |
| Weight trend | known nonnegative load with confirmed performed evidence and correct variant; distinguish failed attempts | show known loads; unknown weights create gaps |
| Rep trend | known performed reps, correct variant | skip unknown reps; distinguish explicit zero |
| RPE trend | known scalar RPE or documented derived side mean | skip unknown; no mean of uncertain ranges |
| Rep-specific PR | reliable positive performed integer reps and load, valid comparable variant | skip incomplete/fractional/ambiguous/annotated noncomparable sets; zero reps cannot be a PR |
| Estimated 1RM | reliable positive load and performed reps, suitable exercise/rep range; RPE if algorithm requires | omit; use separately labeled non-RPE formula if appropriate; estimated is not tested 1RM |
| Volume load | compatible weight convention and known reps/load | sum known contributions; show missing coverage; fractional work only in clearly labeled compatible metric; no fabricated total |
| Session frequency / completion | local completed workout or reliable historical evidence | do not equate release with completion; unknown dates only block time-based calendar charts, not block/week sequence |
| Fatigue/intensity | comparable RPE, load and relevant exercise context | show coverage; don't claim missing data means recovery |

Coverage must be metric-specific: known numerator and eligible recorded observations denominator, not all scheduled sets blindly; label missing/unavailable rather than zero, no interpolation or implied performance during gaps. For historical week-level volume label partial totals and avoid misleading comparisons; charts use gaps and source block/week chronology if actual date unknown. Avoid turning source uncertainty into measured data. Current history still uses canonical integer Actual for complete sets and the existing heaviest-weight calculation; detailed metric eligibility/coverage and charts are future work.

## Development priorities and definition of done
P0: reliable current plan, local recording, videos, backup, no unsafe writes. Plan mapping and write safety are release gates; history warnings are not.
P1: safe current sync on disposable copy, conflict/preflight/readback, usability, offline and recovery. No source changes from review.
P2: first main-lift analytics by exact variant, known fields, chronology and coverage, stable comparable PR/e1RM and weekly view; test sparse/mixed source data. Add recent history and relevant assistances as needed.
P3: enrich accessory analytics, exercise aliases and recurring clear notation if it materially improves usage. One-off errors use source correction/ignore rather than growing parser complexity indefinitely.
Acceptance: all available blocks imported without abort; recognized exercise/set boundaries audited; no hidden or unreleased data or source changes; missing fields do not poison other measurements; explicit tempo remains separate; parser changes synthetic regressions and full source read-only audits where practical. Unknown historical entries may remain. New formatting conventions should have a clear definition and regression test, not a private per-user hardcoded exception.

## Roadmap adherence (user request, 2026-12-09)
Before each feature or major refactor, compare the work against P0–P3 and tell the user if it deviates, why and what is delayed. Do not silently shift priority. Intentional deviations are allowed after discussion. Historical clean-up is not a release gate. Small review usability improvements can reduce current development effort without changing the sequence.

## Review revalidation
Google Sheets remains source of truth. Re-read only the affected block after an external correction, recompute projection including merges and adjacent rows, and replace the cached projection only after a successful read/parse. Provide manual retry; if possible recheck after return from a cell/block link. Never mark fixed solely because a link was opened, a cell changed, a network read failed or a row became hidden/deleted. A transient confirmation that the block was rechecked and current findings are updated is sufficient; a permanent resolved ledger is not required for training data backup. Preserve separately ignored findings and actual workout backups. No automatic source writes, no extra history database.

Build 30 refinement: a bounded modern historical actual-value range can be revalidated without rereading the entire block, provided cached context and structural metadata still agree. Preserve old full-block freshness timestamp and use full block read for changed context, legacy/active/structural cases. Show temporary verified correction, not a persistent resolved ledger. Group optional warnings by main-lift relevance; underlying finding categories and metric eligibility unchanged.

Build 31 bugfix: bounded modern range check also supports active selected block and explicit set-count correction when context agrees. Preserve full freshness; legacy and unsafe cases fall back. A count correction can be confirmed without requiring unrelated missing measurements to be filled. No new parser assumptions or historical cleanup phase.

Build 32: for a known modern actual/count finding, read only target exercise and its identifying headers/adjacent name guards in a single batched rich request plus lightweight merge metadata. Do not fetch other weeks or whole training day. Reparse local snapshot, patch only verified target, no change to full freshness. Unsupported/legacy/structural cases still require full check; do not treat coordinate alone as identity. No bulk correction workflow in this build.

Build 33 UX refinement: concrete findings and reliable correction suggestions only on cards; contextual Help covers gestures and optionality and asks users to contact the developer for recurring valid unsupported notation with anonymized evidence. No parser-rule implementation advice in end-user cards, no new parsing assumptions. Shared strip layout follows DESIGN_SYSTEM.md.

Build 38: check marker is independent completion evidence. Pure check markers affect progress, not performance history or numeric statistics; partial known measurements remain visible, unknown actuals remain unknown. No e1RM/volume expansion. Contextual history defaults to matching earlier weeks of same block/day and unambiguous exact variant/occurrence, entire history broadens to earlier blocks/days. Exclude current/future and reopened evidence; imported/local evidence deduplicated conservatively; ambiguous identity not guessed. No added network request.

Build 46: modern explicit supported half-rep notation is editable and roundtrips as integer part plus half flag, rough '~' retained as separate flag. Exact source decimal remains available; neither half nor rough qualifies as a clean record. Other historical fractional/ambiguous evidence remains conservative, legacy parser unchanged. Display BW for recognized bodyweight exercises with zero additional load; never infer actual body mass. Garmin bodyweight data is a future opt-in separate metric, not a substitute for additional kg or a new history grouping.
