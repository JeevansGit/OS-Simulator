import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

// Run in a fresh working directory with tests/run.sh. All workers use the
// background queue so each explicit switch advances one position in FIFO order.
public class SimulatorTest extends UserlandProcess {
    private static final int PAGE = Hardware.PAGE_SIZE;
    private static final int SPACE = 100 * PAGE;
    private static final CountDownLatch finished = new CountDownLatch(1);
    private int ready;
    private int done;
    private volatile boolean yielded;

    public static void main(String[] args) throws InterruptedException {
        OS.Startup(new SimulatorTest());
        try {
            OS.GetPID();
            check(false, "Host thread submitted a system call");
        } catch (IllegalStateException expected) {
            // The host must be rejected before it changes the pending call.
        }
        check(finished.await(20, TimeUnit.SECONDS), "Timed out waiting for the simulator");
        System.out.println("All simulator checks passed");
        System.exit(0); // The simulator kernel normally runs indefinitely.
    }

    private static void check(boolean passed, String detail) {
        if (!passed) {
            new AssertionError(detail).printStackTrace(System.out);
            System.exit(1);
        }
    }

    private static class Worker extends UserlandProcess {
        private final Runnable task;

        Worker(Runnable task) {
            this.task = task;
        }

        @Override
        public void main() {
            task.run();
        }
    }

    private Worker spawn(Runnable task) {
        Worker worker = new Worker(task);
        OS.CreateProcess(worker, OS.PriorityType.background);
        return worker;
    }

    @Override
    public void main() {
        testMemory();
        testMessages();
        testFaults();
        testTimer();
        testSwap();
        finished.countDown();
    }

    private void testMemory() {
        check(OS.AllocateMemory(0) == -1 && OS.AllocateMemory(-1) == -1, "Invalid size");
        check(OS.AllocateMemory(Integer.MAX_VALUE) == -1, "Size overflow");
        check(OS.AllocateMemory(PAGE + 1) == 0, "First allocation");
        check(OS.AllocateMemory(1) == 2 * PAGE, "Round up allocation");
        check(OS.FreeMemory(2 * PAGE, 1), "Free untouched page");
        Hardware.Write(PAGE, (byte) 42);
        check(!OS.FreeMemory(0, 0) && !OS.FreeMemory(0, -1), "Invalid free size");
        check(!OS.FreeMemory(-1, 1) && !OS.FreeMemory(1, 1), "Invalid free address");
        check(!OS.FreeMemory(SPACE, 1) && !OS.FreeMemory(0, Integer.MAX_VALUE), "Free bounds");
        check(!OS.FreeMemory(0, 3 * PAGE), "Partial free across a hole");
        check(Hardware.Read(PAGE) == 42, "Failed free changed a page");
        check(OS.FreeMemory(0, PAGE + 1) && !OS.FreeMemory(PAGE, 1), "Rounded free");
        for (int[] entry : Hardware.TLB) {
            check(entry[0] == -1 && entry[1] == -1, "Stale TLB entry");
        }
        check(OS.AllocateMemory(SPACE - PAGE) == 0, "Reallocate untouched pages");
        check(Hardware.Read(PAGE) == 0, "Reused page leaked its previous data");
        check(OS.AllocateMemory(PAGE + 1) == -1, "Partial run at table end");
        check(OS.AllocateMemory(1) == SPACE - PAGE, "Last page still available");
        Hardware.Write(SPACE - 1, (byte) 99);
        check(Hardware.Read(SPACE - 1) == 99, "Last valid byte");
        check(OS.FreeMemory(0, SPACE), "Free entire page table");
        System.out.println("Memory checks passed");
    }

    private void testMessages() {
        int receiver = OS.GetPID();
        StringBuilder order = new StringBuilder();
        spawn(() -> {
            order.append('A');
            OS.SendMessage(new KernelMessage(receiver, 17, new byte[0]));
            OS.SendMessage(new KernelMessage(receiver, 18, new byte[0]));
        });
        spawn(() -> order.append('B'));
        check(OS.WaitForMessage().what == 17, "Blocked receive");
        check(order.toString().equals("AB"), "WaitForMessage switched twice");
        check(OS.WaitForMessage().what == 18, "Queued receive");
        System.out.println("Message checks passed");
    }

