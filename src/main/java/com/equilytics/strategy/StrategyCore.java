package com.equilytics.strategy;

import com.equilytics.analysis.indicator.*;
import com.equilytics.analysis.service.AdvancedAnalytics;
import com.equilytics.analysis.service.AnalysisPoint;
import com.equilytics.analysis.strategy.Signal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

/** Research only. All decisions use the current or earlier completed observations. */
public final class StrategyCore {
    private StrategyCore() {}
    public enum State { UNKNOWN, FLAT, LONG }
    public enum Rule { SUPERTREND, EMA_RSI, MACD_ADX, BOLLINGER_VOLUME }
    public record Bar(Instant time, Instant end, double open, double high, double low, double close, long volume) {
        public Bar {
            if(time==null||end==null||!end.isAfter(time)||!Double.isFinite(open)||!Double.isFinite(high)
                ||!Double.isFinite(low)||!Double.isFinite(close)||low<0.00000001||high>=1000000000||high<Math.max(open,close)
                ||low>Math.min(open,close)||volume<0) throw new IllegalArgumentException("Invalid stored bar");
        }
    }
    public record Config(Rule rule, int emaPeriod, double rsiFloor, boolean dailyGate, int costBps) {
        public Config {
            if(rule==null||emaPeriod<2||emaPeriod>50||!Double.isFinite(rsiFloor)||rsiFloor<0||rsiFloor>100
                ||costBps<0||costBps>100) throw new IllegalArgumentException("Invalid strategy settings");
        }
    }
    public record Decision(Instant time, State state) {}
    public record Trade(Instant entry, Instant exit, double entryPrice, double exitPrice, double returnPct) {}
    public record Equity(Instant time,double value) {}
    public record Result(int observations, int knownSignals, double returnPct, double maxDrawdownPct,
                         int closedTrades, Double winRatePct, Double profitFactor, boolean openPosition,
                         List<Trade> trades, List<Equity> equity, List<Decision> decisions) {}
    private static void validate(List<Bar> bars) {
        if(bars.size()>1500) throw new IllegalArgumentException("Too many bars");
        for(int i=1;i<bars.size();i++) if(bars.get(i).time().isBefore(bars.get(i-1).end()))
            throw new IllegalArgumentException("Overlapping or unordered stored bars");
    }
    public static List<Decision> decisions(List<Bar> bars,List<Bar> daily,Config cfg) {
        validate(bars); validate(daily);
        double[] c=bars.stream().mapToDouble(Bar::close).toArray();
        double[] h=bars.stream().mapToDouble(Bar::high).toArray(),l=bars.stream().mapToDouble(Bar::low).toArray();
        double[] ema=Ema.calculate(c,cfg.emaPeriod()),rsi=Rsi.calculate(c,14);
        var st=Supertrend.calculate(h,l,c,10,3);
        var macd=Macd.calculate(c,12,26,9);
        double[] dc=daily.stream().mapToDouble(Bar::close).toArray();
        double[] de=Ema.calculate(dc,20);
        var out=new ArrayList<Decision>();
        var inputs=new ArrayList<AnalysisPoint>();
        for(int i=0;i<bars.size();i++){
            var b=bars.get(i);
            inputs.add(new AnalysisPoint(b.time(),BigDecimal.valueOf(b.open()),BigDecimal.valueOf(b.high()),
                BigDecimal.valueOf(b.low()),BigDecimal.valueOf(b.close()),b.volume(),null,null,
                Double.isFinite(rsi[i])?rsi[i]:null,null,null,null,null,null,Signal.NONE));
        }
        var advanced=AdvancedAnalytics.calculate(inputs,false);
        int d=-1;
        for(int i=0;i<c.length;i++){
            State state=State.UNKNOWN;
            switch(cfg.rule()){
                case SUPERTREND -> {if(st.direction()[i]!=0)state=st.direction()[i]>0?State.LONG:State.FLAT;}
                case EMA_RSI -> {if(Double.isFinite(ema[i])&&Double.isFinite(rsi[i]))state=c[i]>ema[i]&&rsi[i]>=cfg.rsiFloor()?State.LONG:State.FLAT;}
                case MACD_ADX -> {if(advanced.get(i).adx()!=null&&Double.isFinite(macd.histogram()[i]))state=macd.histogram()[i]>0&&advanced.get(i).adx()>=25?State.LONG:State.FLAT;}
                case BOLLINGER_VOLUME -> {if(i>=20){double sum=0,vol=0;for(int j=i-20;j<i;j++){sum+=c[j];vol+=bars.get(j).volume();}
                    double mean=sum/20,ss=0;for(int j=i-20;j<i;j++)ss+=(c[j]-mean)*(c[j]-mean);
                    if(vol>0)state=c[i]>mean+2*Math.sqrt(ss/20)&&bars.get(i).volume()>=1.5*vol/20?State.LONG:State.FLAT;}}
            }
            if(cfg.dailyGate()){
                // Only daily bars whose close precedes the primary bar's OPEN are visible.
                while(d+1<daily.size()&&!daily.get(d+1).end().isAfter(bars.get(i).time()))d++;
                if(d<0||!Double.isFinite(de[d]))state=State.UNKNOWN;
                else if(state==State.LONG&&dc[d]<=de[d])state=State.FLAT;
            }
            out.add(new Decision(bars.get(i).time(),state));
        }
        return List.copyOf(out);
    }
    public static Result backtest(List<Bar> bars,List<Decision> decisions,int start,int costBps){
        validate(bars);
        if(decisions.size()!=bars.size()||start<0||start>bars.size()||costBps<0||costBps>100)
            throw new IllegalArgumentException("Invalid simulation window");
        double cash=100,qty=0,peak=100,drawdown=0,entryCash=0,entryPrice=0,gains=0,losses=0;
        double fee=costBps/10000.0;
        Instant entry=null;
        int wins=0,known=0;
        var trades=new ArrayList<Trade>();var equity=new ArrayList<Equity>();
        for(int i=start;i<bars.size();i++){
            var b=bars.get(i);
            if(!decisions.get(i).time().equals(b.time()))throw new IllegalArgumentException("Misaligned decision");
            if(decisions.get(i).state()!=State.UNKNOWN)known++;
            // No warm-up trade or same-bar fill. UNKNOWN never triggers a trade.
            if(i>start){
                State prior=decisions.get(i-1).state();
                if(prior==State.LONG&&qty==0){entryCash=cash;entryPrice=b.open();entry=b.time();qty=cash/(b.open()*(1+fee));cash=0;}
                else if(prior==State.FLAT&&qty>0){
                    cash=qty*b.open()*(1-fee);qty=0;
                    double pnl=cash-entryCash;if(pnl>0){wins++;gains+=pnl;}else losses-=pnl;
                    trades.add(new Trade(entry,b.time(),entryPrice,b.open(),100*(cash/entryCash-1)));
                }
            }
            double value=cash+qty*b.close();
            if(!Double.isFinite(value)||!Double.isFinite(qty)||!Double.isFinite(gains)||!Double.isFinite(losses))throw new IllegalArgumentException("Simulation numeric range exceeded");
            peak=Math.max(peak,value);drawdown=Math.max(drawdown,100*(1-value/peak));
            equity.add(new Equity(b.time(),value));
        }
        double end=equity.isEmpty()?100:equity.getLast().value();
        return new Result(bars.size()-start,known,end-100,drawdown,trades.size(),trades.isEmpty()?null:100.0*wins/trades.size(),
            losses>0&&Double.isFinite(gains/losses)?gains/losses:null,qty>0,List.copyOf(trades),List.copyOf(equity),List.copyOf(decisions.subList(start,decisions.size())));
    }
}
