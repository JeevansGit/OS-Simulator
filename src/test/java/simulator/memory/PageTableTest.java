package simulator.memory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;
import static simulator.memory.Hardware.PAGE_SIZE;

class PageTableTest {
    private static final int SPACE = PageTable.PAGE_COUNT * PAGE_SIZE;
    private final PageTable pages = new PageTable();

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE, SPACE + 1, Integer.MAX_VALUE})
    void rejectsInvalidSizesWithoutConsumingPages(int size) {
        assertEquals(-1, pages.allocate(size));
        assertEquals(0, pages.allocate(SPACE));
    }

    @Test
    void rejectsPartialRunAtEndOfTable() {
        assertEquals(0, pages.allocate(SPACE - PAGE_SIZE));
        assertEquals(-1, pages.allocate(PAGE_SIZE + 1));
        assertEquals(SPACE - PAGE_SIZE, pages.allocate(1));
        assertEquals(-1, pages.allocate(1));
    }

    @Test
    void roundsUpAndReusesUntouchedPages() {
        assertEquals(0, pages.allocate(PAGE_SIZE + 1));
        assertEquals(2 * PAGE_SIZE, pages.allocate(1));
        assertTrue(pages.free(0, PAGE_SIZE + 1, page -> assertEquals(-1, page.frame)));
        assertEquals(0, pages.allocate(2 * PAGE_SIZE));
    }

    @Test
    void failedFreeLeavesWholeRangeIntact() {
        pages.allocate(2 * PAGE_SIZE);
        assertFalse(pages.free(0, 3 * PAGE_SIZE, page -> fail("Partial release")));
        assertEquals(2 * PAGE_SIZE, pages.allocate(1));
    }

    @Test
    void findsFirstContiguousHole() {
        pages.allocate(6 * PAGE_SIZE);
        pages.free(0, 1, page -> {});
        pages.free(3 * PAGE_SIZE, 2 * PAGE_SIZE, page -> {});
        assertEquals(3 * PAGE_SIZE, pages.allocate(PAGE_SIZE + 1));
        assertEquals(0, pages.allocate(1));
    }
}
