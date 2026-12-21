package simulator.memory;

import simulator.devices.VFS;

import java.nio.file.Path;
import java.util.BitSet;
import java.util.function.Supplier;

import static simulator.memory.Hardware.PAGE_SIZE;

/** Owns the frame and swap allocation maps for a single boot. */
public final class MemoryManager {
    private final Hardware hardware;
    private final VFS vfs;
    private final int swapFile;
    private final BitSet frames = new BitSet();
    private final BitSet swapSlots = new BitSet();

    public MemoryManager(Hardware hardware, VFS vfs, Path swapPath) {
        this.hardware = hardware;
        this.vfs = vfs;
        swapFile = vfs.open("file " + swapPath);
        if (swapFile < 0) throw new IllegalStateException("Could not open " + swapPath);
    }

    public int map(PageTable table, int page, Supplier<PageTable> victim) {
        VirtualToPhysicalMapping mapping = table.mapping(page);
        if (mapping.frame < 0) {
            int frame = frames.nextClearBit(0);
            if (frame >= Hardware.FRAMES) frame = evict(victim.get());
            frames.set(frame);
            mapping.frame = frame;
            if (mapping.swapSlot >= 0) {
                vfs.seek(swapFile, mapping.swapSlot * PAGE_SIZE);
                hardware.loadFrame(frame, vfs.read(swapFile, PAGE_SIZE));
            } else {
                hardware.clearFrame(frame);
            }
        }
        hardware.cache(page, mapping.frame);
        return mapping.frame;
    }

    private int evict(PageTable table) {
        VirtualToPhysicalMapping page = table == null ? null : table.firstResident();
        if (page == null) throw new IllegalStateException("No physical page available");

        int slot = page.swapSlot >= 0 ? page.swapSlot : swapSlots.nextClearBit(0);
        int frame = page.frame;
        vfs.seek(swapFile, slot * PAGE_SIZE);
        if (vfs.write(swapFile, hardware.copyFrame(frame)) != PAGE_SIZE) {
            throw new IllegalStateException("Incomplete swap write");
        }
        swapSlots.set(slot);
        page.swapSlot = slot;
        page.frame = -1;
        return frame;
    }

    public boolean free(PageTable table, int pointer, int size) {
        if (!table.free(pointer, size, this::release)) return false;
        hardware.flushTlb();
        return true;
    }

    public void freeAll(PageTable table) {
        table.releaseAll(this::release);
        hardware.flushTlb();
    }

    private void release(VirtualToPhysicalMapping page) {
        if (page.frame >= 0) frames.clear(page.frame);
        if (page.swapSlot >= 0) swapSlots.clear(page.swapSlot);
    }

    public int residentPages() {
        return frames.cardinality();
    }

    public int usedSwapSlots() {
        return swapSlots.cardinality();
    }
}
