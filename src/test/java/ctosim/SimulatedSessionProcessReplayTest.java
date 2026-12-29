package ctosim;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.api.Test;

import static ctosim.SimulatedSessionTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

public class SimulatedSessionProcessReplayTest {
    private static final String MARKER = "session-replay ";

    @Test
    void identicalInterviewsHaveIdenticalInstancesInFreshJvms() throws Exception {
        List<String> first = runInterview();
        List<String> second = runInterview();
        assertIterableEquals(first, second);
    }

    private static List<String> runInterview() throws Exception {
        String executable = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        Path java = Path.of(System.getProperty("java.home"), "bin", executable);
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        Process child = new ProcessBuilder(java.toString(), "-cp", classpath,
                SimulatedSessionProcessReplayTest.class.getName()).redirectErrorStream(true).start();
        try {
            // Drain both streams during execution so diagnostics cannot fill the pipe.
            var lines = CompletableFuture.supplyAsync(() -> {
                try (var reader = child.inputReader(StandardCharsets.UTF_8)) {
                    return reader.lines().toList();
                } catch (IOException ex) {
                    throw new UncheckedIOException(ex);
                }
            });
            assertTrue(child.waitFor(60, TimeUnit.SECONDS), "Interview JVM timed out");
            List<String> output = lines.get(10, TimeUnit.SECONDS);
            assertEquals(0, child.exitValue(), () -> String.join("\n", output));
            List<String> states = output.stream().filter(line -> line.startsWith(MARKER)).toList();
            assertFalse(states.isEmpty(), () -> String.join("\n", output));
            return states;
        } finally {
            if (child.isAlive()) child.destroyForcibly();
        }
    }

    // Child entry point. Compare intermediate states too, since a later edit
    // can overwrite the evidence of an earlier difference in evaluation order.
    public static void main(String[] args) throws Exception {
        var clock = new SimulatedClock(START);
        var draws = loadXml(fixture("order-draws.xml")).newSimulatedSession(clock, SEED);
        recordDraws(draws);
        for (int edit = 1; edit <= 12; edit++) {
            clock.advance(Duration.ofSeconds(3));
            tick(draws, edit);
            recordDraws(draws);
        }
        finish(draws);
        recordDraws(draws);

        var choices = loadXml(fixture("order-choices.xml"))
                .newSimulatedSession(new SimulatedClock(START), SEED);
        for (int stage : new int[] {2, 1, 2}) {
            tick(choices, stage);
            System.out.println(MARKER + snapshot(choices));
        }
    }

    private static void recordDraws(FormEntryController session) {
        var values = snapshot(session);
        values.replaceAll((path, value) -> value instanceof Date date ? date.getTime() : value);
        var pair = node(session, "pair");
        System.out.println(MARKER + values
                + " relevant=" + node(session, "visible").isRelevant()
                + " enabled=" + node(session, "group/locked").isEnabled()
                + " required=" + node(session, "group/mandatory").isRequired()
                + " pair=" + pair.isEnabled() + "," + pair.isRequired());
    }
}
