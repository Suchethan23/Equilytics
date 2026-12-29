import com.equilytics.strategy.StrategyCore;
import com.equilytics.strategy.StrategyCore.*;
import java.time.*;
import java.util.*;

public class StrategyCoreTest {
    private static int checks;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;}
    private static void near(double a,double b,String label){check(Math.abs(a-b)<1e-8,label);}
    private static void rejects(Runnable r){try{r.run();throw new AssertionError("Expected validation");}catch(IllegalArgumentException e){checks++;}}
    private static Bar bar(int i,double open,double close){
        Instant t=Instant.parse("2024-01-01T00:00:00Z").plus(Duration.ofDays(i));
        return new Bar(t,t.plusSeconds(3600),open,Math.max(open,close)+1,Math.min(open,close)-1,close,100);
    }
    private static List<Decision> states(List<Bar> b,State... s){
        var out=new ArrayList<Decision>();for(int i=0;i<s.length;i++)out.add(new Decision(b.get(i).time(),s[i]));return out;
    }
    public static void main(String[] args){
        var bars=List.of(bar(0,100,100),bar(1,110,120),bar(2,130,130),bar(3,140,140));
        var signals=states(bars,State.LONG,State.FLAT,State.UNKNOWN,State.LONG);
        var r=StrategyCore.backtest(bars,signals,0,0);
        near(r.returnPct(),100*(130.0/110-1),"next-open entry and exit");
        check(r.closedTrades()==1,"one trade");
        check(r.trades().getFirst().entry().equals(bars.get(1).time()),"next entry");
        check(r.trades().getFirst().exit().equals(bars.get(2).time()),"next exit");
        near(r.winRatePct(),100,"win rate");check(r.profitFactor()==null,"no losses undefined");
        check(!r.openPosition(),"last decision cannot fill");
        near(r.equity().getFirst().value(),100,"initial cash");
        var fee=StrategyCore.backtest(bars,signals,0,100);
        near(fee.returnPct(),100*(130.0/110*.99/1.01-1),"two-sided fees");
        var open=StrategyCore.backtest(bars,states(bars,State.LONG,State.UNKNOWN,State.UNKNOWN,State.FLAT),0,0);
        check(open.openPosition(),"unknown holds");check(open.closedTrades()==0,"no forced exit");
        near(open.returnPct(),100*(140.0/110-1),"mark to close");
        var lossBars=List.of(bar(0,100,100),bar(1,100,80),bar(2,70,70));
        var loss=StrategyCore.backtest(lossBars,states(lossBars,State.LONG,State.FLAT,State.FLAT),0,0);
        near(loss.returnPct(),-30,"loss");near(loss.maxDrawdownPct(),30,"drawdown");near(loss.profitFactor(),0,"profit factor");
        var warm=StrategyCore.backtest(bars,signals,1,0);
        near(warm.returnPct(),0,"no warm-up trade");
        var empty=StrategyCore.backtest(List.of(),List.of(),0,0);
        check(empty.observations()==0&&empty.knownSignals()==0,"empty");
        var cfg=new Config(Rule.EMA_RSI,20,50,false,10);
        var series=new ArrayList<Bar>();for(int i=0;i<100;i++)series.add(bar(i,100+i,100+i));
        for(Rule rule:Rule.values()){
            var c=new Config(rule,20,50,false,10);
            var all=StrategyCore.decisions(series,List.of(),c);
            var prefix=StrategyCore.decisions(series.subList(0,70),List.of(),c);
            check(all.subList(0,70).equals(prefix),"prefix invariant "+rule);
            check(all.getFirst().state()==State.UNKNOWN,"warm-up "+rule);
        }
        check(StrategyCore.decisions(series,List.of(),cfg).getLast().state()==State.LONG,"rising EMA RSI");
        var gated=new Config(Rule.EMA_RSI,20,50,true,10);
        check(StrategyCore.decisions(series,List.of(),gated).getLast().state()==State.UNKNOWN,"missing daily gate");
        var d1=StrategyCore.decisions(series,series,gated);
        var d2=StrategyCore.decisions(series,series.subList(0,70),gated);
        check(d1.subList(0,70).equals(d2.subList(0,70)),"daily gate cannot see future");
        check(d1.get(19).state()==State.UNKNOWN&&d1.get(20).state()==State.LONG,"prior daily close only");
        rejects(()->new Config(Rule.EMA_RSI,1,50,false,0));
        rejects(()->new Config(Rule.EMA_RSI,20,Double.NaN,false,0));
        rejects(()->new Config(Rule.EMA_RSI,20,50,false,101));
        rejects(()->StrategyCore.decisions(List.of(bars.get(1),bars.get(0)),List.of(),cfg));
        rejects(()->StrategyCore.backtest(bars,List.of(),0,0));
        rejects(()->bar(0,0,0));
        check(StrategyCore.decisions(List.of(),List.of(),cfg).isEmpty(),"empty decision series");
        System.out.println("StrategyCore checks passed: "+checks);
    }
}
