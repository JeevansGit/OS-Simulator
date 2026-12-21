package simulator.memory;

import java.util.Arrays;
import java.util.Random;
import java.util.function.IntUnaryOperator;

/** Physical memory and a two-entry TLB shared by processes in one simulator. */
public final class Hardware {
    public static final int PAGE_SIZE = 1024;
    public static final int FRAMES = 1024;
    private final byte[] memory = new byte[FRAMES * PAGE_SIZE];
    private final int[] pages = {-1, -1};
    private final int[] frames = {-1, -1};
    private final Random random;

    public Hardware(Random random) {
        this.random = random;
    }

    public void flushTlb() {
        Arrays.fill(pages, -1);
        Arrays.fill(frames, -1);
    }

    public void cache(int page, int frame) {
        int slot = random.nextInt(pages.length);
        pages[slot] = page;
        frames[slot] = frame;
    }

    private int translate(int address, IntUnaryOperator resolveMiss) {
        // Floor division prevents a negative address from hitting virtual page zero.
        int page = Math.floorDiv(address, PAGE_SIZE);
        for (int i = 0; i < pages.length; i++) {
            if (pages[i] == page && frames[i] >= 0) {
                return frames[i] * PAGE_SIZE + address % PAGE_SIZE;
            }
        }
        int frame = resolveMiss.applyAsInt(page);
        return frame * PAGE_SIZE + address % PAGE_SIZE;
    }

    public byte read(int address, IntUnaryOperator resolveMiss) {
        return memory[translate(address, resolveMiss)];
    }

    public void write(int address, byte value, IntUnaryOperator resolveMiss) {
        memory[translate(address, resolveMiss)] = value;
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
