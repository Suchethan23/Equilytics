ALTER TABLE candles
    ALTER COLUMN open_price TYPE NUMERIC
        USING open_price::NUMERIC,

    ALTER COLUMN high_price TYPE NUMERIC
        USING high_price::NUMERIC,

    ALTER COLUMN low_price TYPE NUMERIC
        USING low_price::NUMERIC,

    ALTER COLUMN close_price TYPE NUMERIC
        USING close_price::NUMERIC;