# Diagnostics
Inspired by GoneSmart docs/LOGGING.md. Settings only, no bottom-nav tab. GrizzlyLog is self-contained and does not need READ_LOGS or root to capture own fixed-code events. Rolling app-private 1 or 8 MiB buffer, explicit start/stop separate recording, last five minutes and recording ZIP share with scope and actual timestamps. Persistent recording captures app events across restarts but not while app is inactive; no foreground-service or raw logcat streaming yet. No names, URLs, IDs, tokens, feedback, or external app logs. Exports via narrow FileProvider; newest five cache ZIPs. Root-only optional system-wide main buffer controls: inspect, confirmation, increase to 8 MiB, save original and actual readback, restore only if current matches known applied/original value. OEM behavior and reboot can affect availability; device testing pending. System buffer changes do not alter app-owned event retention. Future raw own-process Logcat/crash capture and continuous recording enhancements tracked separately.

Automatic read refresh records fixed events, including refresh_unchanged when the downloaded projection and tab metadata have not changed. No spreadsheet values or IDs logged.

Build 19: import diagnostic events ending in _cell record two positive 1-based integers (row, column), up to 100 per import; no raw values, names or spreadsheet IDs. Explicit unchanged refresh logs the retained projection audit. Compare these coordinates to a separately provided spreadsheet export. Existing counts remain; no live write test performed.

Build 20 archive audit: archive_block_number gives block number (0 for nonnumbered) and catalog ordinal. archive_parsed_* and archive_*_warnings counts followed by ordinal. import_*_cell row column ordinal identifies archived block issues (selected standalone audit remains row column). No workbook IDs, names or cell contents. Historical fetch failures log ordinal; caches retained. Per-block issue coordinate budget 100. No live sheet writes.

Build 21: unique (event,row,column) coordinates per audit; known shared-weight-only and partial group counts separately, date-style empty cells and valid target ranges do not generate ambiguity coordinates. archive_sync_started/finished/cancelled log block counts to distinguish incomplete imports from fetch failures. All diagnostic payloads remain numeric.

Build 22: archive_chunk_count/loaded count+ordinal, archive_grid_ready/projection_ready ordinal, archive_heap_used_mib/max_mib MiB+ordinal, archive_failure_http status+ordinal; fixed archive_failure_oom/timeout/io/json/state/argument/other ordinal, no exception messages or personal data. archive_sync_finished only complete network traversal with no failed blocks, archive_cache_loaded for offline cache pass, archive_sync_incomplete/aborted for unsuccessful run; terminal outcomes include loaded and total counts. archive_sync_cancelled remains distinct. No raw stack traces.

Build 23: archive_missing_actual_weights counts legacy raw sets with absent weight and present reps/RPE, a subset of raw entries, no inferred weight. Existing HTTP failure code 429 stays numeric; no raw exception contents. Regex validation reused.

Build 24: additional aggregate counts for released/hidden/unreleased day-weeks, missing exercise anchors, measured integer actual sets, partial/fractional measurements, RPE ranges, text prescriptions and recorded Session RPE values. import_missing_exercise_cell uses the existing 1-based numeric coordinate budget. No actual values, names or private source data logged.

Build 24 follow-up: timed_load_observations and ambiguous_source_dates counts, legacy actual date coordinates separate from target schema/weight/RPE ambiguity. No raw text logged.

Unresolved_source_entries is a distinct count of raw-only or wholly unknown source observations; retained raw text or valid partial data is not automatically a decoding failure.

Build 24 name audit: archive_qualifier_labels reports remaining standalone recognized historical technique labels, for review without leaking names.

Build 25: review_pattern/review_structure/review_source aggregate numeric counts only. Raw finding text and location context shown in local review UI; explicit copy only, no automatic export to diagnostic logs.

Build 28: review_plan_structure, review_main_lift_findings, review_other_findings, review_historical_warnings are aggregate counts under historical priority semantics (current block UI reclassifies prescription/count). No source data logged.

Build 30: review_range_read or review_full_read after successful revalidation, no private cell content in diagnostics. review_recheck_completed count remains aggregate.

