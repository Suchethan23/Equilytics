package com.equilytics.marketdata.jobs;

import com.equilytics.stock.entity.Stock;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.*;

/** Explicit evidence for every calendar date in the scheduler lookup window. */
public final class CalendarCoverage {
    private final JdbcTemplate jdbc;
    CalendarCoverage(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public record Status(Stock.Exchange exchange, LocalDate fromDate, LocalDate throughDate,
                  int expectedDays, int verifiedDays, boolean complete) {}
    Status status(Stock.Exchange exchange, Instant now) {
        LocalDate through=now.atZone(ExchangeCalendarService.zone(exchange)).toLocalDate();
        LocalDate from=now.minus(Duration.ofDays(7)).atZone(ExchangeCalendarService.zone(exchange)).toLocalDate();
        int expected=(int)java.time.temporal.ChronoUnit.DAYS.between(from,through)+1;
        // Every day, including closed days, must have fresh evidence consistent with the session table.
        int verified=jdbc.queryForObject("""
                SELECT count(*) FROM exchange_calendar_days d
                LEFT JOIN exchange_sessions s USING(exchange,session_date)
                WHERE d.exchange=? AND d.session_date BETWEEN ? AND ?
                AND d.verified_at BETWEEN ? AND ?
                AND ((d.trading_day AND s.closes_at=d.closes_at AND
                      (s.closes_at AT TIME ZONE 'Asia/Kolkata')::date=d.session_date)
                     OR (NOT d.trading_day AND s.closes_at IS NULL))
                """,Integer.class,exchange.name(),from,through,
                JobStore.utc(now.minus(Duration.ofDays(30))),JobStore.utc(now));
        return new Status(exchange,from,through,expected,verified,verified==expected);
    }
}
