# Development status — 2026-12-28

Evidence: conversation logs, user screenshots, earlier backend ZIP and generated frontend ZIP. These are not the latest Git checkout. No repository changes or tests executed by this documentation package.

## Verified by user-provided evidence

- Java 21.0.2 / Spring Boot 4.2.0 / PostgreSQL 18.7 startup; Flyway V1-V3 validated; Hibernate and Hikari initialized.
- 238 backend tests passed, zero failures/errors/skips; executable JAR repackaged on 2026-12-28. Test context uses H2 and in-memory adapters; not proof of PostgreSQL integration tests.
- 2,835 active NSE instruments shown in React dashboard, backend connected. RELIANCE id 1529 and token 2885 observed in local DB; do not hardcode these IDs.
- Live historical sync returned 19 candles; later backfill fetched 491; analysis returned 100 points with all default indicators non-null. Quote API returned 200. Invalid ranges/future dates returned 400; unknown stocks 404. Zero duplicate candle identities observed before backfill.
- React dev server running; screenshot shows stored RELIANCE candles, overlays and signal markers; another stock shows quote but no stored daily candles. This is consistent with missing history, not proof all charts/controls work.
- User reported Git branch up to date before frontend work; latest commit/remote status unknown.

## Pending verification

Latest checkout, runner cleanup, standalone JAR launch, frontend test/typecheck/build, full API inventory, post-backfill duplicate check, PostgreSQL repository integration, actual repeated upsert updates, indicator numerical reference accuracy, exchange calendar and timestamp handling, quote freshness, security controls, provider limits and licensing. Earlier frontend ZIP utility tests reported 7 passed, not a current local run. Maven warnings: JDBC deprecated API, Mockito dynamic agent, repository metadata HTTP 401; investigate separately, do not suppress blindly.

## Next

Commit docs-only checkpoint after review. Run `scripts/check-baseline.ps1` locally and supply results plus sanitized current source snapshot (no credentials, .git, node_modules, data, build artifacts). Audit current contracts before implementing durable market data jobs. Do not change business logic in this milestone.

## Latest source audit and implementation slice

Inspected user archive `equilytics(1).zip`: V1–V3, backend and frontend source, lockfile, legacy runners, generated artifacts and Git metadata present; engineering docs absent. Added docs and V4 job engine, on-demand empty-chart history, calendar-driven daily scheduling, validated local NSE snapshot additions, persisted historical attempt budget, local API guard, provider error redaction and login cooldown. No runner deletion or dependency upgrades; explicit Spring Boot main class. Existing API payloads, indicators and stock/candle schema preserved. Uploaded local snapshot contained 2,835 eligible NSE EQ entries, zero malformed/duplicate identities under new validator.

Verification in isolated Linux environment: all main Java sources compiled against dependencies extracted from the uploaded Spring Boot JAR (Java 21); standalone smoke checks passed for daily target validation, in-memory candle storage, snapshot validation, login cooldown, throttle callback and local guard. Frontend TypeScript check and seven existing utility tests passed using uploaded dependencies. Full Maven/JUnit suite not run (Maven dependencies unavailable; registry DNS blocked); frontend production bundle blocked by Windows-only Rollup native dependencies; PostgreSQL server unavailable, so V4 SQL, real queue and new JUnit integration tests are unexecuted. No live provider requests, Git push or DB modifications performed. Run local verification before commit or enablement. See MARKET_DATA_ENGINE.md for rollout and limitations.

## v0.2.0 checkpoint and Phase 18 slice

Owner reported commit 47c851d on main/origin/main, local tag v0.2.0-market-data-engine. User logs: 245 backend tests discovered (244 passed, 1 opt-in PG test skipped), 7 frontend tests passed, production bundle built; V1–V4 applied, 2,835 NSE stocks preserved, 491 initial RELIANCE candles. Three HISTORY jobs completed, 2,729 new candles, no duplicate identities observed; request counter 3. Manual RELIANCE sync added one daily candle dated Dec 28 and counter advanced to 4. Expected total 3,221, not independently re-counted. Data reuse observed; actual crash recovery unverified. Intraday sparsity is not proof of missing data.

Phase 18 source overlay: additive V5 review schema, read-only coverage and bounded ensure API, frontend status/polling, calendar import validator, fixed HTTPS opt-in remote snapshot, safe lifecycle review and identity guard, expanded PostgreSQL concurrency and recovery tests. No dependency changes. Daily market-wide and remote master remain opt-in. See PHASE_18.md for rollout and remaining gaps. Local Java main source compilation and frontend TypeScript check/7 utility tests passed; smoke checks documented in verification report. Full Maven/JUnit, real PostgreSQL and Linux frontend production build not verified here; run locally. No live provider calls or DB changes made in this environment.

