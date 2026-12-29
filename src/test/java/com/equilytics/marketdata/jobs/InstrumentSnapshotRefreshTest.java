package com.equilytics.marketdata.jobs;
import com.equilytics.smartapi.ScripEntry;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;
class InstrumentSnapshotRefreshTest {
    @Test void rejectsPartialAndDuplicateSnapshots() {
        var valid=IntStream.range(0,1000).mapToObj(i->new ScripEntry(""+i,"TEST"+i+"-EQ","TEST"+i,"","NSE")).toList();
        assertDoesNotThrow(()->InstrumentSnapshotRefresh.validate(valid,1000));
        assertThrows(IllegalArgumentException.class,()->InstrumentSnapshotRefresh.validate(valid.subList(0,100),1000));
        assertThrows(IllegalArgumentException.class,()->InstrumentSnapshotRefresh.validate(valid,2000));
        var duplicate=new ArrayList<>(valid);duplicate.add(valid.getFirst());
        assertThrows(IllegalArgumentException.class,()->InstrumentSnapshotRefresh.validate(duplicate,1000));
    }
    @Test void ambiguousAndMissingIdentitiesAreNeverAddedOrMutated() {
        var old=new com.equilytics.stock.entity.Stock("OLD","Old",com.equilytics.stock.entity.Stock.Exchange.NSE,null,null);
        old.setId(1L); old.setSymbolToken("100");
        var changed=new com.equilytics.stock.entity.Stock("CHANGE","Change",com.equilytics.stock.entity.Stock.Exchange.NSE,null,null);
        changed.setId(2L); changed.setSymbolToken("200");
        var plan=InstrumentSnapshotRefresh.plan(List.of(new ScripEntry("100","RENAMED-EQ","RENAMED","","NSE"),
                new ScripEntry("201","CHANGE-EQ","CHANGE","","NSE"),new ScripEntry("300","NEW-EQ","NEW","","NSE")),List.of(old,changed));
        assertEquals(List.of("NEW"),plan.additions().stream().map(ScripEntry::name).toList());
        assertEquals(Set.of("TOKEN_REUSED","TOKEN_CHANGED","ABSENT_FROM_SNAPSHOT"),plan.reviews().stream().map(InstrumentSnapshotRefresh.Review::reason).collect(java.util.stream.Collectors.toSet()));
        assertEquals("200",changed.getSymbolToken()); assertTrue(old.isActive());
    }
}
