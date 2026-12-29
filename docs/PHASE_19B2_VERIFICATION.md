# Phase 19B.2 verification

Prior owner baseline: 255 backend tests, 7 frontend tests, two PostgreSQL integration tests and V7 production build passed; main database counts preserved. These are not V8 results.

New source checks in Linux:
- All 88 production Java files compiled using Java 21 and dependencies extracted from the previously supplied Spring Boot JAR.
- Standalone SQLState classification smoke test passed (nested batch exception recognized, unrelated SQLState not recognized). No database used for this smoke test.
- TypeScript `tsc --noEmit` passed; all seven existing frontend utility tests passed under Node 22.
- Full Maven/JUnit tests not executed: Maven and test dependencies unavailable. PostgreSQL server unavailable; V8 migration, trigger, SQL promotion and new integration tests have not been executed here. No claim of PostgreSQL syntax/runtime verification.
- Frontend production build attempted but unavailable Windows-native dependency tree lacks Linux Rollup module; no dependency changes or bypass.
- Added two unit tests and one isolated PostgreSQL promotion test; updated prior migration count assertion to 8. Expected 258 backend tests, including three PostgreSQL tests with no skips when configured. New integration scenarios: missing/expired calendar, incomplete or mismatched mapping, conflicting existing prices, review guard, atomic insert/identical confirmation, duplicate promotion, immutable confirmed candles, alternate timestamps, identical provider upsert, rollback of conflicting JDBC batch, ordinary unconfirmed writes and finality coverage. Verify locally before main DB migration or actual data promotion.
- No real provider calls, official calendar acquisition, licensed bulk data or main database writes. No Git commit/push. No production readiness certification.
