package simulator.demos;

import simulator.memory.Hardware;
import simulator.process.UserlandProcess;

final class MemoryDemoB extends UserlandProcess {
    @Override
    public void main() {
        int address = os().allocateMemory(Hardware.PAGE_SIZE);
        for (int i = 0; i < 10; i++) {
            os().writeMemory(address, (byte) 69);
            System.out.println("B wrote: 69, B reads back: " + os().readMemory(address));
            os().sleep(100);
            cooperate();
        }
    }
}
