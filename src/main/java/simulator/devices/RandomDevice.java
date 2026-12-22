package simulator.devices;

import java.util.Random;

final class RandomDevice implements Device {
    private final Random[] streams = new Random[VFS.CAPACITY];

    @Override
    public int open(String seed) {
        for (int i = 0; i < streams.length; i++) {
            if (streams[i] == null) {
                try {
                    streams[i] = seed.isEmpty() ? new Random() : new Random(Integer.parseInt(seed));
                } catch (NumberFormatException invalidSeed) {
                    streams[i] = new Random();
                }
                return i;
            }
        }
        return -1;
    }

    @Override
    public void close(int id) {
        streams[id] = null;
    }

    @Override
    public byte[] read(int id, int size) {
        byte[] bytes = VFS.allocateReadBuffer(size);
        streams[id].nextBytes(bytes);
        return bytes;
    }

    @Override
    public void seek(int id, int position) {
        // The stream can only move forward. Discard the skipped bytes.
        if (position < 0) throw new IllegalArgumentException("Negative skip");
        while (position > 0) {
            int chunk = Math.min(position, 4096);
            read(id, chunk);
            position -= chunk;
        }
    }

    @Override
    public int write(int id, byte[] data) {
        return 0;
    }
}
