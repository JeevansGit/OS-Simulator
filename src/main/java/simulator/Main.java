package simulator;

import simulator.benchmark.PagingBenchmark;
import simulator.benchmark.SchedulerBenchmark;
import simulator.benchmark.SchedulerTimeline;
import simulator.demos.Demo;
import simulator.kernel.OS;
import simulator.kernel.SchedulingPolicy;
import simulator.memory.Hardware;
import simulator.memory.PagingConfig;
import simulator.memory.ReplacementPolicy;
import simulator.trace.EventTrace;

import java.io.IOException;
import java.util.Locale;

public final class Main {
    private Main() {}

    public static void main(String[] args) throws IOException {
        String selection = args.length == 0 ? "piggy" : args[0];
        if (selection.equals("--help")) {
            usage();
            return;
        }
        try {
            if (selection.equals("benchmark") || selection.equals("scheduler")) {
                benchmark(args, selection.equals("scheduler"));
                return;
            }
            if (!Demo.NAMES.contains(selection)) {
                throw new IllegalArgumentException("Unknown demo " + selection);
            }
            EventTrace trace = EventTrace.OFF;
            SchedulingPolicy scheduling = SchedulingPolicy.AGING;
            ReplacementPolicy paging = PagingConfig.defaults().policy();
            for (int i = 1; i < args.length; i++) {
                String option = args[i];
                if (option.equals("--trace")) {
                    trace = new EventTrace(System.err);
                } else if (option.equals("--scheduler") && i + 1 < args.length) {
                    scheduling = SchedulingPolicy.valueOf(args[++i].toUpperCase(Locale.ROOT));
                } else if (i == 1 && !option.startsWith("-")) {
                    paging = ReplacementPolicy.valueOf(option.toUpperCase(Locale.ROOT));
                } else {
                    throw new IllegalArgumentException("Unknown or incomplete option " + option);
                }
            }
            OS.startup(new Demo(selection), new PagingConfig(Hardware.FRAMES, paging, PagingConfig.DEFAULT_SEED),
                    scheduling, trace);
        } catch (IllegalArgumentException error) {
            System.err.println(error.getMessage());
            usage();
            System.exit(2);
        }
    }

    private static void benchmark(String[] args, boolean scheduler) throws IOException {
        int frames = PagingBenchmark.DEFAULT_FRAMES;
        long seed = PagingConfig.DEFAULT_SEED;
        boolean csv = false;
        boolean timeline = false;
        for (int i = 1; i < args.length; i++) {
            String option = args[i];
            if (option.equals("--csv")) {
                csv = true;
            } else if (scheduler && option.equals("--timeline")) {
                timeline = true;
            } else if (!scheduler && option.equals("--frames") && i + 1 < args.length) {
                frames = Integer.parseInt(args[++i]);
            } else if (option.equals("--seed") && i + 1 < args.length) {
                seed = Long.parseLong(args[++i]);
            } else {
                throw new IllegalArgumentException("Unknown or incomplete option " + option);
            }
        }
        if (timeline && csv) throw new IllegalArgumentException("Choose one output format");
        if (timeline) SchedulerTimeline.write(seed, System.out);
        else if (scheduler) SchedulerBenchmark.run(seed, csv, System.out);
        else PagingBenchmark.run(frames, seed, csv, System.out);
    }

    private static void usage() {
        System.out.println("java -jar target/os-simulator.jar ["
                + String.join("|", Demo.NAMES) + "] [random|fifo|lru|clock]"
                + " [--scheduler weighted|aging|round_robin] [--trace]");
        System.out.println("java -jar target/os-simulator.jar scheduler [--seed N] [--csv|--timeline]");
        System.out.println("java -jar target/os-simulator.jar benchmark [--frames N] [--seed N] [--csv]");
    }
}
