package simulator.demos;

import simulator.memory.Hardware;
import simulator.memory.PageTable;
import simulator.process.UserlandProcess;

/** Fill the entire virtual address space, then check every byte. */
final class Piggy extends UserlandProcess {
    @Override
    public void main() {
        int size = PageTable.PAGE_COUNT * Hardware.PAGE_SIZE;
        int address = os().allocateMemory(size);
        if (address < 0) throw new IllegalStateException("Piggy allocation failed");
        for (int i = 0; i < size; i++) {
            os().writeMemory(address + i, (byte) 21);
        }
        for (int i = 0; i < size; i++) {
            if (os().readMemory(address + i) != 21) {
                throw new IllegalStateException("Piggy FAILED at offset " + i);
            }
        }
        System.out.println("Piggy PASSED");
    }
}
