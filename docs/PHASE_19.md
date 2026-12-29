# Phase 19A — operational safety foundation

Baseline: Git archive v0.3.0, commit a33ce973f28cfc24db5393e6dde0598f975a0582. Owner reported 249 backend tests (including real PostgreSQL), seven frontend tests, V5 and live Phase 18 pilot passed. Latest observed: 2,879 NSE instruments, 44 newly discovered, 16 review rows for 15 stock IDs, five completed jobs. AMDIND 496 daily bars; RELIANCE DAILY refresh completed; TAJGVK quote blocked with HTTP 409. Counts are observations, not fixtures or migration inputs.

## Scope and design decisions

This is the first Phase 19 batch, not full market-wide ingestion. Keep existing stock IDs, symbol/token contracts, JPA/JDBC persistence, analysis algorithms, existing REST payloads, V1–V5 and dependency manifests. V6 adds two tables only. No data rewrite. New operations endpoint and panel, route lazy loading, Windows DPAPI startup helpers. No new dependencies. No automatic calendar guessing or remote calendar scraping. No bulk source or data redistribution assumed authorized. Do not enable market-wide daily jobs or BSE; remain loopback-only.

### Startup scripts (Windows PowerShell 5.1)

Use from project root after reviewing scripts. Existing encrypted files in `%LOCALAPPDATA%\Equilytics\secrets` are reused; no need to enter them again. If missing or incorrect, run `powershell -NoProfile -File .\scripts\setup-secrets.ps1` or rotate just the needed file with `-Name DB_PASSWORD`. TOTP is the original setup secret, not the current OTP. Each encrypted file is replaced individually, not an all-five atomic transaction. A failed setup leaves other previously saved files intact. DPAPI CurrentUser is tied to the Windows account/machine; no plaintext file, no credential in Git. It is not protection from malware running as that account. Keep local directory permissions private. The backend process necessarily receives plaintext environment values; child process inheritance and process memory remain risks. Production needs a managed vault and least privilege.

```powershell
powershell -NoProfile -File .\scripts\start-backend.ps1 -Mode History -CheckOnly
powershell -NoProfile -File .\scripts\start-backend.ps1 -Mode ReadOnly
```

`-CheckOnly` validates JDK, decrypts required credentials and authenticates to the main database with psql (no broker request). It does not prove broker credential validity. `ReadOnly` is a convenience name for provider-disabled mode, NOT a read-only DB or API authorization boundary: Flyway and existing local write APIs remain available. `History` enables the engine and broker; `InstrumentRefresh` also enables remote master refresh. All modes force daily scheduling off and NSE only. History budget defaults to 100, configurable down to 1; this is a local cap, not verified broker quota. Override `-JavaHome` and `-Psql` for other local installations. Upgrade the old JDK patch level separately. Known Spring environment overrides are rejected; review Maven arguments/config files and local profiles as well. Do not bypass execution policy or run as administrator merely to launch.

```powershell
# after regression and V6 verification, stop the provider-disabled backend first
powershell -NoProfile -File .\scripts\start-backend.ps1 -Mode InstrumentRefresh
# in a separate terminal
powershell -NoProfile -File .\scripts\start-frontend.ps1
```

Scripts restore prior process variables on normal exit; a separate `powershell -NoProfile -File` process avoids modifying the calling terminal. Do not start two backends. Frontend script strips known database/broker secret variables before npm/Vite. Do not create VITE secrets or expose Vite publicly.

### Calendar completeness

V4 `exchange_sessions` remains the per-stock pilot target source. V6 `exchange_calendar_days` stores explicit open/closed dates, matching close timestamp, official source reference and verification timestamp. Market-wide scheduler requires every calendar date in its seven-day lookback through today (eight dates in IST) to have evidence verified within 30 days, not future-dated, consistent with session table. This is an additional gate on *new market-wide scheduling*, not a certificate of completeness for historical prices or a cancellation of already queued jobs. Per-stock pilot behavior remains compatible, including the one-hour post-close delay. Existing two test sessions do not automatically become complete calendar evidence. No automatic calendar acquisition yet. An operator must verify dates, holidays, special sessions, closing times and amendments against official exchange notices; record the actual source/circular. Source reference is an operator assertion, not cryptographic verification. The 30-day expiry is a conservative local policy. If calendar amendments conflict, stop automation and review an explicit correction transaction; no silent overwrite.

Import from an operator-prepared CSV with header `exchange,session_date,trading_day,closes_at,source_reference`. Closed dates use `false` and an empty close field; open dates use `true` and offset-aware close. No example fabricated trading dates supplied. Stop backend before import, back up DB, connect to main `equilytics` in SQL Shell, replace paths:

