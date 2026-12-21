package simulator.demos;

import simulator.process.UserlandProcess;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static java.nio.charset.StandardCharsets.UTF_8;

final class DeviceDemo extends UserlandProcess {
    @Override
    public void main() {
        int random = os().open("random 104105");
        System.out.println("Random bytes: " + Arrays.toString(os().read(random, 8)));
        os().close(random);

        try {
            Path path = Files.createTempFile("os-simulator-", ".txt");
            int file = os().open("file " + path);
            byte[] data = "Hello World".getBytes(UTF_8);
            os().write(file, data);
            os().seek(file, 0);
            System.out.println("File contents: " + new String(os().read(file, data.length), UTF_8));
            os().close(file);
            Files.delete(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
