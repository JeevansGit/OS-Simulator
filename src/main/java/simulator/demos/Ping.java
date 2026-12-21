package simulator.demos;

import simulator.messaging.KernelMessage;
import simulator.process.UserlandProcess;

final class Ping extends UserlandProcess {
    @Override
    public void main() {
        int pong = os().getPidByName("Pong");
        System.out.println("I am PING, pong = " + pong);
        int sequence = 0;
        while (true) {
            os().sendMessage(new KernelMessage(pong, sequence++, new byte[0]));
            System.out.println("PING: " + os().waitForMessage());
            cooperate();
        }
    }
}
