-- 008: all-day event flag.
-- Google all-day events arrive as a bare date (start.date) and were stored as UTC
-- midnight, which renders as 05:30 in IST and looks like a timed event. Mark them so
-- the app can show "All day" and skip leave-time planning.

ALTER TABLE calendar_events
    ADD COLUMN IF NOT EXISTS is_all_day boolean NOT NULL DEFAULT false;

-- Backfill rows synced before the flag existed: Google all-day rows are the ones whose
-- start AND end both sit exactly at midnight UTC (end is the exclusive next-day date).
UPDATE calendar_events
SET is_all_day = true
WHERE gcal_event_id IS NOT NULL
  AND start_time = date_trunc('day', start_time)
  AND end_time = date_trunc('day', end_time)
  AND end_time > start_time;
