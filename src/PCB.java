import java.util.LinkedList;

public class PCB { // Process Control Block
    // Initialized to one and incremented plus added all necessary vars
    private static int nextPid = 1; // Counter
    public int pid;
    private OS.PriorityType priority;
    private UserlandProcess UserLandProcess;
    private int timeOutCount; // Used to track timeouts
    int[] deviceIDArray = new int[10]; // Added the array
    VirtualToPhysicalMapping[] pageTable = new VirtualToPhysicalMapping[100]; //<----- DID it
    // Added name and linked list and initialized them
    private String name;
    private LinkedList<KernelMessage> messagesQue = new LinkedList<>();

    // Updated constructor to accept the name string
    PCB(UserlandProcess up, OS.PriorityType priority, String name) {
        this.pid = nextPid++;
        this.priority = priority;
        this.UserLandProcess = up;
        this.timeOutCount = 0;

        // If name is null, default to the class name as by the doc
        if(name != null) {
            this.name = name;
        }else {
            this.name = up.getClass().getSimpleName();
        }
        // Added the for loop to iterate and make it -1
        for(int i = 0; i < deviceIDArray.length; i++) {
            deviceIDArray[i] = -1;
        }
        //itterate to -1
        for(int i = 0; i < pageTable.length; i++) {
            pageTable[i] = null;
        }
    }

    // Single getter for the name
    public String getName() {
        return name;
    }

    // Added  methods so the OS can actually use the messagesQue
    public void addMessage(KernelMessage km) {
        messagesQue.add(km);
    }

    // Returns and removes the oldest message (the "read" operation)
    public KernelMessage getMessage() {
        return messagesQue.poll();
    }

    OS.PriorityType getPriority() {
        return priority;
    }

    public void requestStop() {
        UserLandProcess.requestStop();
        increaseTimeOutCount();
    }

    public void stop() {
        /* calls userlandprocess’ stop. Loops with Thread.sleep() until
           ulp.isStopped() is true. */
        UserLandProcess.stop();
        while(!UserLandProcess.isStopped()) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public boolean isDone() { /* calls userlandprocess’ isDone() */
        return UserLandProcess.isDone();
    }

    void start() {
        UserLandProcess.start();
    }

    void terminate() {
        UserLandProcess.terminate();
    }

    public void setPriority(OS.PriorityType newPriority) {
        priority = newPriority;
    }

    // Increment the timer and if it is equal to or greater than 5 we demote it
    public void increaseTimeOutCount() {
        timeOutCount++;
        if(timeOutCount >= 5) {
            if(priority == OS.PriorityType.realtime) {
                priority = OS.PriorityType.interactive;
            } else if(priority == OS.PriorityType.interactive) {
                priority = OS.PriorityType.background;
            }
            timeOutCount = 0;
        }
    }

    // Reset the counter
    public void resetTimeOutCount() {
        timeOutCount = 0;
    }

    
}

