package simulator.demos;

import simulator.kernel.OS;
import simulator.kernel.Priority;
import simulator.memory.PageTable;
import simulator.process.UserlandProcess;

import static simulator.memory.Hardware.PAGE_SIZE;

/** Keep 1,000 pages live while a final process touches 100 more. */
final class PagingDemo {
    private static final int WORKERS = 10;
    private static final int PAGES = PageTable.PAGE_COUNT;
    private static final int BYTES = PAGES * PAGE_SIZE;

    private PagingDemo() {}

    static void run(OS os) {
        Worker[] workers = new Worker[WORKERS];
        for (int id = 0; id < WORKERS; id++) {
            workers[id] = new Worker(id);
            os.createProcess(workers[id], Priority.BACKGROUND);
        }
        // One FIFO round lets every worker fill its pages and yield.
        os.switchProcess();
        int base = fill(os, WORKERS);
        if (!os.freeMemory(base, BYTES)) throw new IllegalStateException("Free failed");

        // All swapped pages now fit in RAM. Each worker verifies its data and exits.
        os.switchProcess();
        for (Worker worker : workers) {
            if (!worker.verified) throw new IllegalStateException("Incomplete paging run");
        }
    }

    private static int fill(OS os, int id) {
        int base = os.allocateMemory(BYTES);
        if (base < 0) throw new IllegalStateException("Allocation failed");
        for (int page = 0; page < PAGES; page++) {
            int address = base + page * PAGE_SIZE;
            byte value = (byte) (id * 13 + page);
            os.writeMemory(address, value);
            check(os, address, value);
        }
        return base;
    }

    private static void check(OS os, int address, byte expected) {
        if (os.readMemory(address) != expected) {
            throw new IllegalStateException("Unexpected byte at virtual address " + address);
        }
    }

    private static final class Worker extends UserlandProcess {
        private final int id;
        private boolean verified;

        Worker(int id) {
            this.id = id;
        }

        @Override
        public void main() {
            int base = fill(os(), id);
            os().switchProcess();
            for (int page = 0; page < PAGES; page++) {
                check(os(), base + page * PAGE_SIZE, (byte) (id * 13 + page));
            }
            verified = true;
        }
    }
}
