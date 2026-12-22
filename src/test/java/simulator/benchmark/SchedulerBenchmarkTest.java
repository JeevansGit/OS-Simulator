package simulator.benchmark;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import simulator.kernel.SchedulingPolicy;

import java.io.IOException;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static simulator.benchmark.SchedulerBenchmark.*;
import static simulator.benchmark.SchedulerBenchmark.Scenario.*;
import static simulator.kernel.SchedulingPolicy.*;

@Timeout(30)
class SchedulerBenchmarkTest {
    @ParameterizedTest
    @EnumSource(SchedulingPolicy.class)
    void balancedBatchHasHandCalculatedWaitsAndCompletionTimes(SchedulingPolicy policy) throws IOException {
        Result r = measure(BALANCED, policy, 42);
        assertEquals(64, r.order().size());
        // First turns are 0..3 and the four jobs finish after 61..64 turns.
        assertEquals(1.5, r.meanResponse());
        assertEquals(62.5, r.meanTurnaround());
        assertEquals(3, r.maxWait());
        assertEquals(3, r.maxBackgroundWait());
        assertEquals(0, r.longWaits());
    }

    @Test
    void everyPolicyExecutesIdenticalWorkAndReplaysExactly() throws IOException {
        for (Scenario s : Scenario.values()) {
            for (SchedulingPolicy p : SchedulingPolicy.values()) {
                Result r = measure(s, p, 404);
                assertEquals(r, measure(s, p, 404));
                for (int i = 0; i < s.jobs.size(); i++) {
                    assertEquals(s.jobs.get(i).units(), Collections.frequency(r.order(), i));
                }
            }
        }
    }

    @Test
    void agingKeepsWaitsBoundedEvenWhenSeveralJobsAreOverdue() throws IOException {
        int peers = CONTENDED.jobs.size() - 1;
        for (int seed = 0; seed < 20; seed++) {
            Result r = measure(CONTENDED, AGING, seed);
            assertTrue(r.maxWait() <= AGING_THRESHOLD + peers, "Unexpected wait at seed " + seed);
        }
    }

    @Test
    void agingProtectsTheTailOnTheDocumentedTrace() throws IOException {
        Result original = measure(CONTENDED, WEIGHTED, 404);
        Result aged = measure(CONTENDED, AGING, 404);
        assertTrue(aged.maxBackgroundWait() < original.maxBackgroundWait());
        assertTrue(aged.longWaits() < original.longWaits());
        assertEquals(CONTENDED.jobs.size() - 1, measure(CONTENDED, ROUND_ROBIN, 404).maxWait());
    }
}
