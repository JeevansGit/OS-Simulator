package simulator.kernel;

import java.util.Locale;

/** Immutable totals from one simulator run. */
public record Statistics(long tlbHits, long tlbMisses, long pageFaults, long swapReads,
                         long swapWrites, long swapWritesAvoided, long contextSwitches, long systemCalls) {
    public long evictions() {
        return swapWrites + swapWritesAvoided;
    }

    public long memoryAccesses() {
        return tlbHits + tlbMisses;
    }

    public double tlbHitRate() {
        return memoryAccesses() == 0 ? 0.0 : 100.0 * tlbHits / memoryAccesses();
    }

    public String summary() {
        return String.format(Locale.ROOT, """
                Simulator statistics
                Memory accesses    %d
                TLB hits           %d
                TLB misses         %d
                TLB hit rate       %.2f%%
                Page faults        %d
                Swap reads         %d
                Swap writes        %d
                Writes avoided     %d
                Context switches   %d
                System calls       %d""",
                memoryAccesses(), tlbHits, tlbMisses, tlbHitRate(), pageFaults,
                swapReads, swapWrites, swapWritesAvoided, contextSwitches, systemCalls);
    }
}
