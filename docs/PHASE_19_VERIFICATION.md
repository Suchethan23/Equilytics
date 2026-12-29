# Phase 19A verification report

Baseline: a33ce973f28cfc24db5393e6dde0598f975a0582. Source update only, not a release certification.

| Check | Actual result |
|---|---|
| Production Java source compilation | PASS: all 85 files, javac --release 21, classpath extracted from earlier owner-supplied Spring Boot 4.2.0 executable JAR |
| Frontend TypeScript check | PASS: node node_modules/typescript/bin/tsc --noEmit, existing owner-supplied dependencies |
| Frontend utility tests | PASS: npm test, 7/7 |
| Frontend production build | BLOCKED: Windows node_modules archive lacks executable Linux shims and @rollup/rollup-linux-x64-gnu; direct Vite invocation confirms missing native module. No lockfile changes or dependency bypass. |
| Full Maven test compilation/regression | NOT RUN: Maven/test dependency cache unavailable in this environment |
| PostgreSQL V6 migration and extended integration assertions | NOT RUN: no PostgreSQL server here; run against dedicated equilytics_test on Windows |
| Windows PowerShell/DPAPI runtime | NOT RUN: Windows PowerShell and DPAPI unavailable here |
| Live provider calls | NOT RUN: no credentials or authorized live test in this environment |
| Existing V1–V5, dependency manifests, indicator/analysis and candle repository source | Byte comparison against baseline passed |

New PostgreSQL assertions are included in PostgresJobStoreTest: V6, incomplete/expired/mismatched calendar, new scheduler gating, persisted remote throttle, interruption/rejection/unchanged audit, actual local refresh entry point for invalid file and previously accepted hash. These are unexecuted tests, not passing results. No actual process-crash or distributed fencing certification. No official calendar dates or licensed bulk data are bundled. No test fixture is applied to the main database. No credentials, binaries, dependency caches, generated artifacts or database dumps included in ZIPs.

Local verification sequence: see PHASE_19.md. Confirm V6 migration and prior counts, `-CheckOnly`, provider-disabled startup, frontend navigation/build, live remote refresh, same-day restart deduplication and identity guard. Verify official calendar sources before importing. Keep daily automation off. Review any test failures rather than bypassing assertions.
