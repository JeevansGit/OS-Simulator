package simulator.kernel;

import simulator.memory.PageTable;
import simulator.process.UserlandProcess;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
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
    private int nextPid = 1;
    private volatile PCB current;

    Scheduler(Random random, Clock clock, LongConsumer waitUntil) {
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
    }

    // Preserve weighted selection and FIFO order within each priority.
    private PCB select() {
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

    PageTable victim() {
        PCB[] candidates = processes.values().toArray(PCB[]::new);
        if (candidates.length == 0) return null;
        int start = random.nextInt(candidates.length);
        for (int i = 0; i < candidates.length; i++) {
            PCB candidate = candidates[(start + i) % candidates.length];
            if (candidate != current && candidate.pages.hasResidentPage()) {
                return candidate.pages;
            }
        }
        return null;
    }

    boolean hasProcesses() {
        return !processes.isEmpty();
    }

    void terminateAll() {
        for (PCB process : processes.values()) process.program.terminate();
        processes.clear();
    }
}
