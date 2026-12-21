package simulator.demos;

import simulator.kernel.Priority;
import simulator.process.UserlandProcess;

import java.util.List;

/** The first scheduled process creates the selected demo's workers. */
public final class Demo extends UserlandProcess {
    public static final List<String> NAMES =
            List.of("piggy", "memory", "pingpong", "priority", "devices", "stats");
    private final String selection;

    public Demo(String selection) {
        this.selection = selection;
    }

    @Override
    public void main() {
        // The measurement has a fixed endpoint, so it needs no idle process.
        if ("stats".equals(selection)) {
            PagingDemo.run(os());
            System.out.println(os().statistics().summary());
            return;
        }
        os().createProcess(new IdleProcess(), Priority.BACKGROUND);
        switch (selection) {
            case "piggy" -> {
                for (int i = 0; i < 20; i++) {
                    os().createProcess(new Piggy(), Priority.BACKGROUND);
                }
            }
            case "memory" -> {
                os().createProcess(new MemoryDemoA(), Priority.REALTIME);
                os().createProcess(new MemoryDemoB(), Priority.REALTIME);
            }
            case "pingpong" -> {
                os().createProcess(new Ping(), Priority.REALTIME);
                os().createProcess(new Pong(), Priority.REALTIME);
            }
            case "priority" -> {
                os().createProcess(new HelloWorld(), Priority.REALTIME);
                os().createProcess(new GoodbyeWorld(), Priority.INTERACTIVE);
            }
            case "devices" -> os().createProcess(new DeviceDemo(), Priority.BACKGROUND);
            default -> throw new IllegalArgumentException("Unknown demo " + selection);
        }
    }
}
