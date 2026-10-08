public class MemoryTestB extends UserlandProcess {
    @Override
    public void main() {
        int address = OS.AllocateMemory(1024);
        //loop for 10 i dont want to infinte loop for betetr readabillity
        for(int i = 0; i < 10; i++) {
            Hardware.Write(address, (byte) 69);
            byte result = Hardware.Read(address);
            System.out.println("B wrote: 69, B reads back: " + result);
            OS.Sleep(100); //i found this to be the best sleep time
            cooperate();
        }
        OS.Exit();
    }
}