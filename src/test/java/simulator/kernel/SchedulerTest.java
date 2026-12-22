package simulator.kernel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import simulator.process.UserlandProcess;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static simulator.kernel.Priority.*;

class SchedulerTest {
    private final TestClock clock = new TestClock();
    private final Scheduler scheduler = new Scheduler(new Random(17), clock, clock::advanceTo);

    private static final class Stub extends UserlandProcess {
        @Override
        public void main() {}
    }

    @ParameterizedTest
    @CsvSource({"0, REALTIME", "5, REALTIME", "6, INTERACTIVE", "8, INTERACTIVE", "9, BACKGROUND"})
    void selectsWeightedPriorityWhenAllQueuesAreReady(int roll, Priority expected) {
        Random fixedRoll = new Random(0) {
            @Override
            public int nextInt(int bound) {
                assertEquals(10, bound);
                return roll;
            }
        };
        Scheduler queues = new Scheduler(fixedRoll, clock, clock::advanceTo);
        for (Priority priority : Priority.values()) queues.create(new Stub(), priority);
        queues.switchProcess();
        assertEquals(expected, queues.current().priority);
    }

    @Test
    void wakesAtDeadlineAndKeepsFifoOrder() {
        PCB first = scheduler.create(new Stub(), BACKGROUND);
        PCB second = scheduler.create(new Stub(), BACKGROUND);
        scheduler.switchProcess();
        assertSame(first, scheduler.current());
        scheduler.sleep(100);
        clock.advanceTo(99);
        scheduler.switchProcess();
        assertSame(second, scheduler.current());
        clock.advanceTo(100);
        scheduler.switchProcess();
        assertSame(first, scheduler.current());
    }

    @ParameterizedTest
    @EnumSource(SchedulingPolicy.class)
    void waitsOnlyWhenNoJobIsReadyAndWakesTheEarliestSleeper(SchedulingPolicy policy) {
        Scheduler queues = new Scheduler(new Random(17), clock, clock::advanceTo, policy);
        PCB late = queues.create(new Stub(), BACKGROUND);
        PCB early = queues.create(new Stub(), BACKGROUND);
        queues.switchProcess();
        assertSame(late, queues.current());

        queues.sleep(100);
        queues.awaitSleeper();
        assertSame(early, queues.current());
        assertEquals(0, clock.millis(), "Ready work must run immediately");

        queues.sleep(30);
        assertNull(queues.current());
        queues.awaitSleeper();
        assertSame(early, queues.current());
        assertEquals(30, clock.millis());

        queues.exit();
        queues.awaitSleeper();
        assertSame(late, queues.current());
        assertEquals(100, clock.millis());
        queues.exit();
        assertFalse(queues.hasProcesses());
    }

    @Test
    void demotesAfterFiveTicksPerLevel() {
        PCB process = scheduler.create(new Stub(), REALTIME);
        scheduler.switchProcess();
        for (int i = 0; i < 4; i++) scheduler.tick();
        assertEquals(REALTIME, process.priority);
        scheduler.tick();
        assertEquals(INTERACTIVE, process.priority);
        for (int i = 0; i < 5; i++) scheduler.tick();
        assertEquals(BACKGROUND, process.priority);
    }
}
