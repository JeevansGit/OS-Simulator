public class Hardware {
    static byte [] memory = new byte [1024 * 1024];
    static int[][] TLB = new int [2][2];

    //Make the TLB initalized to -1 rather than 0
    static{
        for(int i = 0; i < TLB.length; i++){
            for(int j = 0; j < TLB[i].length; j++){
                TLB[i][j] = -1;
            }
        }
    }
    //Check location return byte if TLB dosnt have it then ask kernel for mapping and try agian
    public static byte Read(int address){
        int virtualPageNumber = address / 1024;
        int pageOffset = address % 1024;
        for(int i = 0; i < TLB.length; i++){
            if(TLB[i][0] == virtualPageNumber){
                int physicalAddress = TLB[i][1] * 1024 + pageOffset;
                return memory[physicalAddress];
            }
        }
        OS.GetMapping(virtualPageNumber);
        return Read(address);
    }

    //same as read but we store it as a byte value
    public static void Write(int address, byte value) {
        int virtualPageNumber = address / 1024;
        int pageOffset = address % 1024;
        for (int i = 0; i < TLB.length; i++) {
            if (TLB[i][0] == virtualPageNumber) {
                int physicalAddress = TLB[i][1] * 1024 + pageOffset;
                memory[physicalAddress] = value; return;
            }
        }
        OS.GetMapping(virtualPageNumber);
        Write(address, value); return;
    }
}