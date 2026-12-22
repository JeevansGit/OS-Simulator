package simulator.kernel;

import org.junit.jupiter.api.Test;
import simulator.memory.PagingConfig;
import simulator.memory.ReplacementPolicy;
import simulator.trace.EventTrace;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EventTraceTest extends KernelFixture {
    @Test
    void eventsMatchCountersAndIdentifyTheEvictedOwner() {
        ByteArrayOutputStream events = new ByteArrayOutputStream();
        paging = new PagingConfig(1, ReplacementPolicy.FIFO, 1);
        try (PrintStream out = new PrintStream(events)) {
            trace = new EventTrace(out);
            runSimulation(os -> {
                os.allocateMemory(1);
                os.writeMemory(0, (byte) 42);
                spawn(os, child -> {
                    child.allocateMemory(1);
                    assertEquals(0, child.readMemory(0));
                    child.switchProcess();
                });
                os.switchProcess();
                assertEquals(42, os.readMemory(0));
            });
        }
        List<String> lines = events.toString().lines().toList();
        assertEquals("1 START pid=1", lines.get(0));
        for (int i = 0; i < lines.size(); i++) assertTrue(lines.get(i).startsWith((i + 1) + " "));
        assertTrue(events.toString().contains("SYSCALL pid=1 name=createProcess"));
        assertTrue(events.toString().contains("SWITCH from=1 to=2"));
        assertTrue(events.toString().contains("SWAP_WRITE pid=1 page=0 frame=0 slot=0"));
        assertTrue(events.toString().contains("CLEAN_EVICTION pid=2 page=0 frame=0"));
        assertTrue(events.toString().contains("SWAP_READ pid=1 page=0 frame=0 slot=0"));
        Statistics stats = kernel.statistics();
        assertEquals(stats.contextSwitches(), count(lines, "SWITCH"));
        assertEquals(stats.systemCalls(), count(lines, "SYSCALL"));
        assertEquals(stats.pageFaults(), count(lines, "PAGE_FAULT"));
        assertEquals(stats.swapWrites(), count(lines, "SWAP_WRITE"));
        assertEquals(stats.swapReads(), count(lines, "SWAP_READ"));
        assertEquals(stats.swapWritesAvoided(), count(lines, "CLEAN_EVICTION"));
        assertEquals(2, count(lines, "EXIT"));
    }

    private long count(List<String> lines, String kind) {
        return lines.stream().filter(line -> line.contains(" " + kind + " ")).count();
    }
}
