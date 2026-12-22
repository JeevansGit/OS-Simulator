package simulator.devices;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.util.Arrays;

/** File driver backed by the host file system. */
final class FakeFileSystem implements Device {
    private final RandomAccessFile[] files = new RandomAccessFile[VFS.CAPACITY];

    @Override
    public int open(String path) {
        if (path.isEmpty()) return -1;
        for (int i = 0; i < files.length; i++) {
            if (files[i] == null) {
                try {
                    files[i] = new RandomAccessFile(path, "rw");
                    return i;
                } catch (IOException e) {
                    return -1;
                }
            }
        }
        return -1;
    }

    @Override
    public void close(int id) {
        try {
            files[id].close();
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            files[id] = null;
        }
    }

    @Override
    public byte[] read(int id, int size) {
        try {
            byte[] buffer = VFS.allocateReadBuffer(size);
            int count = files[id].read(buffer);
            return count == size ? buffer : Arrays.copyOf(buffer, Math.max(0, count));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void seek(int id, int position) {
        try {
            files[id].seek(position);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public int write(int id, byte[] data) {
        try {
            files[id].write(data);
            return data.length;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
