import java.util.Arrays;
import java.util.BitSet;
import java.util.Random;

public class Kernel extends Process {
    private static final int PAGE_SIZE = Hardware.PAGE_SIZE;
    private final Scheduler scheduler;
    private final VFS vfs = new VFS();
    private final Random rand = new Random();
    static boolean[] freePages = new boolean[Hardware.memory.length / PAGE_SIZE];
    private final int swapFileId;
    private final BitSet usedSwapPages = new BitSet();

    public Kernel(UserlandProcess[] startup) {
        PCB[] processes = new PCB[startup.length];
        for (int i = 0; i < startup.length; i++) {
            String name = startup[i].getClass().getSimpleName();
            processes[i] = new PCB(startup[i], OS.PriorityType.background, name);
        }
        scheduler = new Scheduler(processes);
        swapFileId = vfs.Open("file swapfile");
    }

    @Override
    public void main() {
        while (true) {
            handleCall();
            scheduler.startNextProcess();
            stop();
        }
    }

    private void handleCall() {
        PCB caller = scheduler.currentlyRunning;
        try {
            switch (OS.currentCall) {
                case SwitchProcess  -> scheduler.switchProcess();
                case Exit           -> Exit();
                case Sleep          -> scheduler.Sleep(intArg(0));
                case Close          -> Close(intArg(0));
                case Seek           -> Seek(intArg(0), intArg(1));
                case SendMessage    -> SendMessage((KernelMessage) OS.parameters.get(0));
                case GetPID         -> OS.retVal = caller.pid;
                case GetPIDByName   -> OS.retVal = scheduler.GetPidByName(strArg(0));
                case CreateProcess  -> OS.retVal = scheduler.CreateProcess(
                        (UserlandProcess) OS.parameters.get(0), (OS.PriorityType) OS.parameters.get(1));
                case Open           -> OS.retVal = Open(strArg(0));
                case Read           -> OS.retVal = Read(intArg(0), intArg(1));
                case Write          -> OS.retVal = Write(intArg(0), (byte[]) OS.parameters.get(1));
                case WaitForMessage -> OS.retVal = WaitForMessage();
                case AllocateMemory -> OS.retVal = AllocateMemory(intArg(0));
                case FreeMemory     -> OS.retVal = FreeMemory(intArg(0), intArg(1));
                case GetMapping     -> GetMapping(intArg(0));
            }
        } catch (RuntimeException fault) {
            // Never charge a failed call to a newly selected process.
            if (caller == null || caller != scheduler.currentlyRunning) {
                throw fault;
            }
            System.err.println("Terminating PID " + caller.pid + " (" + caller.getName()
                    + ") during " + OS.currentCall);
            fault.printStackTrace();
            Exit();
        }

        if (caller != scheduler.currentlyRunning) {
            Hardware.flushTLB();
        }
    }

    private int intArg(int i)    { return (int) OS.parameters.get(i); }
    private String strArg(int i) { return (String) OS.parameters.get(i); }

    private void Exit() {
        PCB process = scheduler.currentlyRunning;
        for (int i = 0; i < process.deviceIDArray.length; i++) {
            if (process.deviceIDArray[i] != -1) {
                Close(i);
            }
        }
        FreeAllMemory(process);
        scheduler.Exit();
        process.terminate();
    }

    private int Open(String s) {
        int[] devices = scheduler.currentlyRunning.deviceIDArray;
        for (int i = 0; i < devices.length; i++) {
            if (devices[i] == -1) {
                int vfsID = vfs.Open(s);
                if (vfsID == -1) return -1;
                devices[i] = vfsID;
                return i;
            }
        }
        return -1;
    }

    private int deviceId(int id) {
        int[] devices = scheduler.currentlyRunning.deviceIDArray;
        if (id < 0 || id >= devices.length || devices[id] == -1) {
            throw new IllegalArgumentException("Invalid or closed device ID " + id);
        }
        return devices[id];
    }

    private void Close(int id) {
        vfs.Close(deviceId(id));
        scheduler.currentlyRunning.deviceIDArray[id] = -1;
    }

    private byte[] Read(int id, int size) {
        return vfs.Read(deviceId(id), size);
    }

    private void Seek(int id, int to) {
        vfs.Seek(deviceId(id), to);
    }

    private int Write(int id, byte[] data) {
        return vfs.Write(deviceId(id), data);
    }

    private void SendMessage(KernelMessage km) {
        KernelMessage copy = new KernelMessage(km);
        copy.senderPID = scheduler.currentlyRunning.pid;
        PCB target = scheduler.getPcbByPid(copy.targetPID);
        if (target != null) {
            target.addMessage(copy);
            scheduler.wakeUp(copy.targetPID);
        }
    }

    private KernelMessage WaitForMessage() {
        KernelMessage km = scheduler.currentlyRunning.getMessage();
        if (km == null) {
            // Blocking already selects the next process.
            scheduler.waitForMessage();
        }
        return km;
    }

