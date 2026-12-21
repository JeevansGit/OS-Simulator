package simulator.demos;

import simulator.memory.Hardware;
import simulator.process.UserlandProcess;

final class MemoryDemoA extends UserlandProcess {
    @Override
    public void main() {
        int address = os().allocateMemory(Hardware.PAGE_SIZE);
        for (int i = 0; i < 10; i++) {
            os().writeMemory(address, (byte) 100);
            System.out.println("A wrote: 100, A reads back: " + os().readMemory(address));
            cooperate();
        }
    }
}
