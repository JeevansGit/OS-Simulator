package simulator.messaging;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KernelMessageTest {
    @Test
    void deliveryReplacesSenderAndSnapshotsThePayload() {
        byte[] data = {1, 2};
        KernelMessage original = new KernelMessage(99, 8, 17, data);
        KernelMessage delivered = original.from(7);
        data[0] = 0;
        assertEquals(7, delivered.senderPid());
        assertEquals(8, delivered.targetPid());
        assertEquals(17, delivered.what());
        assertArrayEquals(new byte[]{1, 2}, delivered.data());
    }
}
