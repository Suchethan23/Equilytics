-- Read-only snapshot for offline candidate planning; never proof of historical identity.
\set ON_ERROR_STOP on
BEGIN READ ONLY;
SET LOCAL statement_timeout='30s';
\copy (SELECT s.id AS stock_id,s.symbol,s.exchange,s.isin AS current_isin,s.symbol_token AS current_token,s.active,EXISTS (SELECT 1 FROM instrument_master_reviews r WHERE r.stock_id=s.id AND r.run_id=(SELECT id FROM instrument_master_runs WHERE exchange=s.exchange ORDER BY id DESC LIMIT 1)) AS review_required,EXISTS (SELECT 1 FROM stocks t WHERE t.exchange=s.exchange AND t.id<>s.id AND t.symbol_token=s.symbol_token) AS duplicate_token,s.company_name FROM stocks s WHERE s.exchange='NSE' ORDER BY s.symbol) TO 'db-candidates.csv' WITH (FORMAT csv, HEADER true)
ROLLBACK;
