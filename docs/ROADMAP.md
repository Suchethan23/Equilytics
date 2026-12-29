# Roadmap

Order is proposed and may be refined with owner approval; no dates or production readiness promises.

| Milestone | Scope | Exit gate |
|---|---|---|
| 16.1 | Repository engineering documentation | Owner reviews and commits baseline |
| 16.2 | Current checkout audit | Source inventory, test/build results, API and migration reconciliation |
| 16.3 | Security and quality foundations | Secret/dependency review, test isolation, CI checks; local-only until auth complete |
| 16.4 | Market data job foundation | Durable queue, bounded worker, dedup, recovery, rate limits; tests on PostgreSQL |
| 17 | Coverage and on-demand history | Explicit request/status API, sufficient warm-up, stale data UI, existing sync/backfill retained |
| 18 | Instrument lifecycle | Validated snapshots, stable identities, new listings, safe reconciliation |
| 19 | Daily NSE coverage | Authorized bulk feed or rate-limited fallback, calendar-aware scheduling, catch-up, coverage report |
| 20 | Authentication and authorization | Secure sessions, CSRF, roles, ownership, admin restrictions, negative security tests |
| 21 | Persistent watchlists/preferences | User-scoped data, migration and UI |
| 22 | Analytics expansion | Calendar/trailing returns, corporate actions, volume, benchmark comparisons, reference tests |
| 23 | Intraday and strategy monitoring | Completed candles, shared scheduling, persistent signal transitions |
| 24 | Telegram alerts | Verified linking, outbox/dedup, retries, delivery audit |
| 25 | News/sentiment and screener | Licensed sources, provenance, timestamp, relevance and quality checks |
| 26 | BSE | Exchange-specific identifiers/calendar/provider coverage; NSE regression |
| 27 | Production launch | Security, load, observability, recovery, licensing and deployment gates |

Security work starts immediately; no public exposure while authentication is pending. Revisit priority if user-facing deployment is needed earlier. No automated provider-wide ingestion until rate limits, access and licensing verified.

V4 slice delivered in source: 16.1 documentation, 16.2 source audit, partial 16.3 local safeguards, partial 16.4 durable jobs/budget, partial 17 empty-chart history, partial 18 validated local snapshot additions, partial 19 verified-calendar daily scheduler. All require local regression/PG verification; no production readiness claim. Remote master acquisition, lifecycle reconciliation, bulk EOD source and full coverage/gap repair remain pending. Next gate: verify V4 and pilot, then secure user/admin authentication before any multi-user deployment.

Phase 18 slice: daily freshness and confirmation, durable lifecycle review, opt-in remote snapshot acquisition, calendar import validation and PG concurrency tests delivered in source. Verify V5, PG tests and live pilot before further automation. Automatic calendar acquisition, deeper warm-up/gap repair, authoritative lifecycle resolution, bulk EOD and full NSE rollout remain open. No public access before authentication/authorization gates.

Phase 19A operational safety source slice: reusable secure startup, durable snapshot attempts, calendar coverage gate, operations UI, route splitting. Phase 19B pending: authoritative calendar acquisition, licensed bulk EOD provider and finality, verified identity/classification and review workflow, coverage rollout. No market-wide activation until source/terms/capacity and local tests verified. Phase 20 auth remains required before public deployment.

Phase 19B.1 source: manual identity hardening, actual daily coverage, quarantined bulk staging and startup preflight. Verify V7 locally before checkpoint. Next: authorized source and sample, official calendar acquisition, verified listing mappings, finality/provenance and canonical promotion, missed-session recovery, then market-wide scheduling. User auth, analytics, Telegram and BSE remain planned.

Phase 19B.2 source: operator-reviewed promotion and finality provenance/protection, pending local V8 regression. Next gates: authorized source/sample and official calendar evidence, verified identity history/classification, audited corrections, confirmed-only signal semantics, missed-session recovery and automatic market-wide updates. Phase 20 authentication still required before public deployment.

## Consolidated release milestones (owner direction)

One delivery and consolidated verification per major capability: v0.4.0 automated market data; v0.5.0 multi-user; v0.6.0 advanced analytics and live charts; v0.7.0 strategy/Telegram; v0.8.0 market intelligence; v0.9.0 BSE/scaling; v1.0.0 production. Internal incremental work does not require intermediate release tags. Current v0.4.0 candidate adds file normalization and atomic operator workflow; final automation is gated on authorized source, verified listing/calendar/finality, correction and scheduler verification.

The consolidated v0.4.0 candidate now includes reference planning, V9 reviewed enrichment and calendar draft/import. No new intermediate version tag. Authorized automated delivery, finality, correction and unattended scheduling/recovery remain release gates.

## Consolidated milestone update
v0.4.0-rc.1 verified foundation; unattended acquisition, missed-session recovery, identity approvals and audited corrections remain open. v0.5.0 candidate adds authenticated local accounts, private watchlists and preferences. Remaining account recovery, email verification, MFA, richer personalization and full runtime security verification tracked. Continue v0.6.0 advanced analytics/live charts, v0.7.0 strategy/Telegram, v0.8.0 intelligence, v0.9.0 exchange expansion, v1.0.0 production. One consolidated package per milestone.

Local administrator recovery implemented in v0.5.0 continuation; verification pending. Email recovery/verification, MFA and production recovery controls remain open.


v0.6.0 candidate: stored advanced indicators, bounded comparison/screener, full-screen chart and one-instrument opt-in LTP pilot. Full live push, gap recovery, confirmed intraday persistence, live indicator/volume processing, market-wide/benchmark analytics and corporate actions remain open. Continue consolidated major milestones; v0.7.0 strategy/Telegram, v0.8.0 intelligence, v0.9.0 BSE/scalability, v1.0.0 production. Do not mark prior automation or production security gates complete.

## v0.7.0 candidate
Private strategy configurations, four rule families, intraday prior-daily filter, next-open backtests, confirmed daily monitor and single-admin Telegram pilot. Full arbitrary rule builder, portfolio/risk analytics, confirmed intraday alerts, multi-user destination verification, durable delivery retry policy and transport/load verification remain open. v0.8.0 news/sentiment, v0.9.0 BSE/scaling, v1.0.0 production remain planned. Prior automation, security and live-data gates retained.
