import java.util.Arrays;

public class Hardware {
    static final int PAGE_SIZE = 1024;
    static byte[] memory = new byte[1024 * PAGE_SIZE];
    static int[][] TLB = new int[2][2];

    static {
        flushTLB();
    }

    static void flushTLB() {
        for (int[] entry : TLB) {
            Arrays.fill(entry, -1);
        }
    }

    private static int physicalAddress(int address) {
        // A terminated process unwinding a finally block cannot use another
        // process's cached translation.
        OS.currentUser();
        // Floor division keeps even -1 on a negative page. An empty TLB entry
        // also has a page number of -1, so require a valid frame for a hit.
        int page = Math.floorDiv(address, PAGE_SIZE);
        while (true) {
            for (int[] entry : TLB) {
                if (entry[0] == page && entry[1] >= 0) {
                    return entry[1] * PAGE_SIZE + address % PAGE_SIZE;
                }
            }
            // The kernel either installs the translation or ends the process.
            OS.GetMapping(page);
        }
    }

    public static byte Read(int address) {
        return memory[physicalAddress(address)];
    }

    public static void Write(int address, byte value) {
        memory[physicalAddress(address)] = value;
    }
}
