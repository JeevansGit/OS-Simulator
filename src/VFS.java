import java.util.HashMap;

public class VFS implements Device{

    //Device array that contains random decixe and fake file system tht VFS can route to
    private HashMap<String, Device> deviceMap = new HashMap<>();
    private Device[] deviceSlots = new Device[10]; //stores the random devices being used
    private int[] arrayID = new int[10]; //stores the id of said device

    //constructor fo hash
    public VFS() {
        deviceMap.put("random", new randomDevice());
        deviceMap.put("file", new fakeFileSystem());
    }


    @Override
    //pass throughg device slots and if it is null occupy it fill it and map the first word to the hash
    //second word becomes the id
    public int Open(String s) {
        if (s == null || s.isEmpty()) return -1;
        for(int i=0;i< deviceSlots.length;i++){
            if(deviceSlots[i] == null ){
                String[] split =  s.split(" ", 2);
                Device device = deviceMap.get(split[0]);

                if (device == null) return -1;

                String param = (split.length > 1) ? split[1] : "";
                int devId = device.Open(param);

                if (devId == -1) return -1;

                arrayID[i] = devId;
                deviceSlots[i] = device;
                return i;
            }
        }
        return -1;
    }

    //close the array
    @Override
    public void Close(int id) {
        if (id >= 0 && id < deviceSlots.length && deviceSlots[id] != null) {
            deviceSlots[id].Close(arrayID[id]);
            deviceSlots[id] = null;
            arrayID[id]= -1;
        }
    }

    @Override
    //read and return bytes
    public byte[] Read(int id, int size) {
        if (id >= 0 && id < deviceSlots.length && deviceSlots[id] != null) {
            return deviceSlots[id].Read(arrayID[id],size);
        }
        return new byte[0];
    }

    @Override
    //skip
    public void Seek(int id, int to) {
        if (id >= 0 && id < deviceSlots.length && deviceSlots[id] != null) {
            deviceSlots[id].Seek(arrayID[id],to);
        }
    }

    @Override
    //used for fakeFile to write bytes
    public int Write(int id, byte[] data) {
        if (id >= 0 && id < deviceSlots.length && deviceSlots[id] != null) {
            return deviceSlots[id].Write(arrayID[id],data);
        }
        return 0;
    }
}