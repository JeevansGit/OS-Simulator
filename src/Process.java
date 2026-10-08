import java.util.concurrent.Semaphore;
//imported semaphore
public abstract class Process implements Runnable{
    private  Semaphore semaphore = new Semaphore(0);
    private  Thread thread;
    private boolean quantumExpired = false;
    static final ThreadLocal<Process> current = new ThreadLocal<>();

    public Process() {
        this.semaphore = new Semaphore(0);
        this.quantumExpired = false;
        this.thread = new Thread(this);
        this.thread.start();
    }


    /*

    void requestStop() – sets the boolean indicating that this process’ quantum has expired  /did it
abstract void main() – will represent the main of our “program” /did it
boolean isStopped() – indicates if the semaphore is 0  /did it
boolean isDone() – true when the Java thread is not alive    /did it
void start() – releases (increments) the semaphore, allowing this thread to run  /did it
void stop() – acquires (decrements) the semaphore, stopping this thread from running  /did it
void run() – acquire the semaphore, then call main      /did it
void cooperate() – if the boolean is true, set the boolean to false and call OS.switchProcess()     /did it

     */
    public void requestStop() {
        // implement here
        quantumExpired = true;
    }

    public abstract void main(); // this is the class your subclasses will implement

    public boolean isStopped() {
        // implement here
        if (semaphore.availablePermits() == 0) {
            return true;
        } else {
            return false; // obviously wrong
        }
    }

    public boolean isDone() {
        return !thread.isAlive();
    }

    public void start() {
        // implement here
        semaphore.release();
    }

    public void stop() {
        // implement here
        try {
            semaphore.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public void run() {
        // implement here
        current.set(this);
        try {
            semaphore.acquire();
            this.main();
        } catch (Exception e) {}
        finally {
            current.remove();
        }
    }

    public void cooperate() {
        // implement here
        if(quantumExpired) {
            quantumExpired = false;
            OS.switchProcess();

        }
    }
}