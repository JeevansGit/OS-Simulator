package simulator.kernel;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import simulator.memory.PagingConfig;
import simulator.memory.ReplacementPolicy;

import static org.junit.jupiter.api.Assertions.*;
import static simulator.memory.Hardware.PAGE_SIZE;

class PageReplacementTest extends KernelFixture {
    @ParameterizedTest
    @EnumSource(ReplacementPolicy.class)
    void dirtyWritesOnTlbHitsAndCleanReloadsKeepTheirBacking(ReplacementPolicy policy) {
        paging = new PagingConfig(1, policy, 1);
        runSimulation(os -> {
            int a = os.allocateMemory(2 * PAGE_SIZE) + PAGE_SIZE - 1;
            int b = a + PAGE_SIZE;
            assertEquals(0, os.readMemory(a));
            os.writeMemory(a, (byte) 42);
            assertEquals(0, os.readMemory(b));
            assertEquals(42, os.readMemory(a));

            // Evict the reloaded page without a write. Its disk copy is still valid.
            assertEquals(0, os.readMemory(b));
            assertEquals(42, os.readMemory(a));
            assertEquals(1, os.statistics().swapWrites());
            assertEquals(3, os.statistics().swapWritesAvoided());

            os.writeMemory(a, (byte) 99);
            assertEquals(0, os.readMemory(b));
            assertEquals(99, os.readMemory(a));
            Statistics stats = os.statistics();
            assertEquals(7, stats.tlbMisses());
            assertEquals(2, stats.tlbHits());
            assertEquals(7, stats.pageFaults());
            assertEquals(6, stats.evictions());
            assertEquals(2, stats.swapWrites());
            assertEquals(4, stats.swapWritesAvoided());
            assertEquals(3, stats.swapReads());
            assertEquals(1, kernel.memory.usedSwapSlots());
            assertTrue(os.freeMemory(0, 2 * PAGE_SIZE));
            assertEquals(0, kernel.memory.usedSwapSlots());
            assertEquals(stats.evictions(), os.statistics().evictions());
        });
    }

    @ParameterizedTest
    @EnumSource(ReplacementPolicy.class)
    void cleanZeroPagesNeverUseSwapSpace(ReplacementPolicy policy) {
        paging = new PagingConfig(2, policy, 11);
        runSimulation(os -> {
            int base = os.allocateMemory(10 * PAGE_SIZE);
            for (int page = 0; page < 10; page++) {
                assertEquals(0, os.readMemory(base + page * PAGE_SIZE));
            }
            assertEquals(8, os.statistics().swapWritesAvoided());
            assertEquals(0, os.statistics().swapWrites());
            assertEquals(0, os.statistics().swapReads());
            assertEquals(0, kernel.memory.usedSwapSlots());
        });
        assertEquals(0, directory.resolve("swapfile").toFile().length());
    }

    @ParameterizedTest
    @EnumSource(ReplacementPolicy.class)
    void sameVirtualPageInTwoProcessesSharesOneFrameSafely(ReplacementPolicy policy) {
        paging = new PagingConfig(1, policy, 2);
        runSimulation(os -> {
            assertEquals(0, os.allocateMemory(1));
            os.writeMemory(0, (byte) 11);
            spawn(os, child -> {
                assertEquals(0, child.allocateMemory(1));
                assertEquals(0, child.readMemory(0));
                child.writeMemory(0, (byte) 33);
                child.switchProcess();
                assertEquals(33, child.readMemory(0));
            });
            os.switchProcess();
            assertEquals(11, os.readMemory(0));
            os.switchProcess();
            assertEquals(11, os.readMemory(0));
            assertEquals(2, os.statistics().swapWrites());
            assertEquals(3, os.statistics().swapReads());
        });
    }

    @ParameterizedTest
    @CsvSource({"FIFO, 5", "LRU, 4", "CLOCK, 5"})
    void knownReferenceString(ReplacementPolicy policy, long expectedFaults) {
        paging = new PagingConfig(3, policy, 17);
        runSimulation(os -> {
            int base = os.allocateMemory(4 * PAGE_SIZE);
            for (int page : new int[]{0, 1, 2, 0, 3, 0}) {
                os.readMemory(base + page * PAGE_SIZE);
            }
            assertEquals(expectedFaults, os.statistics().pageFaults());
        });
    }
}
