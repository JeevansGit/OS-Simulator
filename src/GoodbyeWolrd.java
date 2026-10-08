public class GoodbyeWolrd extends UserlandProcess {
    public void main() {
        while (true) {
            System.out.println("Goodbye World");
            cooperate();
            try {
                Thread.sleep(50); // sleep for 50
            } catch (Exception e) {
            }

        }

    }
}
