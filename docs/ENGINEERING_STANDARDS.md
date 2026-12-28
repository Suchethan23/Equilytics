# Engineering standards

For every feature: inspect current implementation and tests; document requirement and affected contracts; identify security, concurrency and data integrity risks; propose smallest compatible design; implement; test; review diff; update docs; commit after owner review. Architectural or breaking changes require approval and ADR. No unrelated formatting churn.

Java: constructor injection, clear service boundaries, immutable value objects where practical, explicit transaction boundaries, parameterized SQL, bounded requests, deterministic Clock-based tests. Preserve indicator formulas and semantics unless a separately approved correction includes reference fixtures. Use stable domain IDs. Handle null, missing, stale and invalid data explicitly.

React: strict TypeScript, typed API layer, query keys including stock/interval/settings, cancellation for obsolete requests, no duplicate fetching loops, accessible labels and keyboard navigation, responsive layout, clear loading/empty/error/stale states. Keep secrets and authorization decisions on server. Do not use fake data as live data. Use safe rendering for external news text. Avoid broad state or CSS rewrites.

Database: append Flyway migrations, constraints and indexes justified by access patterns, review lock and backfill cost, test upgrade from prior schema, preserve existing data, use expand/migrate/contract for breaking schema evolution. Prefer forward fixes; rollback plan includes tested restore or compatible deployment. Never edit V1-V3 already applied.

Release: no skipped security gates; no unreviewed dependency upgrades; lockfiles committed; reproducible builds; scan dependencies and secrets; report limitations. Feature flags default off for unfinished features. Public launch requires documented operational readiness, security testing and licensing review.
