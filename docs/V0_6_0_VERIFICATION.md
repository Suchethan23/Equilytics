# v0.6.0 verification report

Actual packaging checks (Linux, Java 21, Node 22):
- 40 standalone research core checks passed: Bollinger/ADX/StochRSI/OBV/VWAP/relative-volume reference values, missing history/flat data, LTP binary decoding and invalid frames, duplicate/out-of-order ticks, sampled OHLC and bounded retention.
- Existing standalone NSE adapter and reference checks passed 17 + 25 = 42.
- Frontend utility tests 11/11 passed (seven existing + four comparison tests). TypeScript `tsc --noEmit` passed using dependencies from the owner's prior Windows archive; dependency manifests unchanged.
- All non-account production Java source compiled using actual Spring libraries extracted from the owner's earlier executable JAR. This includes all new analytics/live classes. Account module including modified security matcher not compiled here: Spring Security jars unavailable. No temporary stubs used.
- Frontend production build attempted: Windows dependency tree lacks Linux Rollup native package. No dependency bypass or lockfile change.
- Full Maven/JUnit and PostgreSQL unavailable here. Expanded existing security integration test includes anonymous rejection, entitled stored analytics, limit rejection, regular-user live denial and disabled admin pilot. Auth test and local Windows scripts not executed here. Live provider handshake, actual tick feed, browser interaction, production load/security and reconnection not verified. No live provider calls or database changes performed.
- Archive diff checked against committed baseline; V1–V10, existing market data service, repository and indicator algorithm files unchanged. No new dependency or migration. No generated dependencies, local data, credential files or Git metadata included.

Expected local regression: 265 backend tests (six PostgreSQL methods), 82 standalone checks, 11 frontend tests, both production builds; no skips/errors/failures. These are expectations, not results. See V0_6_0.md for acceptance and open gates.
