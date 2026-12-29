package com.equilytics.marketdata.jobs;

import com.equilytics.stock.entity.Stock;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/** Prevent provider calls against ambiguous instrument identities; stored data remains readable. */
@Component
@Profile("!test")
public final class InstrumentIdentityGuard {
    private final JdbcTemplate jdbc;
    public InstrumentIdentityGuard(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public boolean blocked(Stock stock) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM instrument_master_reviews r WHERE r.stock_id=? AND r.run_id=(
                    SELECT id FROM instrument_master_runs WHERE exchange=? ORDER BY id DESC LIMIT 1))
                OR EXISTS(SELECT 1 FROM stocks s WHERE s.exchange=? AND s.symbol_token=? AND s.id<>?)
                """,Boolean.class,stock.getId(),stock.getExchange().name(),stock.getExchange().name(),stock.getSymbolToken(),stock.getId()));
    }
    public void requireVerified(Stock stock) {
        if(blocked(stock)) throw new ResponseStatusException(HttpStatus.CONFLICT,"Instrument identity requires review before provider requests");
    }
}
