-- Trusted local DB operator only. Stop both applications before running.
-- Explicit READ COMMITTED transaction, temp tables and independently verified evidence required.
-- Insert missing candles or confirm exactly identical existing candles. Never overwrite differences.
SET LOCAL lock_timeout = '5s';
LOCK TABLE exchange_sessions, exchange_calendar_days, stocks, instrument_master_runs,
    instrument_master_reviews, daily_feed_batches, daily_feed_rows IN SHARE MODE;
LOCK TABLE candles, daily_feed_promotions, daily_candle_confirmations IN SHARE ROW EXCLUSIVE MODE;
DO $$
DECLARE
    b daily_feed_batches%ROWTYPE;
    inserted integer;
    matched integer;
BEGIN
    IF current_setting('transaction_isolation') <> 'read committed' THEN
        RAISE EXCEPTION 'Promotion requires READ COMMITTED';
    END IF;
    IF (SELECT count(*) FROM daily_promotion_manifest) <> 1 THEN
        RAISE EXCEPTION 'Exactly one promotion manifest required';
    END IF;
    SELECT f.* INTO b FROM daily_feed_batches f JOIN daily_promotion_manifest m ON f.id=m.batch_id;
    IF NOT FOUND OR b.exchange <> 'NSE' THEN RAISE EXCEPTION 'Unknown or unsupported batch'; END IF;
    IF EXISTS (SELECT 1 FROM daily_feed_promotions WHERE batch_id=b.id) THEN
        RAISE EXCEPTION 'Batch already promoted; inspect existing receipt';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM exchange_calendar_days d JOIN exchange_sessions s USING(exchange,session_date)
        WHERE d.exchange=b.exchange AND d.session_date=b.session_date AND d.trading_day
        AND d.closes_at=s.closes_at AND d.verified_at BETWEEN now()-interval '30 days' AND now()
        AND s.closes_at <= now()-interval '1 hour'
        AND (s.closes_at AT TIME ZONE 'Asia/Kolkata')::date=d.session_date
    ) THEN RAISE EXCEPTION 'Fresh verified completed session required'; END IF;
    IF (SELECT count(*) FROM daily_feed_rows WHERE batch_id=b.id) <> b.row_count
        OR (SELECT count(*) FROM daily_promotion_mapping) <> b.row_count THEN
        RAISE EXCEPTION 'Every staged row needs exactly one reviewed mapping';
    END IF;
    -- Match explicit historical evidence to the staged identity and current stable listing.
    -- NULL stock ISIN is allowed only with explicit per-row evidence; do not enrich stocks here.
    IF EXISTS (
        SELECT 1 FROM daily_feed_rows r
        LEFT JOIN daily_promotion_mapping m ON m.symbol=r.symbol AND m.series=r.series AND m.isin=r.isin
        LEFT JOIN stocks s ON s.id=m.stock_id
        WHERE r.batch_id=b.id AND (
            s.id IS NULL OR s.exchange<>b.exchange OR NOT s.active OR s.symbol<>r.symbol
            OR s.symbol_token IS DISTINCT FROM m.provider_token OR m.provider_token !~ '^[0-9]{1,50}$'
            OR (s.isin IS NOT NULL AND s.isin<>r.isin)
            OR EXISTS (SELECT 1 FROM stocks other WHERE other.exchange=s.exchange AND other.id<>s.id
                       AND (other.symbol_token=s.symbol_token OR other.isin=r.isin))
            OR EXISTS (SELECT 1 FROM instrument_master_reviews v WHERE v.stock_id=s.id AND v.run_id=(
                       SELECT id FROM instrument_master_runs WHERE exchange=s.exchange ORDER BY id DESC LIMIT 1))
        )
    ) THEN RAISE EXCEPTION 'Missing, inconsistent or restricted listing identity'; END IF;
    IF EXISTS (SELECT 1 FROM daily_promotion_mapping GROUP BY stock_id HAVING count(*)<>1)
        OR EXISTS (SELECT 1 FROM daily_promotion_mapping GROUP BY symbol,series HAVING count(*)<>1)
        OR EXISTS (SELECT 1 FROM daily_promotion_mapping WHERE identity_reference IS NULL OR length(btrim(identity_reference))=0) THEN
        RAISE EXCEPTION 'Ambiguous or missing mapping evidence';
    END IF;
    IF EXISTS (SELECT 1 FROM daily_promotion_mapping m JOIN daily_candle_confirmations c ON c.stock_id=m.stock_id AND c.session_date=b.session_date) THEN
        RAISE EXCEPTION 'Session already confirmed; explicit reconciliation required';
    END IF;
    -- Canonical daily timestamp is midnight IST. Any other same-day timestamp or price/volume mismatch blocks the whole batch.
    IF EXISTS (
        SELECT 1 FROM daily_feed_rows r JOIN daily_promotion_mapping m USING(symbol,series,isin)
        JOIN candles c ON c.stock_id=m.stock_id AND c.candle_interval='ONE_DAY'
            AND c.candle_time >= (b.session_date::timestamp AT TIME ZONE 'Asia/Kolkata')
            AND c.candle_time < ((b.session_date+1)::timestamp AT TIME ZONE 'Asia/Kolkata')
        WHERE r.batch_id=b.id AND (c.candle_time <> (b.session_date::timestamp AT TIME ZONE 'Asia/Kolkata')
            OR (c.open_price,c.high_price,c.low_price,c.close_price,c.volume) IS DISTINCT FROM
               (r.open_price,r.high_price,r.low_price,r.close_price,r.volume))
    ) THEN RAISE EXCEPTION 'Existing candle differs; explicit reconciliation required'; END IF;
    INSERT INTO candles(stock_id,candle_interval,candle_time,open_price,high_price,low_price,close_price,volume)
    SELECT m.stock_id,'ONE_DAY',b.session_date::timestamp AT TIME ZONE 'Asia/Kolkata',
        r.open_price,r.high_price,r.low_price,r.close_price,r.volume
    FROM daily_feed_rows r JOIN daily_promotion_mapping m USING(symbol,series,isin)
    WHERE r.batch_id=b.id AND NOT EXISTS (SELECT 1 FROM candles c WHERE c.stock_id=m.stock_id
        AND c.candle_interval='ONE_DAY' AND c.candle_time=(b.session_date::timestamp AT TIME ZONE 'Asia/Kolkata'));
    GET DIAGNOSTICS inserted = ROW_COUNT;
    matched := b.row_count - inserted;
    INSERT INTO daily_feed_promotions(batch_id,finality_reference,reviewer_reference,inserted_count,matched_count)
    SELECT b.id,finality_reference,reviewer_reference,inserted,matched FROM daily_promotion_manifest;
    INSERT INTO daily_candle_confirmations(candle_id,batch_id,stock_id,exchange,session_date,symbol,series,isin,provider_token,identity_reference)
    SELECT c.id,b.id,m.stock_id,b.exchange,b.session_date,r.symbol,r.series,r.isin,m.provider_token,m.identity_reference
    FROM daily_feed_rows r JOIN daily_promotion_mapping m USING(symbol,series,isin)
    JOIN candles c ON c.stock_id=m.stock_id AND c.candle_interval='ONE_DAY'
        AND c.candle_time=(b.session_date::timestamp AT TIME ZONE 'Asia/Kolkata')
    WHERE r.batch_id=b.id;
    IF (SELECT count(*) FROM daily_candle_confirmations WHERE batch_id=b.id) <> b.row_count THEN
        RAISE EXCEPTION 'Confirmation count mismatch';
    END IF;
END $$;
