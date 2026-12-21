package simulator.memory;

/** A resident page can still own a disk slot after a page-in. */
final class VirtualToPhysicalMapping {
    int frame = -1;
    int swapSlot = -1;
}
