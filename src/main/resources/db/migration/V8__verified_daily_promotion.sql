-- Operator-approved daily evidence. Existing candles remain unverified; no backfill or rewrite.
CREATE TABLE daily_feed_promotions (
    batch_id BIGINT PRIMARY KEY REFERENCES daily_feed_batches(id),
    finality_reference VARCHAR(500) NOT NULL CHECK (length(btrim(finality_reference)) > 0),
    reviewer_reference VARCHAR(500) NOT NULL CHECK (length(btrim(reviewer_reference)) > 0),
    promoted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    inserted_count INTEGER NOT NULL CHECK (inserted_count >= 0),
    matched_count INTEGER NOT NULL CHECK (matched_count >= 0),
    CHECK (inserted_count + matched_count BETWEEN 1 AND 10000)
);
CREATE TABLE daily_candle_confirmations (
    candle_id BIGINT PRIMARY KEY REFERENCES candles(id),
    batch_id BIGINT NOT NULL REFERENCES daily_feed_promotions(batch_id),
    stock_id BIGINT NOT NULL REFERENCES stocks(id),
    exchange VARCHAR(20) NOT NULL CHECK (exchange IN ('NSE','BSE')),
    session_date DATE NOT NULL,
    symbol VARCHAR(50) NOT NULL,
    series VARCHAR(10) NOT NULL CHECK (series = 'EQ'),
    isin VARCHAR(12) NOT NULL,
    provider_token VARCHAR(50) NOT NULL CHECK (provider_token ~ '^[0-9]{1,50}$'),
    identity_reference VARCHAR(500) NOT NULL CHECK (length(btrim(identity_reference)) > 0),
    FOREIGN KEY (batch_id,symbol,series) REFERENCES daily_feed_rows(batch_id,symbol,series),
    UNIQUE(batch_id,symbol,series),
    UNIQUE(stock_id,session_date)
);
CREATE INDEX idx_daily_confirmations_exchange_date ON daily_candle_confirmations(exchange,session_date);

-- The existing JDBC upsert remains valid for unconfirmed bars and identical confirmed bars.
-- Conflicting provider writes fail the transaction rather than silently overwrite approved data.
CREATE FUNCTION protect_confirmed_daily_candle() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    protected_id bigint;
BEGIN
    IF TG_OP <> 'INSERT' THEN
        IF EXISTS (SELECT 1 FROM daily_candle_confirmations WHERE candle_id=OLD.id) THEN
            IF TG_OP = 'DELETE' THEN
                RAISE EXCEPTION USING ERRCODE='EQ001', MESSAGE='Confirmed daily candle requires explicit reconciliation';
            END IF;
            IF NEW IS DISTINCT FROM OLD THEN
                RAISE EXCEPTION USING ERRCODE='EQ001', MESSAGE='Confirmed daily candle requires explicit reconciliation';
            END IF;
        END IF;
    END IF;
    IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
    IF NEW.candle_interval = 'ONE_DAY' THEN
        SELECT candle_id INTO protected_id FROM daily_candle_confirmations
        WHERE stock_id=NEW.stock_id AND session_date=(NEW.candle_time AT TIME ZONE 'Asia/Kolkata')::date;
        IF protected_id IS NOT NULL THEN
            IF TG_OP = 'UPDATE' AND protected_id <> OLD.id THEN
                RAISE EXCEPTION USING ERRCODE='EQ001', MESSAGE='Confirmed daily candle requires explicit reconciliation';
            END IF;
            IF TG_OP = 'INSERT' AND NOT EXISTS (
                SELECT 1 FROM candles c WHERE c.id=protected_id AND c.candle_time=NEW.candle_time
                AND c.stock_id=NEW.stock_id AND c.candle_interval=NEW.candle_interval
                AND (c.open_price,c.high_price,c.low_price,c.close_price,c.volume) IS NOT DISTINCT FROM
                    (NEW.open_price,NEW.high_price,NEW.low_price,NEW.close_price,NEW.volume)
            ) THEN
                RAISE EXCEPTION USING ERRCODE='EQ001', MESSAGE='Confirmed daily candle requires explicit reconciliation';
            END IF;
        END IF;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER protect_confirmed_daily_candle
BEFORE INSERT OR UPDATE OR DELETE ON candles
FOR EACH ROW EXECUTE FUNCTION protect_confirmed_daily_candle();
