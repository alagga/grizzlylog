# Design
GrizzlyLog: original geometric bear mark (gold on onyx), black #121212, graphite #242424, gold #F0C064, white #F5F5F5, red #E5484D reserved for filming, green for completion. Material 3, large numeric input, accessible labels, light/dark theme. Main navigation Plan / Training / Feedback / Verlauf. Week status based on released days, not planned block length. Coach targets clearly distinct from actuals and suggestions. Approved mockup is design target; current shell is not final training UI.

Training preview 0.2.1: fixed four-item bottom navigation with icons; compact workout header and sticky rest timer; inline kg/reps/RPE cells with coach targets beneath; explicit check to commit, green confirmed state; half-step RPE buttons; personal exercise notes separate from sheet notes and coach feedback. No changes written to Sheets. Use an original black/gold design inspired by conventional lifting trackers, not a copied brand UI.

Plan: block selector dropdown; connection hidden in overflow after initial setup; full-width descending week strip with completion check; tap day cards rather than repeated start buttons. Detail has explicit start/resume. Plan navigation badge for newly discovered blocks.

Week status: green verified completed, gray unknown imported/history, orange in progress, neutral upcoming; active label independent of selected status. Same colors in Training chips and Plan week cards with day rows. Plan hierarchy block picker > weeks > days > day detail; selected block retained.

Refined week strip: single-line labels, bold active/current and status-colored outline; no explicit Active text. Current plan week card has matching status border. Compact icon back/blocks control. Training and day details use back arrow. Separate Feedback list and exercise/session History. Two independent completion statuses displayed in Plan.

Plan week cards navigate to Training with the matching week selected. The horizontal selector scrolls to the selected week when outside the visible range. No duplicate week/day screen in Plan; no auto-start.

Normal app header has no preview subtitle; offline state may still be shown. GL-004 later selectable light/dark/true black and accent; preserve semantic status colors.


## Binding layout and interaction rules (2026-12-09)
These are the current rules and supersede conflicting historical build notes.
- Every screen-level horizontal selector (weeks, filter chips, future category selectors) uses the shared `GrizzlyChipStrip` in AppNavigation.kt. The viewport spans the available safe screen width; the 12dp start/end gutter belongs to LazyRow contentPadding, not an outer padded Column or LazyColumn. Chips scroll all the way to the screen edge and the last chip can be fully revealed. Gap is 8dp. Keep stable keys, selection state and scroll position; one horizontal row, not wrapping or multiple tiers. A partially visible next chip is normal during scrolling; fixed clipping at an inset edge is not.
- Vertical page lists containing a screen-level strip must have no global horizontal content padding. Apply `GrizzlyLayout.pageInset` (12dp) to individual cards, text, block selectors and other inset rows. Keep 12dp page alignment; use 12–14dp card interior padding and consistent Material 3 shapes. In-card action rows are a distinct local viewport and must not overflow the card.
- Root headers reuse GrizzlyTopBar. Import review keeps branded header fixed, trailing sync and More menu (Help), and scrolls the controls and findings together. Use existing icons/48dp touch targets, accessible labels, and no repeated action buttons where a gesture or top action suffices. Gesture instructions are available through contextual Help; do not make users guess.
- Red = error, amber/yellow = warning, neutral = low-priority note, green = verified success. Keep semantic color plus icon/label, independent of custom accent. Maintain readable selected/unselected contrast in light, dark and true-black themes.
- User-facing cards contain location, exercise/set, concrete issue, original evidence and, if reliable, a specific proposed correction. No generic parser patterns, implementation notes, or instructions to extend/test the parser. Put operating instructions in contextual Help (Plan/History and review More menu), including how to report a recurring valid unsupported notation to the developer with anonymized evidence. No invented contact address.
- Before a UI commit: check the shared components first, compare analogous screens (especially week/filter strips), verify first/last item reachability, scroll edges, safe insets, font scaling, compact width, dark/light and gestures. Check all affected call sites and both language resources. Document actual device/screenshot verification separately from CI; do not claim visual acceptance based on a successful compile.

