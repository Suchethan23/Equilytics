import java.nio.file.*;
import java.time.*;
import java.time.format.*;
import java.util.*;

/** Offline reference matching. A candidate is not proof of a dated listing or provider mapping. */
public final class NseReferencePlan {
    static final List<String> MASTER=List.of("SYMBOL","NAME OF COMPANY","SERIES","DATE OF LISTING","PAID UP VALUE","MARKET LOT","ISIN NUMBER","FACE VALUE");
    static final List<String> DB=List.of("stock_id","symbol","exchange","current_isin","current_token","active","review_required","duplicate_token","company_name");
    static final List<String> CANDIDATES=List.of("session_date","stock_id","symbol","series","isin","provider_token","company_name","listing_date","current_isin","current_company_name");
    static final List<String> MAP=List.of("session_date","stock_id","symbol","series","isin","provider_token","identity_reference");
    static final DateTimeFormatter NSE_DATE=new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd-MMM-uuuu").toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    record Security(String symbol,String name,String series,LocalDate listed,String isin) {}
    record Stock(long id,String symbol,String isin,String token,boolean active,boolean review,boolean duplicate,String name) {}
    record Plan(List<List<String>> candidates,List<List<String>> exclusions) {}
    static boolean flag(String s) {return switch(s){case "t","true" -> true;case "f","false" -> false;default -> throw new IllegalArgumentException("Invalid database boolean");};}
    static String symbol(String s) {if(!s.matches("[A-Z0-9&._-]{1,50}"))throw new IllegalArgumentException("Invalid symbol");return s;}
    static Map<String,Security> master(NseDailyFile.Csv csv) {
        Map<String,Security> result=new TreeMap<>(); Set<String> isins=new HashSet<>();
        for(var r:csv.rows()) {
            String sym=symbol(r.get(0)),series=r.get(2),isin=r.get(6),name=NseDailyFile.ref(r.get(1),255);
            if(!series.matches("[A-Z0-9]{1,10}") || !NseDailyFile.validIsin(isin) || !isins.add(isin)) throw new IllegalArgumentException("Invalid or duplicate reference ISIN/series");
            var security=new Security(sym,name,series,LocalDate.parse(r.get(3),NSE_DATE),isin);
            if(result.putIfAbsent(sym,security)!=null)throw new IllegalArgumentException("Ambiguous reference symbol");
        }
        return result;
    }
    static Map<String,Stock> stocks(NseDailyFile.Csv csv) {
        Map<String,Stock> result=new TreeMap<>();Set<Long> ids=new HashSet<>();
        for(var r:csv.rows()) {
            long id=NseDailyFile.nonnegativeLong(r.get(0));String sym=symbol(r.get(1));
            if(id==0 || !ids.add(id) || !r.get(2).equals("NSE"))throw new IllegalArgumentException("Invalid database snapshot identity");
            var stock=new Stock(id,sym,r.get(3),r.get(4),flag(r.get(5)),flag(r.get(6)),flag(r.get(7)),NseDailyFile.ref(r.get(8),255));
            if(result.putIfAbsent(sym,stock)!=null)throw new IllegalArgumentException("Duplicate database symbol");
        }
        return result;
    }
    static Plan plan(NseDailyFile.Feed feed,Map<String,Security> securities,Map<String,Stock> stocks) {
        Map<String,Long> tokens=new HashMap<>(),isins=new HashMap<>();
        for(var s:stocks.values()) {if(!s.token().isEmpty())tokens.merge(s.token(),1L,Long::sum);if(!s.isin().isEmpty())isins.merge(s.isin(),1L,Long::sum);}
        List<List<String>> candidates=new ArrayList<>(),excluded=new ArrayList<>();
        for(String sym:feed.eq().keySet()) {
            Security e=securities.get(sym);Stock s=stocks.get(sym);String reason=null;
            if(e==null)reason="NO_REFERENCE";
            else if(!e.series().equals("EQ"))reason="SERIES_MISMATCH";
            else if(e.listed().isAfter(feed.date()))reason="LISTED_AFTER_SESSION";
            else if(s==null)reason="NO_DATABASE_STOCK";
            else if(!s.active() || s.review())reason="IDENTITY_RESTRICTED";
            else if(s.duplicate() || !s.token().matches("[0-9]{1,50}") || tokens.getOrDefault(s.token(),0L)!=1)reason="TOKEN_INVALID_OR_DUPLICATE";
            else if(!s.isin().isEmpty() && !s.isin().equals(e.isin()))reason="ISIN_CONFLICT";
            else if(isins.getOrDefault(e.isin(),0L)>(s.isin().equals(e.isin())?1:0))reason="ISIN_OWNED_BY_OTHER_STOCK";
            if(reason!=null)excluded.add(List.of(sym,"EQ",reason));
            else candidates.add(List.of(feed.date().toString(),Long.toString(s.id()),sym,"EQ",e.isin(),s.token(),e.name(),e.listed().toString(),s.isin(),s.name()));
        }
        return new Plan(candidates,excluded);
    }
    static void create(Path feedPath,LocalDate date,Path masterPath,Path dbPath,Path out) throws Exception {
        var feed=NseDailyFile.inspect(feedPath,date);var m=NseDailyFile.read(masterPath,MASTER);var db=NseDailyFile.read(dbPath,DB);
        var securities=master(m);var p=plan(feed,securities,stocks(db));
        Files.createDirectory(out);
        write(out,"candidates.csv",CANDIDATES,p.candidates());
        write(out,"excluded.csv",List.of("symbol","series","reason"),p.exclusions());
        // Manifest binds the exact input and candidate set for review, not authenticity.
        var manifest=List.of(List.of("session_date","feed_sha256","master_sha256","db_sha256","candidates_sha256","excluded_sha256"),List.of(date.toString(),feed.sha(),NseDailyFile.sha(m.bytes()),NseDailyFile.sha(db.bytes()),hash(out.resolve("candidates.csv")),hash(out.resolve("excluded.csv"))));
        NseDailyFile.write(out,"review-manifest.csv",NseDailyFile.encode(manifest));
        System.out.println("EQ feed="+feed.eq().size()+"; reference securities="+securities.size()+"; candidates="+p.candidates().size()+"; excluded="+p.exclusions().size());
        var reasons=new TreeMap<String,Integer>();for(var r:p.exclusions())reasons.merge(r.get(2),1,Integer::sum);System.out.println("Exclusion reasons: "+reasons);
        System.out.println("Candidate SHA256: "+hash(out.resolve("candidates.csv"))+". NOT approved. No database writes.");
    }
    static String hash(Path p)throws Exception {if(Files.size(p)>10*1024*1024)throw new IllegalArgumentException("Oversized evidence");try(var in=Files.newInputStream(p)){byte[] b=in.readNBytes(10*1024*1024+1);if(b.length>10*1024*1024)throw new IllegalArgumentException("Oversized evidence");return NseDailyFile.sha(b);}}
    static void write(Path dir,String file,List<String> header,List<List<String>> rows)throws Exception {var all=new ArrayList<List<String>>();all.add(header);all.addAll(rows);NseDailyFile.write(dir,file,NseDailyFile.encode(all));}
    /** Requires explicit operator review of the exact candidate file. No auto-approval. */
    static void approve(Path candidate, String expectedHash, String evidence, Path output)throws Exception {
        var csv=NseDailyFile.read(candidate,CANDIDATES);String actual=NseDailyFile.sha(csv.bytes());
        if(!actual.equalsIgnoreCase(expectedHash))throw new IllegalArgumentException("Reviewed candidate hash mismatch");
        evidence=NseDailyFile.ref(NseDailyFile.ref(evidence,400)+"; candidate SHA256="+actual,500);
        List<List<String>> rows=new ArrayList<>();rows.add(MAP);Set<Long> ids=new HashSet<>();Set<String> symbols=new HashSet<>(),isins=new HashSet<>(),tokens=new HashSet<>();LocalDate date=null;
        for(var r:csv.rows()) {
            LocalDate d=LocalDate.parse(r.get(0));if(date==null)date=d;
            long id=NseDailyFile.nonnegativeLong(r.get(1));
            if(!date.equals(d)||id==0||!ids.add(id)||!symbols.add(symbol(r.get(2)))||!r.get(3).equals("EQ")||!NseDailyFile.validIsin(r.get(4))||!isins.add(r.get(4))||!r.get(5).matches("[0-9]{1,50}")||!tokens.add(r.get(5))||LocalDate.parse(r.get(7)).isAfter(d)||(!r.get(8).isEmpty()&&!r.get(8).equals(r.get(4))))throw new IllegalArgumentException("Invalid reviewed candidate");
            rows.add(List.of(r.get(0),r.get(1),r.get(2),r.get(3),r.get(4),r.get(5),evidence));
        }
        Files.write(output,NseDailyFile.encode(rows),StandardOpenOption.CREATE_NEW);
        System.out.println("Operator-attested mappings: "+(rows.size()-1)+". No database writes; V8 checks still required.");
    }
    public static void main(String[] a) {
        try {
            if(a.length==6 && a[0].equals("plan"))create(Path.of(a[1]),LocalDate.parse(a[2]),Path.of(a[3]),Path.of(a[4]),Path.of(a[5]));
            else if(a.length==5 && a[0].equals("approve"))approve(Path.of(a[1]),a[2],a[3],Path.of(a[4]));
            else throw new IllegalArgumentException("Usage: plan FEED DATE MASTER DB_CSV OUT | approve CANDIDATES REVIEWED_SHA256 IDENTITY_EVIDENCE OUTPUT");
        }catch(Exception e){System.err.println("Reference plan rejected: "+(e instanceof IllegalArgumentException?e.getMessage():e.getClass().getSimpleName()));System.exit(1);}
    }
}
