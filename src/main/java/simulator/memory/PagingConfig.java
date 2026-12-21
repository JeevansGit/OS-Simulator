package simulator.memory;

import java.util.Objects;

public record PagingConfig(int frames, ReplacementPolicy policy, long seed) {
    public static final long DEFAULT_SEED = 404L;

    public PagingConfig {
        if (frames < 1 || frames > Hardware.FRAMES) {
            throw new IllegalArgumentException("Frames must be between 1 and " + Hardware.FRAMES);
        }
        Objects.requireNonNull(policy, "policy");
    }

    public static PagingConfig defaults() {
        return new PagingConfig(Hardware.FRAMES, ReplacementPolicy.FIFO, DEFAULT_SEED);
    }
}