    private void GetMapping(int virtualPage) {
        VirtualToPhysicalMapping[] table = scheduler.currentlyRunning.pageTable;
        if (virtualPage < 0 || virtualPage >= table.length) {
            throw new IllegalArgumentException("Invalid virtual page " + virtualPage);
        }
        VirtualToPhysicalMapping mapping = table[virtualPage];
        if (mapping == null) {
            throw new IllegalArgumentException("Unallocated virtual page " + virtualPage);
        }

        if (mapping.physicalPage == -1) {
            int frame = -1;
            for (int i = 0; i < freePages.length; i++) {
                if (!freePages[i]) {
                    frame = i;
                    freePages[i] = true;
                    break;
                }
            }
            if (frame == -1) {
                frame = swapOut();
            }
            if (frame == -1) {
                throw new IllegalStateException("No physical page available");
            }

            // Record ownership before reading so a failed page-in can be cleaned up.
            mapping.physicalPage = frame;
            int offset = frame * PAGE_SIZE;
            if (mapping.onDiskPage != -1) {
                vfs.Seek(swapFileId, mapping.onDiskPage * PAGE_SIZE);
                byte[] data = vfs.Read(swapFileId, PAGE_SIZE);
                if (data.length != PAGE_SIZE) {
                    throw new IllegalStateException("Incomplete swap read");
                }
                System.arraycopy(data, 0, Hardware.memory, offset, PAGE_SIZE);
            } else {
                Arrays.fill(Hardware.memory, offset, offset + PAGE_SIZE, (byte) 0);
            }
        }

        int[] entry = Hardware.TLB[rand.nextInt(Hardware.TLB.length)];
        entry[0] = virtualPage;
        entry[1] = mapping.physicalPage;
    }

    private int swapOut() {
        PCB victim = scheduler.getRandomProcess();
        if (victim == null) return -1;

        for (VirtualToPhysicalMapping mapping : victim.pageTable) {
            if (mapping == null || mapping.physicalPage == -1) continue;

            int slot = mapping.onDiskPage;
            if (slot == -1) {
                slot = usedSwapPages.nextClearBit(0);
            }
            int frame = mapping.physicalPage;
            int offset = frame * PAGE_SIZE;
            byte[] data = Arrays.copyOfRange(Hardware.memory, offset, offset + PAGE_SIZE);
            vfs.Seek(swapFileId, slot * PAGE_SIZE);
            if (vfs.Write(swapFileId, data) != PAGE_SIZE) {
                throw new IllegalStateException("Incomplete swap write");
            }
            usedSwapPages.set(slot);
            mapping.onDiskPage = slot;
            mapping.physicalPage = -1;
            return frame;
        }
        return -1;
    }

    // Round positive byte counts up without overflowing for Integer.MAX_VALUE.
    private int pageCount(int size) {
        return 1 + (size - 1) / PAGE_SIZE;
    }

    private int AllocateMemory(int size) {
        if (size <= 0) return -1;
        VirtualToPhysicalMapping[] table = scheduler.currentlyRunning.pageTable;
        int pagesNeeded = pageCount(size);
        int count = 0;
        for (int i = 0; i < table.length; i++) {
            count = table[i] == null ? count + 1 : 0;
            if (count == pagesNeeded) {
                int start = i + 1 - count;
                for (int page = start; page <= i; page++) {
                    table[page] = new VirtualToPhysicalMapping();
                }
                return start * PAGE_SIZE;
            }
        }
        return -1;
    }

    private boolean FreeMemory(int pointer, int size) {
        if (pointer < 0 || pointer % PAGE_SIZE != 0 || size <= 0) return false;
        VirtualToPhysicalMapping[] table = scheduler.currentlyRunning.pageTable;
        int start = pointer / PAGE_SIZE;
        int pagesNeeded = pageCount(size);
        if (pagesNeeded > table.length - start) return false;

        // Reject the whole request before changing any page in an invalid range.
        for (int i = start; i < start + pagesNeeded; i++) {
            if (table[i] == null) return false;
        }
        for (int i = start; i < start + pagesNeeded; i++) {
            releasePage(table, i);
        }
        Hardware.flushTLB();
        return true;
    }

    private void FreeAllMemory(PCB process) {
        for (int i = 0; i < process.pageTable.length; i++) {
            if (process.pageTable[i] != null) {
                releasePage(process.pageTable, i);
            }
        }
    }

    private void releasePage(VirtualToPhysicalMapping[] table, int page) {
        VirtualToPhysicalMapping mapping = table[page];
        if (mapping.physicalPage != -1) {
            freePages[mapping.physicalPage] = false;
        }
        // A resident page may still own a backing slot after being paged in.
        if (mapping.onDiskPage != -1) {
            usedSwapPages.clear(mapping.onDiskPage);
        }
        table[page] = null;
    }
}
