# Product requirements

Equilytics is a multi-user stock research and analytics platform, not an order execution system. Owner priorities: stable architecture, security, production quality, future extensibility and incremental delivery.

- NSE first, BSE later. Automatically discover new listings and safely reconcile changes to symbols, tokens and trading status; preserve history.
- Maintain daily OHLCV for all eligible active instruments; support on-demand historical backfill and prioritized intraday updates. Show coverage, freshness and failures. Shared data across users.
- Stock research: price/volume charts, indicators, configurable strategies, WoW/MoM/YoY and other performance comparisons, relative volume, benchmarks, corporate actions, news and sentiment. Distinguish trailing returns from calendar-period comparisons and raw from adjusted data.
- Secure login, user-specific watchlists/preferences and alert rules. Admin-only ingestion operations. No cross-user access.
- Telegram: link account securely; notify on confirmed selected-timeframe strategy transitions, deduplicate events, retry deliveries and record status; avoid notifications on initial baseline unless opted in. No order placement.
- Modern responsive accessible UI, clear errors, stale-data indicators and predictable performance. Market data licensing and privacy requirements must be confirmed before multi-user/public rollout.

Acceptance criteria for each feature must be specified before coding; future scope is not a claim of implementation.
