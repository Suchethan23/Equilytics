# ADR 0002 — PostgreSQL persistence
Status: accepted direction, observed working locally.

Use Flyway for schema, JPA adapter for stocks, JDBC batch upserts for immutable candles, exact NUMERIC prices, unique stock/interval/time identity. Preserve domain repository interfaces and stock IDs. H2/in-memory for fast tests, dedicated PostgreSQL for real integration. No edits to applied migrations. Consequence: explicit SQL and transaction tests needed; future partitioning only with measured need.
