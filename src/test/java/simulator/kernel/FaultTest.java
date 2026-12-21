package simulator.kernel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import simulator.devices.VFS;
import simulator.process.UserlandProcess;

import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static simulator.memory.Hardware.PAGE_SIZE;

class FaultTest extends KernelFixture {
    private record Fault(String description, Consumer<OS> action, String expected) {
        @Override
        public String toString() {
            return description;
        }
    }

    static Stream<Fault> faults() {
        return Stream.of(
                new Fault("unallocated page", os -> os.readMemory(PAGE_SIZE), "Unallocated virtual page"),
                new Fault("negative byte", os -> os.writeMemory(-1, (byte) 1), "Invalid virtual page"),
                new Fault("negative page", os -> os.readMemory(-PAGE_SIZE), "Invalid virtual page"),
                new Fault("past last page", os -> os.writeMemory(100 * PAGE_SIZE, (byte) 1), "Invalid virtual page"),
                new Fault("oversized index", os -> os.getMapping(Integer.MAX_VALUE), "Invalid virtual page"),
                new Fault("use after free", os -> {
                    os.freeMemory(0, 1);
                    os.readMemory(0);
                }, "Unallocated virtual page"),
                new Fault("negative device", os -> os.read(-1, 1), "Invalid or closed device ID"),
                new Fault("device out of range", os -> os.write(10, new byte[1]), "Invalid or closed device ID"),
                new Fault("unopened device", os -> os.seek(1, 0), "Invalid or closed device ID"),
                new Fault("closed device", os -> {
                    os.close(0);
                    os.close(0);
                }, "Invalid or closed device ID"),
                new Fault("user exception", os -> {
                    throw new IllegalStateException("test user exception");
                }, "IllegalStateException: test user exception"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("faults")
    void onlyTheFaultingProcessDies(Fault fault) throws InterruptedException {
        class BadWorker extends UserlandProcess {
            Thread thread;
            boolean continued;

            @Override
            public void main() {
                thread = Thread.currentThread();
                os().open("random 7");
                os().allocateMemory(1);
                os().writeMemory(0, (byte) 12);
                fault.action.accept(os());
                continued = true;
            }
        }

        BadWorker worker = new BadWorker();
        runWithFault(os -> {
            os.createProcess(worker, Priority.BACKGROUND);
            os.switchProcess();
            assertEquals(-1, os.getPidByName("BadWorker"));
            assertEquals(0, kernel.memory.residentPages());
            // The kernel owns one VFS slot for swap. All others must be reusable.
            for (int id = 0; id < VFS.CAPACITY - 1; id++) {
                assertEquals(id, os.open("random 7"));
                assertEquals(1, os.read(id, 1).length);
            }
            for (int id = 0; id < VFS.CAPACITY - 1; id++) os.close(id);
        });
        worker.thread.join(1000);
        assertTrue(worker.isDone());
        assertFalse(worker.continued);
        assertTrue(errors.toString().contains(fault.expected), errors::toString);
        assertTrue(errors.toString().contains("\tat simulator."), "Expected a stack trace");
    }

    @Test
    void explicitExitCannotReturnToUserCode() {
        runSimulation(os -> {
            int childPid = spawn(os, child -> {
                child.exit();
                fail("Returned after exit");
            });
            os.switchProcess();
            assertNull(scheduler.find(childPid));
        });
    }

    @Test
    void lastSleeperResumesAfterFaultWithoutAnIdleProcess() {
        runWithFault(os -> {
            os.allocateMemory(1);
            os.writeMemory(0, (byte) 51);
            spawn(os, child -> child.readMemory(0));
            os.sleep(100);
            assertEquals(100, clock.millis());
            assertEquals(51, os.readMemory(0));
            assertTrue(os.freeMemory(0, 1));
        });
        assertTrue(errors.toString().contains("Unallocated virtual page"));
    }
}
