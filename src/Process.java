import java.util.concurrent.Semaphore;

public abstract class Process implements Runnable {
    private final Semaphore semaphore = new Semaphore(0);
    private Thread thread;
    private volatile boolean quantumExpired;
    private boolean terminated;
    static final ThreadLocal<Process> current = new ThreadLocal<>();

    // Only the kernel ends a process. Unwind its blocked call without returning
    // to user code, even if that code handles ordinary exceptions.
    private static final class Terminated extends Error {
        private static final long serialVersionUID = 1L;
    }

    public void requestStop() {
        quantumExpired = true;
    }

    public abstract void main();

    public boolean isStopped() {
        return semaphore.availablePermits() == 0;
    }

    public synchronized boolean isDone() {
        return thread != null && !thread.isAlive();
    }

    public synchronized void start() {
        if (thread == null) {
            thread = new Thread(this);
            thread.start();
        }
        semaphore.release();
    }

    public void stop() {
        // An interrupt must never let two processes run at the same time.
        semaphore.acquireUninterruptibly();
        checkRunning();
    }

    void terminate() {
        terminated = true;
        semaphore.release();
    }

    void checkRunning() {
        if (terminated) {
            throw new Terminated();
        }
    }

    @Override
    public void run() {
        current.set(this);
        try {
            stop();
            main();
        } catch (Terminated exit) {
            // The kernel already released this process's resources.
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            // Returning from main or crashing must also give the CPU back.
            if (this instanceof UserlandProcess && !terminated) {
                OS.processFinished();
            }
            current.remove();
        }
    }

    public void cooperate() {
        if (quantumExpired) {
            quantumExpired = false;
            OS.switchProcess();
        }
    }
}
