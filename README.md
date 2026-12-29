# Equilytics

Java 21 / Spring Boot 4.2.0, PostgreSQL, React / TypeScript. Local research workspace; **not authorized for public or multi-user deployment yet**. See [AGENTS.md](AGENTS.md), [architecture](docs/ARCHITECTURE.md), [roadmap](docs/ROADMAP.md), [development status](docs/DEVELOPMENT_STATUS.md), and [market data engine setup](docs/MARKET_DATA_ENGINE.md).

## Run locally (Windows PowerShell)

Use your existing PostgreSQL database and process environment (`DB_PASSWORD`, optional `DB_URL`, `DB_USERNAME`). Do not store actual credentials in Git. In the root, `./mvnw.cmd clean test` then `./mvnw.cmd spring-boot:run`. Flyway applies additive V4. In `frontend`, use `npm ci`, `npm test`, `npm run build`, `npm run dev`. Visit `http://127.0.0.1:5173`. The backend is loopback only on port 8080. All new automated provider operations are disabled by default.

Use `scripts/check-baseline.ps1` for regression checks. Read the engine setup before enabling any live automation. Preserve your existing database, data directory and Git history when applying the update.

Phase 19A local startup and V6 verification: see [docs/PHASE_19.md](docs/PHASE_19.md). Windows DPAPI scripts reuse previously saved credentials; provider-disabled mode is the default. No market-wide automation or public deployment.

Phase 19B.1: see [safe daily feed staging and rollout](docs/PHASE_19B.md) and [verification](docs/PHASE_19B_VERIFICATION.md). Market-wide automation remains disabled.
