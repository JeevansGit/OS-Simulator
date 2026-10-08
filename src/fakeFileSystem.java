import java.io.RandomAccessFile;
import java.util.Arrays;

public class fakeFileSystem implements Device{
    private RandomAccessFile[] rafArray = new RandomAccessFile[10];

    @Override
    public int Open(String s) {
        //If s is null or empty throw an eception
        if(s == null || s.isEmpty()){
            throw new IllegalArgumentException("s is null or empty");
        }
        //go through the loop it makes u auto do a try
        for(int i = 0; i < rafArray.length; i++){
            if(rafArray[i] == null){
                try{
                    rafArray[i] = new RandomAccessFile(s,"rw");
                    return i;

                } catch(Exception e){
                    return -1;
                }
            }
        }
        return -1;
    }

    @Override
    public void Close(int id) {
        if (id >= 0 && id < rafArray.length && rafArray[id] != null) {
            try {
                rafArray[id].close();
            } catch (Exception e) {
            }
            rafArray[id] = null;
        }
    }

    @Override
    public byte[] Read(int id, int size) {
        if (id < 0 || id >= rafArray.length || rafArray[id] == null) {
            return new byte[0];
        }
        byte [] ret = new byte[size];
        try{
            int bytesRead = rafArray[id].read(ret);
            if (bytesRead == -1) return new byte[0];
            if (bytesRead < size) return Arrays.copyOf(ret, bytesRead);
            return ret;
        }catch(Exception e){
        }
        return new byte[0];
    }

    @Override
    public void Seek(int id, int to) {
        if (id >= 0 && id < rafArray.length && rafArray[id] != null) {
            try {
                rafArray[id].seek(to);
            } catch (Exception e) {
            }
        }
    }

    @Override
    public int Write(int id, byte[] data) {
        if (id < 0 || id >= rafArray.length || rafArray[id] == null) {
            return 0;
        }
        try{
            rafArray[id].write(data);
            return data.length;
        }catch(Exception e){
        }
        return 0;
    }
}