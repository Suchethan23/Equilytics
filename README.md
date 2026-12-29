# Equilytics

Java 21 / Spring Boot 4.2.0, PostgreSQL, React / TypeScript. Local research workspace; **not authorized for public or multi-user deployment yet**. See [AGENTS.md](AGENTS.md), [architecture](docs/ARCHITECTURE.md), [roadmap](docs/ROADMAP.md), [development status](docs/DEVELOPMENT_STATUS.md), and [market data engine setup](docs/MARKET_DATA_ENGINE.md).

## Run locally (Windows PowerShell)

Use your existing PostgreSQL database and process environment (`DB_PASSWORD`, optional `DB_URL`, `DB_USERNAME`). Do not store actual credentials in Git. In the root, `./mvnw.cmd clean test` then `./mvnw.cmd spring-boot:run`. Flyway applies additive V4. In `frontend`, use `npm ci`, `npm test`, `npm run build`, `npm run dev`. Visit `http://127.0.0.1:5173`. The backend is loopback only on port 8080. All new automated provider operations are disabled by default.

Use `scripts/check-baseline.ps1` for regression checks. Read the engine setup before enabling any live automation. Preserve your existing database, data directory and Git history when applying the update.

Phase 19A local startup and V6 verification: see [docs/PHASE_19.md](docs/PHASE_19.md). Windows DPAPI scripts reuse previously saved credentials; provider-disabled mode is the default. No market-wide automation or public deployment.

Phase 19B.1: see [safe daily feed staging and rollout](docs/PHASE_19B.md) and [verification](docs/PHASE_19B_VERIFICATION.md). Market-wide automation remains disabled.

Phase 19B.2: see [operator-reviewed daily promotion](docs/PHASE_19B2.md) and [verification](docs/PHASE_19B2_VERIFICATION.md). Market-wide scheduling remains disabled; no live bulk source is configured.

## v0.4.0 candidate

See [file-driven market data guide](docs/V0_4_0.md) and [verification](docs/V0_4_0_VERIFICATION.md). Inspect the NSE report offline; authorized ingestion requires reviewed identity/calendar/finality evidence and local tests. Market-wide automation remains disabled.

The consolidated candidate now includes `plan-nse-session.ps1` and reviewed V9 reference/calendar workflows. See the same v0.4.0 guide; no intermediate release tag or public deployment.

## v0.5.0 candidate — authenticated local workspace
Login is now required. See [installation and first administrator bootstrap](docs/V0_5_0.md) and [verification](docs/V0_5_0_VERIFICATION.md). Do not expose the application publicly.


## v0.6.0 candidate
See [advanced research and live pilot](docs/V0_6_0.md) and [verification](docs/V0_6_0_VERIFICATION.md). Normal ReadOnly startup keeps live provider disabled. Existing login and database retained.

### v0.7.0 candidate
See [strategy workspace and rollout](docs/V0_7_0.md) and [verification](docs/V0_7_0_VERIFICATION.md). Backtests use stored observations; automatic confirmed daily monitoring and Telegram are opt-in. No trade execution.
