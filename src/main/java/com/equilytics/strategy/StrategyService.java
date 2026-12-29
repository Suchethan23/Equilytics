package com.equilytics.strategy;

import com.equilytics.marketdata.entity.CandleInterval;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;

@Service
public class StrategyService {
    private final JdbcTemplate jdbc;
    private final StrategyData data;
    private final Clock clock;
    private final boolean shared;
    private final TelegramRoute telegram;
    StrategyService(JdbcTemplate jdbc,StrategyData data,Clock clock,
        @Value("${equilytics.accounts.shared-market-data:false}") boolean shared,TelegramRoute telegram){
        this.jdbc=jdbc;this.data=data;this.clock=clock;this.shared=shared;
        this.telegram=telegram;
    }
    public record Draft(String name,Long stockId,CandleInterval interval,StrategyCore.Config config){}
    public record Saved(long id,String name,long stockId,CandleInterval interval,StrategyCore.Config config,
                        boolean monitorEnabled,LocalDate lastSession,StrategyCore.State lastState){}
    public record Backtest(int confirmedObservations,String dataQuality,StrategyCore.Result result){}
    public record Evaluation(String status,LocalDate session,StrategyCore.State state){}
    public record Event(long id,long strategyId,String name,LocalDate sessionDate,String previousState,String state,String deliveryStatus){}
    private static final String FIELDS="id,name,stock_id,candle_interval,rule,ema_period,rsi_floor,daily_gate,cost_bps,monitor_enabled,last_session,last_state";
    private static Saved row(java.sql.ResultSet r,int i)throws java.sql.SQLException{
        String state=r.getString(12);
        return new Saved(r.getLong(1),r.getString(2),r.getLong(3),CandleInterval.valueOf(r.getString(4)),
            new StrategyCore.Config(StrategyCore.Rule.valueOf(r.getString(5)),r.getInt(6),r.getDouble(7),r.getBoolean(8),r.getInt(9)),
            r.getBoolean(10),r.getObject(11,LocalDate.class),state==null?null:StrategyCore.State.valueOf(state));
    }
    private Saved own(long user,long id,boolean lock){
        return jdbc.query("SELECT "+FIELDS+" FROM user_strategies WHERE user_id=? AND id=?"+(lock?" FOR UPDATE":""),
            StrategyService::row,user,id).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Strategy not found"));
    }
    @Transactional(readOnly=true) public List<Saved> list(long user){
        return jdbc.query("SELECT "+FIELDS+" FROM user_strategies WHERE user_id=? ORDER BY id",StrategyService::row,user);
    }
    @Transactional public Saved create(long user,Draft d){
        if(d==null||d.name()==null||d.name().isBlank()||d.name().strip().length()>80||d.name().chars().anyMatch(Character::isISOControl)
            ||d.stockId()==null||d.stockId()<=0||d.interval()==null||d.config()==null||
            (d.interval()==CandleInterval.ONE_DAY&&d.config().dailyGate()))throw new IllegalArgumentException("Invalid strategy");
        jdbc.queryForObject("SELECT id FROM app_users WHERE id=? FOR UPDATE",Long.class,user);
        if(jdbc.queryForObject("SELECT count(*) FROM user_strategies WHERE user_id=?",Integer.class,user)>=20)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Maximum 20 strategies per account");
        if(!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM stocks WHERE id=?)",Boolean.class,d.stockId())))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Stock not found");
        var c=d.config();
        try{
            long id=jdbc.queryForObject("""
                INSERT INTO user_strategies(user_id,name,stock_id,candle_interval,rule,ema_period,rsi_floor,daily_gate,cost_bps)
                VALUES (?,?,?,?,?,?,?,?,?) RETURNING id
                """,Long.class,user,d.name().strip(),d.stockId(),d.interval().name(),c.rule().name(),c.emaPeriod(),c.rsiFloor(),c.dailyGate(),c.costBps());
            return own(user,id,false);
        }catch(DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"Strategy name already exists");}
    }
    @Transactional public void delete(long user,long id){
        own(user,id,true);
        if(Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM strategy_signal_events WHERE strategy_id=? AND delivery_status='SENDING')",Boolean.class,id)))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Delivery in progress; try later");
        jdbc.update("DELETE FROM user_strategies WHERE id=? AND user_id=?",id,user);
    }
    @Transactional public Saved monitor(long user,long id,boolean enabled){
        var s=own(user,id,true);
        if(enabled&&s.interval()!=CandleInterval.ONE_DAY)throw new IllegalArgumentException("Monitoring requires confirmed daily candles");
        if(s.monitorEnabled()!=enabled){
            jdbc.update("UPDATE user_strategies SET monitor_enabled=?,last_session=NULL,last_state=NULL WHERE id=?",enabled,id);
            if(!enabled)jdbc.update("UPDATE strategy_signal_events SET delivery_status='EXPIRED',delivery_updated_at=now() WHERE strategy_id=? AND delivery_status='PENDING'",id);
        }
        return own(user,id,false);
    }
    @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Backtest backtest(long user,long id,int limit){
        if(limit<50||limit>1000)throw new IllegalArgumentException("Backtest bars must be 50 to 1000");
        var s=own(user,id,false);var now=clock.instant();
        var window=data.research(s.stockId(),s.interval(),limit+200,now);
        var daily=s.config().dailyGate()?data.research(s.stockId(),CandleInterval.ONE_DAY,1200,now).bars():List.<StrategyCore.Bar>of();
        var decisions=StrategyCore.decisions(window.bars(),daily,s.config());
        return new Backtest(window.confirmedCount(),"STORED_OBSERVATIONS_NOT_GAP_OR_FINALITY_CERTIFIED",
            StrategyCore.backtest(window.bars(),decisions,Math.max(0,window.bars().size()-limit),s.config().costBps()));
    }
    @Transactional(readOnly=true) public List<Event> events(long user){
        return jdbc.query("""
            SELECT e.id,e.strategy_id,s.name,e.session_date,e.previous_state,e.state,e.delivery_status
            FROM strategy_signal_events e JOIN user_strategies s ON s.id=e.strategy_id
            WHERE s.user_id=? ORDER BY e.id DESC LIMIT 100
            """,(r,i)->new Event(r.getLong(1),r.getLong(2),r.getString(3),r.getObject(4,LocalDate.class),r.getString(5),r.getString(6),r.getString(7)),user);
    }
    private boolean entitled(long user){
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM app_users WHERE id=? AND enabled AND (role='ADMIN' OR ?))",Boolean.class,user,shared));
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Evaluation evaluate(long user,long id){
        var s=own(user,id,true);
        if(!s.monitorEnabled()||!entitled(user))return new Evaluation("DISABLED",null,null);
        var window=data.confirmed(s.stockId(),clock.instant());
        if(window.isEmpty())return new Evaluation("WAITING_FOR_CONFIRMED_HISTORY",null,null);
        var w=window.get();var decisions=StrategyCore.decisions(w.bars(),List.of(),s.config());
        var state=decisions.getLast().state();
        if(state==StrategyCore.State.UNKNOWN)return new Evaluation("INSUFFICIENT_INDICATORS",w.session(),state);
        if(s.lastSession()!=null&&!w.session().isAfter(s.lastSession()))return new Evaluation("ALREADY_EVALUATED",s.lastSession(),s.lastState());
        // First observation and missed-session recovery establish a baseline, not a stale alert.
        boolean changed=w.previous().equals(s.lastSession())&&s.lastState()!=state;
        if(changed){
            boolean send=telegram.enabled()&&user==telegram.adminId()&&Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM app_users WHERE id=? AND enabled AND role='ADMIN')",Boolean.class,user));
            jdbc.update("""
                INSERT INTO strategy_signal_events(strategy_id,session_date,previous_state,state,delivery_status,delivery_route)
                VALUES (?,?,?,?,?,?) ON CONFLICT(strategy_id,session_date) DO NOTHING
                """,id,w.session(),s.lastState().name(),state.name(),send?"PENDING":"LOCAL_ONLY",send?telegram.fingerprint():null);
        }
        jdbc.update("UPDATE user_strategies SET last_session=?,last_state=? WHERE id=?",w.session(),state.name(),id);
        return new Evaluation(changed?"TRANSITION_RECORDED":w.previous().equals(s.lastSession())?"UNCHANGED":"BASELINE_ESTABLISHED",w.session(),state);
    }
    record Target(long user,long id){}
    // Keyset rotation bounds each tick without starving later accounts.
    List<Target> targets(long after){
        return jdbc.query("""
            SELECT s.user_id,s.id FROM user_strategies s JOIN app_users u ON u.id=s.user_id
            WHERE s.monitor_enabled AND u.enabled AND (u.role='ADMIN' OR ?) AND s.id>?
            ORDER BY s.id LIMIT 20
            """,(r,i)->new Target(r.getLong(1),r.getLong(2)),shared,after);
    }
}
