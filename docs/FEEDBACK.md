# Feedback workflow and user guide

## Training versus feedback
Training ends with Session RPE and a saved duration. Feedback may be completed on the same day or days later, without reopening or changing training time. Plan shows workout completion and separate feedback completion for each day and week. A week can be training-complete but feedback-open. No automatic sent/delivery claims.

## What is required?
A red individual set requests one video and nonempty set feedback. A red grouped accessory cell requests one chosen set of that exercise, not every set. Attach a video and write set-specific feedback for that chosen set. All other sets and exercises allow optional feedback and videos. Personal persistent exercise notes are private and are not coach feedback. A saved local session contains a snapshot of film requirements. Legacy sessions can be enriched only from an exact matching plan fingerprint; otherwise requirements are unknown, not silently assumed complete.

## Sending
In Feedback select the day. Prepare or edit each set, exercise feedback and general day feedback. Send one item at a time, in plan order:
1. Heading: "Tag 1 Training:" or "Montag Training:" according to the day label.
2. Each requested or optional set: video with caption, or text for sets without video. Example: "Kniebeuge Satz 2/3 5x150@8: Satzfeedback", followed by a blank line and exercise feedback. Exercise feedback attaches once to the first shareable video for that exercise, otherwise the first shareable set; if no set item exists, it is its own text message.
3. Optional general day feedback as the last message.

A missing required set note blocks that item's send. If a requested video is missing but actuals and set feedback are present, the user may explicitly confirm sharing without video (or manually mark the text sent after confirmation). The original filming request remains, the text-only receipt includes the missing-video state and is reversible. Grouped film requests prefer a filmed set with feedback; otherwise choose a set with feedback for this exception. Adding a video invalidates the text-only receipt. The next unsent item is enabled in sequence. Android sharing opens the user's chosen app; user confirms sent after actual sending. A checkbox can be cleared or set manually. A changed message or attached video changes the content signature and invalidates the previous sent mark. No automatic WhatsApp send. A fully finished session with all required parts present and all current parts marked sent is feedback-complete. A finished session with known requirements and no feedback needed is complete without sending an empty heading. Unknown requirements are never green. Video files/URIs excluded from backup; restore can require reattaching videos and re-confirming media items.

## FAQ
- Can I add feedback tomorrow? Yes. Open Feedback and select the session; training timing and completion remain unchanged.
- Forgot a video? Write the required set feedback, then confirm the missing-video warning to send text only. If you later attach a video, the item becomes open again.
- WhatsApp failed? Uncheck the sent marker and retry.
- Does the app know delivery status? No. A share handoff is not delivery; manually confirm.
- Can I change exercise feedback after sharing? Yes. The affected caption becomes pending again.
- Does feedback write to Google Sheets? No. Local preview is read-only. Safe actual-set synchronization is a separate milestone.

## Build 37 superseding requirement
New feedback is exercise-level only. Existing per-set text/video/captions preserved; no new per-set text required. After all sets of a filmed exercise are confirmed, ask to review even if draft exists. Save confirms, Later retains text and asks before sharing, No feedback only for empty text; explicit decline allowed, never implies video waived. Review gates send/copy/mark in Feedback; independently retain missing-video confirmation and manual receipts. Required missing actuals remain repairable in Feedback (no invented captions). Reopen/reconfirm invalidates review. Legacy completed receipts migrated conservatively; verify on device.

## Build 45 — focused daily feedback and archive (supersedes preparation list)
Feedback is authored primarily in Training. Feedback root shows one card per local day with block/week, actual receipt progress and outstanding requirements. Open a day for a dedicated detail destination using shared top bar/back. Render only actual queue messages (heading, filmed/attached sets, optional text already entered, legacy content, existing day text) and genuinely pending required exercise reviews. No full plan exercise or set list, no creation of optional feedback from the sharing view. Existing text can be corrected; missing required set data/video can be repaired from its message. Grouped film request can choose one of its relevant sets in a small dialog. Preserve order, manual receipt/signature checks, missing-video warning and explicit decline. No automatic sending. Open/Complete/Archive filters use actual completion, archive is independent local UI state. Swipe left or Archive button to hide a nonrunning day, swipe right or Restore in Archive; Undo snackbar, no deletion, no receipt fabrication, no training or sheet modification. Archive survives restart/backup; active workouts cannot be archived and are shown in Open. Device verification pending.

Build 45 refinement (user approved): successful opening of Android share chooser automatically records the current message signature as locally done, without a second confirmation popup. This is optimistic workflow progress, NOT verified delivery; user may undo via compact check icon in message header. Failed launch or copy alone does not mark done. Missing-video confirmation remains before sharing/marking; changed signature invalidates completion. Existing manual marking remains via same icon. Remove separate checkbox row and redundant repeated sent text.
