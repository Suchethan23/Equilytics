import java.nio.file.*;
import java.time.*;
import java.util.*;

public final class NseReferencePlanTest {
    static int passed;
    static void check(boolean v){if(!v)throw new AssertionError("Reference check failed");passed++;}
    interface Checked{void run()throws Exception;}
    static void reject(Checked r)throws Exception{try{r.run();}catch(IllegalArgumentException|java.time.DateTimeException e){passed++;return;}throw new AssertionError("Expected rejection");}
    public static void main(String[] args)throws Exception{
        var d=Files.createTempDirectory("eq-reference-test-");
        try{
            var date=LocalDate.parse("2026-12-29");var f=new NseDailyFile.Feed(date,"hash",Map.of("EXAMPLE",new NseDailyFile.Bar("EXAMPLE","10","12","9","11",100)),Map.of("EQ",1),1);
            var e=new NseReferencePlan.Security("EXAMPLE","Example Company","EQ",date.minusYears(1),"INE002A01018");
            var s=new NseReferencePlan.Stock(1,"EXAMPLE","","123",true,false,false,"EXAMPLE");
            var master=Map.of("EXAMPLE",e);var db=Map.of("EXAMPLE",s);
            var p=NseReferencePlan.plan(f,master,db);check(p.candidates().size()==1&&p.exclusions().isEmpty());
            check(NseReferencePlan.plan(f,Map.of(),db).exclusions().getFirst().get(2).equals("NO_REFERENCE"));
            check(NseReferencePlan.plan(f,master,Map.of()).exclusions().getFirst().get(2).equals("NO_DATABASE_STOCK"));
            check(NseReferencePlan.plan(f,master,Map.of("EXAMPLE",new NseReferencePlan.Stock(1,"EXAMPLE","","123",true,true,false,"EXAMPLE"))).exclusions().getFirst().get(2).equals("IDENTITY_RESTRICTED"));
            check(NseReferencePlan.plan(f,master,Map.of("EXAMPLE",new NseReferencePlan.Stock(1,"EXAMPLE","INE144J01027","123",true,false,false,"EXAMPLE"))).exclusions().getFirst().get(2).equals("ISIN_CONFLICT"));
            check(NseReferencePlan.plan(f,master,Map.of("EXAMPLE",s,"OTHER",new NseReferencePlan.Stock(2,"OTHER","","123",true,false,false,"OTHER"))).exclusions().getFirst().get(2).equals("TOKEN_INVALID_OR_DUPLICATE"));
            check(NseReferencePlan.plan(f,master,Map.of("EXAMPLE",s,"OTHER",new NseReferencePlan.Stock(2,"OTHER","INE002A01018","456",true,false,false,"OTHER"))).exclusions().getFirst().get(2).equals("ISIN_OWNED_BY_OTHER_STOCK"));
            check(NseReferencePlan.plan(f,Map.of("EXAMPLE",new NseReferencePlan.Security("EXAMPLE","Example","BE",date,e.isin())),db).exclusions().getFirst().get(2).equals("SERIES_MISMATCH"));
            check(NseReferencePlan.plan(f,Map.of("EXAMPLE",new NseReferencePlan.Security("EXAMPLE","Example","EQ",date.plusDays(1),e.isin())),db).exclusions().getFirst().get(2).equals("LISTED_AFTER_SESSION"));
            var ref=d.resolve("reference.csv");String rh=String.join(",",NseReferencePlan.MASTER)+"\n";
            String rr="EXAMPLE,Example Company,EQ,01-JAN-2000,1,1,INE002A01018,1\n";
            Files.writeString(ref,rh+rr);check(NseReferencePlan.master(NseDailyFile.read(ref,NseReferencePlan.MASTER)).size()==1);
            Files.writeString(ref,rh+rr+rr);reject(()->NseReferencePlan.master(NseDailyFile.read(ref,NseReferencePlan.MASTER)));
            Files.writeString(ref,rh+rr.replace("INE002A01018","INE002A01019"));reject(()->NseReferencePlan.master(NseDailyFile.read(ref,NseReferencePlan.MASTER)));
            check(NseReferencePlan.plan(f,master,Map.of("EXAMPLE",new NseReferencePlan.Stock(1,"EXAMPLE","","123",false,false,false,"EXAMPLE"))).exclusions().getFirst().get(2).equals("IDENTITY_RESTRICTED"));
            var c=d.resolve("candidates.csv");NseReferencePlan.write(d,"candidates.csv",NseReferencePlan.CANDIDATES,p.candidates());
            reject(()->NseReferencePlan.approve(c,"0".repeat(64),"synthetic",d.resolve("bad.csv")));
            reject(()->NseReferencePlan.approve(c,NseReferencePlan.hash(c)," ",d.resolve("bad.csv")));
            NseReferencePlan.approve(c,NseReferencePlan.hash(c),"synthetic test evidence",d.resolve("mapping.csv"));
            check(NseDailyFile.mappings(NseDailyFile.read(d.resolve("mapping.csv"),NseReferencePlan.MAP),f).size()==1);
            var draft=NseCalendarPlan.draft();check(draft.size()==375);
            check(draft.stream().allMatch(r->r.get(5).equals("UNVERIFIED")));
            check(draft.stream().anyMatch(r->r.get(1).equals("2027-10-29")&&r.get(2).equals("SPECIAL_TIME_PENDING")&&r.get(3).isEmpty()));
            check(draft.stream().anyMatch(r->r.get(1).equals("2026-12-25")&&r.get(2).equals("EXPECTED_CLOSED")));
            check(draft.stream().anyMatch(r->r.get(1).equals("2027-01-26")&&r.get(2).equals("EXPECTED_CLOSED")));
            var cal=d.resolve("calendar.csv");String h=String.join(",",NseCalendarPlan.REVIEWED)+"\n";
            Files.writeString(cal,h+"NSE,2026-12-29,true,2026-12-29T16:00:00+05:30,synthetic\nNSE,2026-12-25,false,,synthetic\n");NseCalendarPlan.validate(cal);check(true);
            Files.writeString(cal,h+"NSE,2026-12-29,true,2026-12-28T16:00:00+05:30,synthetic\n");reject(()->NseCalendarPlan.validate(cal));
            Files.writeString(cal,h+"NSE,2026-12-29,false,2026-12-29T16:00:00+05:30,synthetic\n");reject(()->NseCalendarPlan.validate(cal));
            Files.writeString(cal,h+"NSE,2026-12-29,true,2026-12-29T16:00:00+05:30,\n");reject(()->NseCalendarPlan.validate(cal));
            System.out.println("NseReferencePlan and calendar checks passed: "+passed);
        }finally{try(var walk=Files.walk(d)){for(var p:walk.sorted(Comparator.reverseOrder()).toList())Files.delete(p);}}
    }
}
