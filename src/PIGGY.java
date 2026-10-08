public class PIGGY extends UserlandProcess {
    @Override
    public void main() {
        int address = OS.AllocateMemory(100 * 1024); //made a process that used 100 * 1024 bytes

        //read bytes if it works data should survie being on the disk and then loaded back
        for (int i = 0; i < 100 * 1024; i++) {
            Hardware.Write(address + i, (byte) 21);
        }
        for (int i = 0; i < 100 * 1024; i++) {
            byte result = Hardware.Read(address + i);
            if (result != 21) {
                System.out.println("Piggy FAILED at offset " + i);
                OS.Exit();
            }
        }
        System.out.println("Piggy PASSED");
        OS.Exit();
    }
}
