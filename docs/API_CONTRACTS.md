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

## v0.5.0 candidate access and account API
Existing `/api/stocks` and market payloads are unchanged; authentication now required. Admin-only stock writes, quotes, `/api/instruments/**`, `/api/market-data/**`. USER stored stock/candle/analysis reads require explicit shared-data enablement. Default deny for unknown routes.
- GET `/api/auth/session`: `{user: Profile|null, registrationEnabled, marketAccess}`; GET `/api/auth/csrf`: `{headerName,token}`. POST `/api/auth/login` form `email,password`; POST `/api/auth/logout`; both 204. POST `/api/auth/register` JSON `email,displayName,password` (default disabled). Unsafe requests require CSRF header from csrf endpoint and session cookie.
- PUT `/api/me/profile` `{name}`; POST `/api/me/password` `{currentPassword,newPassword}` (204, invalidates sessions). Profile fields `id,email,displayName,role,enabled`; no hashes.
- GET/POST `/api/me/watchlists` (POST `{name}`); PUT/DELETE `/api/me/watchlists/{id}`; PUT/DELETE `/api/me/watchlists/{id}/stocks/{stock}`. List shape `{id,name,stockIds}`. Ownership from session; other users IDs return 404.
- GET/PUT `/api/me/preferences`: `{defaultExchange,defaultInterval,indicators}` (existing AnalysisSettings fields).
- Admin GET `/api/admin/users?after=0` (max 200), POST `/api/admin/users` (`email,displayName,password`), PATCH `/api/admin/users/{id}/enabled` (`enabled`). No role assignment.
- Frontend sends `X-Equilytics-User` expected account ID to reject stale tab requests; not an auth credential. 401 unauthenticated, 403 forbidden/CSRF, 429 bounded attempt budget, 409 conflicts. See V0_5_0.md.


## v0.6.0 additive endpoints
`GET /api/stocks/{stockId}/advanced-analysis?interval=ONE_DAY&limit=250` (limit 1–1000): `{points:[{timestamp,bollingerMiddle,bollingerUpper,bollingerLower,adx,stochasticRsi,obv,observedVwap,relativeVolume}],unfinishedBarExcluded}`; oldest first, nullable unavailable metrics, same ADMIN/shared-data USER access as existing analysis. Fixed periods and observed VWAP semantics in V0_6_0.md.

`GET /api/market-data/live/{id}`: ADMIN only; `{state,lastTick,bars:[{timestamp,open,high,low,close}]}`. Disabled/unselected/blocked/disconnected returns empty bars; stale explicitly marked; no volume, no canonical candle or signal semantics. Read only, no subscription side effects. No existing payload changes.

## v0.7.0 additive private strategy endpoints
All under `/api/me/strategies`, authenticated owner from session, existing ADMIN/shared-market-data entitlement, CSRF for writes. No user ID or recipient supplied by client.
- GET list; POST `{name,stockId,interval,config:{rule,emaPeriod,rsiFloor,dailyGate,costBps}}` (201). Saved shape adds `id,monitorEnabled,lastSession,lastState`. Rules SUPERTREND, EMA_RSI, MACD_ADX, BOLLINGER_VOLUME. Max 20/account; duplicate name 409.
- DELETE `/{id}` (204; removes own events, 409 if sending); PUT `/{id}/monitor` `{enabled}` (daily only).
- GET `/{id}/backtest?limit=250` (50–1000): `{confirmedObservations,dataQuality,result:{observations,knownSignals,returnPct,maxDrawdownPct,closedTrades,winRatePct,profitFactor,openPosition,trades,equity,decisions}}`. Confirmation count includes warm-up. Trade `{entry,exit,entryPrice,exitPrice,returnPct}`, equity `{time,value}`, decision `{time,state}`. Research only; no provider calls or writes.
- POST `/{id}/evaluate`: `{status,session,state}`; DISABLED, WAITING_FOR_CONFIRMED_HISTORY, INSUFFICIENT_INDICATORS, ALREADY_EVALUATED, BASELINE_ESTABLISHED, UNCHANGED, TRANSITION_RECORDED.
- GET `/events`: latest 100 own `{id,strategyId,name,sessionDate,previousState,state,deliveryStatus}`. Delivery states LOCAL_ONLY/PENDING/SENDING/SENT/FAILED/UNKNOWN/EXPIRED. No token, route fingerprint or destination exposed. Other owners' IDs 404. Existing APIs unchanged.