    private void testFaults() {
        Runnable[] faults = {
            () -> Hardware.Read(PAGE),
            () -> Hardware.Write(-1, (byte) 1),
            () -> Hardware.Read(-PAGE),
            () -> Hardware.Write(SPACE, (byte) 1),
            () -> OS.GetMapping(Integer.MAX_VALUE),
            () -> { OS.FreeMemory(0, 1); Hardware.Read(0); },
            () -> OS.Read(-1, 1),
            () -> OS.Write(10, new byte[1]),
            () -> OS.Seek(1, 0),
            () -> { OS.Close(0); OS.Close(0); },
            () -> { throw new IllegalStateException("test user exception"); },
            OS::Exit
        };
        PrintStream original = System.err;
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        try (PrintStream captured = new PrintStream(errors)) {
            System.setErr(captured);
            for (Runnable fault : faults) {
                Worker worker = spawn(() -> {
                    check(OS.Open("random 7") == 0, "A prior process leaked a device");
                    check(OS.AllocateMemory(1) == 0, "Child allocation");
                    Hardware.Write(0, (byte) 12);
                    fault.run();
                    check(false, "Terminated process continued running");
                });
                OS.switchProcess();
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
                while (!worker.isDone() && System.nanoTime() < deadline) Thread.yield();
                check(worker.isDone(), "Terminated thread was left blocked");
                check(OS.GetPidByName("Worker") == -1, "Worker still registered");
                checkNoFrames();
            }
            // No idle process. The only runnable process faults while we sleep.
            check(OS.AllocateMemory(1) == 0, "Surviving process allocation");
            Hardware.Write(0, (byte) 51);
            spawn(() -> Hardware.Read(0));
            OS.Sleep(100);
            check(OS.GetPidByName("Worker") == -1, "Sleeper failed to resume after a fault");
            check(Hardware.Read(0) == 51, "Fault affected a different process's page");
            check(OS.FreeMemory(0, 1), "Surviving process failed to free its page");
        } finally {
            System.setErr(original);
        }
        String log = errors.toString();
        check(log.contains("IllegalStateException: test user exception") && log.contains("at Process.run("),
                "Missing user exception stack trace");
        check(log.contains("Unallocated virtual page") && log.contains("Invalid virtual page")
                && log.contains("Invalid or closed device ID"), "Missing kernel fault details");
        for (int id = 0; id < 9; id++) {
            check(OS.Open("random 7") == id, "Leaked VFS slot");
            check(OS.Read(id, 1).length == 1, "Valid device read failed");
        }
        for (int id = 0; id < 9; id++) OS.Close(id);
        System.out.println("Fault isolation and exit checks passed");
    }

    private void testTimer() {
        spawn(() -> {
            while (!yielded) Process.current.get().cooperate();
        });
        OS.switchProcess();
        yielded = true;
        OS.switchProcess();
        check(OS.GetPidByName("Worker") == -1, "Timer failed to rotate the runnable queue");
        System.out.println("Timer check passed");
    }

    private void checkNoFrames() {
        for (boolean used : Kernel.freePages) check(!used, "Leaked physical page");
    }

    private void testSwap() {
        // Four release cases plus one more round proving the last slots are reusable.
        for (int round = 0; round < 5; round++) {
            ready = done = 0;
            boolean reload = (round & 2) != 0;
            boolean free = (round & 1) == 0;
            for (int i = 0; i < 10; i++) {
                int seed = i * 13;
                spawn(() -> swapWorker(seed, reload, free));
            }
            OS.switchProcess();
            check(ready == 10, "Failed to fill 1,000 pages");
            check(OS.AllocateMemory(SPACE) == 0, "Pressure allocation");
            for (int i = 0; i < 100; i++) Hardware.Write(i * PAGE, (byte) 7);
            check(new File("swapfile").length() == 76L * PAGE, "Swap slots leaked in round " + round);
            check(OS.FreeMemory(0, SPACE), "Release pressure allocation");
            OS.switchProcess();
            check(done == 10, "Missing swap worker");
            checkNoFrames();
        }
        System.out.println("Swap checks passed over five rounds of 1,100 pages");
    }

    private void swapWorker(int seed, boolean reload, boolean free) {
        check(OS.AllocateMemory(SPACE) == 0, "Worker allocation");
        for (int i = 0; i < 100; i++) Hardware.Write(i * PAGE, (byte) (seed + i));
        ready++;
        OS.switchProcess();
        if (reload) {
            for (int i = 0; i < 100; i++) {
                check(Hardware.Read(i * PAGE) == (byte) (seed + i), "Incorrect swapped data");
            }
        }
        if (free) {
            check(OS.FreeMemory(0, SPACE), "Free swapped pages");
            check(OS.AllocateMemory(SPACE) == 0, "Reallocate swapped pages");
        }
        done++;
    }
}
