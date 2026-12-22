package simulator.kernel;

import simulator.devices.VFS;
import simulator.memory.Hardware;
import simulator.memory.MemoryManager;
import simulator.memory.PagingConfig;
import simulator.messaging.KernelMessage;
import simulator.process.UserlandProcess;
import simulator.trace.EventTrace;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Random;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

final class Kernel {
    private static final int QUANTUM_MS = 250;
    final Scheduler scheduler;
    final Hardware hardware;
    final MemoryManager memory;
    final VFS vfs = new VFS();
    private final OS os;
    private final EventTrace trace;
    private final Semaphore requests = new Semaphore(0);
    private final PrintStream errors;
    private Runnable pending;
    private long systemCalls;
    private long contextSwitches;

    private static final class Request<T> implements Runnable {
        private final Supplier<T> action;
        private T result;

        Request(Supplier<T> action) {
            this.action = action;
        }

        @Override
        public void run() {
            result = action.get();
        }
    }

    Kernel(Scheduler scheduler, PagingConfig paging, Path swapPath, PrintStream errors) {
        this(scheduler, paging, swapPath, errors, EventTrace.OFF);
    }

    Kernel(Scheduler scheduler, PagingConfig paging, Path swapPath, PrintStream errors, EventTrace trace) {
        this.scheduler = scheduler;
        this.trace = Objects.requireNonNull(trace);
        this.errors = errors;
        // TLB replacement draws never consume the page victim generator's stream.
        hardware = new Hardware(new Random(paging.seed() ^ 0x544C42L), paging);
        memory = new MemoryManager(hardware, vfs, swapPath, trace);
        os = new OS(this);
    }

    // Only the scheduled process or kernel runs between semaphore handoffs.
    Statistics statistics() {
        return new Statistics(hardware.tlbHits(), hardware.tlbMisses(), memory.pageFaults(),
                memory.swapReads(), memory.swapWrites(), memory.swapWritesAvoided(), contextSwitches, systemCalls);
    }

    void run(UserlandProcess init, boolean automaticTicks) {
        try (vfs) {
            Timer timer = automaticTicks ? startTimer() : null;
            try {
                createProcess(init, Priority.BACKGROUND);
                scheduler.switchProcess();
                int previousPid = -1;
                while (scheduler.hasProcesses()) {
                    scheduler.awaitSleeper();
                    PCB caller = scheduler.current();
                    if (caller == null) {
                        throw new IllegalStateException("All remaining processes are waiting for messages");
                    }
                    // Compare actual dispatches, including a wake-up after an idle interval.
                    if (previousPid != caller.pid) {
                        if (previousPid != -1) contextSwitches++;
                        trace.dispatch(previousPid, caller.pid);
                        previousPid = caller.pid;
                    }
                    caller.program.resume();
                    requests.acquire();
                    handleCall(caller);
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                if (timer != null) timer.cancel();
                scheduler.terminateAll();
            }
        }
    }

    private Timer startTimer() {
        Timer timer = new Timer("simulator-timer", true);
        timer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                scheduler.tick();
            }
        }, QUANTUM_MS, QUANTUM_MS);
        return timer;
    }

    int createProcess(UserlandProcess program, Priority priority) {
        Objects.requireNonNull(priority);
        Objects.requireNonNull(program);
        program.launch(program.getClass().getSimpleName(), os, () -> submit(this::exit), errors);
        return scheduler.create(program, priority).pid;
    }

    void checkCaller() {
        PCB current = scheduler.current();
        if (current == null || !current.program.isCaller()) {
            throw new IllegalStateException("A running user process is required");
        }
    }

    // The semaphore transfers ownership of the request to the kernel. A blocked
    // process keeps its own result even when other processes issue calls.
    <T> T call(String name, Supplier<T> action) {
        checkCaller();
        PCB caller = scheduler.current();
        systemCalls++;
        trace.syscall(caller.pid, name);
        Request<T> request = new Request<>(action);
        submit(request);
        caller.program.pause();
        return request.result;
    }

    private void submit(Runnable request) {
        pending = request;
        requests.release();
    }

    private void handleCall(PCB caller) {
        try {
            pending.run();
        } catch (RuntimeException fault) {
            if (caller != scheduler.current()) throw fault;
            errors.printf("Terminating PID %d (%s)%n", caller.pid, caller.name);
            fault.printStackTrace(errors);
            exit();
        } finally {
            pending = null;
            if (caller != scheduler.current()) hardware.flushTlb();
        }
    }

    void exit() {
        PCB process = scheduler.current();
        for (int device : process.devices) {
            if (device >= 0) vfs.close(device);
        }
        memory.freeAll(process.pages);
        trace.exit(process.pid);
        scheduler.exit();
        process.program.terminate();
    }

    int open(String spec) {
        int[] devices = scheduler.current().devices;
        for (int i = 0; i < devices.length; i++) {
            if (devices[i] == -1) {
                int handle = vfs.open(spec);
                if (handle < 0) return -1;
                devices[i] = handle;
                return i;
            }
        }
        return -1;
    }

    void close(int id) {
        PCB process = scheduler.current();
        vfs.close(process.deviceId(id));
        process.devices[id] = -1;
    }

    void sendMessage(KernelMessage message) {
        PCB target = scheduler.find(message.targetPid());
        if (target != null) {
            target.messages.add(message.from(scheduler.current().pid));
            scheduler.wakeUp(target.pid);
        }
    }

    KernelMessage receive() {
        KernelMessage message = scheduler.current().messages.poll();
        if (message == null) scheduler.waitForMessage();
        return message;
    }
}
