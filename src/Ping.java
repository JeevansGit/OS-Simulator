public class Ping extends UserlandProcess {
    @Override
    public void main() {
        int pongPid = OS.GetPidByName("Pong");
        System.out.println("I am PING, pong = " + pongPid);

        int what = 0;
        while (true) {
            // 1. Send the ball to Pong
            OS.SendMessage(new KernelMessage(pongPid, what, new byte[0]));

            // 2. Wait for the reply (This blocks/sleeps Ping)
            KernelMessage response = OS.WaitForMessage();

            if (response != null) {
                // Print the response to match your screenshot
                System.out.println("PING: " + response);

                // 4. Increment for the next round
                what++;
            }

            cooperate();
        }
    }
}