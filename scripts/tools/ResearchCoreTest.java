import com.equilytics.analysis.service.AdvancedAnalytics;
import com.equilytics.analysis.service.AnalysisPoint;
import com.equilytics.analysis.strategy.Signal;
import com.equilytics.marketdata.live.ObservedBars;
import com.equilytics.smartapi.live.LtpPacket;
import java.math.BigDecimal;
import java.nio.*;
import java.time.*;
import java.util.*;

/** Standalone Java 21 deterministic checks; no Spring, database or provider calls. */
class ResearchCoreTest {
    private static int checks;
    private static void check(boolean value){checks++;if(!value)throw new AssertionError("Check "+checks+" failed");}
    private static boolean near(Double value,double expected){return value!=null&&Math.abs(value-expected)<1e-8;}
    private static AnalysisPoint bar(Instant time,double price,long volume,Double rsi){
        var p=BigDecimal.valueOf(price);return new AnalysisPoint(time,p,p,p,p,volume,null,null,rsi,null,null,null,null,null,Signal.NONE);
    }
    private static void invalid(byte[] data){try{LtpPacket.decode(data);throw new AssertionError("Invalid packet accepted");}catch(IllegalArgumentException expected){checks++;}}
    public static void main(String[] args){
        Instant t=Instant.parse("2026-12-29T03:45:00Z");
        var input=new ArrayList<AnalysisPoint>();
        for(int i=0;i<30;i++)input.add(bar(t.plusSeconds(60L*i),100+i,i==20?200:100,40.0+i));
        var a=AdvancedAnalytics.calculate(input,true);
        check(a.size()==30);check(a.get(18).bollingerMiddle()==null);check(near(a.get(19).bollingerMiddle(),109.5));
        check(near(a.get(19).bollingerUpper(),109.5+2*Math.sqrt(33.25)));check(near(a.get(19).bollingerLower(),109.5-2*Math.sqrt(33.25)));
        check(a.get(19).relativeVolume()==null);check(near(a.get(20).relativeVolume(),2));check(near(a.get(20).obv(),2100));
        check(a.get(26).adx()==null);check(near(a.get(27).adx(),100));check(a.get(12).stochasticRsi()==null);check(near(a.get(13).stochasticRsi(),100));
        check(near(a.get(1).observedVwap(),100.5));check(AdvancedAnalytics.calculate(input,false).get(29).observedVwap()==null);
        check(near(AdvancedAnalytics.calculate(List.of(bar(t,100,10,50.0),bar(t.plusSeconds(86400),200,20,50.0)),true).get(1).observedVwap(),200));
        var flat=AdvancedAnalytics.calculate(Collections.nCopies(30,bar(t,100,0,50.0)),true).getLast();
        check(flat.stochasticRsi()==null);check(flat.observedVwap()==null);check(flat.relativeVolume()==null);check(near(flat.adx(),0));check(near(flat.obv(),0));
        check(AdvancedAnalytics.calculate(List.of(),true).isEmpty());
        byte[] bytes=new byte[51];var b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);b.put(0,(byte)1);b.put(1,(byte)1);b.put(2,(byte)'4');b.put(3,(byte)'2');b.putLong(27,7);b.putLong(35,t.toEpochMilli());b.putLong(43,12345);
        var p=LtpPacket.decode(bytes);check(p.token().equals("42"));check(p.sequence()==7);check(p.timestamp().equals(t));check(p.price().equals(new BigDecimal("123.45")));
        invalid(Arrays.copyOf(bytes,50));bytes[1]=3;invalid(bytes);bytes[1]=1;b.putLong(43,0);invalid(bytes);b.putLong(43,12345);bytes[2]='x';invalid(bytes);
        var observed=new ObservedBars();check(observed.accept(t,1,new BigDecimal("100")));check(observed.accept(t.plusSeconds(10),2,new BigDecimal("105")));
        check(observed.accept(t.plusSeconds(20),3,new BigDecimal("99")));check(!observed.accept(t.plusSeconds(21),3,new BigDecimal("500")));check(!observed.accept(t.minusSeconds(1),4,new BigDecimal("500")));
        var candle=observed.snapshot().getFirst();check(candle.open().intValueExact()==100&&candle.high().intValueExact()==105&&candle.low().intValueExact()==99&&candle.close().intValueExact()==99);
        check(observed.accept(t.plusSeconds(120),4,new BigDecimal("110")));check(observed.snapshot().size()==2);check(observed.snapshot().getLast().timestamp().equals(t.plusSeconds(120)));
        for(int i=3;i<500;i++)observed.accept(t.plusSeconds(60L*i),i+2,BigDecimal.ONE);
        check(observed.snapshot().size()==390);check(observed.snapshot().getLast().timestamp().equals(t.plusSeconds(499*60L)));
        System.out.println("ResearchCore checks passed: "+checks);
    }
}
