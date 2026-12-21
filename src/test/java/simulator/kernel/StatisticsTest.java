package simulator.kernel;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StatisticsTest extends KernelFixture {
    @Test
    void startsAtZeroAndSamplingDoesNotChangeTheTotals() {
        runSimulation(os -> {
            Statistics before = os.statistics();
            assertEquals(new Statistics(0, 0, 0, 0, 0, 0, 0, 0), before);
            assertEquals(0.0, before.tlbHitRate());
            assertTrue(before.summary().contains("0.00%"));
            assertEquals(before, os.statistics());
            os.getPid();
            assertEquals(1, os.statistics().systemCalls());
            assertEquals(0, before.systemCalls());
        });
    }

    @Test
    void firstTouchFaultsAndRepeatedAccessHits() {
        runSimulation(os -> {
            int page = os.allocateMemory(1);
            assertEquals(0, os.statistics().pageFaults());
            os.writeMemory(page, (byte) 7);
            assertEquals(7, os.readMemory(page));
            Statistics stats = os.statistics();
            assertEquals(2, stats.memoryAccesses());
            assertEquals(1, stats.tlbHits());
            assertEquals(1, stats.tlbMisses());
            assertEquals(50.0, stats.tlbHitRate());
            assertEquals(1, stats.pageFaults());
            assertEquals(0, stats.swapReads());
            assertEquals(0, stats.swapWrites());
            assertEquals(2, stats.systemCalls()); // Allocation and one TLB refill.
        });
    }

    @Test
    void returningToAResidentPageMissesTheTlbWithoutFaultingAgain() {
        runSimulation(os -> {
            int page = os.allocateMemory(1);
            os.writeMemory(page, (byte) 5);
            spawn(os, child -> child.getPid());
            os.switchProcess();
            assertEquals(5, os.readMemory(page));
            Statistics stats = os.statistics();
            assertEquals(2, stats.contextSwitches());
            assertEquals(2, stats.tlbMisses());
            assertEquals(1, stats.pageFaults());
        });
    }

    @Test
    void yieldingOrSleepingAloneDoesNotCountAsChangingProcesses() {
        runSimulation(os -> {
            os.switchProcess();
            os.sleep(100);
            assertEquals(0, os.statistics().contextSwitches());
            assertEquals(2, os.statistics().systemCalls());
        });
    }

    @Test
    void invalidAccessIsAMissButNotADemandPageFault() {
        runWithFault(os -> {
            spawn(os, child -> child.readMemory(0));
            os.switchProcess();
            assertEquals(1, os.statistics().tlbMisses());
            assertEquals(0, os.statistics().pageFaults());
        });
        assertTrue(errors.toString().contains("Unallocated virtual page"));
    }
}
