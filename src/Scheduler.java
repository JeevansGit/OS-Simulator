import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.Timer;
import java.util.TimerTask;
import java.time.Clock;
import java.util.Random;
import java.util.concurrent.locks.LockSupport;


public class Scheduler {
    private LinkedList<PCB> backgroundQue;
    private LinkedList<PCB> interactiveQue;
    private LinkedList<PCB> realtimeQue;
    public PCB currentlyRunning;
    private Timer timer;
    private Clock clock;

    // specific maps for sleeping and PID lookup
    private HashMap<PCB, Long> currentlySleeping;
    private HashMap<Integer, PCB> pcbMap = new HashMap<>();

    //Map for processes that are blocked waiting for a message
    private HashMap<Integer, PCB> waitingForMessage = new HashMap<>();

    Random rand = new Random();

    public Scheduler(PCB[] initalProcess) {
        backgroundQue = new LinkedList<>();
        interactiveQue = new LinkedList<>();
        realtimeQue = new LinkedList<>();
        currentlySleeping = new HashMap<>();

        for (int i = 0; i < initalProcess.length; i++) {
            pcbMap.put(initalProcess[i].pid, initalProcess[i]);
            enqueueByPriority(initalProcess[i]);
        }

        currentlyRunning = null;

        timer = new Timer(true);
        timer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                stopTimer();
            }
        }, 250, 250);

        clock = Clock.systemUTC();
    }

    private synchronized void stopTimer() {
        if (currentlyRunning != null) {
            currentlyRunning.requestStop();
        }
    }

    // Helper to keep the switchProcess logic clean
    private void enqueueByPriority(PCB process) {
        if (process.getPriority() == OS.PriorityType.background) {
            backgroundQue.add(process);
        } else if (process.getPriority() == OS.PriorityType.realtime) {
            realtimeQue.add(process);
        } else {
            interactiveQue.add(process);
        }
    }

    public synchronized void switchProcess() {
        LinkedList<PCB> temp = new LinkedList<>();

        // Check if any sleeping processes need to wake up
        for (PCB process : currentlySleeping.keySet()) {
            if(clock.millis() >= currentlySleeping.get(process)) {
                temp.add(process);
            }
        }

        for (PCB process : temp) {
            currentlySleeping.remove(process);
            enqueueByPriority(process);
        }

        // Re-queue the process that just finished its quantum
        if(currentlyRunning != null) {
            enqueueByPriority(currentlyRunning);
            currentlyRunning = null;
        }

        // priority selection
        if (!realtimeQue.isEmpty()) {
            int randomRoll = rand.nextInt(10);
            if (randomRoll < 6) {
                currentlyRunning = realtimeQue.removeFirst();
            } else if (randomRoll < 9 && !interactiveQue.isEmpty()) {
                currentlyRunning = interactiveQue.removeFirst();
            } else if (!backgroundQue.isEmpty()) {
                currentlyRunning = backgroundQue.removeFirst();
            } else {
                currentlyRunning = realtimeQue.removeFirst();
            }
        } else if (!interactiveQue.isEmpty()) {
            int randomRoll = rand.nextInt(4);
            if (randomRoll < 3) {
                currentlyRunning = interactiveQue.removeFirst();
            } else if (!backgroundQue.isEmpty()) {
                currentlyRunning = backgroundQue.removeFirst();
            } else {
                currentlyRunning = interactiveQue.removeFirst();
            }
        } else if (!backgroundQue.isEmpty()) {
            currentlyRunning = backgroundQue.removeFirst();
        }
    }

    // Called by the kernel after the previous call and its cleanup are complete.
    public void startNextProcess() {
        // Without an idle process, a fault can leave only sleeping processes.
        // No one can issue a new call, so wait here until the first wake-up.
        while (currentlyRunning == null && !currentlySleeping.isEmpty()) {
            LockSupport.parkUntil(Collections.min(currentlySleeping.values()));
            switchProcess();
        }
        if (currentlyRunning != null) {
            currentlyRunning.start();
        }
    }

    public synchronized void Exit() {
        if (currentlyRunning != null) {
            pcbMap.remove(currentlyRunning.pid);
            waitingForMessage.remove(currentlyRunning.pid);
        }
        currentlyRunning = null;
        switchProcess();
    }

    public synchronized void Sleep(long sleepMills) {
        long wakeUpTime = clock.millis() + sleepMills;
        currentlySleeping.put(currentlyRunning, wakeUpTime);
        currentlyRunning = null;
        switchProcess();
    }

    //block a process until a message arrives
    public synchronized void waitForMessage() {
        // Move current process to the "Waiting Room" map
        waitingForMessage.put(currentlyRunning.pid, currentlyRunning);

        // Null it out so it doesn't get re-added to ready queues in switchProcess
        currentlyRunning = null;

        // Give the CPU to someone else
        switchProcess();
    }

    // Logic to wake up a process when mail is delivered
    public synchronized void wakeUp(int pid) {
        // If the PID is actually in our waiting room, bring it back
        PCB process = waitingForMessage.remove(pid);
        if (process != null) {
            enqueueByPriority(process);
        }
    }

    public synchronized int CreateProcess(UserlandProcess up, OS.PriorityType p) {
        String name = up.getClass().getSimpleName();
        PCB process = new PCB(up, p, name);
        pcbMap.put(process.pid, process);
        enqueueByPriority(process);
        return process.pid;
    }

    public synchronized int GetPidByName(String name) {
        for (PCB pcb : pcbMap.values()) {
            if (pcb.getName().equals(name)) {
                return pcb.pid;
            }
        }
        return -1;
    }

    // Visit each candidate once so unlucky draws cannot hide a resident page.
    public synchronized PCB getRandomProcess() {
        PCB[] processes = pcbMap.values().toArray(new PCB[0]);
        if (processes.length == 0) return null;

        int start = rand.nextInt(processes.length);
        for (int i = 0; i < processes.length; i++) {
            PCB candidate = processes[(start + i) % processes.length];
            if (candidate == currentlyRunning) continue;

            for (VirtualToPhysicalMapping mapping : candidate.pageTable) {
                if (mapping != null && mapping.physicalPage != -1) {
                    return candidate;
                }
            }
        }
        return null;
    }

    public synchronized PCB getPcbByPid(int pid) {
        return pcbMap.get(pid);
    }
}
