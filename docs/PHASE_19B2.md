# Phase 19B.2 — operator-reviewed daily promotion and finality evidence

Baseline: owner archive v0.3.2, commit 1415beda9228a8c81b55ac82af4279af88d6858b. Owner logs: 255 backend tests (two PostgreSQL integration tests), 7 frontend tests, production build passed; V7 main database has 2,879 stocks, 3,717 candles, 16 review records, 5 jobs, no staged rows or batches. Coverage: 2,864 eligible, 4 target candles for 2026-12-28. These are prior verified results, not new V8 test results.

## Scope and safety decisions

- Add V8 `daily_feed_promotions` (one receipt per batch) and `daily_candle_confirmations` (one confirmed candle per stock and IST session). Provenance includes batch, staged symbol/series/ISIN, current provider token, explicit identity evidence, operator and finality references. No stock IDs, ISINs, tokens or prior candles are rewritten by migration. Existing data remains unconfirmed. No new dependencies or frameworks.
- `scripts/promote-verified-daily-feed.sql` is an offline trusted DB operator workflow, not an API or scheduler. Require explicit independently reviewed historical listing identity for every row, even when current stock ISIN is populated. A missing current ISIN is allowed only with explicit evidence; the stock is not enriched automatically. Reject active review, duplicate token/ISIN, mismatched current identity, missing mapping, repeated batch or already confirmed session, stale/missing calendar evidence, and any existing same-session candle with different timestamp, OHLC or volume. No automatic correction or remapping. All-or-nothing transaction, bounded lock wait, applications stopped. Partial batches are allowed but never described as complete market coverage.
- Use midnight Asia/Kolkata as the existing daily candle key. Insert missing candles, or attach confirmation to an exactly identical existing candle. Any difference aborts the entire transaction. This deliberately does not yet resolve provisional-versus-final price differences; a reviewed correction workflow is needed before full automation.
- A V8 database trigger prevents conflicting writes/deletion of confirmed daily candles and alternate daily timestamps for the same confirmed session. Identical existing JDBC upserts remain allowed. Ordinary unconfirmed writes remain unchanged. SQLSTATE EQ001 is mapped to a sanitized HTTP 409 for direct sync/backfill and terminal job error `CONFIRMED_CANDLE_CONFLICT` for background work. A conflicting row rolls back its entire JDBC save transaction. Existing provider fetch count is not an insert count. No silent suppression of corrections. No distributed deployment or privileged DB tamper-resistance claim.
- `GET /api/market-data/daily-finality` adds read-only confirmation counts for the latest known target and up to ten receipts. It does not expose evidence strings or prices. Existing API payloads remain unchanged. The existing freshness classifier recognizes matching recorded confirmation as refresh evidence; it still uses its existing state names and does not certify provider finality. New scheduled DAILY jobs skip already confirmed targets; existing budget and calendar gates remain unchanged. No new scheduler is enabled. Existing chart/indicator calculations still use their established candle semantics, not a confirmed-only filter.
- No actual licensed source, source-specific parser, official calendar downloader, automated acquisition/promotion, missed-session recovery, corporate-action adjustment, historical alias mapping or identity reconciliation is implemented. Evidence references are operator attestations, not independent proof. Public deployment remains blocked. No fabricated data in the main DB.

## Install and verify

1. Stop both apps. Review Git status, back up main DB. Extract the update ZIP at the repository root. Do not replace local secrets, data, dependencies or Git history.
2. Configure Java 21 and the isolated `equilytics_test` database as in PHASE_19.md; run `powershell -NoProfile -File .\scripts\check-baseline.ps1`. Expected 258 backend tests (255 + two SQLState tests + one PostgreSQL promotion test), zero failures/errors/skips, three PostgreSQL integration tests and seven frontend tests. Verify JAR and frontend production build. These are expected counts, not results. Clear temporary test credentials. No live provider calls during tests.
3. Only after tests pass, start `powershell -NoProfile -File .\scripts\start-backend.ps1 -Mode ReadOnly`. Verify V8, 14 tables, unchanged stock/candle/review/job counts, empty promotion and confirmation tables. Stop backend and restart in History mode; start frontend with existing script. Verify `/api/market-data/daily-finality` and Data Management. For a known target, confirmed count should be zero until an approved promotion; null if no recent target. Existing coverage and charts remain functional.
4. Do not stage or promote real data until rights, source and identity evidence are verified and the new PostgreSQL tests pass. Do not enable daily market-wide scheduling. Keep V1–V7 unchanged; never edit V8 after applying. If a problem occurs, stop the application and use a forward fix or an owner-approved verified backup restore; do not delete evidence or disable the trigger to bypass a conflict.

