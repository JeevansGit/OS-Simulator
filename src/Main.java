public class Main {
    public static void main(String[] args) {
        OS.Startup(new Init());
    }

    // Run the demos from a scheduled process so the host thread never competes
    // with user processes for the kernel's system call parameters.
    private static class Init extends UserlandProcess {
        @Override
        public void main() {
            OS.CreateProcess(new IdleProcess(), OS.PriorityType.background);
            for (int i = 0; i < 20; i++) {
                OS.CreateProcess(new PIGGY(), OS.PriorityType.background);
            }

            // Other demos can be enabled here.
            // OS.CreateProcess(new MemoryTestA(), OS.PriorityType.realtime);
            // OS.CreateProcess(new MemoryTestB(), OS.PriorityType.realtime);

            // OS.CreateProcess(new Ping(), OS.PriorityType.realtime);
            // OS.CreateProcess(new Pong(), OS.PriorityType.realtime);

            // OS.CreateProcess(new HelloWorld(), OS.PriorityType.realtime);
            // OS.CreateProcess(new GoodbyeWolrd(), OS.PriorityType.interactive);

            // int seedID = OS.Open("random 104105");
            // System.out.println(java.util.Arrays.toString(OS.Read(seedID, 69)));
            // OS.Close(seedID);
            // int fileId = OS.Open("file hello.txt");
            // OS.Write(fileId, "Hello World".getBytes());
            // OS.Seek(fileId, 0);
            // System.out.println(new String(OS.Read(fileId, 11)));
            // OS.Close(fileId);
        }
    }
}
