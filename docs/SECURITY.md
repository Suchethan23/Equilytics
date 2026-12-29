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
