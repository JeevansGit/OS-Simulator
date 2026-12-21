package simulator;

import simulator.demos.Demo;
import simulator.kernel.OS;

public final class Main {
    private Main() {}

    public static void main(String[] args) {
        String selection = args.length == 0 ? "piggy" : args[0];
        if (args.length > 1 || !Demo.NAMES.contains(selection)) {
            System.out.println("Usage: java -jar target/os-simulator.jar ["
                    + String.join("|", Demo.NAMES) + "]");
            return;
        }
        OS.startup(new Demo(selection));
    }
}
