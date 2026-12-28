# Equilytics development instructions

Read `docs/ARCHITECTURE.md`, `docs/ENGINEERING_STANDARDS.md`, `docs/SECURITY.md`, `docs/API_CONTRACTS.md`, and `docs/DEVELOPMENT_STATUS.md` before modifying code. Read the relevant ADRs and actual source. The checked-out source and applied migrations are the implementation truth; documentation records intent and verified status. Resolve discrepancies explicitly, not by guessing.

- Preserve Java 21 / Spring Boot, React / TypeScript, PostgreSQL, Flyway, modular monolith, JPA stock storage and JDBC candle storage. No framework swaps, package moves, or broad refactors without an approved ADR.
- Preserve existing business logic, public method signatures, API payloads, stable stock IDs, and stored data. Additive changes first. Obtain explicit owner approval for breaking changes or architectural changes; security fixes must not be deferred merely for compatibility.
- Never weaken security, bypass dependency checks, hardcode credentials, expose tokens, or log sensitive request/response bodies. Treat external data as untrusted. Keep application local until release security gates pass.
- Design for multiple users, exchanges and providers; NSE is currently enabled, BSE is future scope. Shared market data is not user-specific. Watchlists, preferences and alert rules are private per user.
- Inspect current files before generating replacements. Make small scoped diffs. Explain impact, assumptions, migrations and rollback/recovery before implementation.
- Never edit an applied Flyway migration; append a new version. No destructive database operations without approval and verified backups.
- Run regression and new tests; report actual results, not inferred success. Test real PostgreSQL behavior separately from H2. Verify frontend typecheck/build and API integration.
- Update development status, contracts, roadmap, relevant ADRs and changelog in the same change. Review Git diff and secrets before commit/push. Never claim an unexecuted action succeeded.
- If repository state is unavailable, request the current relevant files or a sanitized snapshot; do not reconstruct current implementation from old chat or old ZIP alone.

See `docs/TESTING_STRATEGY.md` for release gates. No live broker calls in routine automated tests; no trading/order placement in scope.