## Material 3 navigation audit (2026-12-06)
Use shared small Material TopAppBar with destination title, leading Up arrow for child destinations, trailing MoreVert overflow for secondary actions. Plan block switching has a single toolbar action; no duplicate back/layers controls or content headings. Four same-level destinations use NavigationBar only on root screens; detail, active workout, block picker and settings are child destinations with Up. Hardware Back follows the same parent transition inside a child. Settings root uses ListItem categories with supporting text, then Diagnostics / Backup / Advanced pages, keeping recording and backup controls intact. Preserve screen saveable state when settings opens. Week chips: identical typography/outline for all unselected weeks; selected-only medium weight and accent border/fill, status remains a separate colored icon. No latest-week special weight or thick border in Training. Plan cards retain current-week status outline. Keep 48dp touch targets via Material controls, localized content descriptions, single-line ellipsized app-bar titles and consistent spacing. Theme choices remain GL-004.

Official references: https://developer.android.com/develop/ui/compose/components/app-bars ; https://developer.android.com/develop/ui/compose/components/menu ; https://developer.android.com/design/ui/mobile/guides/layout-and-content/layout-and-nav-patterns ; https://developer.android.com/guide/navigation/principles ; https://developer.android.com/develop/ui/compose/accessibility/api-defaults .

Device QA checklist: selected vs newest chip; all four root tabs; each overflow; block picker; day detail and workout Up/Back; open settings from draft and return; each settings child, recording start/stop/share, backup/restore, large font and light/dark. Actual device screenshot/TalkBack validation pending.

Build 14: consistent graphite page and app-bar surfaces with explicitly controlled neutral container colors; branded root bar (bear + GrizzlyLog), child destination titles and Up retained. Settings categories use rounded inset cards with icons. Exercise cards have distinct tinted title area, outline, larger gaps and completion icon. Contextual Help in overflow instead of persistent feedback introduction. Pull-to-refresh on Plan/Training overview, no periodic polling.

Automatic plan refresh supersedes the build-14 pull gesture: remove manual Refresh now and pull-to-refresh; normal automatic checks have no blocking full-screen indicator. Connection settings remain for setup/recovery. Help explains automatic refresh.

Manual Refresh now is available in the Plan/Training overflow as a secondary action alongside automatic refresh. No pull gesture. Help describes both options.

Build 16 running-workout card below root/detail app bar when outside active workout: accent outline, day/week, live elapsed time, optional compact progress. Entire card opens matching session. Workout header has explicit pause/resume and finish. Targets labelled under numeric fields, source/status labels separate; fields use page surface for contrast with exercise cards.

Build 17 supersedes previous removal of the pull gesture. Use Material 3 PullToRefreshBox on root Plan/Training only; manual refresh spinner replaces duplicate top progress indication there (initial empty state may show loading). Background checks stay unobtrusive. Cached data on connected startup is not labelled offline; failed checks retain contextual error messages.

Build 18: branded root title column shows GrizzlyLog above selected block, inline Offline only when network unavailable. Nested destination titles and Up remain. Write-test dialog reachable from Plan/Training overflow only when no active workout; preview candidate and exact A1 target/value, require test-copy URL and explicit checkbox before requesting write permission. Result toast; ambiguous write results explicitly require manual inspection.

Build 19: root pull-to-refresh uses the native Material gesture and shared state, translating the list in the graphics layer (80dp at threshold, bounded overshoot) to reveal the indicator above content. No custom fling velocity. Keep standard nested scroll and no refresh in the editor.

Build 23: same pull gesture and revealed indicator, offset applied during placement instead of constant full-screen graphics layer; lazy row content types, immutable day projections and cached overview calculations. Actual device frame rate still needs verification.

Build 25: exercise name header with secondary technique detail, history variant cards remain separate. Import review full-screen dialog, searchable categorized lazy list, source/expected pattern and copy action. No change to pull-to-refresh behavior.

Build 26: numeric tempo and defining variants are visible in title; redundant technique explanation/competition label below. History groups show common subtitle only and keep original details on each observation.

Build 28: one import review with block scope, ordered Plan/Mainlifts/Other/Warnings/Ignored categories, priority summary rather than alarming all missing values; only Plan cannot be dismissed. Explicit source correction hint and cell link. Training editor unchanged from build 27.

