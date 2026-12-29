-- Run inside an explicit transaction with the two temp tables in docs/PHASE_19B.md.
-- This stages data only. The operator must independently verify source, rights, date and hash.
LOCK TABLE exchange_sessions, exchange_calendar_days IN SHARE MODE;
LOCK TABLE daily_feed_batches IN SHARE ROW EXCLUSIVE MODE;
DO $$
BEGIN
    IF (SELECT count(*) FROM daily_feed_manifest) <> 1 THEN
        RAISE EXCEPTION 'Exactly one daily feed manifest required';
    END IF;
    IF (SELECT count(*) FROM daily_feed_import) NOT BETWEEN 1 AND 10000 THEN
        RAISE EXCEPTION 'Daily feed row count outside staging limits';
    END IF;
    IF EXISTS (SELECT 1 FROM daily_feed_manifest m
        WHERE m.exchange IS DISTINCT FROM 'NSE' OR NOT EXISTS (
            SELECT 1 FROM exchange_calendar_days d JOIN exchange_sessions s USING(exchange,session_date)
            WHERE d.exchange=m.exchange AND d.session_date=m.session_date AND d.trading_day
            AND d.closes_at=s.closes_at AND d.verified_at BETWEEN now()-interval '30 days' AND now()
            AND s.closes_at <= now()-interval '1 hour'
            AND (s.closes_at AT TIME ZONE 'Asia/Kolkata')::date=d.session_date)) THEN
        RAISE EXCEPTION 'No fresh verified completed NSE session for this batch';
    END IF;
    IF EXISTS (SELECT 1 FROM daily_feed_import i CROSS JOIN daily_feed_manifest m
        WHERE i.session_date IS DISTINCT FROM m.session_date) THEN
        RAISE EXCEPTION 'Mixed or incorrect session dates';
    END IF;
    IF EXISTS (SELECT 1 FROM daily_feed_manifest m JOIN daily_feed_batches b
        USING(exchange,session_date,file_sha256)) THEN
        RAISE EXCEPTION 'This file hash is already staged for this session; inspect existing batch';
    END IF;
END $$;
WITH batch AS (
    INSERT INTO daily_feed_batches(exchange,session_date,file_sha256,source_reference,authorization_reference,row_count)
    SELECT exchange,session_date,file_sha256,source_reference,authorization_reference,
           (SELECT count(*) FROM daily_feed_import) FROM daily_feed_manifest RETURNING id
)
INSERT INTO daily_feed_rows(batch_id,symbol,series,isin,open_price,high_price,low_price,close_price,volume)
SELECT batch.id,i.symbol,i.series,i.isin,i.open_price,i.high_price,i.low_price,i.close_price,i.volume
FROM daily_feed_import i CROSS JOIN batch;
