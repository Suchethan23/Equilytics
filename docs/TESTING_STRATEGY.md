# Testing and quality gates

Baseline: 238 backend tests passed on 2026-12-28; rerun after every change. H2 test profile is not equivalent to PostgreSQL. Frontend current full build unverified in supplied evidence.

| Layer | Required coverage |
|---|---|
| Unit | indicators with reference fixtures, service validation, deterministic Clock, provider parsing, retry logic |
| PostgreSQL integration | Flyway clean install and upgrade, JPA stock adapter, JDBC insert/update/dedup, ordering, timestamps, constraints, rollback, concurrency |
| API | status codes, payloads, validation, conditional routes, auth/ownership and rate limits |
| Frontend | typecheck, build, utility tests, loading/error/empty/stale states, chart and routing behavior |
| End-to-end | local test environment with mock provider, stock search -> history -> chart; future login/watchlist/alert flows |
| Operational | job restart recovery, rate limits, provider outage, backup restore, load and latency |

Use dedicated disposable PostgreSQL DB or Testcontainers when Docker available. Never point tests at real Equilytics DB. Use fake provider and Telegram adapters; live smoke tests explicit, bounded and separate. Do not add credentials to CI. Test negative paths and preserve regression suite. Record command, commit, results, failures and untested scope.

Local baseline: `scripts/check-baseline.ps1` (requires installed frontend dependencies; no installs or external broker calls intended). Review test profile before running. CI design follows audit; do not assume current remote platform.

Phase 18: `PostgresJobStoreTest` now exercises concurrent enqueue/claim/budget reservation, simulated recovery/stale attempt fencing, budget deferral, V1–V5, JDBC upsert, freshness and identity guard in a random schema of dedicated local `equilytics_test`. Follow PHASE_18.md. This is not actual process-crash or distributed certification. Add live pilot and browser checks separately; no broker calls in automated tests.

Phase 19A extends PostgresJobStoreTest to V6, missing/expired/conflicting calendar evidence, scheduler gating, persisted refresh attempt throttling and interruption recovery. Synthetic dates only in isolated test schema. Test startup scripts on Windows with DPAPI, invalid credential and missing-file cases, then live unchanged snapshot and restart. Verify route navigation and measure bundle output. No live provider calls in automated tests. See PHASE_19.md.

Phase 19B.1 adds importer and controller negative tests and isolated PostgreSQL staging/coverage tests (V1–V7, malformed/mixed-date/duplicate/missing-calendar batch rejection, no canonical writes, candidate/duplicate guard). Run both PG tests with dedicated credentials and zero skips. Windows port check and frontend production build remain local gates.

Phase 19B.2 gate: expect 258 backend tests, including three isolated PostgreSQL tests (no skips), seven frontend tests and production builds. New promotion test uses synthetic fixtures only, verifies rollback, identity/calendar checks, exact matches and protected writes. Do not promote actual data until PG tests and operator evidence gates pass. See PHASE_19B2_VERIFICATION.md.

The baseline script now runs standalone Java 21 NSE file adapter checks. PostgresPreparedFeedTest runs the actual psql orchestration against a random schema in equilytics_test, verifies dry-run rollback, invalid mapping rollback, commit and duplicate rejection. Requires psql 18, optionally EQ_PG_TEST_PSQL. No real data in fixtures.

Consolidated baseline requires dedicated local equilytics_test credentials (no silent integration skip). Added synthetic reference/calendar checks and psql transaction integration method for V9 enrichment and V6 calendar import. No licensed fixtures committed.

## v0.5.0 candidate gate
Run all previous checks plus AccountRulesTest and PostgresWorkspaceSecurityTest in isolated PostgreSQL; expected 264 JUnit tests, six PostgreSQL test methods, 42 standalone checks, seven frontend tests, both builds. No skipped tests. Manual two-account browser verification, CSRF, session revocation, default shared-data deny and admin route isolation before release. See V0_5_0_VERIFICATION.md.


## v0.6.0 candidate checks
Baseline script adds 40 deterministic standalone research-core checks; existing 42 retained. Frontend suite adds four common-date/custom-range comparison tests. Existing PostgreSQL MVC security test extended for new endpoints; expected 265 backend tests, six PG methods, 82 standalone checks, 11 frontend tests and both builds. No live calls in tests. Actual environment limits and manual acceptance in V0_6_0_VERIFICATION.md.

## v0.7.0
check-baseline.ps1 includes 36 StrategyCore checks; existing PG security test expanded for V11 ownership, CSRF, backtest, confirmed synthetic transition and dedup. Restored v0.6 assertion with matching in-memory fixture. No real Telegram or broker calls in tests. Full local suite, V11 and browser verification required. See V0_7_0_VERIFICATION.md.
