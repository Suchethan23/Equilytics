package com.equilytics.smartapi.http;

import com.equilytics.smartapi.exception.SmartApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.*;

/** Local safety budget, not a claim about Angel One's contractual quota. Counts attempts before sending. */
public final class HistoricalRequestBudget {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final int max;
    private final boolean enabled;
    private static final ZoneId ZONE=ZoneId.of("Asia/Kolkata");
    public HistoricalRequestBudget(JdbcTemplate jdbc,Clock clock,int max,boolean enabled) {
        if(max<1 || max>100000) throw new IllegalArgumentException("Historical request budget must be 1..100000");
        this.jdbc=jdbc;this.clock=clock;this.max=max;this.enabled=enabled;
    }
    private LocalDate today(){return clock.instant().atZone(ZONE).toLocalDate();}
    public Instant nextReset(){return today().plusDays(1).atStartOfDay(ZONE).toInstant();}
    public boolean available(){return !enabled || used()<max;}
    public int used(){return !enabled?0:jdbc.queryForObject("SELECT COALESCE((SELECT requests FROM market_data_request_budget WHERE provider='ANGEL_HISTORY' AND budget_date=?),0)",Integer.class,today());}
    public int limit(){return max;}
    public void reserve(){
        if(!enabled)return;
        var rows=jdbc.query("""
                INSERT INTO market_data_request_budget(provider,budget_date,requests) VALUES ('ANGEL_HISTORY',?,1)
                ON CONFLICT(provider,budget_date) DO UPDATE SET requests=market_data_request_budget.requests+1
                WHERE market_data_request_budget.requests<? RETURNING requests
                """,(r,n)->r.getInt(1),today(),max);
        if(rows.isEmpty())throw new Exhausted();
    }
    public static final class Exhausted extends SmartApiException {
        public Exhausted(){super("Local historical request budget exhausted",400,null);}
    }
}
