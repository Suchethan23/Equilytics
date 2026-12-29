# Phase 18 — freshness and instrument lifecycle pilot

Baseline: user-supplied Git archive v0.2.0, commit 47c851d (reported by owner). Existing architecture, dependencies, indicator algorithms, successful API payloads, V1–V4 and stock/candle schema retained. V5 adds review evidence and source provenance. No production certification.

## Safe installation

1. Stop both servers. Review `git status`; preserve the v0.2.0 checkpoint and back up PostgreSQL. Extract the update ZIP into the existing repository, not a new nested folder. Do not replace `.git`, local `data`, secrets or dependencies. No dependency upgrades in this slice.
2. Run `powershell -NoProfile -File .\scripts\check-baseline.ps1`. Run the separate PostgreSQL test below. Review results before enabling any external calls.
3. Start with `ANGEL_ENABLED=false`, `MARKET_ENGINE_ENABLED=false`, `MARKET_DAILY_ENABLED=false`, `MARKET_MASTER_ENABLED=false`, `MARKET_MASTER_REMOTE_ENABLED=false`. Confirm V5 in Flyway, eight tables, existing counts and charts. V5 is additive; do not edit migration history. Disable automation for recovery; use forward fixes after migration, or restore a verified backup if an approved rollback requires it.
4. Start the frontend (`cd frontend; npm run dev`). Keep both servers loopback-only. Do not expose publicly. Re-enable Angel and engine only after regression/PG tests pass and credentials are configured locally. Keep daily/master/remote disabled for the first pilot.

## Isolated PostgreSQL integration test (required)

In SQL Shell connected as the local PostgreSQL administrator to database `postgres`, create a dedicated role and database if they do not already exist. Do not reuse production credentials or change an existing database without checking ownership.

```sql
CREATE ROLE equilytics_test_user LOGIN;
\password equilytics_test_user
CREATE DATABASE equilytics_test OWNER equilytics_test_user;
```

From project root, same PowerShell session as Java 21:

```powershell
$env:EQ_PG_TEST_URL = 'jdbc:postgresql://localhost:5432/equilytics_test'
$env:EQ_PG_TEST_USER = 'equilytics_test_user'
$pw = Read-Host 'Test database password' -AsSecureString
$env:EQ_PG_TEST_PASSWORD = [System.Net.NetworkCredential]::new('', $pw).Password
$env:ANGEL_ENABLED = 'false'
$env:MARKET_ENGINE_ENABLED = 'false'
try {
    .\mvnw.cmd -Dtest=PostgresJobStoreTest test
    if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL test failed' }
} finally {
    Remove-Item Env:EQ_PG_TEST_PASSWORD,Env:EQ_PG_TEST_URL,Env:EQ_PG_TEST_USER -ErrorAction SilentlyContinue
}
```

Expected: one test executed, zero failures/errors/skips. Test creates a random schema in `equilytics_test`, migrates V1–V5, races eight enqueues/claims/budget reservations, simulates recovery and stale attempt completion, checks budget deferral, JDBC upsert, verified calendar freshness, ensure dedup and identity blocking, then drops only that schema. It does not contact Angel One or kill a real worker. Actual process-crash recovery, multi-instance fencing and runtime Spring/JPA snapshot transaction verification remain separate gates.

## Verified calendar import

No inferred weekday calendar. Obtain authoritative NSE session dates and close times, including holidays and special sessions. Record source/date of verification in your operational records. CSV must have header `exchange,session_date,closes_at`; timestamps include offset, e.g. `+05:30`. Do not populate fictitious dates. Run in SQL Shell connected to the development `equilytics` database. Replace the paths with actual local paths (forward slashes in psql). Stop backend during import.

```sql
BEGIN;
CREATE TEMP TABLE session_import (LIKE exchange_sessions INCLUDING ALL) ON COMMIT DROP;
\copy session_import(exchange,session_date,closes_at) FROM 'C:/path/verified-sessions.csv' WITH (FORMAT csv, HEADER true)
SELECT * FROM session_import ORDER BY exchange,session_date;
\i 'C:/Users/skarra/IdeaProjects/equilytics/scripts/validate-exchange-sessions.sql'
-- Review output before committing; use ROLLBACK on any error or uncertainty.
COMMIT;
```

The helper rejects empty imports, unknown exchange codes, inconsistent IST close dates and conflicting existing closes; duplicate input rows fail the staging primary key. No automatic calendar source yet. Calendar target = latest recorded close at least one hour old, within seven days. A stale or incomplete calendar cannot establish that all intervening sessions are present. BSE calendar storage is supported; BSE automated processing is still disabled.

## Freshness pilot

With credentials set securely in the backend process, enable `ANGEL_ENABLED=true`, `MARKET_ENGINE_ENABLED=true`, keep `MARKET_DAILY_ENABLED=false`, `MARKET_MASTER_ENABLED=false`, `MARKET_MASTER_REMOTE_ENABLED=false`, and set `MARKET_HISTORY_REQUEST_BUDGET=100` only if compatible with your account. The local cap is not a verified broker quota.

