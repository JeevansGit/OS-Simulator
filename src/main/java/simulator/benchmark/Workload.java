package simulator.benchmark;

import java.util.Random;

/** A reference touches the first byte of a page. Reuse each trace for all policies. */
enum Workload {
    SEQUENTIAL, RANDOM, LOCALITY;

    static final int PAGES = 64;
    static final int HOT_PAGES = 8;

    record Access(int page, boolean write, byte value) {}

    Access[] trace(int count, long seed) {
        Random addresses = new Random(seed ^ 0x50414745L);
        Random operations = new Random(seed ^ 0x494FL);
        Access[] trace = new Access[count];
        for (int i = 0; i < count; i++) {
            int page = switch (this) {
                case SEQUENTIAL -> i % PAGES;
                case RANDOM -> addresses.nextInt(PAGES);
                case LOCALITY -> addresses.nextInt(10) < 9
                        ? addresses.nextInt(HOT_PAGES)
                        : HOT_PAGES + addresses.nextInt(PAGES - HOT_PAGES);
            };
            boolean write = operations.nextInt(5) == 0;
            byte value = write ? (byte) (1 + operations.nextInt(255)) : 0;
            trace[i] = new Access(page, write, value);
        }
        return trace;
    }
}
