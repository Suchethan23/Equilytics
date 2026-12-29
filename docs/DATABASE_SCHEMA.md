# Database schema baseline

PostgreSQL, Flyway, UTC timestamps. Based on migrations previously supplied in conversation; verify with current migration files and `information_schema` before coding.

| Migration | Purpose |
|---|---|
| V1 | stocks table |
| V2 | candles table |
| V3 | change candle price precision to NUMERIC |

`stocks`: id BIGINT identity PK, symbol VARCHAR(50), company_name VARCHAR(255), exchange VARCHAR(20), isin VARCHAR(12) nullable, sector VARCHAR(100) nullable, symbol_token VARCHAR(50) nullable, active BOOLEAN, created_at TIMESTAMPTZ. Unique(symbol, exchange); index(exchange, active).

`candles`: id BIGINT identity PK, stock_id FK stocks(id), candle_interval VARCHAR(30), candle_time TIMESTAMPTZ, open_price/high_price/low_price/close_price NUMERIC, volume BIGINT nonnegative. Unique(stock_id, candle_interval, candle_time). JDBC batch upsert; existing data retained. Timestamp precision and provider timestamp semantics need tests.

`flyway_schema_history`: managed by Flyway, never edit manually.

Future additive tables (not implemented): exchange calendars, provider mappings and aliases, instrument master runs, market data jobs, coverage/sync state, latest quotes, corporate actions, users/roles, watchlists, alert rules, signal events, notification outbox. Exact schema and migration numbers require current checkout review. Preserve stock IDs and existing API contracts. No destructive changes without approved migration and backup/restore plan.

## V4 (new, not yet applied in user's environment)

`exchange_sessions` (exchange, session_date, closes_at); `market_data_jobs` (stable stock FK, interval, kind, request_date, bounded range, status, attempts, timestamps, count, error code), unique per kind/date and partial unique active per stock/interval; `instrument_master_runs` (exchange, SHA-256 snapshot, import counts); `market_data_request_budget` (provider, IST date, attempts). No V1–V3 edits. No destructive changes to stock or candle data. Calendar rows require verified source. Future identity/provider mappings remain proposed.

V5 adds `instrument_master_runs.source` (LOCAL default for prior rows, ANGEL_REMOTE for new remote runs) and `instrument_master_reviews` (run FK, nullable stock FK, observed symbol/token, reason, indexes). V1–V4 unchanged; no existing rows deleted. Review records are evidence, not authoritative lifecycle events. Latest accepted run determines provider request blocking. No automatic identity mutation.

V6 `exchange_calendar_days`: composite exchange/date PK, explicit trading_day, nullable close iff closed, source_reference, verified_at. `instrument_refresh_attempts`: identity PK, exchange/source/date, started/finished timestamps, constrained status, sanitized error code, optional accepted master run FK. No modifications to V1–V5 or existing data. New market-wide scheduling requires fresh, matching evidence for each date in the eight-date window. See PHASE_19.md.

V7 adds daily_feed_batches and daily_feed_rows, separate from canonical candles; source/authorization references, normalized-file hash, session and row count, constrained EQ OHLCV rows. Non-unique stocks(exchange,symbol_token) index supports duplicate detection. V1–V6 unchanged. No promotion or deletion.

V8 adds `daily_feed_promotions` (batch PK/FK, reviewer/finality evidence, counts) and `daily_candle_confirmations` (candle PK/FK, batch and staged-row FK, stock FK, exchange/session and identity snapshot). Unique stock/session and batch/row. Trigger protects confirmed daily candle values, keys and deletion; alternate daily timestamps blocked for confirmed sessions. No migration-time changes to existing candle rows. See PHASE_19B2.md.

v0.4.0 candidate uses V1–V8 unchanged. Existing V7/V8 tables hold normalized hash, raw and mapping hash references, approval and confirmations; no new migration.

V9 `instrument_reference_enrichments`: additive audit table for operator-reviewed metadata updates, with stable stock FK, session, symbol/token, previous/verified ISIN, previous/enriched company name, evidence and timestamp. No existing records rewritten by migration. Only missing ISINs and symbol-placeholder names may be enriched by the new transaction; stale identity or review conflicts reject.

## V10 candidate
`app_users` (unique normalized email, BCrypt hash, role, enabled, auth_version), `user_watchlists` (owner FK, unique name per owner), `user_watchlist_items` (list/stock composite PK), `user_preferences` (owner PK, validated indicator defaults), `account_audit_events` (actor/subject/event/time). Five new tables; V1–V9 unchanged; no stock/candle rewrite.

## V11 strategy workspaces
`user_strategies`: owner FK, stock FK, immutable rule config, monitor flag and last evaluated session/state. Unique owner/name. `strategy_signal_events`: strategy FK, unique strategy/session, previous/new state, delivery status/route fingerprint/timestamps. Owner deletion or explicit strategy deletion cascades private records only. No existing table changes or backfill. V1–V10 immutable. Expected 22 tables after V11 given prior 20-table baseline.
