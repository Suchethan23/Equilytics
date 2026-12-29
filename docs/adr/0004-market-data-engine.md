# ADR 0004 — Shared exchange-aware data engine
Status: proposed; implementation design requires checkout audit and owner review.

Use existing provider/repository contracts and additive persistent job infrastructure. NSE daily coverage for all eligible active listings; BSE later; prioritize intraday by demand/alerts. Validate instrument snapshots and preserve stable IDs/history. Deduplicate jobs, bound concurrency, persist leases/retries, use exchange calendar, expose freshness and coverage. Prefer authorized bulk daily source if available; verify terms and limits first. Keep existing sync/backfill routes. No automatic deletion on missing master row. Alternative: synchronous loop rejected due to restart, rate-limit and concurrency risks. Exact schema, job API and worker semantics pending design review.

Implementation slice: V4 durable queue with single-worker PostgreSQL advisory lock and restart recovery, explicit verified sessions, local historical request budget, on-demand empty-chart history, validated local snapshot additions. No public deployment or distributed-worker guarantees. Bulk data, remote master acquisition, full reconciliation and provider licensing review remain pending. See MARKET_DATA_ENGINE.md for exact semantics and acceptance gates.

Phase 18 additive refinement: verified calendar daily target checks and post-close refresh evidence; no inference of intraday gaps or finality. Reuse existing job identities and provider budget. V5 lifecycle review audit, fixed-origin remote acquisition and guard for flagged instruments. No automated token/symbol remapping or delisting. Owner review and runtime gates pending. See PHASE_18.md.

Phase 19A additive operational controls: explicit date-level calendar evidence (30-day local verification expiry) gates new market-wide scheduling; per-stock pilot unchanged. Persist snapshot attempts with cooperating advisory lock and hourly retry floor; existing accepted runs and reviews retained. No new worker framework or provider. Pending authorized bulk source, official calendar acquisition, verified identity mappings and distributed fencing. See PHASE_19.md.

Phase 19B.1 additive quarantine tables and coverage query; no canonical bulk writes until authorized source, verified listing identity, provenance/finality and promotion policy are approved. Manual identity mutation restrictions are security fixes, not a new identity architecture.

Phase 19B.2 additive operator-only V8 promotion policy: insert missing or confirm identical daily candles, retain stable IDs, record per-row identity evidence and batch provenance. Conflicts fail closed; no correction path or automated promotion. Owner review and PostgreSQL verification required before use. No framework or storage contract replacement.

v0.4.0 candidate: offline source adapter reuses V7/V8; bulk file normalization and atomic local operator workflow do not replace persistent jobs. Future authorized acquisition and streaming remain separate provider adapters; no automatic promotion without evidence.

Additive v0.4.0 candidate extension: offline reference/calendar planning, explicit reviewed metadata enrichment audit V9, no automatic approval, no new runtime provider or network acquisition. Existing scheduler, repositories and APIs retained.
