import java.nio.file.*;
import java.time.*;
import java.util.*;

/** Draft calendar only; never marks evidence verified. Special sessions remain unknown. */
public final class NseCalendarPlan {
    static final String CIRCULAR="NSE/CMTR/78111 (2026-12-22) https://nsearchives.nseindia.com/content/circulars/CMTR78111.pdf";
    static final Set<LocalDate> HOLIDAYS=dates("2027-01-26","2027-03-10","2027-03-22","2027-03-26","2027-04-14","2027-04-15","2027-04-19","2027-05-17","2027-06-16");
    static final Set<LocalDate> HOLIDAYS_2026=dates("2026-12-25");
    static final LocalDate SPECIAL=LocalDate.parse("2027-10-29");
    static final List<String> HEADER=List.of("exchange","session_date","draft_status","draft_closes_at","source_reference","review_status");
    static final List<String> REVIEWED=List.of("exchange","session_date","trading_day","closes_at","source_reference");
    static Set<LocalDate> dates(String... values){Set<LocalDate> result=new HashSet<>();for(String s:values)result.add(LocalDate.parse(s));return Set.copyOf(result);}
    static List<List<String>> draft(){
        List<List<String>> result=new ArrayList<>();
        for(LocalDate d=LocalDate.of(2026,12,22);!d.isAfter(LocalDate.of(2027,12,31));d=d.plusDays(1)){
            boolean weekend=d.getDayOfWeek()==DayOfWeek.SATURDAY||d.getDayOfWeek()==DayOfWeek.SUNDAY;
            String status=d.equals(SPECIAL)?"SPECIAL_TIME_PENDING":weekend||HOLIDAYS.contains(d)||HOLIDAYS_2026.contains(d)?"EXPECTED_CLOSED":"EXPECTED_OPEN";
            String close=status.equals("EXPECTED_OPEN")?d+"T16:00:00+05:30":"";
            String ref=d.getYear()==2027?CIRCULAR:"2026 holiday list supplied by operator; confirm amendments and session timings";
            result.add(List.of("NSE",d.toString(),status,close,ref,"UNVERIFIED"));
        }return result;
    }
    static void validate(Path file)throws Exception {
        var csv=NseDailyFile.read(file,REVIEWED);Set<LocalDate> seen=new HashSet<>();
        for(var r:csv.rows()){
            LocalDate d=LocalDate.parse(r.get(1));if(!r.get(0).equals("NSE")||!seen.add(d))throw new IllegalArgumentException("Invalid or duplicate calendar date");
            if(!r.get(2).equals("true")&&!r.get(2).equals("false"))throw new IllegalArgumentException("Trading day must be true or false");
            boolean open=r.get(2).equals("true");
            if(open){var close=OffsetDateTime.parse(r.get(3));if(!close.getOffset().equals(ZoneOffset.ofHoursMinutes(5,30))||!close.toLocalDate().equals(d))throw new IllegalArgumentException("Close must be on session date in IST");}
            else if(!r.get(3).isEmpty())throw new IllegalArgumentException("Closed date cannot have close time");
            NseDailyFile.ref(r.get(4),500);
        }
        System.out.println("Reviewed-format calendar rows: "+seen.size()+"; SHA256: "+NseDailyFile.sha(csv.bytes())+". Format validation is not verification of evidence.");
    }
    public static void main(String[] a){try{
        if(a.length==2&&a[0].equals("draft")){var rows=new ArrayList<List<String>>();rows.add(HEADER);rows.addAll(draft());Files.write(Path.of(a[1]),NseDailyFile.encode(rows),StandardOpenOption.CREATE_NEW);System.out.println("Unverified draft only: "+(rows.size()-1)+" dates; special session time pending.");}
        else if(a.length==2&&a[0].equals("validate"))validate(Path.of(a[1]));
        else throw new IllegalArgumentException("Usage: draft OUT | validate REVIEWED_CSV");
    }catch(Exception e){System.err.println("Calendar rejected: "+(e instanceof IllegalArgumentException?e.getMessage():e.getClass().getSimpleName()));System.exit(1);}}
}
