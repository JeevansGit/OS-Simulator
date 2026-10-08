public class Pong extends UserlandProcess {
    @Override
    public void main() {
        int pingPid = OS.GetPidByName("Ping");
        System.out.println("I am PONG, ping = " + pingPid);

        while (true) {
            //Wait for Ping to send something
            KernelMessage incoming = OS.WaitForMessage();

            if (incoming != null) {
                //Print what we received
                System.out.println("PONG: " + incoming);

                // Reply immediately back to the sender
                OS.SendMessage(new KernelMessage(incoming.senderPID, incoming.what, new byte[0]));
            }

            cooperate();
        }
    }
}