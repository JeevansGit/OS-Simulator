package simulator.kernel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import simulator.memory.PageTable;
import simulator.messaging.KernelMessage;
import simulator.process.UserlandProcess;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static simulator.memory.Hardware.PAGE_SIZE;

class KernelTest extends KernelFixture {
    private static final int SPACE = PageTable.PAGE_COUNT * PAGE_SIZE;

    @Test
    void freeingResidentAndUntouchedPagesInvalidatesCachedTranslations() {
        runSimulation(os -> {
            assertEquals(0, os.allocateMemory(PAGE_SIZE + 1));
            os.writeMemory(PAGE_SIZE, (byte) 42);
            assertEquals(42, os.readMemory(PAGE_SIZE));
            assertTrue(os.freeMemory(0, PAGE_SIZE + 1));
            assertFalse(os.freeMemory(PAGE_SIZE, 1));
            assertEquals(0, kernel.memory.residentPages());
            assertEquals(0, os.allocateMemory(SPACE));
            assertEquals(0, os.readMemory(PAGE_SIZE));
            os.writeMemory(SPACE - 1, (byte) 99);
            assertEquals(99, os.readMemory(SPACE - 1));
            assertTrue(os.freeMemory(0, SPACE));
        });
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "0, -1", "-1, 1", "1, 1", "102400, 1", "0, 2147483647", "0, 2049"})
    void invalidFreeIsAtomic(int pointer, int size) {
        runSimulation(os -> {
            int p = os.allocateMemory(2 * PAGE_SIZE);
            os.writeMemory(p, (byte) 42);
            assertFalse(os.freeMemory(pointer, size));
            assertEquals(42, os.readMemory(p));
            assertEquals(2 * PAGE_SIZE, os.allocateMemory(1));
        });
    }

    @Test
    void switchingProcessesIsolatesIdenticalVirtualAddresses() {
        runSimulation(os -> {
            os.allocateMemory(1);
            os.writeMemory(0, (byte) 51);
            spawn(os, child -> {
                assertEquals(0, child.allocateMemory(1));
                assertEquals(0, child.readMemory(0));
                child.writeMemory(0, (byte) 77);
                child.switchProcess();
                assertEquals(77, child.readMemory(0));
            });
            os.switchProcess();
            assertEquals(51, os.readMemory(0));
            os.switchProcess();
            assertEquals(51, os.readMemory(0));
        });
    }

    @Test
    void blockedReceiveSwitchesOnceAndQueuedMessagesStayInOrder() {
        runSimulation(os -> {
            int receiver = os.getPid();
            StringBuilder order = new StringBuilder();
            int sender = spawn(os, child -> {
                order.append('A');
                byte[] payload = {42};
                child.sendMessage(new KernelMessage(receiver, 17, payload));
                payload[0] = 0;
                child.sendMessage(new KernelMessage(receiver, 18, new byte[0]));
            });
            spawn(os, child -> order.append('B'));
            KernelMessage first = os.waitForMessage();
            assertEquals("AB", order.toString());
            assertEquals(sender, first.senderPid());
            assertEquals(17, first.what());
            assertArrayEquals(new byte[]{42}, first.data());
            assertEquals(18, os.waitForMessage().what());
        });
    }

    @Test
    void explicitTimerTickYieldsOnceAndResumesTheWorker() {
        StringBuilder order = new StringBuilder();
        runSimulation(os -> {
            os.createProcess(new UserlandProcess() {
                @Override
                public void main() {
                    order.append('A');
                    scheduler.tick();
                    cooperate();
                    order.append('C');
                }
            }, Priority.BACKGROUND);
            os.switchProcess();
            order.append('B');
            os.switchProcess();
        });
        assertEquals("ABC", order.toString());
    }

    @Test
    void rejectsCallsFromTheHostThread() {
        runSimulation(os -> {
            CompletableFuture.runAsync(() ->
                    assertThrows(IllegalStateException.class, os::getPid)).join();
            assertEquals(1, os.getPid());
        });
    }
}
