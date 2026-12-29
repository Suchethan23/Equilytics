# Deployment direction

Local: Java 21, PostgreSQL, Node 22.13.0 observed, npm 10.8.2 observed. Backend `./mvnw.cmd spring-boot:run`, frontend `npm run dev` from frontend. Vite proxy /api -> 127.0.0.1:8080. Set secrets in process environment without printing them. Disable SmartAPI for routine tests. `./mvnw.cmd clean package` and `npm run build` produce build artifacts; verify standalone JAR separately. Commit lockfile, not node_modules/dist/target.

Production (planned): HTTPS same-origin reverse proxy serving compiled frontend and API, private PostgreSQL, controlled migrations, separate runtime role, external secrets, health checks, metrics, sanitized logs, durable job workers, backup/restore, rolling deployment only after compatibility tests. Never use Vite dev server publicly. Confirm data licensing, auth and security gates before release. Capacity, hosting, domain, CI provider and SLOs are not yet selected.

## v0.5.0 candidate
Local-only authenticated workspace; bootstrap administrator as documented in V0_5_0.md. No internet exposure or production TLS/reverse proxy support yet.


## v0.6.0
No schema/dependency change. Keep loopback only. Normal startup disables live pilot; optional explicit stock/date flags only after authorized regular-session evidence and local verification. Stop backend to stop connection. See V0_6_0.md.

## v0.7.0
Normal ReadOnly/History startup unchanged; monitoring and Telegram off. Optional `-EnableStrategyMonitor` uses confirmed daily data only. Telegram requires operator-bound admin/private chat and DPAPI token; see V0_7_0.md. Do not enable before local verification and authorization. Backup before V11; do not downgrade applied migrations by editing SQL.
