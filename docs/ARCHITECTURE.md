# Architecture baseline

Status: accepted direction; current implementation details must be reconciled with latest checkout.

## System boundaries

```text
React + TypeScript (Vite, TanStack Query, Axios, Lightweight Charts)
  -> same-origin /api (Vite proxy locally; HTTPS reverse proxy in production)
  -> Spring Boot REST controllers / future Spring Security
  -> domain services: stock, instrument, marketdata, analysis
  -> repository contracts -> JPA stocks / JDBC candles -> PostgreSQL
  -> provider contracts -> Angel One SmartAPI
```

Keep backend at repository root and frontend in `frontend/`. Existing modules: stock, instrument, marketdata, analysis, smartapi and common/configuration as present in source. New modules are additive; exact names require review. No microservices, Redis or message broker until justified by measured load. Stateless request processing where possible; durable job state in PostgreSQL. Authentication sessions may be server-side and shared when horizontally scaling.

## Market data boundaries

Keep `CandleProvider`, existing sync/backfill services and repository contracts. Extend provider capability through adapters, not provider-specific logic in controllers or analytics. Separate instrument identity from provider tokens. Existing stock IDs remain stable. Future company/security identity and exchange listing mappings are additive; never merge NSE/BSE price series. ISIN identifies a security, not necessarily an entire company. Track token validity and symbol aliases; do not infer identity solely from token or ticker.

Shared OHLCV data is fetched once per listing/timeframe/range and reused. Persist raw candles, explicit provider provenance and timestamps where supported; future adjustments are separate. Quote freshness differs from completed candles. Use UTC storage and exchange-aware calendar/session rules, not a global hardcoded session. Retain exact decimal prices. Indicators remain backend-owned and independent of web framework. Frontend displays missing values as unavailable.

## Planned data engine

Persistent job queue, bounded workers, shared provider rate budget, retry/backoff with jitter, lease expiry/recovery, idempotent upserts, gap detection and freshness. Do not hold database transactions open across network calls. Deduplicate overlapping requests; serialize or coordinate writes per listing/interval; prevent older responses overwriting newer finalized data. Instrument master snapshots validated before applying changes. Missing rows alone never prove delisting. Bulk daily feed preferred only if authorized and validated; fallback provider requests subject to limits. Daily coverage for all eligible active NSE listings; intraday prioritized by demand/alerts. BSE disabled until validated.

## Deployment direction

Local loopback only until auth and security verified. Production HTTPS same-origin frontend/API, private DB, external secret management, least privilege runtime DB role separate from migration role, health/readiness, metrics, structured redacted logs, backups and restore drills. Capacity and SLO targets require owner agreement and load tests. No public data redistribution until licensing is verified.

## Implemented V4 slice

See MARKET_DATA_ENGINE.md. Added `marketdata.jobs` module, using existing `MarketDataSyncService`, `CandleProvider`, `StockImporter`, repositories and Spring scheduling. Durable queue uses PostgreSQL partial unique index and single worker advisory lock; interrupted jobs recovered under that lock. Local daily request budget is atomic and persistent. Manual and worker history calls serialized in the same service instance. No new framework or frontend dependency. This is deliberately a single-instance implementation; distributed fencing and provider coordination are pending, not assumed. Local guard and provider redaction are defense-in-depth, not production authentication. ADR 0004 remains partially implemented; later extensions require review.

Phase 18 extends the existing marketdata/jobs module with read-only coverage, bounded ensure requests using existing HISTORY/DAILY jobs, and instrument snapshot review/identity protection. No framework or package restructuring. Remote snapshot adapter is fixed-origin, opt-in; PostgreSQL remains the shared source of truth. Existing chart/indicator algorithms unchanged. See PHASE_18.md.

Phase 19A adds V6 operational evidence to the existing job module: `CalendarCoverage` gates new market-wide scheduling, `InstrumentRefreshAudit` persists attempts, and `/api/market-data/operations` exposes read-only status. Existing per-stock pilot, provider adapter, stock identity, candle storage and indicator algorithms unchanged. Route modules lazy-loaded; no new dependency. See PHASE_19.md.

Phase 19B.1 adds quarantined operator-staged daily feed evidence (V7) and read-only candle coverage within the existing jobs module. Staging is not a canonical candle provider and has no promotion path. Manual identity mutations restricted; existing analysis/repository contracts unchanged. See PHASE_19B.md.

Phase 19B.2 adds V8 confirmation evidence and an offline transactional operator promotion script. Canonical storage and indicator contracts are retained; existing JDBC upserts reject conflicting confirmed daily writes. No new provider, public write API or scheduler. See PHASE_19B2.md.

The v0.4.0 candidate adds an offline Java 21 source-format adapter and trusted local psql orchestration of the existing V7/V8 contracts. No new runtime service, API, schema, dependencies or analytics logic. Future streaming remains an additive provider adapter and authorized backend gateway.

The consolidated v0.4.0 candidate adds offline NSE reference matching and calendar drafts, reviewed V9 metadata enrichment with old/new audit, and a V6 reviewed calendar wrapper. No runtime/API or indicator changes; no automatic identity approval or website collection.

## v0.5.0 candidate extension
Add account module with Spring Security, server-side sessions, JDBC account/ownership services and protected React routes. Shared market storage unchanged; no per-user candle duplication. Local guard remains. See ADR 0005 and V0_5_0.md.


## v0.6.0 candidate extension
Add AdvancedAnalytics read-only service and controller on existing analysis results, provider-independent LivePriceSource and SmartAPI LTP pilot adapter. No change to canonical CandleProvider, storage, existing analysis formulas or account services. Existing session/role/local guard protects snapshots. Browser polls local backend only; future push gateway and confirmed candle reconciliation pending. See ADR 0006.

## v0.7.0 candidate
Add strategy module (pure rules/backtest, bounded JDBC read model, private strategy service, optional scheduled monitor/delivery). Reuse existing indicators, account session/ownership and V8 finality; no canonical writes or provider calls from research. V11 adds private configs and transition receipts. See ADR 0007.
