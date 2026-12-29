# Security requirements

Current status: local development only; no verified multi-user auth. Production launch blocked until controls below tested. Never assume private repository or localhost alone makes secrets safe.

- Secrets: DB_PASSWORD, ANGEL_API_KEY, ANGEL_CLIENT_CODE, ANGEL_PIN, ANGEL_TOTP_SECRET and future Telegram tokens server-side only. No values in Git, frontend, screenshots, logs or build artifacts. Rotate exposed secrets; review history. Use managed secrets in production.
- Auth: Spring Security, adaptive password hashing (Argon2id or BCrypt with calibrated cost), rate-limited login, generic auth failures, session rotation, logout/invalidation, secure recovery and verification. Prefer same-origin secure HttpOnly SameSite session cookies with CSRF protection; final ADR before implementation. Never store long-lived auth tokens in localStorage.
- Authorization: deny by default; explicit USER/ADMIN roles, ownership checks in service/data access, admin-only imports/backfills and job operations. Test IDOR and cross-user access. Never rely on frontend hiding buttons.
- Web/API: HTTPS, HSTS in production, CSP, XSS-safe rendering, controlled CORS, CSRF, bounded input/body sizes, rate limits and concurrency budgets. Parameterized SQL. Sanitize upstream errors; custom exception handlers must not leak internal details. No untrusted URLs fetched without allowlist/SSRF defenses.
- Data/provider: validate master files and candles; bound file size/decompression, check schema and provenance; fail closed on invalid snapshots. Respect broker/exchange terms and data redistribution permissions. No orders/trading. Avoid repeated login attempts; share provider rate budget across workers.
- Infrastructure: private DB, separate migration/runtime roles, least privilege, encrypted backups, restore drills, patching, dependency/secret scanning, sanitized audit logs and alerting. No public Vite dev server. Local bind 127.0.0.1; verify actual config.
- Telegram: one-time expiring linking tokens, verify account ownership, no secrets in notifications, dedup and retry; opt-out and deletion. News content treated as untrusted; no executable HTML.

Release requires threat model, negative security tests, dependency findings triaged, backup restore and operational incident plan. Security changes that restrict formerly open endpoints must be coordinated and documented, not bypassed for compatibility.

## Implemented local safeguards in V4 slice

Loopback host/origin/fetch-site guard for API, no forwarded-header trust, no-store/nosniff, approved HTTPS SmartAPI origin in Spring configuration, raw upstream body debug output removed, legacy TOTP print removed, generic provider errors, login cooldown, opt-in automation and persisted historical attempt cap. These intentionally tighten behavior without changing successful response payloads. Local CLI without Origin remains supported. No user authentication, role checks, public CSRF/session controls, quote quota or distributed security certification yet. Keep local only.

Phase 18: remote snapshot URL fixed to documented HTTPS endpoint, no redirects/credentials, bounded compressed/decoded size, timeouts and validation. Latest snapshot review blocks new broker requests for flagged stock IDs (manual sync/backfill/quote and background jobs); no automatic identity remap/deletion. Review evidence is not authoritative identity verification. Single-instance and local-only restrictions remain; do not bypass review or expose APIs publicly.

Phase 19A Windows scripts reuse DPAPI CurrentUser files outside repository, validate database login before startup, reject known configuration overrides, restore process env and force daily scheduling off. `ReadOnly` mode disables provider, not DB writes. No plaintext files; process memory and same-user malware risks remain. V6 operational status read-only, local guard retained. Existing manual import token update path requires authoritative reconciliation safeguards before production; do not use it to bypass identity review. No public deployment.

Phase 19B.1 restricts manual import to bootstrap, blocks changed token PATCH and direct creation with an existing token, and excludes duplicate tokens from provider eligibility. Local scheduled snapshot cannot supersede remote evidence. No distributed uniqueness guarantee; direct DB writes and internal service methods are trusted. Bulk staging is operator-only quarantine; no canonical writes or live feed. References are not proof of licensing. Keep local only.

Phase 19B.2: promotion is offline trusted DB operator only, no API. Require independently verified source/authorization, finality and per-row historical identity evidence. All-or-nothing insert/identical match; no auto remap or overwrite. V8 trigger blocks conflicting confirmed candle writes, sanitized 409 and terminal job conflict. No privileged DB tamper-resistance or production authorization claim. Do not disable trigger or bypass reviews.

v0.4.0 candidate: bounded strict CSV parsing, explicit dated identity evidence, local encrypted DB credential loading, dry-run default and explicit commit, hash references and existing V7/V8 validation. No licensed data or secrets in Git; no network acquisition or public write endpoint. Evidence authenticity and license are external operator responsibilities.

The v0.4.0 reference/calendar planner exports only local DB metadata in a read-only transaction. Drafts and candidate joins are not verification. Reviewed writes require explicit hash, source evidence, backup, stopped applications and opt-in commit; no provider credentials or network requests. Trusted DB owner can bypass these controls; production role separation remains pending. NSE website automated collection prohibited by published terms; authorized delivery required.

## v0.5.0 candidate security
Spring Security, BCrypt, session fixation protection, CSRF, local attempt budget, server-side role/ownership enforcement, auth_version revocation. Local HTTP only, HttpOnly SameSite Strict cookie, no JWT in localStorage. Default registration and USER shared data off. Bootstrap one-time process environment, no default credential. See V0_5_0.md for limitations (TLS, recovery, MFA, distributed controls, DB roles, dependency review and runtime testing pending).

Local administrator recovery (v0.5.0 continuation): offline trusted DB-owner operation only; exact password confirmation, BCrypt cost 12, atomic version increment and ADMIN_PASSWORD_RESET audit. No recovery HTTP endpoint. Bootstrap now requires confirmation. Production recovery and MFA remain pending.


## v0.6.0 pilot controls
New stored analytics follows existing read entitlement; live snapshots ADMIN only under existing market-data matcher and per-request revocation. No public subscription endpoint. Fixed TLS provider origin, credentials only in backend headers, no raw provider error logs, one explicit stock/date, calendar/identity gate, bounded frames/retries/retention. Default off and excluded from test profile. No live activation without permissions and operator verification. Production security and live transport integration tests remain open.

## v0.7.0
Private strategy endpoints reuse session/CSRF/expected-user guard and explicit shared-market entitlement; ownership in SQL. No user-supplied owner or destination. Telegram opt-in only for operator-selected enabled admin/private chat, DPAPI token, fixed HTTPS origin, no redirects or raw logs, fingerprint binding, durable claim and no ambiguous resend. No live broker calls or orders. Confirmed daily monitoring fails closed on missing calendar/identity/finality. Local-only; no production deployment certification.
