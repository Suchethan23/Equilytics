# v0.7.0 verification

Actual execution in isolated Linux environment:
- 36 new StrategyCore standalone checks passed (next-open fills, costs, drawdown, unknown/empty, no warm-up trade, prefix invariance for all four rules, prior daily gate, invalid inputs).
- 17 NSE daily adapter + 25 reference/calendar + 40 research/live core checks passed.
- 11 existing frontend utility tests passed; TypeScript noEmit passed with dependencies from earlier uploaded archive.
- All non-account main Java sources compiled against actual Spring Boot 4.2/Spring 7.1 libraries extracted from earlier uploaded executable JAR.
- Vite production build attempted, blocked by missing @rollup/rollup-linux-x64-gnu. No lockfile/dependency modifications.
- Maven, Spring Security dependencies, PostgreSQL server and Windows PowerShell unavailable in this environment. Account controller compilation, full Maven/PG, V11 migration, actual scheduler/Telegram, Windows scripts and browser runtime remain unverified. No broker or Telegram requests performed.

Prior v0.6.0 defect discovered in committed test: authenticated advanced-analysis assertion had been replaced by a duplicate GET /api/stocks while debugging 404. Test profile uses in-memory stock repository; JDBC fixture was absent there. Restore assertion and mirror fixture with identical ID; strengthen list assertion. No production security/market API changes. V11 migration-count assertion updated in existing PG job test.

Local gates:
1. Run check-baseline.ps1 with isolated PG credentials. Expected 265 Maven tests (existing integration method expanded), 118 standalone checks (42+40+36), 11 frontend tests = 394 checks/tests counted by existing convention. Zero failures/errors/skips; both builds successful.
2. Expanded PG security integration verifies restored v0.6 endpoint, ownership, CSRF, empty/filled backtest, no confirmation => waiting, synthetic 120-session baseline, next session transition, dedup, local-only and private events. No live transport. Test synthetic calendar is intentionally not a real NSE calendar.
3. Backup main DB; start ReadOnly; V11 success and two new tables; verify previous accounts, stocks, candles, watchlists and preferences preserved.
4. Browser: create EMA_RSI strategy for stored daily history, backtest 250 bars, inspect equity/trades and cost assumption, verify other account cannot read it; enable daily monitoring manually and expect WAITING if confirmations missing. Intraday rule can be backtested with daily gate but cannot monitor. Disable/delete test strategy if desired.
5. Do not enable real Telegram until operator permissions, private chat ownership, isolated transport/failure tests and confirmed data are available. Actual send, crash recovery, race/scale testing and full intraday confirmation remain open.

No final release or production certification. Prior v0.4–v0.6 activation gates retained.
