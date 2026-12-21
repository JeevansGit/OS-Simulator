import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class OS {
    private static Kernel ki;

    public static final List<Object> parameters = new ArrayList<>();
    public static Object retVal;

    public enum CallType {
        SwitchProcess, SendMessage, Open, Close, Read, Seek, Write, GetMapping,
        CreateProcess, Sleep, GetPID, AllocateMemory, FreeMemory, GetPIDByName,
        WaitForMessage, Exit
    }
    public static CallType currentCall;
    public enum PriorityType {realtime, interactive, background}

    public static synchronized void Startup(UserlandProcess init) {
        if (ki != null) {
            throw new IllegalStateException("The OS is already running");
        }
        ki = new Kernel(new UserlandProcess[]{init});
        currentCall = CallType.SwitchProcess;
        ki.start();
    }

    static Process currentUser() {
        Process caller = Process.current.get();
        if (!(caller instanceof UserlandProcess)) {
            throw new IllegalStateException("A running user process is required");
        }
        caller.checkRunning();
        return caller;
    }

    // Check the caller before writing to the shared system call fields.
    private static Process submit(CallType type, Object... args) {
        Process caller = currentUser();
        parameters.clear();
        Collections.addAll(parameters, args);
        currentCall = type;
        retVal = null;
        ki.start();
        return caller;
    }

    private static Object call(CallType type, Object... args) {
        Process caller = submit(type, args);
        caller.stop();
        return retVal;
    }

    // A process leaving run() has no more instructions to resume.
    static void processFinished() {
        submit(CallType.Exit);
    }

    public static void switchProcess() {
        call(CallType.SwitchProcess);
    }

    public static int CreateProcess(UserlandProcess up, PriorityType priority) {
        return (int) call(CallType.CreateProcess, up, priority);
    }

    public static int GetPID() {
        return (int) call(CallType.GetPID);
    }

    public static void Exit() {
        call(CallType.Exit);
    }

    public static void Sleep(int mills) {
        call(CallType.Sleep, mills);
    }

    // Devices
    public static int Open(String s) {
        return (int) call(CallType.Open, s);
    }

    public static void Close(int id) {
        call(CallType.Close, id);
    }

    public static byte[] Read(int id, int size) {
        return (byte[]) call(CallType.Read, id, size);
    }

    public static void Seek(int id, int to) {
        call(CallType.Seek, id, to);
    }

    public static int Write(int id, byte[] data) {
        return (int) call(CallType.Write, id, data);
    }

    // Messages
    public static void SendMessage(KernelMessage km) {
        call(CallType.SendMessage, km);
    }

    public static KernelMessage WaitForMessage() {
        while (true) {
            Object result = call(CallType.WaitForMessage);
            if (result instanceof KernelMessage) {
                return (KernelMessage) result;
            }
        }
    }

    public static int GetPidByName(String name) {
        return (int) call(CallType.GetPIDByName, name);
    }

    // Memory
    public static void GetMapping(int virtualPage) {
        call(CallType.GetMapping, virtualPage);
    }

    public static int AllocateMemory(int size) {
        return (int) call(CallType.AllocateMemory, size);
    }

    public static boolean FreeMemory(int pointer, int size) {
        return (boolean) call(CallType.FreeMemory, pointer, size);
    }
}
