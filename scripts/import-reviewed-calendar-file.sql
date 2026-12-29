-- Explicitly reviewed dates only; default rollback. Run from prepared directory.
\set ON_ERROR_STOP on
\if :{?apply}
\else
  \set apply false
\endif
BEGIN ISOLATION LEVEL READ COMMITTED;
SET LOCAL lock_timeout='5s';
SET LOCAL statement_timeout='30s';
CREATE TEMP TABLE calendar_import (
    exchange varchar(20) NOT NULL, session_date date NOT NULL,
    trading_day boolean NOT NULL, closes_at timestamptz,
    source_reference varchar(500) NOT NULL, PRIMARY KEY(exchange,session_date)
) ON COMMIT DROP;
\copy calendar_import FROM 'reviewed-calendar.csv' WITH (FORMAT csv, HEADER MATCH, FORCE_NULL (closes_at))
\ir import-verified-calendar.sql
SELECT count(*) AS reviewed_days, count(*) FILTER (WHERE trading_day) AS trading_days FROM calendar_import;
\if :apply
  COMMIT;
\else
  ROLLBACK;
  \echo Calendar dry run rolled back.
\endif
