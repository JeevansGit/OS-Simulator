package simulator.memory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static simulator.memory.ReplacementPolicy.*;

class FrameTableTest {
    private FrameTable full(ReplacementPolicy policy) {
        FrameTable frames = new FrameTable(new PagingConfig(3, policy, 17));
        for (int i = 0; i < 3; i++) {
            assertEquals(i, frames.select());
            frames.install(i, new VirtualToPhysicalMapping(1, i));
        }
        return frames;
    }

    @Test
    void clockClearsReferencesAndResumesAtNextFrame() {
        FrameTable frames = full(CLOCK);
        // All three pages get a second chance on the first pass.
        assertEquals(0, frames.select());
        frames.release(0);
        frames.install(0, new VirtualToPhysicalMapping(1, 0));
        frames.access(1, false);
        assertEquals(2, frames.select());
        frames.release(2);
        frames.install(2, new VirtualToPhysicalMapping(1, 2));
        assertEquals(1, frames.select());
    }

    @ParameterizedTest
    @CsvSource({"FIFO, 0", "LRU, 1"})
    void readingTheOldestPageOnlyChangesLruOrder(ReplacementPolicy policy, int expected) {
        FrameTable frames = full(policy);
        frames.access(0, false);
        assertEquals(expected, frames.select());
    }

    @Test
    void tlbHitPromotesTheOlderFrameForLru() {
        Hardware hardware = new Hardware(new Random(1), new PagingConfig(2, LRU, 404));
        FrameTable frames = hardware.frameTable;
        frames.install(0, new VirtualToPhysicalMapping(1, 0));
        frames.install(1, new VirtualToPhysicalMapping(1, 1));
        hardware.cache(0, 0);
        hardware.read(0, page -> fail("Expected a TLB hit"));
        assertEquals(1, frames.select());
    }

    @Test
    void randomSamplesAllFramesUsingTheConfiguredSeed() {
        Random expected = new Random(17);
        FrameTable frames = full(RANDOM);
        for (int i = 0; i < 20; i++) {
            int index = frames.select();
            assertEquals(expected.nextInt(3), index);
            frames.release(index);
            frames.install(index, new VirtualToPhysicalMapping(1, index));
        }
    }

    @Test
    void freedFrameHasNoOwnerAndTheNextPageStartsClean() {
        FrameTable frames = full(FIFO);
        VirtualToPhysicalMapping old = frames.owner(1);
        frames.access(1, true);
        assertTrue(frames.isDirty(1));
        frames.release(1);
        assertEquals(-1, old.frame);
        assertNull(frames.owner(1));
        assertEquals(1, frames.select());
        frames.install(1, new VirtualToPhysicalMapping(1, 1));
        assertFalse(frames.isDirty(1));
        assertEquals(0, frames.select());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Hardware.FRAMES + 1})
    void rejectsInvalidFrameLimits(int frames) {
        assertThrows(IllegalArgumentException.class, () -> new PagingConfig(frames, FIFO, 0));
    }
}
