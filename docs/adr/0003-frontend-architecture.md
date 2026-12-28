# ADR 0003 — React and TypeScript
Status: accepted by owner; frontend running locally.

Use React/TypeScript, Vite, Tailwind, TanStack Query, Axios, React Router and Lightweight Charts. Keep frontend in `frontend/`, backend root unchanged. Relative /api requests through local proxy; same-origin production preferred. Backend owns financial calculations and authorization. Current watchlist browser-local, not authenticated. No framework swaps without approval. Consequence: maintain API types, lockfile and build/test gates.
