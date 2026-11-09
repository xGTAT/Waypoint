# Event interactions batch (branch `event-interactions`, coded 2026-11-09)

Requested in Slack 2026-11-09 13:24 IST (thread 1792963312.035849, message 1794210847.397029).
Code only this round; build + emulator test comes later when tunnel access is given.

## What was coded

1. **Long-press opens a selection view** (Week tab event list)
   - Long-pressing an event enters selection mode with that event selected, replacing the
     old one-by-one delete popup.
   - Rows show a round check indicator and highlight when selected; tap toggles, tapping
     the last selected event exits. Material 3 selection pattern.
   - The header switches to a contextual bar: X to exit, "N selected", trash action.
   - System Back exits selection mode (BackHandler), per Material guidance.
   - Delete asks once for the whole batch ("Delete N events?"), then
     `ScheduleViewModel.deleteEvents` deletes one by one so a single failure does not
     stop the rest, and reports the counts.

2. **Swipe right to delete, with confirmation every time**
   - Each event row is a `SwipeToDismissBox` (start-to-end only) that reveals a red
     delete background with a trash icon; threshold is 40% of row width.
   - Past the threshold the row snaps back and the confirmation dialog opens. The gesture
     itself never deletes; only the dialog does (NN/g guidance on destructive swipes).

3. **Deleted events never come back on sync**
   - No client change needed: the backend already tombstones Google event ids on DELETE
     `/calendar/events/{id}` (`calendar_deletions`, migration 006) and sync filters them
     (`app/api/calendar.py`, `calendar_sync`, covered by `tests/test_sync_tombstones.py`).
   - Confirmation copy now says this explicitly.

4. **Harder swipe-down on the event card** (`EventSheet`)
   - New `ui/design/SheetDismiss` + `StrictDismissSheet`: dismiss only when the sheet is
     dragged past 35% of its own height. A smaller drag settles back with the spring,
     which reads as the requested tug. A passing drag dismisses with the normal
     swipe-down animation. Positional only (no velocity branch): the request was
     "small motion tugs, big motion dismisses", so a fast full swipe still dismisses
     but a short flick never does, and the rule stays deterministic and testable.
   - Scrim tap, Back, Save and close actions still dismiss immediately (non-gesture exits
     are never gated, per Material).
   - Other popups in the app are Material `AlertDialog`s with no swipe-dismiss gesture, so
     the event sheet is the only swipe-dismissible card; nothing else needed the rule.

## UX sources used

- NN/g "Using Swipe to Trigger Contextual Actions" (confirm or undo destructive swipes,
  keep the swiped content in view).
- NN/g "Bottom Sheets: Definition and UX Guidelines" (always keep a non-gesture exit).
- Material Design selection pattern (long-press enters selection, contextual bar, Back exits).
- design-skills repo guidance: Material 3 components, system Back always works.

## Needs device/emulator testing later

- Long-press enters selection; tap toggles; Back exits; header count updates.
- Bulk delete of 2+ events incl. one failure path; snackbar counts.
- Swipe-right reveal, threshold feel, dialog on every swipe, row resets on Cancel.
- Delete a Google event, then Sync: it must not reappear (backend tombstones; verify end to end).
- Event sheet: small drag tugs back, big drag dismisses with animation, hard short fling
  dismisses, scrim/Back still close; check at 200% font size.
- New unit test `SheetDismissTest` (6 cases) and instrumented `EventInteractionsTest`
  (6 cases: selection entry/toggle, Back exit, swipe confirm + row reset, bulk confirm,
  sheet tug vs dismiss, sheet Back) run on the emulator; results in waypoint-bulk-bugs.txt.