Build 30: review has fixed branded top bar, controls and cards in one scrolling list, single horizontally scrollable six-filter row. Search and explanatory paragraph removed. Plain import count and explicit review navigation affordance. Verified fix card shows original and corrected cell value, green confirmation and short collapse/fade animation.

Build 31: review cards are tap-to-open and long-press-to-copy with accessible gesture labels; remove duplicate text actions. Per-card and top-bar refresh icon; top-bar uses last applicable target, selected block or explicit block menu. Show visible progress; confirmed correction card remains 5.5s, then collapses. Optional ignore retained.

Build 31 refinement: red error filters, amber main-lift warnings and neutral low-priority notes/ignored. Same short Mainlifts title in both, distinct severity icons/accessibility labels; selected tint follows category, not app accent. Optional cards swipe end-to-start to ignore or restore, with Undo snackbar and accessible action; Plan cannot be dismissed. No permanent ignore button.

## Contextual Help and guided tours (binding)
Follow [HELP_AND_ONBOARDING.md](HELP_AND_ONBOARDING.md). Every destination has consistent accessible contextual Help; update it whenever a control or behavior changes. First-use tours are one shared, theme-aware native spotlight/gesture system with concise panels, progress, skip/replay, reduced motion and synthetic examples; do not block real workflows or mutate state. Design approval and actual compact-device testing required before broad rollout. Full audit follows [AUDIT_PLAYBOOK.md](AUDIT_PLAYBOOK.md). Build 33 contextual review Help is not full destination coverage or an implemented tour engine.

Build 34 tour prototype: shared GuidedTourOverlay and TourAnchors; actual safe-screen bounds for spotlight, dim layer blocks underlying actions, native themed rounded panel with progress/skip/back/next, scrollable fallback if no space/anchor, synthetic sample card for finite gestures and reduced-motion static alternative. No actual finding edits. Reuse component for future destinations after device/design approval; no broad rollout yet.

Build 35: in-place tour gesture demonstration in the actual list with full-card spotlight, native card styling and clear example label. Shared TourGestureStage takes inert card content; animate card offset rather than only a diagram in the panel. Compact/large-font fallback can include same sample in panel when no spotlight fits. No live actions, no duplicate sample in normal explanation panel. Preserve underlying list/filter/scroll state; validate on device before wider rollout.

Severity explanations in Help and tours describe the general color meaning (red = errors, yellow = warnings, grey = lower-priority notes/ignored), not the current category membership. This does not change classification.

Build 37: compact set preview with × kg @ RPE and film icon on same row. Completed fields dim and lock, check button remains actionable to reopen; no repeated status/empty-check text. Under-row previous actual, compact exercise header actions (external link, feedback, history) with content descriptions. Rest timer swipe hides current attempt, six-second Undo/permanent disable feedback. Unified editable notes and history bottom sheets; no extra per-set feedback action. Device checks still pending, especially header width, font scale, timer swipe, semantic status, both themes.

Build 38: same-block and entire-history FilterChips in existing exercise history bottom sheet; contextual explanatory text, grouped block/week/day entries and confirmed numeric/partial evidence. Imported check-only set fields show missing values rather than targets. Warm-up check and set reopen share progress semantics. Verify on device, narrow screens and accessibility pending.

GL-014 proposed compact workout editor (2026-12-10): shared field heading once per exercise, set number left, values/check inline, visible prior-week line, smaller header/padding and concise note preview without sacrificing targets, provenance, film or other actions. Preserve locked dimmed completed fields, accessible touch targets (48dp), adaptive fallback and keyboard behavior. User has not yet approved exact layout. Rest timer first-use question replaces the timer card until Yes/No; no timer start before consent, no duplicate prompt/timer. Existing preference/hide behavior preserved. Implementation and device comparison pending.

Build 39 candidate GL-014: compact layout approved. One set heading row (Satz/kg/Wdh/RPE), index/film indicator, editable fields and check inline, compact target and previous-week lines, accessible camera action, 48dp field height, smaller card/chrome padding and two-line note preview with full edit/history. Existing expanded row layout fallback below 280dp usable width or font scale above 1.2. Timer question occupies timer area until explicit consent; timer never starts before consent, hidden for historical sessions. Actual visual/device/focus/accessibility acceptance pending.
