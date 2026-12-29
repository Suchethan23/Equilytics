package com.equilytics.account;

import com.equilytics.analysis.service.AnalysisSettings;
import com.equilytics.marketdata.entity.CandleInterval;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@Service
public class WorkspaceService {
    private final JdbcTemplate jdbc;
    WorkspaceService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public record Watchlist(long id,String name,List<Long> stockIds) {}
    public record Preferences(String defaultExchange,CandleInterval defaultInterval,AnalysisSettings indicators) {}
    @Transactional(readOnly=true) public List<Watchlist> lists(long user) {
        // One statement; no cross-user IDs or N+1 queries.
        Map<Long,String> names=new LinkedHashMap<>(); Map<Long,List<Long>> items=new LinkedHashMap<>();
        jdbc.query("SELECT w.id,w.name,i.stock_id FROM user_watchlists w LEFT JOIN user_watchlist_items i ON i.watchlist_id=w.id WHERE w.user_id=? ORDER BY w.id,i.stock_id",r->{
            long id=r.getLong(1); names.putIfAbsent(id,r.getString(2)); var ids=items.computeIfAbsent(id,k->new ArrayList<>());
            long stock=r.getLong(3); if(!r.wasNull()) ids.add(stock);
        },user);
        return names.entrySet().stream().map(e->new Watchlist(e.getKey(),e.getValue(),List.copyOf(items.get(e.getKey())))).toList();
    }
    private void lock(long user) { jdbc.queryForObject("SELECT id FROM app_users WHERE id=? FOR UPDATE",Long.class,user); }
    private void own(long user,long list) {
        if(!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM user_watchlists WHERE id=? AND user_id=?)",Boolean.class,list,user)))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Watchlist not found");
    }
    @Transactional public Watchlist create(long user,String name) {
        lock(user); name=AccountRules.label(name);
        if(jdbc.queryForObject("SELECT COUNT(*) FROM user_watchlists WHERE user_id=?",Long.class,user)>=20) throw new ResponseStatusException(HttpStatus.CONFLICT,"Watchlist limit reached");
        var key=new GeneratedKeyHolder(); final String label=name;
        try { jdbc.update(c->{var s=c.prepareStatement("INSERT INTO user_watchlists(user_id,name) VALUES (?,?)",new String[]{"id"});s.setLong(1,user);s.setString(2,label);return s;},key); }
        catch(DuplicateKeyException ex){throw new ResponseStatusException(HttpStatus.CONFLICT,"Watchlist name already exists");}
        return new Watchlist(Objects.requireNonNull(key.getKey()).longValue(),name,List.of());
    }
    @Transactional public void rename(long user,long list,String name) {
        lock(user);own(user,list);
        try {jdbc.update("UPDATE user_watchlists SET name=? WHERE id=? AND user_id=?",AccountRules.label(name),list,user);}
        catch(DuplicateKeyException ex){throw new ResponseStatusException(HttpStatus.CONFLICT,"Watchlist name already exists");}
    }
    @Transactional public void delete(long user,long list) {
        lock(user);own(user,list);
        if(jdbc.queryForObject("SELECT COUNT(*) FROM user_watchlists WHERE user_id=?",Long.class,user)<=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"Keep at least one watchlist");
        jdbc.update("DELETE FROM user_watchlists WHERE id=? AND user_id=?",list,user);
    }
    @Transactional public void add(long user,long list,long stock) {
        lock(user);own(user,list);
        if(Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM user_watchlist_items WHERE watchlist_id=? AND stock_id=?)",Boolean.class,list,stock))) return;
        if(jdbc.queryForObject("SELECT COUNT(*) FROM user_watchlist_items WHERE watchlist_id=?",Long.class,list)>=500) throw new ResponseStatusException(HttpStatus.CONFLICT,"Watchlist item limit reached");
        if(!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM stocks WHERE id=?)",Boolean.class,stock))) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Stock not found");
        jdbc.update("INSERT INTO user_watchlist_items(watchlist_id,stock_id) VALUES (?,?)",list,stock);
    }
    @Transactional public void remove(long user,long list,long stock) {
        lock(user);own(user,list);jdbc.update("DELETE FROM user_watchlist_items WHERE watchlist_id=? AND stock_id=?",list,stock);
    }
    public Preferences preferences(long user) {
        return jdbc.queryForObject("SELECT default_exchange,default_interval,sma_period,ema_period,rsi_period,macd_fast,macd_slow,macd_signal,supertrend_atr_period,supertrend_factor FROM user_preferences WHERE user_id=?",
                (r,n)->new Preferences(r.getString(1),CandleInterval.valueOf(r.getString(2)),new AnalysisSettings(r.getInt(3),r.getInt(4),r.getInt(5),r.getInt(6),r.getInt(7),r.getInt(8),r.getInt(9),r.getDouble(10))),user);
    }
    @Transactional public Preferences save(long user,Preferences p) {
        if(p==null || p.defaultExchange()==null || !Set.of("ALL","NSE","BSE").contains(p.defaultExchange()) || p.defaultInterval()==null || p.indicators()==null) throw new IllegalArgumentException("Invalid preferences");
        var s=p.indicators();
        if(java.util.stream.IntStream.of(s.smaPeriod(),s.emaPeriod(),s.rsiPeriod(),s.macdFast(),s.macdSlow(),s.macdSignal(),s.supertrendAtrPeriod()).anyMatch(v->v>1000) || s.supertrendFactor()>1000) throw new IllegalArgumentException("Indicator settings exceed allowed bounds");
        jdbc.update("UPDATE user_preferences SET default_exchange=?,default_interval=?,sma_period=?,ema_period=?,rsi_period=?,macd_fast=?,macd_slow=?,macd_signal=?,supertrend_atr_period=?,supertrend_factor=? WHERE user_id=?",p.defaultExchange(),p.defaultInterval().name(),s.smaPeriod(),s.emaPeriod(),s.rsiPeriod(),s.macdFast(),s.macdSlow(),s.macdSignal(),s.supertrendAtrPeriod(),s.supertrendFactor(),user);
        return preferences(user);
    }
}
