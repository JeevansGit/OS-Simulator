import java.util.Random;

public class randomDevice implements Device {
    private Random[] randomArray = new Random[10];

    @Override
    //make a for loop to iterate through the whoel of random array and fill null spots with random
    public int Open(String s) {
        for(int i =0; i < randomArray.length; i++){
            if(randomArray[i] == null){
                if(s != null && !s.isEmpty()) {
                    //turn the s strign to int
                    try {
                        randomArray[i] = new Random(Integer.parseInt(s));
                        return i;
                    } catch (NumberFormatException e) {
                        randomArray[i] = new Random();
                        return i;
                    }
                }else{
                    randomArray[i] = new Random();
                    return i;
                }
            }
        }
        return -1;
    }

    @Override
    //made the safety checvks

    public void Close(int id) {
        //close the array pos by making it null
        if (id >= 0 && id < randomArray.length) {
            randomArray[id] = null;
        }
    }

    @Override
    public byte[] Read(int id, int size) {
        if (id >= 0 && id < randomArray.length && randomArray[id] != null) {
            byte[] byteArray = new byte[size];
            randomArray[id].nextBytes(byteArray);
            return byteArray;
        }
        return new byte[0];
    }

    @Override
    //same as read but just dont return just used to skip over
    public void Seek(int id, int to) {
        if (id >= 0 && id < randomArray.length && randomArray[id] != null) {
            byte[] byteArray = new byte[to];
            randomArray[id].nextBytes(byteArray);
        }
    }

    @Override
    public int Write(int id, byte[] data) {
        //leave it alone should only return 0
        return 0;
    }
}