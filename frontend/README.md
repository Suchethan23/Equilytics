# Equilytics frontend

A React + TypeScript research workspace for the existing Equilytics Spring Boot backend. This is the complete source for the first frontend release, not a replacement for the Java backend. It is intentionally local-only until authentication and authorization exist.

## Start on Windows (PowerShell)

1. Stop Vite if it is running. Back up your existing `frontend` directory or commit its changes. Extract this archive so that `frontend/package.json` is directly inside the existing Equilytics repository. Do not nest `frontend/frontend` or overwrite the backend `src/` directory. The archive has no `node_modules` or lockfile; npm generates a fresh lockfile on installation.
2. Start the backend from the repository root, in a terminal with Java 21 and your existing database environment variables. SmartAPI can remain disabled for stored-data research:

   ```powershell
   $env:ANGEL_ENABLED = 'false'
   .\mvnw.cmd spring-boot:run
   ```

   Enable SmartAPI and supply your existing broker credentials **only in the backend terminal** if you want to use quotes, sync or backfill. Never place credentials in frontend source, VITE_ variables or browser storage.
3. In a second terminal, from the repository root:

   ```powershell
   cd frontend
   npm install
   npm test
   npm run build
   npm run dev
   ```

   Open **http://127.0.0.1:5173**. Node 22.13.0 meets the pinned Vite 7 engine requirement. The archive uses Vite 7 rather than the user's newer starter version to target a known Node 22-compatible toolchain. The Vite development and preview servers bind to loopback only. `npm run preview` serves the built frontend locally on 4173, with the same development API proxy. It is not a production deployment server.

## What works with the existing API

- Overview: actual instrument counts, stock API status, saved instruments.
- Stock explorer: client-side symbol/company/sector search, exchange and active-state filters, pagination, links to stock details.
- Stock details: eight supported candle intervals, selectable result count, interactive OHLC candlestick chart with SMA, EMA, Supertrend, volume, RSI, MACD and BUY/SELL markers. Indicator values and strategy signals come from Java, not duplicate JS algorithms.
- Quote: explicitly request latest available provider quote; previous close is the API's `close` field. Feed timestamp is shown as returned, not assumed to be a fresh trade. Stored daily close is available without SmartAPI.
- Historical operations: sync and backfill using the selected interval, with validation, no automatic write retries and analysis cache invalidation. Limits mirror the proposed backend limits (1,827 days daily / 30 days intraday); server-side validation remains authoritative. Dates entered in IST are converted to UTC ISO timestamps, and the end of today is capped at now.
- Performance: trailing daily, weekly, monthly, annual and YTD **price** returns from stored completed daily bars. These are not comparisons of completed calendar-period returns or total returns. A baseline is the last available close on or before the anchor, at most seven days earlier; absent baselines display a dash. The one-day comparison is the previous stored bar. Corporate actions and missing trading sessions are not independently adjusted/verified. Daily timestamps are interpreted in Asia/Kolkata.
- Volume: latest daily volume, prior 20-bar average, relative volume and previous-bar change.
- Watchlist: local browser storage of stock IDs; no user identity or server persistence.
- Signal monitor: manually evaluate stored latest Supertrend signals for up to 20 watchlisted instruments at one selected interval. This does not schedule market requests or send alerts.
- Data management: explicit instrument master import (uses the backend's configured file path).
- Settings: local configuration and integration status.

## Not implemented yet

User registration/login, server-side watchlists, Telegram linking/delivery, scheduled market-data and signal evaluation, licensed news ingestion and sentiment scoring require backend features that do not exist yet. Their navigation destinations are clearly labeled as planned. No fake login, fake news, fake notifications or sample market data are used. Stock CRUD remains available through the backend API; this frontend is a research workspace, not a full admin console. No trading/order APIs are used.

## API contract

| Method | Path | Used for |
|---|---|---|
| GET | `/api/stocks` | Overview, explorer, watchlist |
| GET | `/api/stocks/{id}` | Stock detail |
| GET | `/api/stocks/{id}/analysis?interval=...&limit=...` | Candles and indicators, performance and signals |
| GET | `/api/stocks/{id}/quote` | On-demand quote |
| POST | `/api/stocks/{id}/candles/sync?interval=...&lookbackDays=...` | Incremental sync |
| POST | `/api/stocks/{id}/candles/backfill?interval=...&from=...&to=...` | Historical backfill |
| POST | `/api/instruments/import` | Import local instrument master |

Analysis query parameters also include `smaPeriod`, `emaPeriod`, `rsiPeriod`, `macdFast`, `macdSlow`, `macdSignal`, `supertrendAtrPeriod`, `supertrendFactor`. All API paths are relative; Vite proxies `/api` to `http://127.0.0.1:8080`. No CORS change is required for local development. In production configure a same-origin reverse proxy or serve the compiled SPA through Spring Boot with a history fallback for frontend routes (never rewrite `/api` routes).

## Files

- `src/api/`: Axios client, error handling and typed backend requests
- `src/types/`: backend response contracts
- `src/utils/`: IST date handling, returns, volume and formatting
- `src/hooks/`, `src/components/`: shared state, chart, tables, indicator and history controls
- `src/layouts/`: responsive navigation shell
- `src/pages/`: dashboard, explorer, detail, signals, data management and planned modules
- `src/index.css`: Tailwind entry plus custom dark responsive styling
- `tests/analytics.test.ts`: pure utility regression tests

## Verification and limitations

Seven utility tests passed under Node 22.16 in the creation environment. The pure utility modules passed strict TypeScript checking, and all source/test TS/TSX files passed TypeScript syntax/transpilation checks. The npm registry was inaccessible in that environment, so dependency installation, complete dependency-aware type checking, Vite production bundling and browser/live-backend testing could not be performed. Run the commands above on your machine before committing. Package versions are pinned; `npm install` will generate `package-lock.json` (commit it after verification).

Manual acceptance checklist:

- Overview shows actual stocks; stop Spring Boot and refresh to check the error state.
- Search RELIANCE; select its detail page; daily chart should show existing historical bars and indicators. Try an interval with no stored data.
- Toggle chart overlays and change indicator settings; verify the API returns the chosen parameters.
- Star a stock; reload; open Watchlist and evaluate stored signals.
- With SmartAPI enabled, request a quote once; test a small historical sync/backfill and verify PostgreSQL count/duplicates. A timed-out write may still complete server-side; refresh before retrying.
- With SmartAPI disabled, quote/sync/backfill errors should be understandable and stored analysis should still work.
- Check narrow-screen navigation, then `npm run build` and `npm run preview`.

The backend remains the source of truth. Frontend limits and the in-browser write guard are not authorization or server-side concurrency controls. Before exposing the application, implement authentication, authorization, CSRF/session strategy, rate limits, upstream error sanitization, licensing checks and production deployment configuration. Lightweight Charts attribution is enabled; retain required attribution and review third-party licenses before redistribution.
