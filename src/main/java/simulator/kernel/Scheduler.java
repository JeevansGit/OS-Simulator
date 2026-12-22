package simulator.kernel;

import simulator.process.UserlandProcess;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Random;
import java.util.function.LongConsumer;

final class Scheduler {
    private final Queue<PCB> realtime = new ArrayDeque<>();
    private final Queue<PCB> interactive = new ArrayDeque<>();
    private final Queue<PCB> background = new ArrayDeque<>();
    private final Map<Integer, PCB> processes = new LinkedHashMap<>();
    private final Map<PCB, Long> sleeping = new LinkedHashMap<>();
    private final Map<Integer, PCB> waiting = new LinkedHashMap<>();
    private final Random random;
    private final Clock clock;
    private final LongConsumer waitUntil;
    private final SchedulingPolicy policy;
    private long dispatches;
    private long nextOrder;
    private int nextPid = 1;
    private volatile PCB current;

    Scheduler(Random random, Clock clock, LongConsumer waitUntil) {
        this(random, clock, waitUntil, SchedulingPolicy.AGING);
    }

    Scheduler(Random random, Clock clock, LongConsumer waitUntil, SchedulingPolicy policy) {
        this.policy = Objects.requireNonNull(policy);
        this.random = random;
        this.clock = clock;
        this.waitUntil = waitUntil;
    }

    PCB create(UserlandProcess program, Priority priority) {
        PCB process = new PCB(nextPid++, program, priority);
        processes.put(process.pid, process);
        enqueue(process);
        return process;
    }

    PCB current() {
        return current;
    }

    PCB find(int pid) {
        return processes.get(pid);
    }

    int pidByName(String name) {
        for (PCB process : processes.values()) {
            if (process.name.equals(name)) return process.pid;
        }
        return -1;
    }

    synchronized void tick() {
        if (current != null) current.expireQuantum();
    }

    private void enqueue(PCB process) {
        // Sleeping and message waits are excluded. Every wake-up starts a new ready wait.
        process.readySince = dispatches;
        process.enqueueOrder = nextOrder++;
        switch (process.priority) {
            case REALTIME -> realtime.add(process);
            case INTERACTIVE -> interactive.add(process);
            case BACKGROUND -> background.add(process);
        }
    }

    synchronized void switchProcess() {
        long now = clock.millis();
        sleeping.entrySet().removeIf(entry -> {
            if (entry.getValue() > now) return false;
            enqueue(entry.getKey());
            return true;
        });
        if (current != null) enqueue(current);
        current = select();
        if (current != null) dispatches++;
    }

    private PCB select() {
        if (policy != SchedulingPolicy.WEIGHTED) {
            // FIFO within each priority means only the three heads can be oldest.
            Queue<PCB> oldest = earlier(earlier(realtime, interactive), background);
            if (oldest.isEmpty()) return null;
            if (policy == SchedulingPolicy.ROUND_ROBIN
                    || dispatches - oldest.element().readySince >= SchedulingPolicy.AGING_THRESHOLD) {
                return oldest.remove();
            }
        }
        return selectWeighted();
    }

    private Queue<PCB> earlier(Queue<PCB> a, Queue<PCB> b) {
        if (a.isEmpty()) return b;
        if (b.isEmpty()) return a;
        return a.element().enqueueOrder < b.element().enqueueOrder ? a : b;
    }

    // Preserve the original weighted draw, including its fallback when a queue is empty.
    private PCB selectWeighted() {
        if (!realtime.isEmpty()) {
            int roll = random.nextInt(10);
            if (roll < 6) return realtime.remove();
            if (roll < 9 && !interactive.isEmpty()) return interactive.remove();
            return background.isEmpty() ? realtime.remove() : background.remove();
        }
        if (!interactive.isEmpty()) {
            if (random.nextInt(4) < 3 || background.isEmpty()) return interactive.remove();
        }
        return background.poll();
    }

    synchronized void exit() {
        processes.remove(current.pid);
        current = null;
        switchProcess();
    }

    synchronized void sleep(long millis) {
        sleeping.put(current, clock.millis() + millis);
        current = null;
        switchProcess();
    }

    void awaitSleeper() {
        while (current == null && !sleeping.isEmpty()) {
            waitUntil.accept(Collections.min(sleeping.values()));
            switchProcess();
        }
    }

    synchronized void waitForMessage() {
        waiting.put(current.pid, current);
        current = null;
        switchProcess();
    }

    void wakeUp(int pid) {
        PCB process = waiting.remove(pid);
        if (process != null) enqueue(process);
    }

    boolean hasProcesses() {
        return !processes.isEmpty();
    }

    void terminateAll() {
        for (PCB process : processes.values()) process.program.terminate();
        processes.clear();
    }
}