## v0.3.0 owner-reported verification and Phase 19A
Owner supplied committed archive a33ce97. Phase 18: 249 backend tests, seven frontend tests, isolated PostgreSQL and V5 verified; remote master 44 new instruments (2,879 total), 16 reviews across 15 stock IDs, 3,221 candles preserved at import. AMDIND history 496 bars, RELIANCE DAILY job completed, TAJGVK quote 409 and ineligible freshness verified. Five completed jobs. Phase 19A source adds V6, startup scripts, durable refresh attempts, calendar coverage gate, operational UI and route lazy loading. See PHASE_19_VERIFICATION.md for actual environment checks and pending Windows/PostgreSQL gates. No full market-wide or production readiness claim.

## v0.3.1 and Phase 19B.1
Owner archive 7dac532; owner logs confirm 249 backend tests, 7 frontend tests, V6 PostgreSQL integration and build. Main DB 2,879 stocks, 3,717 candles, 16 reviews, 5 jobs; refresh UNCHANGED. New Phase 19B.1 source: manual importer and token safeguards, actual coverage, quarantined V7 staging, startup port check. See PHASE_19B_VERIFICATION.md for actual checks and pending gates. No bulk promotion or automatic official calendar acquisition.

Owner v0.3.2 verification: 255 backend tests, 7 frontend tests, two PostgreSQL integration tests and production build passed; V7 main DB 2,879 stocks, 3,717 candles, 16 reviews, 5 jobs, 0 staged batches/rows. Phase 19B.2 source adds V8 operator-reviewed promotion, confirmation protection and read-only finality status. Local V8 regression/PG/production build pending; authorized source, calendar acquisition, correction workflow and unattended scheduling remain blocked.

v0.4.0 candidate uses actual v0.3.3 source. NSE security-wise report adapter validated 2,833 EQ records of 3,608. 17 standalone checks and seven frontend tests passed; TypeScript passed. Full Maven/PG/Windows and Vite build remain pending. No real data imported. See V0_4_0_VERIFICATION.md.

Consolidated v0.4.0 candidate continuation: owner verified V8 startup, 14 tables, 2,879 stocks, 3,717 candles, 16 reviews and zero bulk receipts; local report validation/hash passed. Reference CSV 2,666 securities; 2,461 EQ symbol overlap with daily report. New offline planner, calendar draft, reviewed V9 enrichment and calendar import wrappers implemented; see V0_4_0_VERIFICATION.md for actual checks. Authorized source, historical identity, finality, correction and unattended acquisition/recovery remain open.

## v0.5.0 candidate
Baseline 96c8857 v0.4.0-rc.1; 309 prior automated checks passed. Account module, protected UI and V10 implemented; local full regression/security verification pending. See V0_5_0_VERIFICATION.md for actual checks and blockers. v0.4.0 unattended acquisition, correction, identity and recovery gates remain open. No final tag or production deployment.

Owner verified V10 test migrations and targeted MVC security test after test-only fixes. Main administrator exists; local password comparison returned false. Recovery overlay adds offline admin reset and bootstrap confirmation; local full regression and recovery execution pending. No new release tag or migration.


## v0.6.0 candidate
Owner supplied committed v0.5.0-rc.1 df84045; owner marked runtime checklist complete. Additive advanced analytics, bounded comparison/screener and one-instrument opt-in LTP pilot implemented. 40 new standalone checks, 42 existing adapter checks, 11 frontend tests and TypeScript passed here. Non-account production Java compiled with prior real libraries. Full Maven/PG/security, Windows scripts, frontend production build and live/browser verification pending. No new migration; V1–V10 preserved. See V0_6_0_VERIFICATION.md. v0.4.0 and v0.5.0 outstanding gates retained.

## v0.7.0 candidate
Owner archive 7458881 v0.6.0-rc.1; prior owner reported runtime completion. Discovered v0.6 authenticated advanced-analysis assertion accidentally replaced during diagnosis; restore and mirror fixture in test-profile stock repository. Add V11 strategy configs/events, research rules/backtest, confirmed daily monitor, single-admin Telegram pilot and UI. 36 new standalone checks, 82 previous standalone checks, 11 frontend tests and TypeScript passed; non-account Java compiled. Full Maven/PG, V11, Windows, browser, actual transport pending; Vite blocked by missing Linux Rollup. See V0_7_0_VERIFICATION.md. No previous release gates closed.
