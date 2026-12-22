package simulator.memory;

/** A resident page can still own a disk slot after a page-in. */
final class VirtualToPhysicalMapping {
    // An eviction can belong to a different process than the fault.
    final int pid;
    final int number;
    int frame = -1;
    int swapSlot = -1;

    VirtualToPhysicalMapping(int pid, int number) {
        this.pid = pid;
        this.number = number;
    }
}
