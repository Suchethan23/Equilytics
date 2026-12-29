import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

/** Standalone Java 21 tests, no network, no DB, no licensed fixtures. */
public final class NseDailyFileTest {
    private static int passed;
    private static final LocalDate DATE=LocalDate.parse("2026-12-29");
    private static final String HEADER="SYMBOL, SERIES, DATE1, PREV_CLOSE, OPEN_PRICE, HIGH_PRICE, LOW_PRICE, LAST_PRICE, CLOSE_PRICE, AVG_PRICE, TTL_TRD_QNTY, TURNOVER_LACS, NO_OF_TRADES, DELIV_QTY, DELIV_PER\n";
    private static final String EQ="EXAMPLE, EQ, 29-Dec-2026, 10, 10, 12, 9, 11, 11, 10, 123, 1, 2, -, -\n";
    private static final String OTHER="EXAMPLE, BE, 29-Dec-2026, 10, 10, 12, 9, 11, 11, 10, 123, 1, 2, -, -\n";
    private static final String MAP="session_date,stock_id,symbol,series,isin,provider_token,identity_reference\n2026-12-29,1,EXAMPLE,EQ,INE002A01018,123,\"Synthetic evidence, not a real mapping\"\n";
    interface Checked {void run() throws Exception;}
    static void check(boolean b) {if(!b)throw new AssertionError("Unexpected result");passed++;}
    static void rejects(Checked r) throws Exception {try {r.run();} catch(IllegalArgumentException|java.time.DateTimeException e){passed++;return;}throw new AssertionError("Expected rejection");}
    public static void main(String[] args) throws Exception {
        Path d=Files.createTempDirectory("eq-daily-test-");
        try {
            Path f=d.resolve("source.csv"),m=d.resolve("mapping.csv");
            Files.writeString(f,HEADER+EQ+OTHER);Files.writeString(m,MAP);
            var feed=NseDailyFile.inspect(f,DATE);
            check(feed.rows()==2 && feed.eq().size()==1 && feed.eq().get("EXAMPLE").volume()==123);
            check(NseDailyFile.validIsin("INE002A01018") && !NseDailyFile.validIsin("INE002A01019"));
            check(NseDailyFile.parseLine("A, \"B,C\", \"D\"\"E\"").equals(List.of("A","B,C","D\"E")));
            rejects(()->NseDailyFile.inspect(f,DATE.minusDays(1)));
            Files.writeString(f,HEADER+EQ+EQ);rejects(()->NseDailyFile.inspect(f,DATE));
            Files.writeString(f,HEADER+EQ.replace(", 12, 9,",", 8, 9,"));rejects(()->NseDailyFile.inspect(f,DATE));
            Files.writeString(f,HEADER+EQ.replace(", 123,",", -1,"));rejects(()->NseDailyFile.inspect(f,DATE));
            Files.writeString(f,HEADER+EQ.replace("29-Dec-2026","31-Feb-2026"));rejects(()->NseDailyFile.inspect(f,DATE));
            Files.writeString(f,HEADER+EQ+EQ.replace("EXAMPLE","OTHER"));
            rejects(()->NseDailyFile.prepare(f,DATE,m,d.resolve("reject"),"source","auth","finality","reviewer",false));
            check(!Files.exists(d.resolve("reject")));
            NseDailyFile.prepare(f,DATE,m,d.resolve("out"),"source","auth","finality","reviewer",true);
            check(Files.readString(d.resolve("out/excluded.csv")).contains("OTHER"));
            check(Files.readString(d.resolve("out/normalized.csv")).contains("\"11\",\"123\""));
            check(Files.readString(d.resolve("out/manifest.csv")).contains(NseDailyFile.sha(Files.readAllBytes(d.resolve("out/normalized.csv")))));
            Files.writeString(m,MAP.replace("INE002A01018","INE002A01019"));rejects(()->NseDailyFile.prepare(f,DATE,m,d.resolve("badisin"),"source","auth","finality","reviewer",true));
            Files.writeString(m,MAP.replace("2026-12-29","2026-12-28"));rejects(()->NseDailyFile.prepare(f,DATE,m,d.resolve("baddate"),"source","auth","finality","reviewer",true));
            Files.writeString(m,MAP);rejects(()->NseDailyFile.prepare(f,DATE,m,d.resolve("blank"),"source"," ","finality","reviewer",true));
            rejects(()->NseDailyFile.parseLine("A,\"unterminated"));
            System.out.println("NseDailyFile checks passed: "+passed);
        } finally {try(var walk=Files.walk(d)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.delete(p);}}
    }
}
