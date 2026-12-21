package simulator.messaging;

public record KernelMessage(int senderPid, int targetPid, int what, byte[] data) {
    public KernelMessage(int targetPid, int what, byte[] data) {
        this(0, targetPid, what, data);
    }

    // The kernel supplies the real sender and snapshots the payload on send.
    public KernelMessage from(int pid) {
        return new KernelMessage(pid, targetPid, what, data.clone());
    }

    @Override
    public String toString() {
        return "from: " + senderPid + " to: " + targetPid + " what: " + what;
    }
}
