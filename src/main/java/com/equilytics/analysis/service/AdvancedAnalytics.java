package com.equilytics.analysis.service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Pure calculations on the existing completed-bar contract; no provider calls or writes. */
public final class AdvancedAnalytics {
    private AdvancedAnalytics() {}
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    public record Point(Instant timestamp, Double bollingerMiddle, Double bollingerUpper,
                        Double bollingerLower, Double adx, Double stochasticRsi,
                        Double obv, Double observedVwap, Double relativeVolume) {}

    public static List<Point> calculate(List<AnalysisPoint> bars, boolean intraday) {
        var out = new ArrayList<Point>(bars.size());
        double obv = 0, pv = 0, vol = 0, tr = 0, plus = 0, minus = 0, dxSum = 0, adx = 0;
        int dxCount = 0;
        LocalDate date = null;
        for (int i = 0; i < bars.size(); i++) {
            var b = bars.get(i);
            double close = b.close().doubleValue(), high = b.high().doubleValue(), low = b.low().doubleValue();
            Double mid = null, upper = null, lower = null, relative = null, stoch = null, adxValue = null;
            if (i >= 19) {
                double sum = 0;
                for (int j = i-19; j <= i; j++) sum += bars.get(j).close().doubleValue();
                mid = sum / 20;
                double squares = 0;
                for (int j = i-19; j <= i; j++) { double d = bars.get(j).close().doubleValue()-mid; squares += d*d; }
                double sd = Math.sqrt(squares/20); upper = mid+2*sd; lower = mid-2*sd;
            }
            if (i >= 20) {
                double total = 0;
                for (int j=i-20; j<i; j++) total += bars.get(j).volume();
                if (total > 0) relative = b.volume()/(total/20);
            }
            if (i >= 13 && b.rsi() != null) {
                double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
                boolean valid = true;
                for (int j=i-13; j<=i; j++) {
                    Double r = bars.get(j).rsi();
                    if (r == null || !Double.isFinite(r)) { valid=false; break; }
                    min=Math.min(min,r); max=Math.max(max,r);
                }
                if (valid && max>min) stoch=100*(b.rsi()-min)/(max-min);
            }
            if (i>0) {
                var p=bars.get(i-1);
                double pc=p.close().doubleValue();
                obv += Math.signum(close-pc)*b.volume();
                double range=Math.max(high-low,Math.max(Math.abs(high-pc),Math.abs(low-pc)));
                double up=high-p.high().doubleValue(), down=p.low().doubleValue()-low;
                double pd=up>down && up>0?up:0, md=down>up && down>0?down:0;
                if(i<=14){tr+=range;plus+=pd;minus+=md;}
                else {tr=tr-tr/14+range;plus=plus-plus/14+pd;minus=minus-minus/14+md;}
                if(i>=14){
                    double dx=tr==0 || plus+minus==0?0:100*Math.abs(plus-minus)/(plus+minus);
                    if(dxCount<14){dxSum+=dx;dxCount++;if(dxCount==14)adx=dxSum/14;}
                    else adx=(adx*13+dx)/14;
                    if(dxCount==14)adxValue=adx;
                }
            }
            LocalDate day=b.timestamp().atZone(IST).toLocalDate();
            if(!day.equals(date)){date=day;pv=0;vol=0;}
            if(intraday){pv+=(high+low+close)/3*b.volume();vol+=b.volume();}
            out.add(new Point(b.timestamp(),mid,upper,lower,adxValue,stoch,obv,
                    intraday && vol>0?pv/vol:null,relative));
        }
        return List.copyOf(out);
    }
}
