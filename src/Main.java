public class Main {
    public static void main(String[] args) {

        //
        //All the other test cases pass and work including piggy i just commented them out to get rid of clutter feel free to uncomment it out and test them.
        //Same thing I did for paging
        OS.Startup(new IdleProcess());
        for (int i = 0; i < 20; i++) {
            OS.CreateProcess(new PIGGY(), OS.PriorityType.background);
        }

        //PAGING
        //Tests for Paging I just left all my othr test cases as empty I tested them and they all work just left it this way
        //for reeadabllity
//        OS.Startup(new IdleProcess());
//        OS.CreateProcess(new MemoryTestA(), OS.PriorityType.realtime);
//        OS.CreateProcess(new MemoryTestB(), OS.PriorityType.realtime);

        //MESSAGES
        //test for ping pong Messages
        //made a idle background process
//        OS.Startup(new IdleProcess());
//        OS.CreateProcess(new Ping(), OS.PriorityType.realtime);
//        OS.CreateProcess(new Pong(), OS.PriorityType.realtime);

        //DEVICES
        //basc test case to see if it would read
        //works and closes and file takes id at 0 after close
//        int seedID = OS.Open("random 104105");
//        System.out.println("Opened random device at id: " + seedID);
//        byte[] data = OS.Read(seedID, 69); //byte data
//        System.out.println("Read " + data.length + " random bytes: " + java.util.Arrays.toString(data));
//        OS.Close(seedID);
//        int fileId = OS.Open("file hello.txt");
//        System.out.println("Opened file device at id: " + fileId);
//        byte[] writeData = {72, 101, 108, 108, 111, 32, 87, 111, 114, 108, 100};
//        OS.Write(fileId, writeData);
//        System.out.println("Wrote hello world to file");
//        OS.Seek(fileId, 0);
//        byte[] readData = OS.Read(fileId, 11);
//        System.out.println("Read back: " + new String(readData));
//        OS.Close(fileId);
//        System.out.println("Closed file device");

               //PRIORITY SCHUDLER
              //test cases with a hog an idle and interactive
//             OS.CreateProcess(new HelloWorld(), OS.PriorityType.realtime);
//            OS.CreateProcess(new GoodbyeWolrd(), OS.PriorityType.interactive);
//            OS.CreateProcess(new IdleProcess(), OS.PriorityType.background);

    }
}