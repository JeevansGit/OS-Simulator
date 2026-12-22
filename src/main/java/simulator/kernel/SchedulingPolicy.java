package simulator.kernel;

/** AGING keeps weighted selection until a ready process has waited long enough. */
public enum SchedulingPolicy {
    WEIGHTED, AGING, ROUND_ROBIN;

    public static final int AGING_THRESHOLD = 12;
}
