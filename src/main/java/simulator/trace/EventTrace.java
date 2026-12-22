package simulator.trace;

import java.io.PrintStream;

/** A boot-local event sequence. Only the thread holding the simulator permit emits events. */
public final class EventTrace {
    public static final EventTrace OFF = new EventTrace(null);

    private final PrintStream output;
    private long sequence;

    public EventTrace(PrintStream output) {
        this.output = output;
    }

    public void syscall(int pid, String name) {
        if (output != null) output.println(++sequence + " SYSCALL pid=" + pid + " name=" + name);
    }

    public void dispatch(int previous, int pid) {
        if (output == null) return;
        if (previous == -1) output.println(++sequence + " START pid=" + pid);
        else output.println(++sequence + " SWITCH from=" + previous + " to=" + pid);
    }

    public void page(String event, int pid, int page, int frame, int slot) {
        if (output == null) return;
        output.println(++sequence + " " + event + " pid=" + pid + " page=" + page
                + " frame=" + frame + (slot >= 0 ? " slot=" + slot : ""));
    }

    public void exit(int pid) {
        if (output != null) output.println(++sequence + " EXIT pid=" + pid);
    }
}
