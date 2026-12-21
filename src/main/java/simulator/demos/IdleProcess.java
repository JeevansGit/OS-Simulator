package simulator.demos;

import simulator.process.UserlandProcess;

final class IdleProcess extends UserlandProcess {
    @Override
    public void main() {
        while (!Thread.currentThread().isInterrupted()) {
            cooperate();
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
