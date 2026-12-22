package simulator.benchmark;

import simulator.kernel.Priority;
import simulator.kernel.SchedulingPolicy;

import java.io.IOException;
import java.io.PrintStream;
import java.util.EnumMap;
import java.util.Locale;

import static simulator.benchmark.SchedulerBenchmark.Scenario.CONTENDED;

/** Standalone SVG that renders in both the README and a browser. */
public final class SchedulerTimeline {
    private static final int TURNS = 30;
    private static final int LEFT = 170;
    private static final int STEP = 30;

    private SchedulerTimeline() {}

    public static void write(long seed, PrintStream out) throws IOException {
        out.println("""
                <svg xmlns="http://www.w3.org/2000/svg" width="1100" height="308" viewBox="0 0 1100 308" role="img" aria-labelledby="title desc">
                  <title id="title">First 30 turns under contention</title>
                  <desc id="desc">One row per scheduler. Each cell identifies the job that ran on that turn.</desc>
                  <rect width="1100" height="308" rx="16" fill="#101d31"/>
                  <g font-family="Arial, sans-serif" fill="#f4f7fc">
                    <text x="28" y="44" font-size="24" font-weight="bold">First 30 turns under contention</text>""");
        out.println("    <text x=\"1068\" y=\"44\" text-anchor=\"end\" fill=\"#c5d2e7\">Seed " + seed + "</text>");
        out.println("    <text x=\"28\" y=\"87\" fill=\"#c5d2e7\">Policy</text>");
        for (int i = 0; i < TURNS; i++) {
            out.printf(Locale.ROOT, "    <text x=\"%d\" y=\"87\" text-anchor=\"middle\" fill=\"#c5d2e7\" font-size=\"14\">%d</text>%n",
                    LEFT + i * STEP + 14, i + 1);
        }

        // Number each job within its priority in creation order.
        var counts = new EnumMap<Priority, Integer>(Priority.class);
        String[] labels = new String[CONTENDED.jobs.size()];
        for (int i = 0; i < labels.length; i++) {
            Priority priority = CONTENDED.jobs.get(i).priority();
            labels[i] = priority.name().substring(0, 1) + counts.merge(priority, 1, Integer::sum);
        }
        int y = 102;
        for (SchedulingPolicy policy : SchedulingPolicy.values()) {
            var order = SchedulerBenchmark.measure(CONTENDED, policy, seed).order();
            String name = switch (policy) {
                case WEIGHTED -> "Weighted";
                case AGING -> "Aging";
                case ROUND_ROBIN -> "Round robin";
            };
            out.printf(Locale.ROOT, "    <text x=\"28\" y=\"%d\" font-size=\"17\" font-weight=\"bold\">%s</text>%n", y + 26, name);
            for (int turn = 0; turn < TURNS; turn++) {
                int job = order.get(turn);
                String color = switch (CONTENDED.jobs.get(job).priority()) {
                    case REALTIME -> "#98c9ff";
                    case INTERACTIVE -> "#6ee2cb";
                    case BACKGROUND -> "#ffc273";
                };
                int x = LEFT + STEP * turn;
                out.printf(Locale.ROOT, "    <rect x=\"%d\" y=\"%d\" width=\"28\" height=\"42\" rx=\"4\" fill=\"%s\"/>%n",
                        x, y, color);
                out.printf(Locale.ROOT, "    <text x=\"%d\" y=\"%d\" font-size=\"14\" fill=\"#101d31\" text-anchor=\"middle\" font-weight=\"bold\">%s</text>%n",
                        x + 14, y + 26, labels[job]);
            }
            y += 51;
        }
        out.println("""
                    <g font-size="16">
                      <text x="170" y="282" fill="#98c9ff">R  /  Realtime</text>
                      <text x="365" y="282" fill="#6ee2cb">I  /  Interactive</text>
                      <text x="565" y="282" fill="#ffc273">B  /  Background</text>
                      <text x="1068" y="282" text-anchor="end" fill="#c5d2e7">Each cell is one turn</text>
                    </g>
                  </g>
                </svg>""");
    }
}
