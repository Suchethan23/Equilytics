package com.equilytics.strategy;

import com.equilytics.marketdata.entity.CandleInterval;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.time.*;
import java.util.*;

@Component
final class StrategyData {
    private static final ZoneId IST=ZoneId.of("Asia/Kolkata");
    private final JdbcTemplate jdbc;
    StrategyData(JdbcTemplate jdbc){this.jdbc=jdbc;}
    record Window(List<StrategyCore.Bar> bars,int confirmedCount) {}
    // Research uses stored observations and verified session closes when available; otherwise
    // normal session end is a time-completion estimate, NOT provider finality.
    Window research(long stock,CandleInterval interval,int limit,Instant now){
        var rows=jdbc.query("""
            SELECT c.candle_time,c.open_price,c.high_price,c.low_price,c.close_price,c.volume,
                   s.closes_at, d.candle_id IS NOT NULL AS confirmed
            FROM candles c JOIN stocks t ON t.id=c.stock_id
            LEFT JOIN exchange_sessions s ON s.exchange=t.exchange AND s.session_date=(c.candle_time AT TIME ZONE 'Asia/Kolkata')::date
            LEFT JOIN daily_candle_confirmations d ON d.candle_id=c.id
            WHERE c.stock_id=? AND c.candle_interval=? AND c.candle_time<?
            ORDER BY c.candle_time DESC LIMIT ?
            """,(r,i)->{
                Instant time=r.getObject(1,OffsetDateTime.class).toInstant();
                var verified=r.getObject(7,OffsetDateTime.class);
                Instant close=verified==null?time.atZone(IST).toLocalDate().atTime(15,30).atZone(IST).toInstant():verified.toInstant();
                Instant end=interval==CandleInterval.ONE_DAY?close:time.plus(interval.duration());
                if(end.isAfter(close))end=close;
                if(!end.isAfter(time)||end.isAfter(now))return null;
                return new Row(new StrategyCore.Bar(time,end,r.getDouble(2),r.getDouble(3),r.getDouble(4),r.getDouble(5),r.getLong(6)),r.getBoolean(8));
            },stock,interval.name(),now.atOffset(ZoneOffset.UTC),limit+1);
        var bars=new ArrayList<StrategyCore.Bar>();int confirmed=0;
        for(var row:rows.reversed())if(row!=null){bars.add(row.bar());if(row.confirmed())confirmed++;}
        if(bars.size()>limit){bars.removeFirst(); // recount only when a row was removed
            confirmed=(int)rows.stream().filter(Objects::nonNull).limit(limit).filter(Row::confirmed).count();}
        return new Window(List.copyOf(bars),confirmed);
    }
    private record Row(StrategyCore.Bar bar,boolean confirmed){}
    record Confirmed(LocalDate session,LocalDate previous,List<StrategyCore.Bar> bars){}
    // Require a complete recent calendar, a recent closed target and 120 consecutive
    // explicitly confirmed sessions with matching current identity. No provider calls.
    Optional<Confirmed> confirmed(long stock,Instant now){
        LocalDate today=now.atZone(IST).toLocalDate(),from=today.minusDays(7);
        var utc=now.atOffset(ZoneOffset.UTC);
        var exchange=jdbc.query("""
            SELECT s.exchange FROM stocks s WHERE s.id=? AND s.active AND s.exchange='NSE'
              AND s.isin IS NOT NULL AND s.symbol_token IS NOT NULL
              AND NOT EXISTS(SELECT 1 FROM instrument_master_reviews r WHERE r.stock_id=s.id AND r.run_id=(
                  SELECT id FROM instrument_master_runs WHERE exchange=s.exchange ORDER BY id DESC LIMIT 1))
              AND NOT EXISTS(SELECT 1 FROM stocks t WHERE t.exchange=s.exchange AND t.id<>s.id AND t.symbol_token=s.symbol_token)
            """,(r,i)->r.getString(1),stock);
        if(exchange.isEmpty())return Optional.empty();
        String ex=exchange.getFirst();
        int verified=jdbc.queryForObject("""
            SELECT count(*) FROM exchange_calendar_days d LEFT JOIN exchange_sessions s USING(exchange,session_date)
            WHERE d.exchange=? AND d.session_date BETWEEN ? AND ? AND d.verified_at BETWEEN ? AND ?
              AND ((d.trading_day AND d.closes_at=s.closes_at AND (s.closes_at AT TIME ZONE 'Asia/Kolkata')::date=d.session_date)
                OR (NOT d.trading_day AND s.closes_at IS NULL))
            """,Integer.class,ex,from,today,utc.minusDays(30),utc);
        if(verified!=8)return Optional.empty();
        var sessions=jdbc.query("""
            SELECT d.session_date,d.closes_at FROM exchange_calendar_days d JOIN exchange_sessions s USING(exchange,session_date)
            WHERE d.exchange=? AND d.trading_day AND d.closes_at=s.closes_at AND d.closes_at<=?
              AND d.session_date<=? AND d.verified_at<=?
            ORDER BY d.session_date DESC LIMIT 120
            """,(r,i)->new Session(r.getObject(1,LocalDate.class),r.getObject(2,OffsetDateTime.class).toInstant()),ex,utc,today,utc);
        if(sessions.size()!=120||sessions.getFirst().date().isBefore(from)||sessions.getFirst().close().isAfter(now.minus(Duration.ofHours(1))))return Optional.empty();
        var first=sessions.getLast().date();var last=sessions.getFirst().date();
        long days=java.time.temporal.ChronoUnit.DAYS.between(first,last)+1;
        if(days>365)return Optional.empty();
        int covered=jdbc.queryForObject("""
            SELECT count(*) FROM exchange_calendar_days d LEFT JOIN exchange_sessions s USING(exchange,session_date)
            WHERE d.exchange=? AND d.session_date BETWEEN ? AND ? AND d.verified_at<=?
            AND ((d.trading_day AND d.closes_at=s.closes_at AND (s.closes_at AT TIME ZONE 'Asia/Kolkata')::date=d.session_date)
                OR (NOT d.trading_day AND s.closes_at IS NULL))
            """,Integer.class,ex,first,last,utc);
        if(covered!=days)return Optional.empty();
        var rows=jdbc.query("""
            SELECT d.session_date,c.candle_time,c.open_price,c.high_price,c.low_price,c.close_price,c.volume
            FROM daily_candle_confirmations d JOIN candles c ON c.id=d.candle_id
            JOIN stocks s ON s.id=d.stock_id
            WHERE d.stock_id=? AND d.exchange=s.exchange AND d.symbol=s.symbol AND d.isin=s.isin
            AND d.provider_token=s.symbol_token AND c.stock_id=s.id AND c.candle_interval='ONE_DAY'
            AND d.session_date BETWEEN ? AND ? ORDER BY d.session_date
            """,(r,i)->new ConfirmedRow(r.getObject(1,LocalDate.class),r.getObject(2,OffsetDateTime.class).toInstant(),
                r.getDouble(3),r.getDouble(4),r.getDouble(5),r.getDouble(6),r.getLong(7)),stock,first,last);
        if(rows.size()!=120)return Optional.empty();
        var bars=new ArrayList<StrategyCore.Bar>();
        for(int i=0;i<120;i++){
            var row=rows.get(i);var session=sessions.get(119-i);
            if(!row.date().equals(session.date())||!row.time().atZone(IST).toLocalDate().equals(row.date())||!session.close().isAfter(row.time()))return Optional.empty();
            bars.add(new StrategyCore.Bar(row.time(),session.close(),row.open(),row.high(),row.low(),row.close(),row.volume()));
        }
        return Optional.of(new Confirmed(last,sessions.get(1).date(),List.copyOf(bars)));
    }
    private record Session(LocalDate date,Instant close){}
    private record ConfirmedRow(LocalDate date,Instant time,double open,double high,double low,double close,long volume){}
}
