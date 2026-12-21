package simulator.memory;

import java.util.function.Consumer;

public final class PageTable {
    public static final int PAGE_COUNT = 100;
    private final VirtualToPhysicalMapping[] pages = new VirtualToPhysicalMapping[PAGE_COUNT];

    // Subtract first to avoid overflowing on large requests.
    private int pageCount(int bytes) {
        return 1 + (bytes - 1) / Hardware.PAGE_SIZE;
    }

    public int allocate(int size) {
        if (size <= 0) return -1;
        int needed = pageCount(size);
        int count = 0;
        for (int i = 0; i < pages.length; i++) {
            count = pages[i] == null ? count + 1 : 0;
            if (count == needed) {
                int start = i + 1 - count;
                for (int page = start; page <= i; page++) {
                    pages[page] = new VirtualToPhysicalMapping();
                }
                return start * Hardware.PAGE_SIZE;
            }
        }
        return -1;
    }

    boolean free(int pointer, int size, Consumer<VirtualToPhysicalMapping> release) {
        if (pointer < 0 || pointer % Hardware.PAGE_SIZE != 0 || size <= 0) return false;
        int start = pointer / Hardware.PAGE_SIZE;
        int count = pageCount(size);
        if (count > pages.length - start) return false;

        // Validate the full range before changing a single page.
        for (int i = start; i < start + count; i++) {
            if (pages[i] == null) return false;
        }
        for (int i = start; i < start + count; i++) {
            release.accept(pages[i]);
            pages[i] = null;
        }
        return true;
    }

    void releaseAll(Consumer<VirtualToPhysicalMapping> release) {
        for (int i = 0; i < pages.length; i++) {
            if (pages[i] != null) {
                release.accept(pages[i]);
                pages[i] = null;
            }
        }
    }

    VirtualToPhysicalMapping mapping(int page) {
        if (page < 0 || page >= pages.length) {
            throw new IllegalArgumentException("Invalid virtual page " + page);
        }
        if (pages[page] == null) {
            throw new IllegalArgumentException("Unallocated virtual page " + page);
        }
        return pages[page];
    }

    public boolean hasResidentPage() {
        return firstResident() != null;
    }

    VirtualToPhysicalMapping firstResident() {
        for (VirtualToPhysicalMapping mapping : pages) {
            if (mapping != null && mapping.frame >= 0) return mapping;
        }
        return null;
    }
}