Build 31: review_recheck_started, review_recheck_ms (elapsed ms including auth), review_fix_confirmed 0/1; review_range_fallback 1 block request, 2 cache unavailable/stamp mismatch, 3 unsupported/oversized range, 4 validation fallback. Only numeric aggregate evidence; no cell contents or identifiers.

Build 32: review_requested_cells is total cells requested in the sparse guarded ranges, before fallback; review_range_read/full_read and duration indicate actual path. No names, values, sheet IDs or coordinates added to diagnostics.

Build 37 records set_reopened and local_save_ms (elapsed milliseconds only); no values or identifying content. Device start timing and scrolling measurements pending.

Build 42: numeric sheets_quota_wait_ms, sheets_read_ms, sheets_read_retry, sheets_grid_extent, write_snapshot_ms, write_batch_ms, write_test_ms, refresh_ms; fixed auto_refresh_superseded, refresh_cancelled, archive_paused_for_write, write_test_local_projection and write_test_refresh_fallback. No values/IDs/private text. Log evidence from Build 41: one write_test_verified after 38.546 s; automatic refresh before took about 81 s and following read about 55.5 s; local save 19/66 ms. No cell values or type of write present; no claim of independent round-trip or new-device timing.

Build 43: numeric write_guard_cells/write_readback_cells (requested cells), write_guard_ms/write_readback_ms including quota wait, existing sheets_read_ms/quota/retry and write_batch_ms/write_test_ms. write_test_refresh_needed indicates explicit check/refresh instead of redundant full import. Build 42 real log: startup refresh 7010 ms; verified write 22978 ms, 10 full structure requests, 15 individual cell reads (5 per pass), 1 write 1111 ms; local projection event, no postwrite full refresh. User reports menus fixed. No raw cell values or identifiers stored.

Build 44 auto_sync_enabled/disabled/auth_needed, auto_sync_requested/verified/conflict/failed/unconfirmed/local_projection counts, auto_sync_ms elapsed, auto_sync_journal_failed, prior read/write timings. No private values, identifiers or notes logged. Measure actual batch latency and menu responsiveness on device.

Build 46: Build45 recording contains 9 verified auto batches, 3036–4933 ms (mean 4382 ms), 16 local set confirmations, no transport failure events. Backup shows 11 imported of 16 for most recent finished session. Read-only inspection of authorized copy confirms two blank grouped actual cells alongside date-formatted displayed rep ranges, matching planner exclusion. Add privacy-safe auto_sync_plan_destination/layout/prescription/remote_slot/roundtrip/note/journal/note_baseline counters, video_reference_save_failed. No cell text, user IDs, URI, source name, or personal feedback stored in diagnostic events. No developer write; pending recovery on app test.

Build 49 calendar uses fixed event codes calendar_load_failed, calendar_saved, calendar_save_failed, without competition names, dates, attempts, IDs or workout details. Backup event counts retain session semantics; no new network diagnostics or polling.

Build 50 adds statistics_recheck_complete/failed fixed event codes, no IDs, names, actual values or links. No new network polling.

Build53 candidate: `write_read_*` counts classify missing/mismatched sheet, grid, ranges, mapping and guard (merge, row/column visibility, values, date evidence); `write_reject_*` counts identify setup/baseline/fresh target and guard failures; `write_target_*` counts identify unsafe field/mapping/hidden/formula/protection/rich text, expected mismatch, changed identity/type/value; `write_unconfirmed_*` counts identify readback missing/mismatch; `write_failure_<phase>_<kind>` carries numeric HTTP status for http, target count otherwise (setup/baseline/fresh/journal/send/readback/patch; timeout/io/json/security/state/argument/other). `write_patch_unavailable`, `auto_sync_plan_session_identity`, `auto_sync_plan_duplicate_destination`, `auto_sync_auth_status`, `auto_sync_auth_other/transient/context_changed`, `auto_sync_journal_verify_failed`, `auto_sync_projection_failed`, `auto_sync_verified_refresh_needed`, `auto_sync_writer_unexpected`. All codes fixed, no spreadsheet identifiers, values, cell contents or exception strings. Existing outcome/count/timing events and retry/write guard logic unchanged. Daily capture: start explicit recording before training, export recording and local backup after finishing; last-five-minute export can omit earlier events. Actual device event verification pending.
