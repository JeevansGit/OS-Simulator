package simulator.benchmark;

import simulator.kernel.OS;
import simulator.kernel.Priority;
import simulator.kernel.SchedulingPolicy;
import simulator.memory.PagingConfig;
import simulator.process.UserlandProcess;

import java.io.IOException;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static simulator.kernel.Priority.*;
import static simulator.kernel.SchedulingPolicy.AGING_THRESHOLD;

/** One dispatch gives a worker one unit of service, independent of host timing. */
public final class SchedulerBenchmark {
    private SchedulerBenchmark() {}

    record Job(Priority priority, int units) {}

    record Group(Priority priority, int count, int units) {}

    enum Scenario {
        BALANCED(new Group(BACKGROUND, 4, 16)),
        MIXED(new Group(REALTIME, 2, 4), new Group(INTERACTIVE, 2, 12), new Group(BACKGROUND, 2, 30)),
        CONTENDED(new Group(REALTIME, 4, 64), new Group(INTERACTIVE, 3, 48), new Group(BACKGROUND, 3, 16));

        final List<Job> jobs;

        Scenario(Group... groups) {
            List<Job> batch = new ArrayList<>();
            for (Group group : groups) {
                batch.addAll(Collections.nCopies(group.count(), new Job(group.priority(), group.units())));
            }
            jobs = List.copyOf(batch);
        }
    }

    record Result(Scenario workload, SchedulingPolicy policy, List<Integer> order,
                  double meanResponse, double meanTurnaround, int maxWait, int maxBackgroundWait,
                  int longWaits) {}

    // No worker can run until the launcher returns. All jobs are ready at time zero.
    private static final class Batch extends UserlandProcess {
        final List<Job> jobs;
        final List<Integer> order = new ArrayList<>();

        Batch(List<Job> jobs) {
            this.jobs = jobs;
        }

        @Override
        public void main() {
            for (int i = 0; i < jobs.size(); i++) {
                Job job = jobs.get(i);
                int index = i;
                os().createProcess(new UserlandProcess() {
                    @Override
                    public void main() {
                        for (int remaining = job.units(); remaining > 0; remaining--) {
                            order.add(index);
                            if (remaining > 1) os().switchProcess();
                        }
                    }
                }, job.priority());
            }
        }
    }

    static Result measure(Scenario scenario, SchedulingPolicy policy, long seed) throws IOException {
        Batch batch = new Batch(scenario.jobs);
        PagingConfig defaults = PagingConfig.defaults();
        OS.measure(batch, new PagingConfig(defaults.frames(), defaults.policy(), seed), policy);

        int n = scenario.jobs.size();
        int[] finish = new int[n];
        int[] service = new int[n];
        int response = 0, turnaround = 0, maxWait = 0, maxBackgroundWait = 0, longWaits = 0;
        for (int t = 0; t < batch.order.size(); t++) {
            int job = batch.order.get(t);
            if (service[job] == 0) response += t;
            service[job]++;
            int wait = t - finish[job];
            maxWait = Math.max(maxWait, wait);
            if (scenario.jobs.get(job).priority() == BACKGROUND) {
                maxBackgroundWait = Math.max(maxBackgroundWait, wait);
            }
            if (wait > AGING_THRESHOLD) longWaits++;
            finish[job] = t + 1;
        }
        for (int job = 0; job < n; job++) {
            if (service[job] != scenario.jobs.get(job).units()) {
                throw new IllegalStateException("Incomplete scheduler run for " + scenario + " / " + policy);
            }
            turnaround += finish[job];
        }
        return new Result(scenario, policy, List.copyOf(batch.order), (double) response / n,
                (double) turnaround / n, maxWait, maxBackgroundWait, longWaits);
    }

    public static void run(long seed, boolean csv, PrintStream out) throws IOException {
        if (csv) {
            out.println("workload,policy,seed,jobs,dispatches,mean_response,mean_turnaround,"
                    + "max_wait,max_background_wait,waits_over_" + AGING_THRESHOLD);
        } else {
            out.println("Scheduler benchmark (worker dispatches, seed " + seed + ")\n");
            out.println("| Workload | Policy | Mean response | Mean turnaround | Max wait | Max background wait | Waits > "
                    + AGING_THRESHOLD + " |");
            out.println("| --- | --- | ---: | ---: | ---: | ---: | ---: |");
        }
        for (Scenario scenario : Scenario.values()) {
            for (SchedulingPolicy policy : SchedulingPolicy.values()) {
                Result r = measure(scenario, policy, seed);
                if (csv) {
                    out.printf(Locale.ROOT, "%s,%s,%d,%d,%d,%.2f,%.2f,%d,%d,%d%n", scenario, policy, seed,
                            scenario.jobs.size(), r.order().size(), r.meanResponse(), r.meanTurnaround(),
                            r.maxWait(), r.maxBackgroundWait(), r.longWaits());
                } else {
                    out.printf(Locale.ROOT, "| %s | %s | %.2f | %.2f | %d | %d | %d |%n", scenario, policy,
                            r.meanResponse(), r.meanTurnaround(), r.maxWait(), r.maxBackgroundWait(), r.longWaits());
                }
            }
        }
    }
}
