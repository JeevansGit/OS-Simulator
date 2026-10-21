import java.util.Random;

public class Kernel extends Process {

    private final Scheduler scheduler;
    private VFS vfs = new VFS();
    private Random rand  = new Random();
    static boolean[] freePages = new boolean[1024];
    private int swapFileId = -1;
    private int nextSwapPage = 0;


    public Kernel(UserlandProcess[] startup) {
        PCB[] PCB = new PCB[startup.length];
        for (int i = 0; i < startup.length; i++) {
            String name = startup[i].getClass().getSimpleName();
            PCB[i] = new PCB(startup[i], OS.PriorityType.background, name);
        }
        scheduler = new Scheduler(PCB);
        swapFileId = vfs.Open("file swapfile");
    }

   @Override
public void main() {
    while (true) {
        handleCall();
        // run the process the scheduler picked
        if (scheduler.currentlyRunning != null) {
            scheduler.currentlyRunning.start();
        }
        // stop the kernel so only one process runs
        stop();
    }
}

private void handleCall() {
    PCB before = scheduler.currentlyRunning;

    switch (OS.currentCall) {
        // VOID CALLS: the kernel does the task and nothing useful comes back.
        // retVal = 0 only signals "finished" so the caller stops waiting.
        case SwitchProcess  -> { SwitchProcess(); OS.retVal = 0; }
        case Exit           -> { Exit(); OS.retVal = 0; }
        case Sleep          -> { Sleep(intArg(0)); OS.retVal = 0; }
        case Close          -> { Close(intArg(0)); OS.retVal = 0; }
        case Seek           -> { Seek(intArg(0), intArg(1)); OS.retVal = 0; }
        case SendMessage    -> { SendMessage((KernelMessage) OS.parameters.get(0)); OS.retVal = 0; }

        // PROCESS CALLS: the kernel method sets retVal to a real answer (a PID)
        case GetPID         -> GetPid();
        case GetPIDByName   -> GetPidByName(strArg(0));
        case CreateProcess  -> CreateProcess((UserlandProcess) OS.parameters.get(0),
                                             (OS.PriorityType) OS.parameters.get(1));

        // DEVICE CALLS: open a file or random device, then read/write its bytes
        case Open           -> Open(strArg(0));
        case Read           -> Read(intArg(0), intArg(1));
        case Write          -> Write(intArg(0), (byte[]) OS.parameters.get(1));

        // MESSAGE CALLS: WaitForMessage picks up mail from another process
        case WaitForMessage -> WaitForMessage();

        // MEMORY CALLS: allocate, free, and map pages
        case AllocateMemory -> OS.retVal = AllocateMemory(intArg(0));
        case FreeMemory     -> OS.retVal = FreeMemory(intArg(0), intArg(1));
        case GetMapping     -> GetMapping(intArg(0));
    }

    // any call that changed the running process (Switch, Sleep, Exit,
    // WaitForMessage) must clear the TLB so the next process can't
    // reuse the previous process's cached translations
    if (scheduler.currentlyRunning != before) {
        flushTLB();
    }
}

// helpers that pull typed arguments out of OS.parameters
private int intArg(int i)    { return (int) OS.parameters.get(i); }
private String strArg(int i) { return (String) OS.parameters.get(i); }

// delegates to the scheduler; the TLB flush happens in handleCall()
private void SwitchProcess() {
    scheduler.switchProcess();
}

// sets every TLB entry to -1 so the next access is a miss
private void flushTLB() {
        for (int[] TLB_entry : Hardware.TLB) {
            for (int j = 0; j < TLB_entry.length; j++) {
                TLB_entry[j] = -1;
            }
        }
}

    private void Exit() {
        PCB currentlyRunning = scheduler.currentlyRunning;
        for(int i = 0; i < currentlyRunning.deviceIDArray.length; i++){
            if(currentlyRunning.deviceIDArray[i] != -1){
                Close(i);
            }
        }
        FreeAllMemory(currentlyRunning);
        scheduler.Exit();

    }

