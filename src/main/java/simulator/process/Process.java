package simulator.process;

import simulator.kernel.OS;

import java.io.PrintStream;
import java.util.concurrent.Semaphore;

/** A simulated process owns a Java thread. The kernel hands it one permit at a time. */
public abstract class Process implements Runnable {
    private final Semaphore permits = new Semaphore(0);
    private volatile boolean quantumExpired;
    private volatile boolean terminated;
    private Thread thread;
    private OS os;
    private Runnable onReturn;
    private PrintStream errors;

    public final void launch(String name, OS os, Runnable onReturn, PrintStream errors) {
        if (thread != null) throw new IllegalStateException("Process already launched");
        this.os = os;
        this.onReturn = onReturn;
        this.errors = errors;
        thread = new Thread(this, name);
        thread.start();
    }

    public abstract void main();

    protected final OS os() {
        return os;
    }

    public final void requestStop() {
        quantumExpired = true;
    }

    public final void cooperate() {
        if (quantumExpired) {
            quantumExpired = false;
            os.switchProcess();
        }
    }

    public final boolean isCaller() {
        return Thread.currentThread() == thread && !terminated;
    }

    public final boolean isDone() {
        return thread != null && !thread.isAlive();
    }

    public final void resume() {
        permits.release();
    }

    public final void pause() {
        permits.acquireUninterruptibly();
        if (terminated) throw new Terminated();
    }

    public final void terminate() {
        terminated = true;
        resume();
    }

    // An exit interrupts the blocked system call even if user code catches Exception.
    private static final class Terminated extends Error {
        private static final long serialVersionUID = 1L;
    }

    @Override
    public final void run() {
        try {
            pause();
            main();
        } catch (Terminated exit) {
            // The kernel already released this process's resources.
        } catch (Exception e) {
            e.printStackTrace(errors);
        } finally {
            if (!terminated) onReturn.run();
        }
    }
}
