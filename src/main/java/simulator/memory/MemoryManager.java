package simulator.memory;

import simulator.devices.VFS;
import simulator.trace.EventTrace;

import java.nio.file.Path;
import java.util.BitSet;
import java.util.Objects;

import static simulator.memory.Hardware.PAGE_SIZE;

/** Owns the frame and swap allocation maps for a single boot. */
public final class MemoryManager {
    private final Hardware hardware;
    private final VFS vfs;
    private final int swapFile;
    private final FrameTable frames;
    private final EventTrace trace;
    private final BitSet swapSlots = new BitSet();
    private long pageFaults;
    private long swapReads;
    private long swapWrites;
    private long swapWritesAvoided;

    public MemoryManager(Hardware hardware, VFS vfs, Path swapPath) {
        this(hardware, vfs, swapPath, EventTrace.OFF);
    }

    public MemoryManager(Hardware hardware, VFS vfs, Path swapPath, EventTrace trace) {
        this.trace = Objects.requireNonNull(trace);
        this.hardware = hardware;
        frames = hardware.frameTable;
        this.vfs = vfs;
        swapFile = vfs.open("file " + swapPath);
        if (swapFile < 0) throw new IllegalStateException("Could not open " + swapPath);
    }

    public int map(PageTable table, int page) {
        VirtualToPhysicalMapping mapping = table.mapping(page);
        if (mapping.frame < 0) {
            // A valid page needs a frame. A TLB miss alone does not imply a fault.
            pageFaults++;
            int frame = frames.select();
            trace.page("PAGE_FAULT", mapping.pid, page, frame, mapping.swapSlot);
            if (frames.owner(frame) != null) evict(frame);
            if (mapping.swapSlot >= 0) {
                vfs.seek(swapFile, mapping.swapSlot * PAGE_SIZE);
                hardware.loadFrame(frame, vfs.read(swapFile, PAGE_SIZE));
                swapReads++;
                trace.page("SWAP_READ", mapping.pid, page, frame, mapping.swapSlot);
            } else {
                hardware.clearFrame(frame);
            }
            frames.install(frame, mapping);
        }
        hardware.cache(page, mapping.frame);
        return mapping.frame;
    }

    private void evict(int frame) {
        VirtualToPhysicalMapping page = frames.owner(frame);
        if (frames.isDirty(frame)) {
            int slot = page.swapSlot >= 0 ? page.swapSlot : swapSlots.nextClearBit(0);
            vfs.seek(swapFile, slot * PAGE_SIZE);
            if (vfs.write(swapFile, hardware.copyFrame(frame)) != PAGE_SIZE) {
                throw new IllegalStateException("Incomplete swap write");
            }
            swapWrites++;
            swapSlots.set(slot);
            page.swapSlot = slot;
            trace.page("SWAP_WRITE", page.pid, page.number, frame, slot);
        } else {
            // Clean data is either all zeros or already saved in its original slot.
            swapWritesAvoided++;
            trace.page("CLEAN_EVICTION", page.pid, page.number, frame, page.swapSlot);
        }

        // Keep ownership intact until a required write has succeeded.
        hardware.invalidateFrame(frame);
        frames.release(frame);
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
        if (page.frame >= 0) frames.release(page.frame);
        if (page.swapSlot >= 0) swapSlots.clear(page.swapSlot);
    }

    public long pageFaults() {
        return pageFaults;
    }

    public long swapReads() {
        return swapReads;
    }

    public long swapWrites() {
        return swapWrites;
    }

    public long swapWritesAvoided() {
        return swapWritesAvoided;
    }

    public int residentPages() {
        return frames.size();
    }

    public int usedSwapSlots() {
        return swapSlots.cardinality();
    }
}