Open a stock. New `GET /api/market-data/freshness/{stockId}?interval=ONE_DAY` is read-only. The frontend polls it every 60s when enabled and calls bounded `POST /api/market-data/ensure/{stockId}?interval=ONE_DAY` only when required. The response includes `coverage` and a nullable `job`. Old `/history` and manual endpoints remain available for eligible identities.

- NO_DATA: enqueue existing HISTORY job (730 days daily, 14 intraday).
- CALENDAR_UNKNOWN: existing daily data shown; no guessed stale sync.
- STALE: verified daily target missing, including when a newer bar hides that target. Enqueue existing DAILY kind, same identity as scheduler; catch-up bounded to 730 days, including overlap.
- SESSION_UNCONFIRMED: target row exists but no successful qualifying post-close job; enqueue one DAILY confirmation. Manual sync has no durable job evidence, so one confirmation may be redundant. A HISTORY job with range covering target and ending at least one hour after close also counts as evidence.
- SESSION_PRESENT: target present and qualifying refresh recorded. This does NOT certify finality, every expected candle, or numerical correctness.
- LIMITED_HISTORY: same as SESSION_PRESENT but fewer than 100 observed bars; manual backfill available. The count is capped at 100 and is a display threshold, not an indicator-specific warm-up requirement. Automatic deeper backfill deferred until listing age/indicator-specific requirements are known.
- INTRADAY_UNVERIFIED: existing intraday data shown without claiming complete intervals; automatic intraday stale/gap repair deferred until provider no-trade semantics and session boundaries verified.

Existing job polling refreshes charts on completion; a changed latest timestamp also invalidates analysis. Failed/terminal jobs are not blindly re-enqueued for the same target. Data stays visible while jobs run. Job state and freshness are separate. Use a verified newer session or an eligible stale stock to test; do not delete or falsify real candles to manufacture staleness. For example, inspect coverage for RELIANCE (1529) and TCS (1359) using their current IDs. A current target can cause one confirmation request if only manual sync evidence exists.

## Instrument lifecycle pilot

After PG tests, first enable `MARKET_MASTER_ENABLED=true`, `MARKET_MASTER_REMOTE_ENABLED=false` with a validated local snapshot. Verify latest run and review counts on Data management. Existing identical hashes are skipped; a V4 run with the same hash is not reprocessed until a new snapshot arrives. Do not use the old local manual import to override a flagged identity.

Then, after reviewing access/terms, enable `MARKET_MASTER_REMOTE_ENABLED=true` as well. The fixed HTTPS source is the Angel One documented instrument master endpoint: https://margincalculator.angelone.in/OpenAPI_File/files/OpenAPIScripMaster.json (documentation: https://smartapi.angelone.in/docs/ResponseStructure). No arbitrary URLs, redirects, auth headers or credentials. Bounds: 64 MiB wire and decoded content, connect/read timeouts, approximate 90-second read deadline, length and JSON checks, duplicate identity and coverage validation. Gzip supported. Downloaded bytes are processed directly, not written over the manual local snapshot. A successful/unchanged remote download is limited to once per IST date per process; failures retry on the existing hourly poll. A restart can repeat a download. The URL is documented but live format/availability and licensing were not tested. Unexpected segment formats are rejected rather than guessed. Old previously accepted hashes are skipped, not reapplied.

New unambiguous NSE EQ names/tokens are added through the existing importer; history is loaded on demand or by the enabled daily scheduler. Existing IDs, symbols, tokens, status and history are not automatically changed. Review rows record changed token, reused token, inactive instrument present or absent active instrument. Latest accepted run flags block broker sync/backfill/quote and automatic jobs for affected stocks; stored data stays readable. This is an intentional security/data-integrity restriction (HTTP 409). No automatic deactivation, symbol rename, token remap, delisting or ISIN match. Resolve using authoritative exchange/provider evidence and a subsequent accepted snapshot; if the same snapshot must be re-reviewed, a reviewed administrative workflow is still required. Do not delete audit rows to bypass the guard. Snapshot import and review audit are wrapped in the existing transaction manager; live JPA/JDBC atomicity needs local verification. Single-instance deployment only; concurrent manual identity edits are not certified.

```sql
SELECT id,exchange,source,imported_at,created,updated,skipped,failed FROM instrument_master_runs ORDER BY id DESC LIMIT 5;
SELECT * FROM instrument_master_reviews ORDER BY id DESC LIMIT 20;
```

`failed` in new runs includes review item count, not necessarily distinct instruments. Source provenance records acquisition method, not authoritative listing proof. No automated bulk EOD provider added. Keep `MARKET_DAILY_ENABLED=false` until calendar completeness, provider quota/licensing, test results, and safe throughput are confirmed. See MARKET_DATA_ENGINE.md for existing daily scheduler. No BSE enablement, public authentication, distributed worker guarantees, full historical gap repair, corporate action adjustment or alerting in this slice.
