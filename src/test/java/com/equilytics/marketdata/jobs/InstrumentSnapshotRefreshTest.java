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
}
