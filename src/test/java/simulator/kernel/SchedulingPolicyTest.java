package simulator.kernel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import simulator.process.UserlandProcess;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static simulator.kernel.Priority.*;
import static simulator.kernel.SchedulingPolicy.*;

class SchedulingPolicyTest {
    private final TestClock clock = new TestClock();

    private static final class Stub extends UserlandProcess {
        @Override
        public void main() {}
    }

    private Scheduler alwaysFavorRealtime(SchedulingPolicy policy) {
        Random alwaysZero = new Random(0) {
            @Override
            public int nextInt(int bound) {
                return 0;
            }
        };
        return new Scheduler(alwaysZero, clock, clock::advanceTo, policy);
    }

    @Test
    void weightedDrawsCanKeepSkippingBackground() {
        Scheduler s = alwaysFavorRealtime(WEIGHTED);
        s.create(new Stub(), BACKGROUND);
        PCB high = s.create(new Stub(), REALTIME);
        for (int i = 0; i < 100; i++) {
            s.switchProcess();
            assertSame(high, s.current());
        }
    }

    @Test
    void agingBreaksAnUnluckyStreakWithoutChangingBasePriority() {
        Scheduler s = alwaysFavorRealtime(AGING);
        PCB low = s.create(new Stub(), BACKGROUND);
        PCB high = s.create(new Stub(), REALTIME);
        for (int cycle = 0; cycle < 3; cycle++) {
            for (int i = 0; i < AGING_THRESHOLD; i++) {
                s.switchProcess();
                assertSame(high, s.current());
            }
            s.switchProcess();
            assertSame(low, s.current());
            assertEquals(BACKGROUND, low.priority);
        }
    }

    @Test
    void simultaneousOverdueJobsRunInArrivalOrderAcrossQueues() {
        Scheduler s = alwaysFavorRealtime(AGING);
        PCB first = s.create(new Stub(), BACKGROUND);
        PCB second = s.create(new Stub(), INTERACTIVE);
        s.create(new Stub(), REALTIME);
        for (int i = 0; i < AGING_THRESHOLD; i++) s.switchProcess();
        s.switchProcess();
        assertSame(first, s.current());
        s.switchProcess();
        assertSame(second, s.current());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void blockedTimeDoesNotEarnReadyAge(boolean sleeping) {
        Scheduler s = alwaysFavorRealtime(AGING);
        PCB low = s.create(new Stub(), BACKGROUND);
        s.switchProcess();
        PCB high = s.create(new Stub(), REALTIME);
        if (sleeping) s.sleep(500);
        else s.waitForMessage();
        for (int i = 0; i < 3 * AGING_THRESHOLD; i++) s.switchProcess();
        if (sleeping) clock.advanceTo(500);
        else s.wakeUp(low.pid);
        for (int i = 0; i < AGING_THRESHOLD; i++) {
            s.switchProcess();
            assertSame(high, s.current());
        }
        s.switchProcess();
        assertSame(low, s.current());
    }

    @Test
    void arrivalsCannotOvertakeAnOverdueJob() {
        Scheduler s = alwaysFavorRealtime(AGING);
        PCB oldest = s.create(new Stub(), BACKGROUND);
        for (int i = 0; i < AGING_THRESHOLD; i++) {
            s.create(new Stub(), REALTIME);
            if (i == 0) s.switchProcess();
            else s.exit();
            assertEquals(REALTIME, s.current().priority);
        }
        s.create(new Stub(), REALTIME);
        s.exit();
        assertSame(oldest, s.current());
    }

    @Test
    void roundRobinRequeuesBehindAllOtherPriorities() {
        Scheduler s = alwaysFavorRealtime(ROUND_ROBIN);
        PCB a = s.create(new Stub(), BACKGROUND);
        PCB b = s.create(new Stub(), REALTIME);
        PCB c = s.create(new Stub(), INTERACTIVE);
        for (PCB next : new PCB[]{a, b, c, a, b, c}) {
            s.switchProcess();
            assertSame(next, s.current());
        }
        s.exit();
        assertSame(a, s.current());
        s.exit();
        s.exit();
        assertNull(s.current());
    }
}
