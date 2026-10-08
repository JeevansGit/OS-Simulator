public class KernelMessage {

    int senderPID;
    int targetPID;
    int what;
    byte[] data;

    //standard constructor
    public KernelMessage( int targetPID, int what, byte[] data) {
        this.targetPID = targetPID;
        this.what = what;
        this.data = data;
    }

    //copy constructor
    public KernelMessage (KernelMessage copy) {
        //copy everything over into this
        this.senderPID = copy.senderPID;
        this.targetPID = copy.targetPID;
        this.what = copy.what;
        this.data = new byte[copy.data.length];
        //use copy array to copy all the components
        System.arraycopy(copy.data, 0, this.data, 0, copy.data.length);
    }
    @Override
    public String toString() {
        return "from: " + senderPID + " to: " + targetPID + " what: " + what;
    }

}
