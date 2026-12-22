package simulator.kernel;

import simulator.devices.VFS;
import simulator.memory.PageTable;
import simulator.messaging.KernelMessage;
import simulator.process.UserlandProcess;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Queue;

/** State owned by one process, including its local device descriptors. */
final class PCB {
    final int pid;
    final String name;
    final UserlandProcess program;
    final PageTable pages;
    final Queue<KernelMessage> messages = new ArrayDeque<>();
    final int[] devices = new int[VFS.CAPACITY];
    Priority priority;
    long readySince;
    long enqueueOrder;
    private int timeouts;

    PCB(int pid, UserlandProcess program, Priority priority) {
        this.pid = pid;
        this.pages = new PageTable(pid);
        this.name = program.getClass().getSimpleName();
        this.program = program;
        this.priority = priority;
        Arrays.fill(devices, -1);
    }

    void expireQuantum() {
        program.requestStop();
        if (++timeouts == 5) {
            priority = priority == Priority.REALTIME ? Priority.INTERACTIVE : Priority.BACKGROUND;
            timeouts = 0;
        }
    }

    int deviceId(int id) {
        if (id < 0 || id >= devices.length || devices[id] == -1) {
            throw new IllegalArgumentException("Invalid or closed device ID " + id);
        }
        return devices[id];
    }
}