    private int CreateProcess(UserlandProcess up, OS.PriorityType priority) {
        int pid = scheduler.CreateProcess(up, priority);
        OS.retVal = pid;
        return pid;
    }

    private void Sleep(int mills) {
        scheduler.Sleep(mills);
    }

    private int GetPid() {
        int pid = scheduler.currentlyRunning.pid;
        OS.retVal = pid;
        return pid;
    }

    //open run the loop and if its -1 fill it if its -1 return it
    //else return the id
    private int Open(String s) {
        PCB currentlyRunning = scheduler.currentlyRunning;
        for(int i = 0; i < currentlyRunning.deviceIDArray.length; i++) {
            if(currentlyRunning.deviceIDArray[i] == -1){
                int vfsID = vfs.Open(s);
                if(vfsID == -1){
                    OS.retVal = -1;
                    return -1;
                }else{
                    currentlyRunning.deviceIDArray[i] = vfsID;
                    OS.retVal = i;
                    return i;
                }
            }
        }
        OS.retVal = -1;
        return -1;
    }
    //These all follow the same repetitve action
    //close and then set id -1
    private void Close(int id) {
        PCB currentlyRunning = scheduler.currentlyRunning;
        vfs.Close(currentlyRunning.deviceIDArray[id]);
        currentlyRunning.deviceIDArray[id] = -1;
    }

    //read through
    private byte[] Read(int id, int size) {
        PCB currentlyRunning = scheduler.currentlyRunning;
        byte[] data = vfs.Read(currentlyRunning.deviceIDArray[id], size);
        OS.retVal = data;
        return data;
    }

    //seek and skip
    private void Seek(int id, int to) {
        PCB currentlyRunning = scheduler.currentlyRunning;
        vfs.Seek(currentlyRunning.deviceIDArray[id], to);
    }

    //write the byte data
    private int Write(int id, byte[] data) {
        PCB currentlyRunning = scheduler.currentlyRunning;
        int result = vfs.Write(currentlyRunning.deviceIDArray[id], data);
        OS.retVal = result;
        return result;
    }

    private void SendMessage(KernelMessage km) {
        //make a copy
        KernelMessage copy = new KernelMessage(km);
        //sender copy of curently runninf
        copy.senderPID = scheduler.currentlyRunning.pid;
        PCB target = scheduler.getPcbByPid(copy.targetPID);
        //null check
        if(target != null){
            target.addMessage(copy);
            scheduler.wakeUp(copy.targetPID);
        }
    }

    private KernelMessage WaitForMessage() {
        KernelMessage km = scheduler.currentlyRunning.getMessage();
        if(km == null){
            scheduler.waitForMessage();
            scheduler.switchProcess();
        }
        OS.retVal = km;
        return km;
    }

    //moved retval from os to krenel to ensure kernel sets it prevetns crashing
    private int GetPidByName(String name) {
        int pid = scheduler.GetPidByName(name);
        OS.retVal = pid;
        return pid;
    }

    private void GetMapping(int virtualPage) {
        PCB currentlyRunning = scheduler.currentlyRunning;
        VirtualToPhysicalMapping mapping = currentlyRunning.pageTable[virtualPage];

        if (mapping.physicalPage == -1) {
            // find a free physical page
            int freePage = -1;
            for (int i = 0; i < freePages.length; i++) {
                if (!freePages[i]) {
                    freePage = i;
                    freePages[i] = true;
                    break;
                }
            }
            // no free page found swap one out
            if(freePage == -1){
                freePage = swapOut();
            }
            if (freePage == -1) {
                System.out.println("NO MEMORY");
                Exit();
                return;
            }
            // if this page was previously swapped to disk, load it back
            if (mapping.onDiskPage != -1) {
                vfs.Seek(swapFileId, mapping.onDiskPage * 1024);
                byte[] data = vfs.Read(swapFileId, 1024);
                System.arraycopy(data, 0, Hardware.memory, freePage * 1024, data.length);
            } else {
                // brand new page  zero it out
                for (int i = freePage * 1024; i < freePage * 1024 + 1024; i++) {
                    Hardware.memory[i] = 0;
                }
            }
            mapping.physicalPage = freePage;
        }

        int randUpdate = rand.nextInt(2);
        Hardware.TLB[randUpdate][0] = virtualPage;
        Hardware.TLB[randUpdate][1] = mapping.physicalPage;
    }

