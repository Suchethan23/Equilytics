import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.format.*;
import java.util.*;
import java.util.regex.Pattern;

/** Local, dependency-free NSE security-wise delivery report adapter. No network or database access. */
public final class NseDailyFile {
    private static final int MAX_BYTES = 10 * 1024 * 1024, MAX_ROWS = 10000;
    private static final List<String> SOURCE = List.of("SYMBOL","SERIES","DATE1","PREV_CLOSE","OPEN_PRICE","HIGH_PRICE","LOW_PRICE","LAST_PRICE","CLOSE_PRICE","AVG_PRICE","TTL_TRD_QNTY","TURNOVER_LACS","NO_OF_TRADES","DELIV_QTY","DELIV_PER");
    private static final List<String> MAPPING = List.of("session_date","stock_id","symbol","series","isin","provider_token","identity_reference");
    private static final DateTimeFormatter NSE_DATE = new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd-MMM-uuuu").toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern SYMBOL = Pattern.compile("[A-Z0-9&._-]{1,50}");
    record Bar(String symbol, String open, String high, String low, String close, long volume) {}
    record Feed(LocalDate date, String sha, Map<String,Bar> eq, Map<String,Integer> series, int rows) {}
    record Mapping(long stockId, String symbol, String isin, String token, String reference) {}
    record Csv(byte[] bytes, List<List<String>> rows) {}

