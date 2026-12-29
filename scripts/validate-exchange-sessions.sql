-- Run in psql only AFTER BEGIN, creating and populating session_import (see docs/PHASE_18.md).
-- Fails the transaction if input is empty, invalid or conflicting with an existing verified close.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM session_import) OR EXISTS (
        SELECT 1 FROM session_import WHERE exchange NOT IN ('NSE','BSE')
        OR (closes_at AT TIME ZONE 'Asia/Kolkata')::date <> session_date
    ) THEN RAISE EXCEPTION 'Invalid or empty verified session import'; END IF;
    IF EXISTS (SELECT 1 FROM session_import i JOIN exchange_sessions s USING(exchange,session_date)
        WHERE i.closes_at <> s.closes_at) THEN
        RAISE EXCEPTION 'Existing session close differs; review and correct explicitly';
    END IF;
END $$;
INSERT INTO exchange_sessions(exchange,session_date,closes_at)
SELECT exchange,session_date,closes_at FROM session_import ON CONFLICT DO NOTHING;
