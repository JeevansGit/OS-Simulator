public class MemoryTestA extends UserlandProcess {
    @Override
    public void main() {
        int address = OS.AllocateMemory(1024);
        //loop for 10 i dont want to infinte loop for betetr readabillity
        for(int i = 0; i < 10; i++) {
            Hardware.Write(address, (byte) 100);
            byte result = Hardware.Read(address);
            System.out.println("A wrote: 100, A reads back: " + result);
            cooperate();
        }
        OS.Exit();
    }
}