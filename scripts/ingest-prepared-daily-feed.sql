-- Run with psql -X, working directory = freshly prepared batch directory.
-- Trusted local operator, applications stopped, verified backup and evidence required.
-- Default is a transactional dry run; -v apply=true explicitly commits.
\set ON_ERROR_STOP on
\if :{?apply}
\else
  \set apply false
\endif
BEGIN ISOLATION LEVEL READ COMMITTED;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '120s';
CREATE TEMP TABLE daily_feed_manifest (
    exchange text NOT NULL, session_date date NOT NULL, file_sha256 text NOT NULL,
    source_reference text NOT NULL, authorization_reference text NOT NULL
) ON COMMIT DROP;
CREATE TEMP TABLE daily_feed_import (
    session_date date NOT NULL, symbol text NOT NULL, series text NOT NULL,
    isin text NOT NULL, open_price numeric NOT NULL, high_price numeric NOT NULL,
    low_price numeric NOT NULL, close_price numeric NOT NULL, volume bigint NOT NULL
) ON COMMIT DROP;
CREATE TEMP TABLE daily_promotion_mapping (
    stock_id bigint NOT NULL, symbol text NOT NULL, series text NOT NULL,
    isin text NOT NULL, provider_token text NOT NULL, identity_reference text NOT NULL,
    PRIMARY KEY(symbol,series), UNIQUE(stock_id)
) ON COMMIT DROP;
CREATE TEMP TABLE daily_promotion_approval (
    finality_reference text NOT NULL, reviewer_reference text NOT NULL
) ON COMMIT DROP;
CREATE TEMP TABLE daily_promotion_manifest (
    batch_id bigint NOT NULL, finality_reference text NOT NULL, reviewer_reference text NOT NULL
) ON COMMIT DROP;
\copy daily_feed_manifest FROM 'manifest.csv' WITH (FORMAT csv, HEADER MATCH)
\copy daily_feed_import FROM 'normalized.csv' WITH (FORMAT csv, HEADER MATCH)
\copy daily_promotion_mapping FROM 'mapping.csv' WITH (FORMAT csv, HEADER MATCH)
\copy daily_promotion_approval FROM 'approval.csv' WITH (FORMAT csv, HEADER MATCH)
-- Reuse existing V7/V8 validation; do not bypass canonical write protection.
\ir stage-daily-feed.sql
INSERT INTO daily_promotion_manifest
SELECT b.id,a.finality_reference,a.reviewer_reference
FROM daily_feed_batches b JOIN daily_feed_manifest m USING(exchange,session_date,file_sha256)
CROSS JOIN daily_promotion_approval a;
\ir promote-verified-daily-feed.sql
SELECT p.batch_id,b.session_date,b.row_count,p.inserted_count,p.matched_count,
       (SELECT count(*) FROM daily_candle_confirmations c WHERE c.batch_id=p.batch_id) AS confirmations
FROM daily_feed_promotions p JOIN daily_feed_batches b ON b.id=p.batch_id
JOIN daily_promotion_manifest m ON m.batch_id=p.batch_id;
\if :apply
  COMMIT;
  \echo Approved batch committed.
\else
  ROLLBACK;
  \echo Dry run rolled back. Sequence numbers may have advanced.
\endif
