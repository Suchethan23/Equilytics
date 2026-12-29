-- Run in psql after BEGIN and populating calendar_import (see docs/PHASE_19.md).
-- Only operator-verified official source data. No inferred weekdays.
LOCK TABLE exchange_sessions, exchange_calendar_days IN SHARE ROW EXCLUSIVE MODE;
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM calendar_import) OR EXISTS (
        SELECT 1 FROM calendar_import WHERE exchange NOT IN ('NSE','BSE')
        OR length(btrim(source_reference))=0
        OR trading_day <> (closes_at IS NOT NULL)
        OR (closes_at AT TIME ZONE 'Asia/Kolkata')::date <> session_date
    ) THEN RAISE EXCEPTION 'Invalid or empty calendar import'; END IF;
    IF EXISTS (SELECT 1 FROM calendar_import i JOIN exchange_sessions s USING(exchange,session_date)
        WHERE NOT i.trading_day OR i.closes_at <> s.closes_at)
    OR EXISTS (SELECT 1 FROM calendar_import i JOIN exchange_calendar_days d USING(exchange,session_date)
        WHERE i.trading_day <> d.trading_day OR i.closes_at IS DISTINCT FROM d.closes_at)
    THEN RAISE EXCEPTION 'Conflicting calendar evidence; explicit review required'; END IF;
END $$;
INSERT INTO exchange_sessions(exchange,session_date,closes_at)
SELECT exchange,session_date,closes_at FROM calendar_import WHERE trading_day
ON CONFLICT DO NOTHING;
INSERT INTO exchange_calendar_days(exchange,session_date,trading_day,closes_at,source_reference,verified_at)
SELECT exchange,session_date,trading_day,closes_at,source_reference,now() FROM calendar_import
ON CONFLICT(exchange,session_date) DO UPDATE SET source_reference=excluded.source_reference,
    verified_at=excluded.verified_at;
