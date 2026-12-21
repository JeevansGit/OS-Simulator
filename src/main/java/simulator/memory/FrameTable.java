package simulator.memory;

import java.util.BitSet;
import java.util.Random;

/** Reverse mappings and replacement state for all processes in one machine. */
final class FrameTable {
    private static final class Frame {
        VirtualToPhysicalMapping owner;
        long loadedAt;
        long lastUsed;
        boolean referenced;
        boolean dirty;
    }

    private final Frame[] frames;
    private final BitSet occupied = new BitSet();
    private final ReplacementPolicy policy;
    private final Random random;
    private long sequence;
    private int hand;

    FrameTable(PagingConfig config) {
        frames = new Frame[config.frames()];
        for (int i = 0; i < frames.length; i++) frames[i] = new Frame();
        policy = config.policy();
        random = new Random(config.seed());
    }

    int size() {
        return occupied.cardinality();
    }

    VirtualToPhysicalMapping owner(int index) {
        return frames[index].owner;
    }

    boolean isDirty(int index) {
        return frames[index].dirty;
    }

    void install(int index, VirtualToPhysicalMapping page) {
        Frame frame = frames[index];
        frame.owner = page;
        page.frame = index;
        frame.loadedAt = frame.lastUsed = ++sequence;
        frame.referenced = true;
        frame.dirty = false;
        occupied.set(index);
    }

    void release(int index) {
        Frame frame = frames[index];
        frame.owner.frame = -1;
        frame.owner = null;
        occupied.clear(index);
    }

    // Even a TLB hit must affect recency, Clock and the dirty bit.
    void access(int index, boolean write) {
        Frame frame = frames[index];
        frame.lastUsed = ++sequence;
        frame.referenced = true;
        if (write) frame.dirty = true;
    }

    int select() {
        int free = occupied.nextClearBit(0);
        if (free < frames.length) return free;
        return switch (policy) {
            case RANDOM -> random.nextInt(frames.length);
            case FIFO, LRU -> oldest();
            case CLOCK -> secondChance();
        };
    }

    private int oldest() {
        int victim = 0;
        for (int i = 1; i < frames.length; i++) {
            if (timestamp(frames[i]) < timestamp(frames[victim])) victim = i;
        }
        return victim;
    }

    private long timestamp(Frame frame) {
        return policy == ReplacementPolicy.FIFO ? frame.loadedAt : frame.lastUsed;
    }

    private int secondChance() {
        while (true) {
            int candidate = hand;
            hand = (hand + 1) % frames.length;
            if (!frames[candidate].referenced) return candidate;
            frames[candidate].referenced = false;
        }
    }
}
