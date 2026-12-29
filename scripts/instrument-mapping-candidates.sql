-- Read-only report. Current metadata is NOT verified historical listing evidence.
-- Do not copy this directly into a reviewed mapping or infer ISIN from a token.
BEGIN READ ONLY;
SELECT s.id AS stock_id,s.symbol,s.exchange,s.isin AS current_isin,s.symbol_token AS current_token,
    s.active, EXISTS (SELECT 1 FROM instrument_master_reviews r WHERE r.stock_id=s.id
       AND r.run_id=(SELECT id FROM instrument_master_runs WHERE exchange=s.exchange ORDER BY id DESC LIMIT 1)) AS review_required,
    EXISTS (SELECT 1 FROM stocks t WHERE t.exchange=s.exchange AND t.id<>s.id AND t.symbol_token=s.symbol_token) AS duplicate_token
FROM stocks s WHERE s.exchange='NSE' ORDER BY s.symbol;
ROLLBACK;
