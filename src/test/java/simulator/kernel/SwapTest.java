package simulator.kernel;

import org.junit.jupiter.api.Test;
import simulator.memory.Hardware;
import simulator.memory.PageTable;

import static org.junit.jupiter.api.Assertions.*;
import static simulator.memory.Hardware.PAGE_SIZE;

class SwapTest extends KernelFixture {
    private static final int PAGES = PageTable.PAGE_COUNT;
    private static final int SPACE = PAGES * PAGE_SIZE;
    private static final int EVICTIONS = 11 * PAGES - Hardware.FRAMES;
    private int ready;
    private int done;

    @Test
    void reusesSwapAfterFreeAndExitWithOrWithoutReload() {
        runSimulation(os -> {
            // Each new round verifies that slots from the previous round were returned.
            round(os, false, true);
            round(os, false, false);
            round(os, true, true);
            round(os, true, false);
            round(os, false, true);
        });

        Statistics stats = kernel.statistics();
        assertEquals(5L * EVICTIONS, stats.swapWrites());
        assertEquals(2L * EVICTIONS, stats.swapReads());
        assertEquals(5L * 11 * PAGES + stats.swapReads(), stats.pageFaults());
    }

    private void round(OS os, boolean reload, boolean free) {
        ready = done = 0;
        for (int i = 0; i < 10; i++) {
            int seed = i * 13;
            spawn(os, child -> worker(child, seed, reload, free));
        }
        os.switchProcess();
        assertEquals(10, ready);
        assertEquals(0, os.allocateMemory(SPACE));
        for (int i = 0; i < PAGES; i++) os.writeMemory(i * PAGE_SIZE, (byte) 7);
        assertEquals(EVICTIONS, kernel.memory.usedSwapSlots());
        assertEquals((long) EVICTIONS * PAGE_SIZE, directory.resolve("swapfile").toFile().length());
        assertTrue(os.freeMemory(0, SPACE));
        os.switchProcess();
        assertEquals(10, done);
        assertEquals(0, kernel.memory.residentPages());
        assertEquals(0, kernel.memory.usedSwapSlots());
    }

    private void worker(OS os, int seed, boolean reload, boolean free) {
        assertEquals(0, os.allocateMemory(SPACE));
        for (int i = 0; i < PAGES; i++) os.writeMemory(i * PAGE_SIZE, (byte) (seed + i));
        ready++;
        os.switchProcess();
        if (reload) {
            for (int i = 0; i < PAGES; i++) {
                assertEquals((byte) (seed + i), os.readMemory(i * PAGE_SIZE));
            }
        }
        if (free) {
            assertTrue(os.freeMemory(0, SPACE));
            assertEquals(0, os.allocateMemory(SPACE));
        }
        done++;
    }
}