## Operator-only promotion (future authorized use, not part of main DB smoke test)

Prerequisites: local trusted operator, both applications stopped, verified backup, licensed raw unadjusted EQ daily data, approved provider finality and publication semantics, correct session evidence imported using the existing calendar script, verified file hash and staging manifest, independently verified historical listing identity for every staged row. The prior two test sessions alone are not verified V6 evidence. No guessed ISIN, ticker aliases or token history. The existing `stage-daily-feed.sql` and normalized CSV contract in PHASE_19B.md remain the staging mechanism. Source-specific normalization and licensing must be reviewed before use.

Review staged metadata and candidate identities (candidate matches are not evidence):

```sql
SELECT id, exchange, session_date, row_count, source_reference, authorization_reference
FROM daily_feed_batches ORDER BY id DESC LIMIT 10;
-- Replace <batch_id> with an actual staged batch ID.
SELECT r.symbol, r.series, r.isin, s.id AS candidate_stock_id, s.symbol_token, s.isin AS current_isin
FROM daily_feed_rows r JOIN daily_feed_batches b ON b.id=r.batch_id
LEFT JOIN stocks s ON s.exchange=b.exchange AND s.symbol=r.symbol
WHERE r.batch_id=<batch_id> ORDER BY r.symbol;
```

Prepare a reviewed CSV outside Git with exact header:

```text
stock_id,symbol,series,isin,provider_token,identity_reference
```

Every identity reference must establish the listing on the batch session date and its relationship to the stable local stock ID, not merely repeat a current symbol. No secrets or licensed data in Git. The reviewer and finality references must be non-secret and independently verified. The operator must also confirm source and authorization references and file hash recorded during staging; the app cannot prove those assertions.

In one psql session connected to the intended database (replace placeholders with verified values; do not execute examples as-is):

```sql
\set ON_ERROR_STOP on
BEGIN ISOLATION LEVEL READ COMMITTED;
CREATE TEMP TABLE daily_promotion_manifest (
    batch_id bigint NOT NULL, finality_reference text NOT NULL, reviewer_reference text NOT NULL
) ON COMMIT DROP;
CREATE TEMP TABLE daily_promotion_mapping (
    stock_id bigint NOT NULL, symbol text NOT NULL, series text NOT NULL,
    isin text NOT NULL, provider_token text NOT NULL, identity_reference text NOT NULL,
    PRIMARY KEY(symbol,series), UNIQUE(stock_id)
) ON COMMIT DROP;
INSERT INTO daily_promotion_manifest VALUES (<batch_id>,'<verified finality reference>','<reviewer reference>');
\copy daily_promotion_mapping FROM 'C:/path/reviewed-mappings.csv' WITH (FORMAT csv, HEADER MATCH)
\i 'C:/Users/skarra/IdeaProjects/equilytics/scripts/promote-verified-daily-feed.sql'
SELECT p.batch_id,p.inserted_count,p.matched_count,count(f.candle_id) AS confirmations
FROM daily_feed_promotions p JOIN daily_candle_confirmations f ON f.batch_id=p.batch_id
JOIN daily_promotion_manifest m ON m.batch_id=p.batch_id
GROUP BY p.batch_id,p.inserted_count,p.matched_count;
-- Review before committing. If anything fails or differs, ROLLBACK instead.
COMMIT;
```

Retry after an uncertain commit by inspecting the receipt; repeating a promoted batch is rejected without additional writes. Do not edit existing confirmed data or manually copy staged prices to candles. This workflow intentionally has no correction/override path. The operator role can bypass database safeguards; production least-privilege separation and audited corrections remain prerequisites.

## Next gates

Obtain a permitted bulk source and sanitized representative file/schema plus storage/use/redistribution and finality terms. Obtain authoritative exchange calendar evidence including amendments. Implement bounded provider-specific parsing and acquisition, verified historical identity/ISIN enrichment and instrument classification, audited correction policy, confirmed-only analytics/signals as separately reviewed, missed-session recovery and scheduler. Keep targeted SmartAPI history and existing budget. No automatic market-wide rollout or public exposure before these gates.
