# Phase 19B.1 verification

Owner baseline v0.3.1: 249 backend and 7 frontend tests passed, V6 isolated PostgreSQL integration passed, frontend production bundle built. This is not the new regression result.

New source verification in Linux:
- All 87 production Java files compiled with Java 21 against dependencies extracted from the earlier supplied Spring Boot JAR. No Maven dependency changes.
- Standalone Java smoke passed: bootstrap, repeated matching import, no local remap/addition on established master, no token reuse in audited additions, duplicate input rejection, 1,000-row synthetic reader input, trailing JSON rejection, empty input rejection. No real provider calls.
- TypeScript `tsc --noEmit` passed; all seven existing frontend utility tests passed with Node 22.
- Vite production bundle could not be built: available Windows dependency tree lacks Linux Rollup native module. No dependency bypass or lockfile edits.
- Maven/JUnit suite not executed: Maven/test dependencies unavailable here. PostgreSQL server not available; V7 SQL, new staging integration and duplicate guard SQL not executed here. Windows startup port preflight untested here. No main database changes or Git push.
- Added four importer tests, one controller security test, one isolated PostgreSQL staging/coverage test; updated existing PG migration count assertion to 7. Expected 255 tests, not a claim of passing. Verify both opt-in PG tests with zero skips.
- No actual authorized bulk feed supplied, no official calendar acquisition, no canonical price promotion, no unattended market-wide ingestion. Staging and coverage are intentionally not finality certification.
