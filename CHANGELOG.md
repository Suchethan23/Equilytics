# Changelog

## Unreleased
- Engineering documentation baseline proposed for repository review (no runtime code changes).

## Observed baseline — December 2026
- Migrated Java backend to Spring Boot with PostgreSQL stock and candle persistence and Flyway V1-V3.
- Live Angel One historical sync/backfill and quote retrieval verified through user-provided outputs.
- React/TypeScript frontend running locally; stock dashboard and RELIANCE charts observed.
- Backend 238 tests passed and executable JAR packaged on December 28.

This is a retrospective summary, not a verified Git release history. Merge with existing changelog if present.

## Unreleased — market data engine foundation
- Added V4 additive schema, durable jobs, daily calendar scheduling, persisted historical request budget and snapshot import audit.
- Added automatic history on empty charts, job polling and operations status.
- Added local API guard, provider response redaction, login cooldown and explicit Maven main class. Existing manual operations and indicator logic retained.
- Added regression and opt-in PostgreSQL tests; local full suite and integration verification pending.

## Unreleased — Phase 18 freshness and lifecycle pilot
- Add read-only daily freshness and bounded ensure routes using existing jobs; display status and cached charts during refresh.
- Add V5 lifecycle review evidence, opt-in fixed-origin remote snapshot, and provider request guard for flagged identities.
- Add verified calendar import validation and expanded isolated PostgreSQL concurrency/recovery/budget tests.
- Preserve existing successful API contracts, indicators, dependencies and V1–V4. No public deployment or market-wide automation enablement.
