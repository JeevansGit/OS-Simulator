package simulator;

import simulator.benchmark.PagingBenchmark;
import simulator.demos.Demo;
import simulator.kernel.OS;
import simulator.memory.Hardware;
import simulator.memory.PagingConfig;
import simulator.memory.ReplacementPolicy;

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
            if (selection.equals("benchmark")) {
                benchmark(args);
                return;
            }
            if (!Demo.NAMES.contains(selection) || args.length > 2) {
                throw new IllegalArgumentException("Unknown demo or extra arguments");
            }
            ReplacementPolicy policy = args.length == 2
                    ? ReplacementPolicy.valueOf(args[1].toUpperCase(Locale.ROOT))
                    : PagingConfig.defaults().policy();
            OS.startup(new Demo(selection), new PagingConfig(Hardware.FRAMES, policy, PagingConfig.DEFAULT_SEED));
        } catch (IllegalArgumentException error) {
            System.err.println(error.getMessage());
            usage();
            System.exit(2);
        }
    }

    private static void benchmark(String[] args) throws IOException {
        int frames = PagingBenchmark.DEFAULT_FRAMES;
        long seed = PagingConfig.DEFAULT_SEED;
        boolean csv = false;
        for (int i = 1; i < args.length; i++) {
            String option = args[i];
            if (option.equals("--csv")) {
                csv = true;
            } else if (option.equals("--frames") && i + 1 < args.length) {
                frames = Integer.parseInt(args[++i]);
            } else if (option.equals("--seed") && i + 1 < args.length) {
                seed = Long.parseLong(args[++i]);
            } else {
                throw new IllegalArgumentException("Unknown or incomplete option " + option);
            }
        }
        PagingBenchmark.run(frames, seed, csv, System.out);
    }

    private static void usage() {
        System.out.println("java -jar target/os-simulator.jar ["
                + String.join("|", Demo.NAMES) + "] [random|fifo|lru|clock]");
        System.out.println("java -jar target/os-simulator.jar benchmark [--frames N] [--seed N] [--csv]");
    }
}
