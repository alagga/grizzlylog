# Design
GrizzlyLog: original geometric bear mark (gold on onyx), black #121212, graphite #242424, gold #F0C064, white #F5F5F5, red #E5484D reserved for filming, green for completion. Material 3, large numeric input, accessible labels, light/dark theme. Main navigation Plan / Training / Feedback / Verlauf. Week status based on released days, not planned block length. Coach targets clearly distinct from actuals and suggestions. Approved mockup is design target; current shell is not final training UI.

Training preview 0.2.1: fixed four-item bottom navigation with icons; compact workout header and sticky rest timer; inline kg/reps/RPE cells with coach targets beneath; explicit check to commit, green confirmed state; half-step RPE buttons; personal exercise notes separate from sheet notes and coach feedback. No changes written to Sheets. Use an original black/gold design inspired by conventional lifting trackers, not a copied brand UI.

Plan: block selector dropdown; connection hidden in overflow after initial setup; full-width descending week strip with completion check; tap day cards rather than repeated start buttons. Detail has explicit start/resume. Plan navigation badge for newly discovered blocks.

Week status: green verified completed, gray unknown imported/history, orange in progress, neutral upcoming; active label independent of selected status. Same colors in Training chips and Plan week cards with day rows. Plan hierarchy block picker > weeks > days > day detail; selected block retained.

Refined week strip: single-line labels, bold active/current and status-colored outline; no explicit Active text. Current plan week card has matching status border. Compact icon back/blocks control. Training and day details use back arrow. Separate Feedback list and exercise/session History. Two independent completion statuses displayed in Plan.

Plan week cards navigate to Training with the matching week selected. The horizontal selector scrolls to the selected week when outside the visible range. No duplicate week/day screen in Plan; no auto-start.

Normal app header has no preview subtitle; offline state may still be shown. GL-004 later selectable light/dark/true black and accent; preserve semantic status colors.