    public static void main(String[] args) {
        try {
            if (args.length == 3 && args[0].equals("inspect")) {
                print(inspect(Path.of(args[1]), LocalDate.parse(args[2])));
            } else if ((args.length == 9 || args.length == 10) && args[0].equals("prepare")) {
                boolean partial = args.length == 10 && args[9].equals("--allow-partial");
                if (args.length == 10 && !partial) throw new IllegalArgumentException("Unknown option");
                prepare(Path.of(args[1]), LocalDate.parse(args[2]), Path.of(args[3]), Path.of(args[4]), args[5], args[6], args[7], args[8], partial);
            } else throw new IllegalArgumentException("Usage: inspect FILE YYYY-MM-DD | prepare FILE DATE MAPPINGS OUT SOURCE AUTHORIZATION FINALITY REVIEWER [--allow-partial]");
        } catch (Exception ex) {
            System.err.println("Daily file rejected: " + (ex instanceof IllegalArgumentException ? ex.getMessage() : ex.getClass().getSimpleName()));
            System.exit(1);
        }
    }
    static Csv read(Path path, List<String> header) throws IOException {
        if (!Files.isRegularFile(path) || Files.size(path) > MAX_BYTES) throw new IllegalArgumentException("Missing or oversized input file");
        byte[] bytes;
        try (var in = Files.newInputStream(path)) { bytes = in.readNBytes(MAX_BYTES+1); }
        if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("Input exceeds size limit");
        String text = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        if (text.startsWith("\ufeff")) text = text.substring(1);
        List<List<String>> rows = new ArrayList<>();
        try (var reader = new BufferedReader(new StringReader(text))) {
            String first = reader.readLine();
            if (first == null || !parseLine(first).equals(header)) throw new IllegalArgumentException("Unexpected CSV header");
            for (String line; (line=reader.readLine()) != null;) {
                if (rows.size() >= MAX_ROWS) throw new IllegalArgumentException("Too many CSV records");
                var fields = parseLine(line);
                if (fields.size() != header.size()) throw new IllegalArgumentException("Wrong CSV field count at record " + (rows.size()+1));
                rows.add(fields);
            }
        }
        if (rows.isEmpty()) throw new IllegalArgumentException("Empty CSV");
        return new Csv(bytes, rows);
    }
    // Strict single-line CSV. Supports quoted fields and escaped quotes, rejects embedded newlines/control chars.
    static List<String> parseLine(String line) {
        if (line.length()>8192 || line.chars().anyMatch(c->c<32 || c==127)) throw new IllegalArgumentException("Invalid CSV line");
        List<String> fields = new ArrayList<>();
        int i=0;
        while (true) {
            while (i<line.length() && line.charAt(i)==' ') i++;
            StringBuilder b = new StringBuilder();
            if (i<line.length() && line.charAt(i)=='"') {
                i++; boolean closed=false;
                while (i<line.length()) {
                    char c=line.charAt(i++);
                    if(c=='"') { if(i<line.length() && line.charAt(i)=='"') {b.append('"');i++;} else {closed=true;break;} }
                    else b.append(c);
                }
                if(!closed) throw new IllegalArgumentException("Unterminated CSV quote");
                while(i<line.length() && line.charAt(i)==' ') i++;
                if(i<line.length() && line.charAt(i)!=',') throw new IllegalArgumentException("Unexpected character after CSV quote");
            } else {
                while(i<line.length() && line.charAt(i)!=',') {char c=line.charAt(i++);if(c=='"') throw new IllegalArgumentException("Unexpected CSV quote");b.append(c);}
            }
            fields.add(b.toString().strip());
            if(i==line.length()) break;
            i++;
        }
        return fields;
    }
    static Feed inspect(Path path, LocalDate date) throws Exception {
        Csv csv=read(path,SOURCE);
        Map<String,Bar> eq=new TreeMap<>(); Map<String,Integer> series=new TreeMap<>(); Set<String> keys=new HashSet<>();
        for (var r:csv.rows()) {
            String symbol=r.get(0), kind=r.get(1);
            if(!SYMBOL.matcher(symbol).matches() || !kind.matches("[A-Z0-9]{1,10}")) throw new IllegalArgumentException("Invalid symbol or series");
            if(!LocalDate.parse(r.get(2),NSE_DATE).equals(date)) throw new IllegalArgumentException("Mixed or unexpected trading date");
            if(!keys.add(symbol+":"+kind)) throw new IllegalArgumentException("Duplicate symbol/series");
            series.merge(kind,1,Integer::sum);
            if(!kind.equals("EQ")) continue;
            BigDecimal o=price(r.get(4)),h=price(r.get(5)),l=price(r.get(6)),c=price(r.get(8));
            if(h.compareTo(o.max(c).max(l))<0 || l.compareTo(o.min(c))>0) throw new IllegalArgumentException("Invalid OHLC for EQ row");
            long v=nonnegativeLong(r.get(10));
            eq.put(symbol,new Bar(symbol,o.toPlainString(),h.toPlainString(),l.toPlainString(),c.toPlainString(),v));
        }
        if(eq.isEmpty()) throw new IllegalArgumentException("No EQ records");
        return new Feed(date,sha(csv.bytes()),eq,series,csv.rows().size());
    }
    static BigDecimal price(String s) {
        if(!s.matches("[0-9]{1,9}(\\.[0-9]{1,8})?")) throw new IllegalArgumentException("Invalid price format");
        BigDecimal p=new BigDecimal(s);
        if(p.signum()<=0 || p.compareTo(new BigDecimal("1000000000"))>=0) throw new IllegalArgumentException("Price out of range");
        return p;
    }
    static long nonnegativeLong(String s) {
        if(!s.matches("[0-9]{1,19}")) throw new IllegalArgumentException("Invalid integer");
        return Long.parseLong(s);
    }
    static boolean validIsin(String s) {
        if(!s.matches("[A-Z]{2}[A-Z0-9]{9}[0-9]")) return false;
        StringBuilder digits=new StringBuilder();
        for(char c:s.toCharArray()) {if(c>='A') digits.append(c-'A'+10);else digits.append(c);}
        int sum=0; boolean doubleIt=false;
        for(int i=digits.length()-1;i>=0;i--) {int n=digits.charAt(i)-'0';if(doubleIt)n*=2;sum+=n/10+n%10;doubleIt=!doubleIt;}
        return sum%10==0;
    }
    static String ref(String s, int max) {
        if(s.isBlank() || s.length()>max || s.chars().anyMatch(c->c<32 || c==127)) throw new IllegalArgumentException("Missing or invalid evidence reference");
        return s;
    }
    static Map<String,Mapping> mappings(Csv csv, Feed feed) {
        Map<String,Mapping> result=new TreeMap<>();Set<Long> ids=new HashSet<>();Set<String> isins=new HashSet<>(),tokens=new HashSet<>();
        for(var r:csv.rows()) {
            long id=nonnegativeLong(r.get(1)); String symbol=r.get(2),isin=r.get(4),token=r.get(5);
            if(!LocalDate.parse(r.get(0)).equals(feed.date()) || id==0 || !r.get(3).equals("EQ") || !feed.eq().containsKey(symbol) || !validIsin(isin) || !token.matches("[0-9]{1,50}")) throw new IllegalArgumentException("Invalid or unmatched dated mapping");
            if(!ids.add(id) || !isins.add(isin) || !tokens.add(token) || result.containsKey(symbol)) throw new IllegalArgumentException("Duplicate mapping identity");
            result.put(symbol,new Mapping(id,symbol,isin,token,ref(r.get(6),500)));
        }
        return result;
    }
    static void prepare(Path raw, LocalDate date, Path mapping, Path out, String source, String authorization, String finality, String reviewer, boolean partial) throws Exception {
        Feed feed=inspect(raw,date); Csv evidence=read(mapping,MAPPING); var verified=mappings(evidence,feed);
        if(!partial && verified.size()!=feed.eq().size()) throw new IllegalArgumentException("Not every EQ record has reviewed identity evidence; use explicit partial option only after review");
        source=ref(ref(source,400)+"; raw SHA256="+feed.sha(),500);
        authorization=ref(authorization,500);finality=ref(finality,500);
        reviewer=ref(ref(reviewer,400)+"; mapping SHA256="+sha(evidence.bytes()),500);
        List<List<String>> normalized=new ArrayList<>(), promotion=new ArrayList<>(), excluded=new ArrayList<>();
        normalized.add(List.of("session_date","symbol","series","isin","open_price","high_price","low_price","close_price","volume"));
        promotion.add(List.of("stock_id","symbol","series","isin","provider_token","identity_reference"));
        excluded.add(List.of("symbol","series","reason"));
        for(Bar b:feed.eq().values()) {
            Mapping m=verified.get(b.symbol());
            if(m==null) {excluded.add(List.of(b.symbol(),"EQ","NO_REVIEWED_MAPPING"));continue;}
            normalized.add(List.of(date.toString(),b.symbol(),"EQ",m.isin(),b.open(),b.high(),b.low(),b.close(),Long.toString(b.volume())));
            promotion.add(List.of(Long.toString(m.stockId()),b.symbol(),"EQ",m.isin(),m.token(),m.reference()));
        }
        byte[] normalizedBytes=encode(normalized);
        // Create a new directory only after validation; never overwrite a prior prepared batch.
        Files.createDirectory(out);
        write(out,"normalized.csv",normalizedBytes);
        write(out,"mapping.csv",encode(promotion));
        write(out,"excluded.csv",encode(excluded));
        write(out,"manifest.csv",encode(List.of(List.of("exchange","session_date","file_sha256","source_reference","authorization_reference"),List.of("NSE",date.toString(),sha(normalizedBytes),source,authorization))));
        write(out,"approval.csv",encode(List.of(List.of("finality_reference","reviewer_reference"),List.of(finality,reviewer))));
        print(feed);System.out.println("Prepared rows: "+verified.size()+"; excluded EQ rows: "+(feed.eq().size()-verified.size()));
        System.out.println("Prepared normalized SHA256: "+sha(normalizedBytes)+". No database writes performed.");
    }
    static void write(Path dir,String name,byte[] bytes) throws IOException {Files.write(dir.resolve(name),bytes,StandardOpenOption.CREATE_NEW);}
    static byte[] encode(List<List<String>> rows) {
        StringBuilder out=new StringBuilder();
        for(var row:rows) {out.append(String.join(",",row.stream().map(s->"\""+s.replace("\"","\"\"")+"\"").toList())).append('\n');}
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }
    static String sha(byte[] b) throws Exception {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));}
    static void print(Feed f) {System.out.println("NSE session: "+f.date()+"; rows: "+f.rows()+"; EQ validated: "+f.eq().size()+"; series: "+f.series()+"; SHA256: "+f.sha());}
}
