# Market Data Engine — first implementation slice

## Safe rollout

This is an additive, local-only implementation. No stock/candle rows are deleted, and V1–V3 remain unchanged. V4 adds queue, calendar, snapshot audit and request-budget tables. Back up PostgreSQL before applying migrations. Keep existing `.git`, `data/`, credentials and lockfile. Do not use Flyway clean or modify previously applied migrations. Stop both servers, apply source overlay, review Git diff, then run the baseline script. Start with `ANGEL_ENABLED=false` and `MARKET_ENGINE_ENABLED=false`; verify old charts and endpoints and V4 in `flyway_schema_history`. To disable automation, stop and restart with `MARKET_ENGINE_ENABLED=false`; pending jobs remain durable. A code rollback to the old release may require Flyway configuration/version compatibility review because V4 is already applied; prefer forward fixes, never delete migration history or tables casually.

## Opt-in pilot (same PowerShell terminal as credentials)

```powershell
$env:ANGEL_ENABLED = 'true'
$env:MARKET_ENGINE_ENABLED = 'true'
$env:MARKET_DAILY_ENABLED = 'false'
$env:MARKET_MASTER_ENABLED = 'false'
$env:MARKET_HISTORY_REQUEST_BUDGET = '100'
.\mvnw.cmd spring-boot:run
```

The 100 cap is a conservative local safety cap, NOT a verified provider allowance. Confirm your account's current terms/limits first; lower it if required. It counts historical provider attempts (including manual sync/backfill and provider retries while engine enabled), resets at midnight IST and persists across restart. Quote/login traffic is separate and not covered by this cap. Existing 1.5-second historical request spacing remains. No orders are placed. Keep one application instance; distributed coordination is not certified.

Open a stock without stored candles. The frontend sends one bounded POST per stock/interval mount after a successful empty analysis response; database uniqueness deduplicates requests. Daily history requests cover up to 730 calendar days, intraday 14. A single worker prioritizes on-demand history, retries up to three attempts, defers on budget exhaustion, and pauses background work after auth failure. GET analysis stays read-only. Job success means fetched rows were saved, not that every expected candle exists. NO_DATA is terminal for that day's history request. A manual sync/backfill remains available. Open Data management to see job status, counts, daily target coverage and budget. A terminal job refreshes the selected chart; existing nonempty charts do not auto-fetch on navigation.

```powershell
Invoke-RestMethod http://127.0.0.1:8080/api/market-data/status
$stock = Invoke-RestMethod 'http://127.0.0.1:8080/api/stocks/search?symbol=TCS&exchange=NSE'
$job = Invoke-RestMethod -Method Post "http://127.0.0.1:8080/api/market-data/history/$($stock.id)?interval=ONE_DAY"
Invoke-RestMethod "http://127.0.0.1:8080/api/market-data/jobs/$($job.id)"
```

Repeat the POST while active: same job ID. Restart while a job is pending: worker resumes. Do not deliberately kill a production DB process. No provider credentials in screenshots/logs.

## Daily market-wide updates (second gate)

Requires a verified exchange session calendar and a provider quota/licensing review. The scheduler uses the latest recorded session whose close is at least one hour in the past and at most seven days old. No weekday assumptions; holidays/special sessions must come from authoritative calendar evidence. Load only verified dates. Example CSV header: `exchange,session_date,closes_at`; each row is an actual trading session, close as ISO timestamp with offset. Use SQL Shell connected to the development database; replace the CSV path with your own verified file:

```sql
BEGIN;
CREATE TEMP TABLE session_import (LIKE exchange_sessions INCLUDING ALL) ON COMMIT DROP;
\copy session_import(exchange,session_date,closes_at) FROM 'C:/path/verified-sessions.csv' WITH (FORMAT csv, HEADER true)
-- Inspect rows and dates before commit; abort if incorrect.
SELECT * FROM session_import ORDER BY session_date;
INSERT INTO exchange_sessions SELECT * FROM session_import
WHERE exchange='NSE' AND (closes_at AT TIME ZONE 'Asia/Kolkata')::date=session_date
ON CONFLICT(exchange,session_date) DO UPDATE SET closes_at=EXCLUDED.closes_at;
COMMIT;
```

