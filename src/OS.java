import java.util.ArrayList;
import java.util.List;

public class OS {
    private static Kernel ki; // The one and only one instance of the kernel.

    public static List<Object> parameters = new ArrayList<>();
    public static Object retVal;

    public enum CallType {SwitchProcess,SendMessage, Open, Close, Read, Seek, Write, GetMapping, CreateProcess, Sleep, GetPID, AllocateMemory, FreeMemory, GetPIDByName, WaitForMessage, Exit}
    public static CallType currentCall;

    private static void startTheKernel() {
        Process caller = Process.current.get();
        ki.start();

        if(caller != null && caller != ki){
            caller.stop();
        } else {
            while (retVal == null) {
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    public static void switchProcess() {
        parameters.clear();
        currentCall = CallType.SwitchProcess;
        retVal = null;
        startTheKernel();
    }

    public static void Startup(UserlandProcess init) {
        //created the new Kernel
        ki = new Kernel(new UserlandProcess[]{init});
        parameters.clear();
        currentCall = CallType.SwitchProcess;
        retVal = null;
        startTheKernel();
    }

    public enum PriorityType {realtime, interactive, background}

    public static int CreateProcess(UserlandProcess up, PriorityType priority) {
        parameters.clear();
        parameters.add(up);
        parameters.add(priority);
        currentCall = CallType.CreateProcess;//( set correct call type before starting kernel)
        retVal = null;
        startTheKernel();
        return (int) retVal;
    }

    public static int GetPID() {
        parameters.clear();
        currentCall = CallType.GetPID;
        retVal = null;
        startTheKernel();
        return (int) retVal;
    }

    public static void Exit() {
        parameters.clear();
        currentCall = CallType.Exit;
        retVal = null;
        startTheKernel();
    }

    public static void Sleep(int mills) {
        parameters.clear();
        parameters.add(mills);
        currentCall = CallType.Sleep;
        retVal = null;
        startTheKernel();
    }

    //Im assuming none of this should be touched yet

    // Devices
    //Call open start the kernel and return
    //same goes for almost all except void types

    public static int Open(String s) {
        parameters.clear();
        parameters.add(s);
        currentCall = CallType.Open;
        retVal = null;
        startTheKernel();
        return (int) retVal;
    }

    public static void Close(int id) {
        parameters.clear();
        parameters.add(id);
        currentCall = CallType.Close;
        retVal = null;
        startTheKernel();
    }

    public static byte[] Read(int id, int size) {
        parameters.clear();
        parameters.add(id);
        parameters.add(size);
        currentCall = CallType.Read;
        retVal = null;
        startTheKernel();
        return (byte[]) retVal;
    }

    public static void Seek(int id, int to) {
        parameters.clear();
        parameters.add(id);
        parameters.add(to);
        currentCall = CallType.Seek;
        retVal = null;
        startTheKernel();
    }

    public static int Write(int id, byte[] data) {
        parameters.clear();
        parameters.add(id);
        parameters.add(data);
        currentCall = CallType.Write;
        retVal = null;
        startTheKernel();
        return (int) retVal;
    }

    // Messages
    //added and chanched message funcs
    public static void SendMessage(KernelMessage km) {
        parameters.clear();
        parameters.add(km);
        currentCall = CallType.SendMessage;
        retVal = null;
        startTheKernel();
    }

    public static KernelMessage WaitForMessage() {
        while (true) {
            parameters.clear();
            currentCall = CallType.WaitForMessage;
            retVal = null;
            startTheKernel();

            if (retVal instanceof KernelMessage) {
                return (KernelMessage) retVal;
            }
        }
    }

    public static int GetPidByName(String name) {
        parameters.clear();
        parameters.add(name);
        currentCall = CallType.GetPIDByName;
        retVal = null;
        startTheKernel();
        return (int) retVal;

    }

    // Memory
    public static void GetMapping(int virtualPage) {
        parameters.clear();
        parameters.add(virtualPage);
        currentCall = CallType.GetMapping;
        retVal = null;
        startTheKernel();
    }

    public static int AllocateMemory(int size ) {
        parameters.clear();
        parameters.add(size);
        currentCall = CallType.AllocateMemory;
        retVal = null;
        startTheKernel();
        return (int) retVal;
    }

    public static boolean FreeMemory(int pointer, int size) {
        parameters.clear();
        parameters.add(pointer);
        parameters.add(size);
        currentCall = CallType.FreeMemory;
        retVal = null;
        startTheKernel();
        return (boolean) retVal;
    }
}