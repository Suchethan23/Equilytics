# v0.5.0 candidate verification

Actual packaging-environment checks (Java 21 / Node 22):
- 42 existing standalone market adapter/reference/calendar checks passed (17 + 25).
- 12 temporary standalone smoke assertions for account input rules and bounded attempt budget passed. This does not exercise BCrypt or Spring Security.
- Java compilation of existing production source plus new WorkspaceService, AccountRules and AttemptBudget passed using libraries extracted from the owner's earlier executable JAR. Five new Spring Security-dependent classes were excluded; full backend compilation is NOT verified.
- Frontend `tsc --noEmit` and all seven existing analytics utility tests passed. No browser interaction test executed.
- Frontend production build blocked: available dependency tree is Windows-specific and lacks Linux Rollup native module; no lockfile or dependency bypass performed.
- Maven not installed, wrapper dependency download unavailable (DNS/network), Spring Security jars unavailable, no PostgreSQL server. New JUnit tests and full V10 PostgreSQL/MVC security test are authored but NOT run here. Windows bootstrap script unexecuted here. Local consolidated verification required before use.
- New tests: AccountRulesTest (3 methods) and PostgresWorkspaceSecurityTest (1 method, actual session/CSRF, ownership, admin access, password revocation, disable, preferences, synthetic data). Expected 264 JUnit tests, 6 PostgreSQL test methods, zero skips. Existing 260 tests previously passed at baseline; not claimed passed after security changes.
- Source comparison: existing V1–V9 and all existing market/analysis Java business logic unchanged; LocalApiGuard order strengthened; additive account module; no npm dependency changes. Maven adds Boot-managed security starter and security-test. ZIP excludes local data, credentials, .git, generated artifacts and dependencies.

Open gates: full backend compile, V10 integration, real browser login/logout, default shared-data deny check, account isolation and security tests, dependency vulnerability review, email verification/recovery, MFA, distributed limits, production HTTPS/roles, recent-view and theme features. No production readiness claim. Existing v0.4.0 market acquisition and reconciliation gaps remain open; no data permissions inferred.

## Recovery continuation

Owner verified full production/test compilation, V10 in isolated PostgreSQL, and the corrected full MVC security test (1 passed, zero skips). The initial missing DirtiesContext import and MockMvc requested-session-ID simulation were corrected in the owner archive and preserved. Owner reported main V10 administrator creation and a local password comparison returning false. No authentication configuration change is needed for a forgotten password.

Recovery overlay: standalone offline admin reset, exact password confirmation for bootstrap, unit confirmation test and expanded PostgreSQL MVC test (recovery, rollback on audit failure, previous-password rejection, old-session revocation, new login and workspace preservation). No new migration/dependency. Expected 265 backend tests, six PostgreSQL methods, 42 adapter checks and seven frontend tests. Actual checks here: Java 21 compile of new recovery class against available Spring JDBC/transaction libraries and temporary crypto API signature stubs (not shipped; no BCrypt execution); six confirmation/policy smoke checks; 42 standalone market adapter checks; alternate-main launcher smoke using an earlier Boot executable JAR. No full Maven build, real PostgreSQL recovery, actual BCrypt reset or Windows PowerShell execution here. Local regression and runtime recovery remain required.