```sql
BEGIN;
CREATE TEMP TABLE calendar_import (
    exchange VARCHAR(20) NOT NULL,
    session_date DATE NOT NULL,
    trading_day BOOLEAN NOT NULL,
    closes_at TIMESTAMPTZ,
    source_reference VARCHAR(500) NOT NULL,
    PRIMARY KEY(exchange,session_date)
) ON COMMIT DROP;
\copy calendar_import FROM 'C:/path/verified-calendar.csv' WITH (FORMAT csv, HEADER true)
SELECT * FROM calendar_import ORDER BY exchange,session_date;
\i 'C:/Users/skarra/IdeaProjects/equilytics/scripts/import-verified-calendar.sql'
-- Review all output; only commit if validation and source review succeed.
COMMIT;
```

Use ROLLBACK on any error. Script locks both tables for the short import transaction, rejects conflicts with existing closes or prior evidence, adds missing open sessions, and refreshes evidence timestamps for matching dates. Reverification must be based on current authoritative records, not blind reimport. Do not label the two Phase 18 test sessions official unless verified. A conflicting conservative close boundary requires explicit review. The existing Phase 18 import script remains for limited pilot use.

### Durable master refresh

V6 `instrument_refresh_attempts` records RUNNING, ACCEPTED, UNCHANGED, REJECTED, INTERRUPTED; sanitized error codes and accepted run link. Remote attempts at most once per successful IST date, and at least one hour between attempt starts across restarts. First V6 run may download even if V5 accepted a snapshot earlier that day; existing hash dedup prevents reimport. Same hash records UNCHANGED (no new master run). Failed attempts retry on hourly poll. A PostgreSQL session advisory lock (731903212) coordinates cooperating refresh workers; stale RUNNING attempts marked INTERRUPTED when next lock acquired. Accepted run, reviews and accepted attempt finish share existing transaction manager. If DB unavailable audit may fail; next refresh recovers pending attempts. Network outside transaction. Still local single-instance supported; lock is not distributed fencing for manual imports or external writes. No automatic review resolution. Existing `failed` master run count includes reviews, unchanged for compatibility; attempts show actual rejected downloads/imports separately. The old manual importer can update tokens; do not use it to reconcile identities. A future authorized workflow must guard all identity mutation paths. No new identity mapping, ISIN inference or type inference from symbol names.

### Operational API and UI

`GET /api/market-data/operations` returns `calendars` (exchange, fromDate, throughDate, expectedDays, verifiedDays, complete) and `refreshAttempts` (latest 20, id, source, requestDate, startedAt, finishedAt, status, errorCode, runId). 503 when engine disabled, same local guard as existing endpoints. Data Management shows coverage and audit attempts; no admin write endpoint. Lazy route imports keep shell mounted and defer chart-heavy modules; actual bundle size must be measured on Windows. Existing APIs unchanged.

## Install and verify

1. Stop both servers. Back up main DB; preserve v0.3.0 Git checkpoint. Review update ZIP and extract at project root. Do not overwrite local secrets, `.git`, data or node_modules. No dependency changes.
2. Set Java 21 in test terminal, configure dedicated `equilytics_test` credentials as in PHASE_18.md; run `powershell -NoProfile -File .\scripts\check-baseline.ps1` with test credentials present. Verify no skipped PG test. V1–V6 applied in random isolated schema. Additional assertions cover missing/expired/conflicting calendar evidence, scheduler gate, persisted attempt throttling, interrupted attempt recovery and rejected/unchanged status. No broker calls. Clear test env afterward. Never use main DB for tests.
3. Run `start-backend.ps1 -Mode ReadOnly` as above; confirm V6 and ten tables. Verify stock, candle, review, job and run counts remain unchanged. Start frontend separately; existing routes/charts/indicators must work. Stop backend.
4. Run `start-backend.ps1 -Mode InstrumentRefresh -CheckOnly`, then actual mode. Verify `/api/market-data/operations` and Data Management. Calendar expected incomplete until evidence imported. Verify latest attempt is ACCEPTED or UNCHANGED if successful, or REJECTED with sanitized reason. If accepted, counts may increase with legitimate new instruments; no automatic remap or deletion. Restart same day after success and verify no new attempt. Do not force provider failures or bypass validation. Check existing freshness and identity guard APIs.
5. Record results and commit after review. No automatic daily market-wide scheduling. If a runtime issue occurs, stop app, disable features and use forward fixes; do not delete V6 history or tables. Restoring pre-V6 backup requires explicit approval and may lose subsequent data.

## Deferred gates

Authorized bulk EOD ingestion and automated official calendar acquisition require source access, licensing/redistribution review, stable format and verified sample data. Instrument classification, verified ISIN, symbol alias and provider-token validity history, review resolution require authoritative evidence and a reviewed additive identity design. Existing `AnalysisService` drops newest unfinished bar using 15:30 IST; this is not special-session aware and cannot certify final provider data. No changes to indicator logic or candle semantics here. Add explicit finality/provenance and completed-candle signal policy before Telegram/backtesting. No distributed worker certification, public authentication or market-wide rollout. See PHASE_19_VERIFICATION.md.