Do not invent calendar dates. Use ROLLBACK instead of COMMIT if review fails. After confirming the pilot, set `MARKET_DAILY_ENABLED=true` and set `MARKET_HISTORY_REQUEST_BUDGET` to an approved value sufficient for the active universe, chunks, retries and on-demand calls. The scheduler refuses to enqueue the market-wide daily run if the local cap is smaller than the eligible instrument count (minimum one request per stock). Even a sufficient local cap is not proof of provider capacity. At 2,835 listings, one request each plus 2-second worker delay and 1.5-second spacing takes substantial time. If limits are insufficient, keep daily automation disabled and implement an authorized bulk EOD feed. The engine uses latest stored daily candle (bounded 730-day catch-up), verifies the provider actually returned the target session, and upserts via existing repository. It supersedes older pending daily jobs when a newer confirmed session is available. Missing target candles retry; no-trade/suspension classification and full gap reconciliation are pending. A completed job is not a verified complete historical series. Do not treat coverage counts as data quality certification.

## Instrument lifecycle pilot

`MARKET_MASTER_ENABLED=true` (with engine and SmartAPI enabled) polls the configured local `SCRIP_MASTER_PATH` hourly. It validates a bounded snapshot, rejects duplicate or malformed NSE EQ identities and low coverage, hashes snapshots, imports only new unambiguous tickers, and records outcomes in `instrument_master_runs`. It never deletes, deactivates, reactivates or automatically changes tokens for existing instruments. Ambiguous token/symbol changes require review; counts are recorded as failed/needs review. The existing manual import behavior is unchanged. Supply the latest authorized snapshot atomically (replace the file only after complete download). Automatic remote download, source provenance verification, official lifecycle event matching, ISIN/alias mapping and BSE import are not implemented yet. BSE automation is intentionally rejected until verified. Newly added eligible NSE listings are included in the next daily scheduling pass or on-demand history.

## Tests

Run the baseline suite locally. Optional PostgreSQL queue/budget integration test: create a separate local `equilytics_test` database owned by a dedicated test role. Set `EQ_PG_TEST_URL=jdbc:postgresql://localhost:5432/equilytics_test`, `EQ_PG_TEST_USER`, and `EQ_PG_TEST_PASSWORD` in the process environment. Run `./mvnw.cmd -Dtest=PostgresJobStoreTest test`. The test creates a random isolated schema, applies V1–V4, checks dedup/recovery and budget, then drops only that test schema. It skips without explicit test URL. Never use your main DB credentials or database for this test. Additional unit tests cover daily target verification, snapshot validation, local origin guard, upstream error redaction and login cooldown.

## Known limits and release blockers

No Spring Security user accounts yet. Local guard is defense-in-depth, not authentication. Do not expose backend or Vite via public proxy, LAN, tunnel or container port. Single worker advisory lock uses a borrowed connection, not a long-running DB transaction; manual sync/backfill serialized in the same service instance. Distributed fencing, multi-instance provider throttling, per-user quotas, quote throttling, job retention, full calendar-aware indicator completion, corporate actions, bulk source, remote master acquisition, alerting, CI and production auth remain required. Existing indicator calculations and API payloads intentionally unchanged. Existing manual sync can still request long ranges; production admin authorization and bounded concurrency remain release gates. Provider availability/terms and redistribution rights unverified.

## Phase 18 extension

The earlier sections describe the V4 baseline. For current installation, V5, freshness/ensure routes, remote snapshot, identity guard, calendar validation and expanded PostgreSQL tests, follow `PHASE_18.md`. Manual provider requests now reject latest-snapshot flagged instruments. Existing successful payloads and stored reads are unchanged. Do not enable market-wide scheduling before gates pass.

Phase 19B.1: actual stored daily candle coverage is distinct from job completion. Quarantined normalized feed batches can be staged only by operator after source/rights/calendar review; no automatic acquisition or promotion. See PHASE_19B.md.

Phase 19B.2: V8 allows offline operator-reviewed insert-only or exact-match daily promotion, with per-row identity evidence and receipt. Existing conflicting values abort the entire promotion; confirmed writes conflict rather than overwrite. Matching confirmation counts as refresh evidence, new DAILY jobs skip confirmed targets; existing budget/calendar gates remain. No automatic promotion or provider acquisition. See PHASE_19B2.md.

v0.4.0 candidate adds file-driven preparation and atomic operator-approved staging/promotion; no change to runtime worker or budget. Read-only gap report uses current eligibility and fresh calendar evidence. Unattended acquisition/recovery remains pending.

See V0_4_0.md for read-only reference plan, reviewed calendar import, V9 metadata enrichment and V7/V8 authorized file ingestion. Market-wide scheduling stays disabled; gap report is not automatic recovery.
