package simulator.benchmark;

import simulator.kernel.OS;
import simulator.kernel.Statistics;
import simulator.memory.PagingConfig;
import simulator.memory.ReplacementPolicy;
import simulator.process.UserlandProcess;

import java.io.IOException;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static simulator.memory.Hardware.PAGE_SIZE;

/** Compares the same memory references on fresh boots through the real system calls. */
public final class PagingBenchmark {
    public static final int DEFAULT_FRAMES = 16;
    private static final int ACCESSES = 10_000;

    private PagingBenchmark() {}

    record Result(Workload workload, ReplacementPolicy policy, Statistics stats) {}

    static List<Result> compare(int frames, long seed, int count) throws IOException {
        List<Result> rows = new ArrayList<>();
        for (Workload workload : Workload.values()) {
            Workload.Access[] trace = workload.trace(count, seed);
            for (ReplacementPolicy policy : ReplacementPolicy.values()) {
                PagingConfig config = new PagingConfig(frames, policy, seed);
                Replay replay = new Replay(trace);
                Statistics stats = OS.measure(replay, config);
                if (!replay.completed || stats.memoryAccesses() != trace.length) {
                    throw new IllegalStateException("Incomplete benchmark for " + workload + " / " + policy);
                }
                rows.add(new Result(workload, policy, stats));
            }
        }
        return rows;
    }

    public static void run(int frames, long seed, boolean csv, PrintStream output) throws IOException {
        List<Result> results = compare(frames, seed, ACCESSES);
        if (csv) {
            output.println("workload,policy,frames,seed,accesses,page_faults,evictions,swap_reads,"
                    + "swap_writes,writes_avoided,tlb_hits,tlb_misses,tlb_hit_percent");
        } else {
            output.printf(Locale.ROOT, "Paging benchmark (%d frames, %d pages, %d accesses per run, seed %d)%n%n",
                    frames, Workload.PAGES, ACCESSES, seed);
            output.println("| Workload | Policy | Faults | Swap reads | Swap writes | Writes avoided | TLB hit rate |");
            output.println("| --- | --- | ---: | ---: | ---: | ---: | ---: |");
        }
        for (Result row : results) {
            Statistics s = row.stats();
            if (csv) {
                output.printf(Locale.ROOT, "%s,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%.2f%n",
                        row.workload(), row.policy(), frames, seed, s.memoryAccesses(), s.pageFaults(),
                        s.evictions(), s.swapReads(), s.swapWrites(), s.swapWritesAvoided(),
                        s.tlbHits(), s.tlbMisses(), s.tlbHitRate());
            } else {
                output.printf(Locale.ROOT, "| %s | %s | %d | %d | %d | %d | %.2f%% |%n",
                        row.workload(), row.policy(), s.pageFaults(), s.swapReads(), s.swapWrites(),
                        s.swapWritesAvoided(), s.tlbHitRate());
            }
        }
    }

    private static final class Replay extends UserlandProcess {
        private final Workload.Access[] trace;
        private boolean completed;

        Replay(Workload.Access[] trace) {
            this.trace = trace;
        }

        @Override
        public void main() {
            int base = os().allocateMemory(Workload.PAGES * PAGE_SIZE);
            if (base < 0) throw new IllegalStateException("Benchmark allocation failed");
            byte[] expected = new byte[Workload.PAGES];
            for (Workload.Access access : trace) {
                int page = access.page();
                int address = base + page * PAGE_SIZE;
                if (access.write()) {
                    os().writeMemory(address, access.value());
                    expected[page] = access.value();
                } else if (os().readMemory(address) != expected[page]) {
                    throw new IllegalStateException("Wrong data on page " + page);
                }
            }
            completed = true;
        }
    }
}
