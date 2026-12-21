package simulator.memory;

import java.util.Arrays;
import java.util.Random;
import java.util.function.IntUnaryOperator;

/** Physical memory and a two-entry TLB shared by processes in one simulator. */
public final class Hardware {
    public static final int PAGE_SIZE = 1024;
    public static final int FRAMES = 1024;
    private final byte[] memory;
    final FrameTable frameTable;
    private final int[] pages = {-1, -1};
    private final int[] tlbFrames = {-1, -1};
    private final Random random;
    private long tlbHits;
    private long tlbMisses;

    public Hardware(Random random) {
        this(random, PagingConfig.defaults());
    }

    public Hardware(Random random, PagingConfig config) {
        this.random = random;
        memory = new byte[config.frames() * PAGE_SIZE];
        frameTable = new FrameTable(config);
    }

    public long tlbHits() {
        return tlbHits;
    }

    public long tlbMisses() {
        return tlbMisses;
    }

    public void flushTlb() {
        Arrays.fill(pages, -1);
        Arrays.fill(tlbFrames, -1);
    }

    // A reused frame may still be cached by the process causing its eviction.
    void invalidateFrame(int frame) {
        for (int i = 0; i < tlbFrames.length; i++) {
            if (tlbFrames[i] == frame) {
                pages[i] = -1;
                tlbFrames[i] = -1;
            }
        }
    }

    public void cache(int page, int frame) {
        int slot = random.nextInt(pages.length);
        pages[slot] = page;
        tlbFrames[slot] = frame;
    }

    private int translate(int address, boolean write, IntUnaryOperator resolveMiss) {
        // Floor division prevents a negative address from hitting virtual page zero.
        int page = Math.floorDiv(address, PAGE_SIZE);
        for (int i = 0; i < pages.length; i++) {
            if (pages[i] == page && tlbFrames[i] >= 0) {
                tlbHits++;
                frameTable.access(tlbFrames[i], write);
                return tlbFrames[i] * PAGE_SIZE + address % PAGE_SIZE;
            }
        }
        tlbMisses++;
        int frame = resolveMiss.applyAsInt(page);
        frameTable.access(frame, write);
        return frame * PAGE_SIZE + address % PAGE_SIZE;
    }

    public byte read(int address, IntUnaryOperator resolveMiss) {
        return memory[translate(address, false, resolveMiss)];
    }

    public void write(int address, byte value, IntUnaryOperator resolveMiss) {
        memory[translate(address, true, resolveMiss)] = value;
    }

    byte[] copyFrame(int frame) {
        int start = frame * PAGE_SIZE;
        return Arrays.copyOfRange(memory, start, start + PAGE_SIZE);
    }

    void loadFrame(int frame, byte[] data) {
        if (data.length != PAGE_SIZE) throw new IllegalStateException("Incomplete swap read");
        System.arraycopy(data, 0, memory, frame * PAGE_SIZE, PAGE_SIZE);
    }

    void clearFrame(int frame) {
        Arrays.fill(memory, frame * PAGE_SIZE, (frame + 1) * PAGE_SIZE, (byte) 0);
    }
}
