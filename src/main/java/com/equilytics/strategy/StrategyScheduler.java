package com.equilytics.strategy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
@EnableScheduling
@ConditionalOnProperty(name="equilytics.strategy.monitor-enabled",havingValue="true")
final class StrategyScheduler {
    private static final Logger log=LoggerFactory.getLogger(StrategyScheduler.class);
    private final StrategyService service;
    private final JdbcTemplate jdbc;
    private final TelegramRoute telegram;
    private long cursor;
    StrategyScheduler(StrategyService service,JdbcTemplate jdbc,TelegramRoute telegram){
        this.service=service;this.jdbc=jdbc;this.telegram=telegram;
    }
    @Scheduled(fixedDelay=60000,initialDelay=15000)
    public void evaluate(){
        try{
            var targets=service.targets(cursor);
            if(targets.isEmpty()){cursor=0;return;}
            for(var t:targets){
                cursor=t.id();
                try{service.evaluate(t.user(),t.id());}
                catch(RuntimeException e){log.warn("Strategy evaluation failed ({})",e.getClass().getSimpleName());}
            }
        }catch(RuntimeException e){log.warn("Strategy scheduler failed ({})",e.getClass().getSimpleName());}
    }
    private record Delivery(long id,String symbol,String exchange,String date,String state){}
    @Scheduled(fixedDelay=30000,initialDelay=20000)
    public void deliver(){
        try{
            // A crash after claim may have delivered; never retry an ambiguous request.
            jdbc.update("UPDATE strategy_signal_events SET delivery_status='UNKNOWN',delivery_updated_at=now() WHERE delivery_status='SENDING' AND delivery_updated_at<now()-interval '2 minutes'");
            jdbc.update("""
                UPDATE strategy_signal_events e SET delivery_status='EXPIRED',delivery_updated_at=now()
                WHERE e.delivery_status='PENDING' AND (e.created_at<now()-interval '24 hours' OR NOT EXISTS(
                  SELECT 1 FROM user_strategies s JOIN app_users u ON u.id=s.user_id
                  WHERE s.id=e.strategy_id AND s.monitor_enabled AND u.enabled AND u.role='ADMIN'
                    AND u.id=? AND e.delivery_route=? AND s.last_session=e.session_date))
                """,telegram.adminId(),telegram.fingerprint());
            if(!telegram.enabled())return;
            // One durable atomic claim per tick; only the operator-bound admin can be delivered.
            var claimed=jdbc.query("""
                WITH candidate AS (
                  SELECT e.id FROM strategy_signal_events e JOIN user_strategies s ON s.id=e.strategy_id
                  JOIN app_users u ON u.id=s.user_id
                  WHERE e.delivery_status='PENDING' AND e.delivery_route=? AND u.id=? AND u.enabled AND u.role='ADMIN'
                    AND s.monitor_enabled AND s.last_session=e.session_date AND e.created_at>=now()-interval '24 hours'
                  ORDER BY e.id LIMIT 1 FOR UPDATE OF e SKIP LOCKED
                ), claim AS (
                  UPDATE strategy_signal_events e SET delivery_status='SENDING',delivery_updated_at=now()
                  FROM candidate c WHERE e.id=c.id RETURNING e.*
                )
                SELECT e.id,t.symbol,t.exchange,e.session_date,e.state FROM claim e
                JOIN user_strategies s ON s.id=e.strategy_id JOIN stocks t ON t.id=s.stock_id
                """,(r,i)->new Delivery(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5)),telegram.fingerprint(),telegram.adminId());
            if(claimed.isEmpty())return;
            var d=claimed.getFirst();
            boolean allowed=Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM strategy_signal_events e JOIN user_strategies s ON s.id=e.strategy_id
                  JOIN app_users u ON u.id=s.user_id JOIN stocks t ON t.id=s.stock_id
                  WHERE e.id=? AND e.delivery_status='SENDING' AND t.active
                  AND EXISTS(SELECT 1 FROM daily_candle_confirmations d WHERE d.stock_id=t.id
                      AND d.session_date=e.session_date AND d.exchange=t.exchange AND d.symbol=t.symbol
                      AND d.isin=t.isin AND d.provider_token=t.symbol_token)
                  AND NOT EXISTS(SELECT 1 FROM instrument_master_reviews r WHERE r.stock_id=t.id AND r.run_id=(
                      SELECT id FROM instrument_master_runs WHERE exchange=t.exchange ORDER BY id DESC LIMIT 1))
                  AND NOT EXISTS(SELECT 1 FROM stocks x WHERE x.exchange=t.exchange AND x.id<>t.id AND x.symbol_token=t.symbol_token)
                  AND s.monitor_enabled AND u.enabled AND u.role='ADMIN' AND u.id=? AND s.last_session=e.session_date)
                """,Boolean.class,d.id(),telegram.adminId()));
            String result=allowed?telegram.send("Equilytics research signal #"+d.id()+"\n"+d.exchange()+" "+d.symbol()+"\nSession: "+d.date()+"\nState: "+d.state()+"\nNot an order or trade recommendation."):"EXPIRED";
            jdbc.update("UPDATE strategy_signal_events SET delivery_status=?,delivery_updated_at=now() WHERE id=? AND delivery_status='SENDING'",result,d.id());
        }catch(RuntimeException e){log.warn("Strategy delivery failed ({})",e.getClass().getSimpleName());}
    }
}
