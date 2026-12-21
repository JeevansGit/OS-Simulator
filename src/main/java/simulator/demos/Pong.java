package simulator.demos;

import simulator.messaging.KernelMessage;
import simulator.process.UserlandProcess;

final class Pong extends UserlandProcess {
    @Override
    public void main() {
        System.out.println("I am PONG, ping = " + os().getPidByName("Ping"));
        while (true) {
            KernelMessage message = os().waitForMessage();
            System.out.println("PONG: " + message);
            os().sendMessage(new KernelMessage(message.senderPid(), message.what(), new byte[0]));
            cooperate();
        }
    }
}
