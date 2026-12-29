-- Read-only local operator report. Current eligibility is not proof of historical listing membership.
-- Only fresh, explicitly verified, completed sessions. No requests or mutations.
BEGIN READ ONLY;
SET LOCAL statement_timeout='30s';
WITH sessions AS (
    SELECT d.exchange,d.session_date FROM exchange_calendar_days d
    JOIN exchange_sessions s USING(exchange,session_date)
    WHERE d.exchange='NSE' AND d.trading_day AND d.closes_at=s.closes_at
      AND d.verified_at BETWEEN now()-interval '30 days' AND now()
      AND s.closes_at <= now()-interval '1 hour'
      AND d.session_date >= (now() AT TIME ZONE 'Asia/Kolkata')::date-30
), eligible AS (
    SELECT s.id,s.exchange FROM stocks s WHERE s.exchange='NSE' AND s.active
    AND s.symbol_token IS NOT NULL AND btrim(s.symbol_token)<>''
    AND NOT EXISTS (SELECT 1 FROM stocks t WHERE t.exchange=s.exchange AND t.id<>s.id AND t.symbol_token=s.symbol_token)
    AND NOT EXISTS (SELECT 1 FROM instrument_master_reviews r WHERE r.stock_id=s.id AND r.run_id=(SELECT id FROM instrument_master_runs WHERE exchange=s.exchange ORDER BY id DESC LIMIT 1))
)
SELECT d.session_date,count(e.id) AS currently_eligible,
    count(e.id) FILTER (WHERE EXISTS (SELECT 1 FROM candles c WHERE c.stock_id=e.id AND c.candle_interval='ONE_DAY'
      AND c.candle_time >= (d.session_date::timestamp AT TIME ZONE 'Asia/Kolkata')
      AND c.candle_time < ((d.session_date+1)::timestamp AT TIME ZONE 'Asia/Kolkata'))) AS stored,
    count(e.id) FILTER (WHERE EXISTS (SELECT 1 FROM daily_candle_confirmations f WHERE f.stock_id=e.id AND f.session_date=d.session_date)) AS confirmed
FROM sessions d LEFT JOIN eligible e USING(exchange)
GROUP BY d.session_date ORDER BY d.session_date DESC;
ROLLBACK;
