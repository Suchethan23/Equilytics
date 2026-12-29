package com.equilytics.marketdata.jobs;
import org.junit.jupiter.api.Test;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;
class RemoteInstrumentSnapshotTest {
    @Test void boundsAndTruncation() throws IOException {
        byte[] bytes={1,2,3};
        assertArrayEquals(bytes,RemoteInstrumentSnapshot.readBounded(new ByteArrayInputStream(bytes),3,3,System.nanoTime()));
        assertThrows(IOException.class,()->RemoteInstrumentSnapshot.readBounded(new ByteArrayInputStream(bytes),4,4,System.nanoTime()));
        assertThrows(IOException.class,()->RemoteInstrumentSnapshot.readBounded(new ByteArrayInputStream(bytes),-1,2,System.nanoTime()));
        assertEquals("https",RemoteInstrumentSnapshot.SOURCE.getScheme());
    }
}
