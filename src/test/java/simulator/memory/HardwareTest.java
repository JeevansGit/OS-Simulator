package simulator.memory;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static simulator.memory.Hardware.PAGE_SIZE;

class HardwareTest {
    private final Hardware hardware = new Hardware(new Random(42));

    @Test
    void hitUsesCachedFrameAndOffsetUntilFlush() {
        hardware.cache(2, 7);
        int address = 3 * PAGE_SIZE - 1;
        hardware.write(address, (byte) 42, page -> fail("Unexpected write miss"));
        assertEquals(42, hardware.read(address, page -> fail("Unexpected read miss")));
        assertEquals(42, hardware.copyFrame(7)[PAGE_SIZE - 1]);
        hardware.flushTlb();
        assertEquals(0, hardware.read(address, page -> {
            assertEquals(2, page);
            return 3;
        }));
    }

    @Test
    void invalidatingOneFramePreservesTheOtherCachedTranslation() {
        Hardware twoSlots = new Hardware(new Random(1)); // Selects slots 1 and 0.
        twoSlots.cache(2, 7);
        twoSlots.cache(3, 8);
        twoSlots.invalidateFrame(7);
        twoSlots.read(3 * PAGE_SIZE, page -> fail("Unrelated translation was cleared"));
        twoSlots.read(2 * PAGE_SIZE, page -> 4);
        assertEquals(1, twoSlots.tlbHits());
        assertEquals(1, twoSlots.tlbMisses());
    }

    @Test
    void negativeByteMissesBothPageZeroAndEmptyEntries() {
        hardware.cache(0, 1);
        assertThrows(IllegalArgumentException.class, () -> hardware.read(-1, page -> {
            assertEquals(-1, page);
            throw new IllegalArgumentException("Negative virtual page");
        }));
    }
}
