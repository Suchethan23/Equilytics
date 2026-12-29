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

## Unreleased — Phase 19A operational safety
- Reuse DPAPI-encrypted local credentials with checked Windows startup and rotation scripts; daily automation disabled in all modes.
- V6 adds explicit calendar-day evidence and persistent instrument refresh attempts; block new market-wide scheduling when calendar evidence is incomplete or expired.
- Add read-only operational status endpoint and frontend panel; lazy-load route modules without changing routes or indicator calculations.
- Extend isolated PostgreSQL integration assertions. Preserve V1–V5 and existing contracts. Full local verification pending; no authorized bulk feed or public deployment.

## Phase 19B.1 (unreleased)
- Bootstrap-only manual import, token mutation restrictions and duplicate-token provider guard.
- V7 quarantined daily feed staging and actual daily candle coverage API/UI.
- Startup port preflight. No bulk promotion or daily scheduler enablement.

## Phase 19B.2 (source; local verification pending)
- Add V8 operator-reviewed daily promotion receipts and per-candle confirmation evidence; reject conflicting writes and expose read-only finality counts. No automated acquisition or promotion.
- Add PostgreSQL promotion integration test and SQLState conflict tests. See docs/PHASE_19B2.md.

## v0.4.0 release candidate (not final)

- Added bounded NSE security-wise CSV adapter, dated reviewed identity mapping, atomic dry-run/apply wrapper reusing V7/V8, read-only candidate and gap reports, standalone checks and isolated psql integration test. No network acquisition, automatic correction, scheduler enablement or dependency/migration changes. See docs/V0_4_0.md.

### v0.4.0 candidate continuation (not final)
- NSE equity reference matching, exclusions and hash-bound review; draft 2027 calendar and reviewed import.
- Additive V9 enrichment audit; fill missing ISIN and symbol-placeholder company names only, with transactional stale-identity checks.
- Expanded standalone and isolated PostgreSQL tests; no new runtime dependencies or API changes.
- Authorized automatic delivery and unattended market-wide ingestion remain blocked.

## v0.5.0 candidate (unverified locally)
- Add Spring Security, local first-admin bootstrap, account provisioning, session/CSRF controls and role-based API access.
- Add V10 private watchlists, account preferences and audit tables.
- Add authenticated React workspace and protected operations. Existing market automation gates remain open.


## v0.6.0 candidate
Add stored advanced indicators, Bollinger/VWAP overlays, full-screen chart, bounded comparison/screener and disabled-by-default one-instrument SmartAPI LTP pilot. No migration or dependency changes. Full local regression and live verification pending. See docs/V0_6_0.md.

## Unreleased — v0.7.0 candidate
- Add V11 private strategies and durable signal receipts; four research rules, prior daily gate, bounded next-open backtests and strategy UI.
- Add opt-in confirmed daily monitor and single-admin Telegram delivery pilot; default off, no automatic ambiguous retries.
- Restore accidentally replaced v0.6 advanced-analysis security assertion and mirror synthetic stock fixture in test-profile repository; update migration-count assertion.
- Local full Maven/PG, V11, browser and Telegram transport verification pending.
