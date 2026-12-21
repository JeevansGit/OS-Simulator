package simulator.benchmark;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import simulator.kernel.Statistics;
import simulator.memory.ReplacementPolicy;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(30)
class PagingBenchmarkTest {
    @Test
    void replayProducesTheSameTwelveMeasurements() throws IOException {
        List<PagingBenchmark.Result> rows = PagingBenchmark.compare(8, 404, 256);
        assertEquals(Workload.values().length * ReplacementPolicy.values().length, rows.size());
        assertEquals(rows, PagingBenchmark.compare(8, 404, 256));
        for (PagingBenchmark.Result row : rows) {
            Statistics stats = row.stats();
            assertEquals(256, stats.memoryAccesses());
            assertEquals(stats.pageFaults() - 8, stats.evictions());
            Workload.Access[] trace = row.workload().trace(256, 404);
            long firstTouches = Arrays.stream(trace).mapToInt(Workload.Access::page).distinct().count();
            long writes = Arrays.stream(trace).filter(Workload.Access::write).count();
            // A clean disk copy can be read several times after a single write.
            assertTrue(stats.swapReads() <= stats.pageFaults() - firstTouches);
            assertTrue(stats.swapWrites() <= writes);
            assertTrue(stats.pageFaults() <= stats.tlbMisses());
        }
    }

    @Test
    void everyPolicyAvoidsEvictionWhenAllPagesFit() throws IOException {
        for (PagingBenchmark.Result row : PagingBenchmark.compare(Workload.PAGES, 99, 128)) {
            assertEquals(0, row.stats().evictions());
            assertEquals(0, row.stats().swapReads());
            if (row.workload() == Workload.SEQUENTIAL) {
                assertEquals(Workload.PAGES, row.stats().pageFaults());
            }
        }
    }

    @Test
    void workloadsUseTheSameReadWriteSchedule() {
        Workload.Access[] scan = Workload.SEQUENTIAL.trace(1024, 1);
        Workload.Access[] random = Workload.RANDOM.trace(1024, 1);
        Workload.Access[] local = Workload.LOCALITY.trace(1024, 1);
        int hot = 0;
        for (int i = 0; i < scan.length; i++) {
            assertEquals(i % Workload.PAGES, scan[i].page());
            assertEquals(scan[i].write(), random[i].write());
            assertEquals(scan[i].write(), local[i].write());
            assertEquals(scan[i].value(), local[i].value());
            if (local[i].page() < Workload.HOT_PAGES) hot++;
        }
        assertTrue(hot > 850 && hot < 1000);
    }
}
