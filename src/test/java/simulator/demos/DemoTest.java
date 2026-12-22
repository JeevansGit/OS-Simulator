package simulator.demos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import simulator.Main;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class DemoTest {
    @Test
    void deviceDemoSwitchesDirectlyToItsWorkerAndExits(@TempDir Path directory) throws Exception {
        // Run in a child JVM so an accidental infinite idle loop cannot hang the test suite.
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        Path classes = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path log = directory.resolve("demo.log");
        Process demo = new ProcessBuilder(java.toString(), "-cp", classes.toString(),
                Main.class.getName(), "devices", "--trace")
                .directory(directory.toFile())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        try {
            assertTrue(demo.waitFor(10, TimeUnit.SECONDS), "Device demo did not exit");
            String output = Files.readString(log);
            assertEquals(0, demo.exitValue(), output);
            assertTrue(output.contains("File contents: Hello World"), output);
            assertEquals(1, output.lines().filter(line -> line.contains(" SWITCH ")).count(), output);
            assertEquals(1, output.lines().filter(line -> line.endsWith(" name=createProcess")).count(), output);
        } finally {
            if (demo.isAlive()) demo.destroyForcibly().waitFor();
        }
    }
}
