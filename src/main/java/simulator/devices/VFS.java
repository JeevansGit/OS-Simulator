package simulator.devices;

import java.util.Map;

/** Maps each open handle to a driver and that driver's local handle. */
public final class VFS implements Device, AutoCloseable {
    public static final int CAPACITY = 10;

    private record Handle(Device device, int id) {}

    private final Map<String, Device> drivers = Map.of(
            "file", new FakeFileSystem(),
            "random", new RandomDevice());
    private final Handle[] handles = new Handle[CAPACITY];

    @Override
    public int open(String spec) {
        if (spec == null || spec.isBlank()) return -1;
        String[] parts = spec.split(" ", 2);
        Device driver = drivers.get(parts[0]);
        if (driver == null) return -1;

        for (int i = 0; i < handles.length; i++) {
            if (handles[i] == null) {
                int id = driver.open(parts.length == 2 ? parts[1] : "");
                if (id < 0) return -1;
                handles[i] = new Handle(driver, id);
                return i;
            }
        }
        return -1;
    }

    private Handle lookup(int id) {
        return id >= 0 && id < handles.length ? handles[id] : null;
    }

    @Override
    public void close(int id) {
        Handle handle = lookup(id);
        if (handle != null) {
            handle.device.close(handle.id);
            handles[id] = null;
        }
    }

    @Override
    public byte[] read(int id, int size) {
        Handle handle = lookup(id);
        return handle == null ? new byte[0] : handle.device.read(handle.id, size);
    }

    @Override
    public void seek(int id, int position) {
        Handle handle = lookup(id);
        if (handle != null) handle.device.seek(handle.id, position);
    }

    @Override
    public int write(int id, byte[] data) {
        Handle handle = lookup(id);
        return handle == null ? 0 : handle.device.write(handle.id, data);
    }

    @Override
    public void close() {
        for (int i = 0; i < handles.length; i++) close(i);
    }
}
