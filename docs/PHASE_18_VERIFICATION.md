# Phase 18 verification report

Baseline archive: equilytics-v0.2.0.zip (owner reported 47c851d). No live broker calls, Git remote writes, or changes to user's PostgreSQL database performed.

Executed in isolated Linux environment:
- Java 21.0.12.1: compiled all main sources with `javac --release 21 -parameters`, using the dependencies extracted from the earlier uploaded Spring Boot executable JAR. Passed. Deprecation notes remain. This is not a Maven build or JUnit run.
- Standalone Java smoke checks against compiled classes: six freshness classification assertions, lifecycle plan (new listing, reused token, changed token, absent listing; no mutation), bounded/truncated stream checks. Passed.
- Parsed the older supplied local instrument master using the new strict JSON mapper; 2,835 eligible NSE EQ entries validated. This is not a current remote snapshot verification.
- Frontend TypeScript `tsc --noEmit` using dependencies from earlier uploaded frontend: passed. Existing frontend utility tests: 7/7 passed (Node 22.16.0). No browser integration test run.
- Production bundle attempt blocked: uploaded dependencies are Windows-specific; Linux Rollup native module unavailable. No dependency bypass or lockfile change.
- Full Maven/JUnit suite and PostgreSQL integration test not executed here (Maven/test dependencies and PostgreSQL server unavailable). New JUnit tests supplied for local execution. V5 SQL and real Spring/JPA/JDBC transaction behavior are not certified.
- No source changes to indicator algorithms or existing stock/candle repositories; V1–V4 and frontend package/lock files byte-identical to baseline. ZIP integrity verified when packaged.

Release gates: local regression and production build, isolated PostgreSQL test, V5 migration/record counts, verified calendar, one-stock freshness pilot, local/remote snapshot pilot and identity guard, then provider quota/licensing review. Keep public access and market-wide automation disabled. See PHASE_18.md.
