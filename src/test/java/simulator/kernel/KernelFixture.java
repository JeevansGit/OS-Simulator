package simulator.kernel;

import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import simulator.memory.PagingConfig;
import simulator.process.UserlandProcess;
import simulator.trace.EventTrace;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(15)
abstract class KernelFixture {
    @TempDir Path directory;
    final TestClock clock = new TestClock();
    final Scheduler scheduler = new Scheduler(new Random(100), clock, clock::advanceTo);
    final ByteArrayOutputStream errors = new ByteArrayOutputStream();
    final AtomicReference<Throwable> failure = new AtomicReference<>();
    PagingConfig paging = PagingConfig.defaults();
    EventTrace trace = EventTrace.OFF;
    Kernel kernel;

    // JUnit runs on the kernel thread. Relay assertion failures from process
    // threads so an early process exit can never turn a failed test green.
    class Worker extends UserlandProcess {
        private final Consumer<OS> task;

        Worker(Consumer<OS> task) {
            this.task = task;
        }

        @Override
        public void main() {
            try {
                task.accept(os());
            } catch (AssertionError | RuntimeException failureInWorker) {
                failure.compareAndSet(null, failureInWorker);
            }
        }
    }

    int spawn(OS os, Consumer<OS> task) {
        return os.createProcess(new Worker(task), Priority.BACKGROUND);
    }

    void runSimulation(Consumer<OS> program) {
        runWithFault(program);
        assertEquals("", errors.toString(), "Unexpected process fault");
    }

    void runWithFault(Consumer<OS> program) {
        boolean[] completed = {false};
        try (PrintStream log = new PrintStream(errors)) {
            kernel = new Kernel(scheduler, paging, directory.resolve("swapfile"), log, trace);
            kernel.run(new Worker(os -> {
                program.accept(os);
                completed[0] = true;
            }), false);
        }
        if (failure.get() != null) throw new AssertionError("Process assertion failed", failure.get());
        assertTrue(completed[0], () -> "Initial process unexpectedly exited: " + errors);
        assertEquals(0, kernel.memory.residentPages(), "Leaked physical frame");
        assertEquals(0, kernel.memory.usedSwapSlots(), "Leaked swap slot");
    }
}
