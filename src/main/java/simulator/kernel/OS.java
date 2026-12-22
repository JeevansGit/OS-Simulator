package simulator.kernel;

import simulator.memory.PagingConfig;
import simulator.messaging.KernelMessage;
import simulator.process.UserlandProcess;
import simulator.trace.EventTrace;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Random;
import java.util.concurrent.locks.LockSupport;

/** System calls available to the currently scheduled process. */
public final class OS {
    private static Thread activeKernel;
    private final Kernel kernel;
    private final Scheduler scheduler;

    OS(Kernel kernel) {
        this.kernel = kernel;
        this.scheduler = kernel.scheduler;
    }

    public static void startup(UserlandProcess init) {
        startup(init, PagingConfig.defaults());
    }

    public static void startup(UserlandProcess init, PagingConfig paging) {
        startup(init, paging, SchedulingPolicy.AGING, EventTrace.OFF);
    }

    public static synchronized void startup(UserlandProcess init, PagingConfig paging,
                                            SchedulingPolicy policy, EventTrace trace) {
        // The live demo owns the working directory's swap file until it exits.
        if (activeKernel != null && activeKernel.isAlive()) {
            throw new IllegalStateException("The OS is already running");
        }
        Scheduler scheduler = new Scheduler(new Random(), Clock.systemUTC(), LockSupport::parkUntil, policy);
        Kernel kernel = new Kernel(scheduler, paging, Path.of("swapfile"), System.err, trace);
        activeKernel = new Thread(() -> kernel.run(init, true), "simulator-kernel");
        activeKernel.start();
    }

    /** Run a finite workload with its own swap file and no wall-clock preemption. */
    public static Statistics measure(UserlandProcess workload, PagingConfig paging) throws IOException {
        return measure(workload, paging, SchedulingPolicy.AGING);
    }

    public static Statistics measure(UserlandProcess workload, PagingConfig paging,
                                     SchedulingPolicy policy) throws IOException {
        Path swapPath = Files.createTempFile("os-simulator-", ".swap");
        try {
            Scheduler scheduler = new Scheduler(new Random(paging.seed()), Clock.systemUTC(),
                    LockSupport::parkUntil, policy);
            Kernel kernel = new Kernel(scheduler, paging, swapPath, System.err);
            kernel.run(workload, false);
            return kernel.statistics();
        } finally {
            Files.deleteIfExists(swapPath);
        }
    }

    private void call(String name, Runnable action) {
        kernel.call(name, () -> {
            action.run();
            return null;
        });
    }

    /** Read counters without adding a system call to the measurement. */
    public Statistics statistics() {
        kernel.checkCaller();
        return kernel.statistics();
    }

    public int createProcess(UserlandProcess program, Priority priority) {
        return kernel.call("createProcess", () -> kernel.createProcess(program, priority));
    }

    public int getPid() {
        return kernel.call("getPid", () -> scheduler.current().pid);
    }

    public int getPidByName(String name) {
        return kernel.call("getPidByName", () -> scheduler.pidByName(name));
    }

    public void switchProcess() {
        call("switchProcess", scheduler::switchProcess);
    }

    public void sleep(int millis) {
        call("sleep", () -> scheduler.sleep(millis));
    }

    public void exit() {
        call("exit", kernel::exit);
    }

    public int open(String specification) {
        return kernel.call("open", () -> kernel.open(specification));
    }

    public void close(int id) {
        call("close", () -> kernel.close(id));
    }

    public byte[] read(int id, int size) {
        return kernel.call("read", () -> kernel.vfs.read(scheduler.current().deviceId(id), size));
    }

    public void seek(int id, int position) {
        call("seek", () -> kernel.vfs.seek(scheduler.current().deviceId(id), position));
    }

    public int write(int id, byte[] data) {
        return kernel.call("write", () -> kernel.vfs.write(scheduler.current().deviceId(id), data));
    }

    public void sendMessage(KernelMessage message) {
        call("sendMessage", () -> kernel.sendMessage(message));
    }

    public KernelMessage waitForMessage() {
        KernelMessage message;
        do {
            message = kernel.call("waitForMessage", kernel::receive);
        } while (message == null);
        return message;
    }

    public int allocateMemory(int size) {
        return kernel.call("allocateMemory", () -> scheduler.current().pages.allocate(size));
    }

    public boolean freeMemory(int pointer, int size) {
        return kernel.call("freeMemory", () -> kernel.memory.free(scheduler.current().pages, pointer, size));
    }

    public int getMapping(int page) {
        return kernel.call("getMapping", () -> kernel.memory.map(scheduler.current().pages, page));
    }

    public byte readMemory(int address) {
        kernel.checkCaller();
        return kernel.hardware.read(address, this::getMapping);
    }

    public void writeMemory(int address, byte value) {
        kernel.checkCaller();
        kernel.hardware.write(address, value, this::getMapping);
    }
}
