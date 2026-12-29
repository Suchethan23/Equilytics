# Phase 19B.1 — safe market-wide ingestion foundation

Baseline: owner archive v0.3.1, commit 7dac5328828646e76bdd218b6e009f89c68cf9ce. Owner logs confirm 249 backend tests, 7 frontend tests, V6 PostgreSQL integration and production bundle; main DB 2,879 stocks, 3,717 candles, 16 reviews (15 stock IDs), 5 jobs, 1 accepted master run and 1 UNCHANGED refresh attempt. No new live provider calls performed for this update.

## Scope and decisions

- Manual `POST /api/instruments/import` retains its response shape but is bootstrap-only: if NSE stocks exist, matching active unique identities are skipped; all other entries are counted as failed. No token overwrite, new local additions or review clearing. Audited remote refresh still discovers unambiguous additions. Local scheduled snapshots cannot supersede accepted remote evidence. Shared NSE EQ identity validation, 64 MiB file cap, minimum 1,000 eligible entries and rejection of trailing JSON for local reader. This is a deliberate security restriction. `PATCH /api/stocks/{id}/token` accepts unchanged token only; changed token returns 409. Direct stock creation rejects an already assigned token; duplicate token eligibility checks provide defense in depth, not a distributed uniqueness guarantee. No automatic reconciliation or deletion.
- V7 adds `daily_feed_batches`, `daily_feed_rows` and a non-unique exchange/token index. Existing candles, indicators, job semantics, V1–V6 and dependency manifests are unchanged. Staging is quarantined: no canonical writes, no provider calls, no scheduled bulk ingestion, no signal generation. A normalized CSV is not an official exchange format adapter. Candidate matching uses current symbol+ISIN, active stock, no latest review and no duplicate provider token; it does not establish historical identity or authorization. Missing ISIN is not guessed.
- `GET /api/market-data/daily-coverage` (engine enabled, local only) shows eligible stocks with any daily history and actual target-session candle presence, distinct from completed jobs. Null target counts mean no recent known session. Target can be from an incomplete calendar; presence does not establish finality. UI displays up to ten staged batches and candidate counts. No raw staged prices exposed by API.
- Startup script checks port 8080 before launching Maven. No new startup mode; daily scheduling remains off. Existing calendar import remains the supported operator-verified mechanism. No official calendar downloader yet.

## Install and verify

1. Stop both apps, review Git status and back up main DB. Extract update ZIP at project root. Do not overwrite encrypted credentials or local data. No npm install required if dependencies intact.
2. Set Java 21 and EQ_PG_TEST_URL/USER/PASSWORD for dedicated `equilytics_test` as in PHASE_19.md. Run `powershell -NoProfile -File .\scripts\check-baseline.ps1`. Expected 255 backend tests (249 previous + 4 importer + 1 controller + 1 PostgreSQL staging), zero skipped with PG configured, 7 frontend tests. Verify both PostgreSQL tests pass; expected count is not a verified result. Clear temporary test credentials.
3. Run `powershell -NoProfile -File .\scripts\start-backend.ps1 -Mode ReadOnly`. Verify V7 applied and 12 tables; stocks/candles/reviews/jobs preserved. New staging tables empty. Stop and start `-Mode History` (no remote master refresh) for coverage API test. Start frontend with existing script. Check `/api/market-data/daily-coverage` and Data Management. No staged batches expected. Do not use manual import to resolve identities. Test security changes in isolated automated tests, not by modifying live stock records.
4. Keep market-wide scheduling off. Commit only after reviewing results. Do not edit applied migrations or delete staging tables to roll back. Stop application and use forward fixes; restoring backup requires owner approval and may lose later data.

## Operator-only staging workflow (optional; do not run with unlicensed data)

Prerequisites: documented permission for intended storage/use, authorized file obtained through permitted channel, independently verified official trading session and closing time (see PHASE_19.md calendar import), confirmed provider file publication/finality semantics, and a normalized CSV produced by a reviewed transformation. The app cannot verify license, file provenance or completeness from a reference string. No live download or automatic normalization is supplied. Do not insert guessed calendar dates. The two Phase 18 test sessions alone do not qualify as V6 evidence.

CSV columns, in this exact order (header only; no fabricated live rows):

```text
session_date,symbol,series,isin,open_price,high_price,low_price,close_price,volume
```

One NSE session, EQ series only, raw unadjusted prices, decimal precision up to 8 places, integer volume, max 10,000 rows. Check file size (recommended max 10 MiB) and hash the exact normalized file with `Get-FileHash -Algorithm SHA256 -LiteralPath ...`; record lowercase SHA-256. The hash is operator supplied, not independently computed by PostgreSQL. Do not place licensed data in Git. The script rejects duplicate hashes for the same session; different hashes can coexist as separate evidence, never silently replace earlier batches. A partial file can be staged; it is not certified complete.

In psql connected to the intended database, enter the following with actual verified values, not placeholders. `ON_ERROR_STOP` prevents a script from continuing after errors. Run in a single session; use ROLLBACK on error.

```sql
\set ON_ERROR_STOP on
BEGIN;
CREATE TEMP TABLE daily_feed_manifest (
    exchange text NOT NULL, session_date date NOT NULL,
    file_sha256 text NOT NULL, source_reference text NOT NULL,
    authorization_reference text NOT NULL
) ON COMMIT DROP;
CREATE TEMP TABLE daily_feed_import (
    session_date date NOT NULL, symbol text NOT NULL, series text NOT NULL,
    isin text NOT NULL, open_price numeric NOT NULL, high_price numeric NOT NULL,
    low_price numeric NOT NULL, close_price numeric NOT NULL, volume bigint NOT NULL
) ON COMMIT DROP;
-- Replace all placeholders with verified non-secret references before execution.
INSERT INTO daily_feed_manifest VALUES ('NSE','<verified YYYY-MM-DD>',
    '<lowercase SHA-256>','<source reference>','<authorization reference>');
\copy daily_feed_import FROM 'C:/path/authorized-normalized.csv' WITH (FORMAT csv, HEADER MATCH)
\i 'C:/Users/skarra/IdeaProjects/equilytics/scripts/stage-daily-feed.sql'
SELECT id,exchange,session_date,row_count FROM daily_feed_batches ORDER BY id DESC LIMIT 5;
-- Only commit if all validation and operator checks succeed.
COMMIT;
```

The staging script checks a fresh matching calendar record, one-hour post-close boundary, manifest cardinality, row count, date consistency and duplicate hash. DB constraints reject malformed identity fields, duplicate symbols/ISINs, invalid OHLC, negative volume and excessive precision. Transaction rolls back the whole batch on error. The local DB operator is trusted; direct SQL can bypass script checks, and no admin authorization workflow exists yet. No raw price promotion path exists. Never manually copy staged rows into `candles`.

## Next gates (not implemented)

Official calendar source/format and amendments, licensed bulk source and sample file, verified ISIN and listing history (including symbol/token validity and corporate actions), provider-specific instrument types, canonical candle provenance/finality and precedence, authorized reconciliation workflow, ingestion/promotion with missed-session recovery and scheduler, capacity/retention/redistribution, public auth and production deployment. Do not raise the historical cap to bypass the bulk feed need. See PHASE_19B_VERIFICATION.md.
