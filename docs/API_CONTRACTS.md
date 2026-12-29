# API contract baseline

Base `/api`. Existing routes below are observed or proposed in earlier implementation; verify exact controller annotations against latest checkout. JSON, UTC ISO-8601 instants, stable stock IDs, enum strings. Problem responses use `application/problem+json`; preserve current 400/404 semantics. Authentication will intentionally restrict access with documented frontend changes; payload compatibility remains.

| Method | Route | Notes |
|---|---|---|
| GET | /stocks | array of Stock |
| GET | /stocks/{id} | Stock |
| GET | /stocks/search | symbol, exchange |
| POST | /stocks | create; inspect DTO |
| PUT | /stocks/{id} | update; inspect DTO |
| PATCH | /stocks/{id}/token | inspect current mapping |
| DELETE | /stocks/{id} | inspect current semantics |
| POST | /instruments/import | total, created, updated, skipped, failed |
| GET | /stocks/{id}/candles | interval, from, to |
| GET | /stocks/{id}/candles/latest | interval, count |
| GET | /stocks/{id}/candles/latest-time | stockId, interval, timestamp (nullable) |
| POST | /stocks/{id}/candles/sync | interval, lookbackDays; initial lookback only if empty |
| POST | /stocks/{id}/candles/backfill | interval, from, to; explicit historical range |
| GET | /stocks/{id}/analysis | interval, limit, indicator settings |
| GET | /stocks/{id}/quote | latest available provider quote |

SmartAPI sync/backfill/quote conditional on `smartapi.enabled`. Fetch count is not newly inserted row count. Existing GET analysis must remain read-only; future automatic data loading should enqueue via explicit bounded POST, not silently make GET expensive.

Stock fields: id, symbol, companyName, exchange, isin, sector, active, createdAt, symbolToken. NSE/BSE enum; BSE not enabled operationally. Candle intervals: ONE_MINUTE, THREE_MINUTE, FIVE_MINUTE, TEN_MINUTE, FIFTEEN_MINUTE, THIRTY_MINUTE, ONE_HOUR, ONE_DAY. No weekly/monthly enum yet.

Analysis response: stockId, interval, settings, unfinishedBarExcluded, points (oldest first). Point: timestamp, open, high, low, close, volume, sma, ema, rsi, macd, macdSignal, macdHistogram, supertrend, supertrendDirection, supertrendSignal. Null means unavailable, not zero. Defaults SMA20 EMA20 RSI14 MACD12/26/9 Supertrend10/3; limit 1..5000. Verify period bounds and warm-up from source. Quote fields: exchange, tradingSymbol, symbolToken, ltp, open, high, low, close (previous close in observed response), percentChange, tradeVolume, exchFeedTime (provider string, timezone not assumed). Never label as live without freshness evidence.

Frontend reference: `frontend/src/types/market.ts` and `frontend/src/api/market.ts` in supplied frontend ZIP. Add contract tests before changes; version or deprecate breaking APIs with approval.

## Additive V4 engine routes (implemented, local verification pending)

- `GET /market-data/status`: enabled, dailyEnabled, exchanges, counts by job status, recent (max 50), coverage per exchange (targetSession, eligible, completed, budgetSufficientForMinimum), historicalRequestsUsed and historicalRequestLimit. Disabled engine returns empty status, not an error.
- `POST /market-data/history/{stockId}?interval=ONE_DAY`: 202 with durable job, existing active/same-day job may be returned. 503 when disabled, 404 unknown stock, 409 ineligible. No arbitrary range in this endpoint.
- `GET /market-data/jobs/{id}`: job or 404, 503 if disabled.
- Job fields: id, stockId, interval, kind, requestDate, from, to, status, attempts, updatedAt, candlesFetched, errorCode. Status PENDING/RUNNING/RETRY/COMPLETED/FAILED/NO_DATA/SUPERSEDED. Counts fetched, not inserted. Errors use sanitized codes.
- Existing provider failures now return sanitized 502 instead of raw internal error details. Local API guard rejects foreign host/origin/cross-site requests with 403. No public auth yet.

## Phase 18 additive routes

- `GET /market-data/freshness/{stockId}?interval=...`: stockId, interval, state, latestStored, targetSession, targetClose, observedBars (capped at 100), minimumBars (100 display threshold), eligible, needsJob. No writes or provider calls.
- `POST /market-data/ensure/{stockId}?interval=...`: 202 with `{coverage, job}` (job nullable). Existing HISTORY/DAILY kinds and unique keys; no user-supplied ranges. Existing 503/404/409 behavior retained. See PHASE_18.md for states and evidence limits.
- `GET /market-data/instrument-status`: latest accepted NSE run (nullable), first 100 review items, reviewCount. Local only. New runs' failed count includes review items.
- Provider requests for latest-snapshot flagged instruments now return 409 or fail queued jobs safely; successful payloads unchanged. Stored data reads remain available.

Phase 19A additive GET `/api/market-data/operations`: `calendars[]` (exchange, fromDate, throughDate, expectedDays, verifiedDays, complete) and `refreshAttempts[]` (id, source, requestDate, startedAt, finishedAt nullable, status, errorCode nullable, runId nullable; latest 20). Returns 503 if engine disabled. Existing status/freshness/instrument-status payloads unchanged. No write or review-resolution API.

## Phase 19B.1 additive API and security restrictions
`GET /api/market-data/daily-coverage` returns `exchanges` (exchange, targetSession, eligible, withAnyDailyHistory, withTargetCandle, missingTargetCandle; last two null if no target) and `stagedBatches` (id, exchange, sessionDate, stagedAt, rowCount, candidateMatches). Engine disabled returns 503. Presence is not finality. Manual `/api/instruments/import` keeps existing response shape but is bootstrap-only; established master returns matching identities as skipped and others failed. Token PATCH rejects changes with 409; direct create rejects an already assigned token. These are deliberate security restrictions.

Phase 19B.2: `GET /api/market-data/daily-finality` (engine enabled, local only) returns `exchanges: [{exchange,targetSession,confirmedTargetCandles}]` (null count without target) and `promotions: [{batchId,exchange,sessionDate,promotedAt,insertedCount,matchedCount}]` (latest ten). Existing coverage payload unchanged. Confirmation counts are for matching eligible identities, not independent provider certification. Conflicting confirmed daily writes return sanitized HTTP 409; jobs fail with `CONFIRMED_CANDLE_CONFLICT`. Existing successful response shapes unchanged. No promotion write endpoint.

v0.4.0 candidate: no REST contract changes. Offline adapter and psql workflow reuse existing staging/promotion; no public import endpoint. Existing daily coverage and finality API report resulting canonical data after authorized commit.

V9 reference/calendar workflow is local operator CLI/SQL only; no new or changed public REST contracts. Existing coverage/finality/operations endpoints remain unchanged.
