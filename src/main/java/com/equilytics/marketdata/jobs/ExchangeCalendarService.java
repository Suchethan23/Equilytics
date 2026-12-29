package com.equilytics.marketdata.jobs;

import com.equilytics.stock.entity.Stock;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.*;
import java.util.Optional;

/** Explicit operator-verified exchange sessions only. No weekday/holiday guesses. */
final class ExchangeCalendarService {
    private final JdbcTemplate jdbc;
    ExchangeCalendarService(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    static ZoneId zone(Stock.Exchange exchange) {
        return switch (exchange) { case NSE, BSE -> ZoneId.of("Asia/Kolkata"); };
    }
    record Session(LocalDate date, Instant close) {}
    Optional<Session> latest(Stock.Exchange exchange, Instant now) {
        return jdbc.query("""
                SELECT session_date,closes_at FROM exchange_sessions
                WHERE exchange=? AND closes_at<=? AND closes_at>=?
                AND (closes_at AT TIME ZONE 'Asia/Kolkata')::date=session_date ORDER BY closes_at DESC LIMIT 1
                """, (r,n)->new Session(r.getObject(1,LocalDate.class),r.getObject(2,OffsetDateTime.class).toInstant()),
                exchange.name(),JobStore.utc(now.minus(Duration.ofHours(1))),JobStore.utc(now.minus(Duration.ofDays(7))))
                .stream().findFirst();
    }
}