    //pick a physical page copy it to the disk and give it to the page tht needs it
    private int swapOut() {
        PCB victim = scheduler.getRandomProcess();

        // if no victim found we cant swap
        if (victim == null) return -1;

        // find a page in the victim that has a physical page
        int stolenPage = -1;
        for (int i = 0; i < victim.pageTable.length; i++) {
            if (victim.pageTable[i] != null && victim.pageTable[i].physicalPage != -1) {
                stolenPage = i;
                break;
            }
        }

        VirtualToPhysicalMapping victimMapping = victim.pageTable[stolenPage];

        // write victim page to swap file if it doesn't have a disk page yet
        if (victimMapping.onDiskPage == -1) {
            victimMapping.onDiskPage = nextSwapPage++;
        }
        vfs.Seek(swapFileId, victimMapping.onDiskPage * 1024);
        byte[] data = new byte[1024];
        System.arraycopy(Hardware.memory, victimMapping.physicalPage * 1024, data, 0, 1024);
        vfs.Write(swapFileId, data);

        // free the physical page and return it
        int freedPage = victimMapping.physicalPage;
        victimMapping.physicalPage = -1;
        return freedPage;
    }

    //Go trhough the currently running process convert from bytes to pages and then check if theres a space for the processs
    //if not throw error else fit it in the space show that the page is in use and turn  it into a physical paghe
    //Go trhough the currently running process convert from bytes to pages and then check if theres a space for the processs
//if not throw error else fit it in the space show that the page is in use and turn  it into a physical paghe
    private int AllocateMemory(int size) {
        PCB currentlyRunning = scheduler.currentlyRunning;
        int pagesNeeded = size / 1024;
        int count = 0;
        int startPage = -1;
        for (int i = 0; i < currentlyRunning.pageTable.length; i++) {
            if (currentlyRunning.pageTable[i] == null) {
                if (count == 0) startPage = i;
                count++;
                if (count == pagesNeeded) {
                    break;
                }
            } else {
                // reset if we hit a used page
                count = 0;
                startPage = -1;
            }
        }
        if (startPage == -1) {
            return -1;
        }
        //change from int to VTPM
        for (int i = 0; i < pagesNeeded; i++) {
            currentlyRunning.pageTable[startPage + i] = new VirtualToPhysicalMapping();
        }
        return startPage * 1024;
    }

    //Check if it is a physcial page and then free that memory
    private boolean FreeMemory(int pointer, int size) {
        PCB currentlyRunning = scheduler.currentlyRunning;
        int startPage = pointer / 1024;
        int pagesNeeded = size / 1024;
        for(int i = 0; i < pagesNeeded; i++){ //change to VTPM
            VirtualToPhysicalMapping mapping = currentlyRunning.pageTable[startPage + i];
            if(mapping != null && mapping.physicalPage != -1){
                freePages[mapping.physicalPage] = false;
                currentlyRunning.pageTable[startPage + i] = null;
            }
        }
        return true;
    }

    //loop through pageTable for evry vr mapping to physcial clear it out on exit
    private void FreeAllMemory(PCB currentlyRunning) {
        for(int i = 0; i < currentlyRunning.pageTable.length; i++){
            VirtualToPhysicalMapping mapping = currentlyRunning.pageTable[i];
            if(mapping != null &&  mapping.physicalPage != -1){
                freePages[mapping.physicalPage] = false;
                currentlyRunning.pageTable[i] = null;
            }
        }
    }

}