package simulator.devices;

public interface Device {
    int open(String parameter);
    void close(int id);
    byte[] read(int id, int size);
    void seek(int id, int position);
    int write(int id, byte[] data);
}
