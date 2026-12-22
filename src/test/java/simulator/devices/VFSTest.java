package simulator.devices;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class VFSTest {
    @Test
    void routesOverlappingDriverIdsAndReusesClosedSlots(@TempDir Path directory) {
        try (VFS vfs = new VFS()) {
            int random = vfs.open("random 1234");
            int file = vfs.open("file " + directory.resolve("test file.bin"));
            assertEquals(0, random);
            assertEquals(1, file);
            byte[] expected = new byte[16];
            new Random(1234).nextBytes(expected);
            assertArrayEquals(expected, vfs.read(random, 16));
            assertEquals(0, vfs.write(random, expected));
            assertEquals(3, vfs.write(file, new byte[]{2, 3, 4}));
            vfs.seek(file, 1);
            assertArrayEquals(new byte[]{3, 4}, vfs.read(file, 10));
            assertEquals(0, vfs.read(file, 1).length);
            vfs.close(file);
            assertEquals(file, vfs.open("random 5"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"random", "file"})
    void checksReadBoundsBeforeConsumingData(String driver, @TempDir Path directory) {
        byte[] expected = new byte[VFS.MAX_READ_BYTES];
        new Random(1234).nextBytes(expected);
        try (VFS vfs = new VFS()) {
            boolean file = driver.equals("file");
            int id = vfs.open(file ? "file " + directory.resolve("input.bin") : "random 1234");
            assertTrue(id >= 0);
            if (file) {
                assertEquals(expected.length, vfs.write(id, expected));
                vfs.seek(id, 0);
            }

            for (int size : new int[]{Integer.MIN_VALUE, -1, VFS.MAX_READ_BYTES + 1, Integer.MAX_VALUE}) {
                assertThrows(IllegalArgumentException.class, () -> vfs.read(id, size));
            }
            assertEquals(0, vfs.read(id, 0).length);
            assertArrayEquals(expected, vfs.read(id, VFS.MAX_READ_BYTES));
        }
    }

    @Test
    void rejectsUnknownDriversAndFullTable() {
        try (VFS vfs = new VFS()) {
            assertEquals(-1, vfs.open("unknown"));
            assertEquals(-1, vfs.open("file"));
            for (int id = 0; id < VFS.CAPACITY; id++) assertEquals(id, vfs.open("random"));
            assertEquals(-1, vfs.open("random"));
        }
    }
}
