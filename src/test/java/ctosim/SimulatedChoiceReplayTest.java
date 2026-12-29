package ctosim;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulatedChoiceSupport.*;
import static ctosim.SimulatedSessionTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedChoiceReplayTest {
    private record Round(List<String> first, List<String> second, List<String> many,
                         List<String> filtered, List<Row> repeats) {}

    private static Round round(FormEntryController session, int limit) {
        tick(session, limit);
        return new Round(order(session, "first"), order(session, "second"),
                order(session, "many"), order(session, "filtered"), rows(session));
    }

    private static List<Round> interview(FormEntryController session) {
        return List.of(round(session, 6), round(session, 4), round(session, 8));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, SEED, Long.MIN_VALUE, Long.MAX_VALUE})
    void identicalInterviewsReplayOnTheSameLoadAndOnReload(long seed) throws Exception {
        var form = choiceForm();
        var expected = interview(simulated(form, seed));
        assertEquals(expected, interview(simulated(form, seed)), "same loaded form");
        assertEquals(expected, interview(simulated(choiceForm(), seed)), "independent load");
        var explicit = form.newSimulatedSession(new SimulatedClock(START), seed,
                Map.of("username", "simulated"));
        assertEquals(expected, interview(explicit), "explicit default properties");
    }

    @Test
    void interleavingOtherSeedsAndOrdinaryPromptsCannotDisturbReplay() throws Exception {
        var expectedA = interview(simulated(choiceForm(), SEED));
        var expectedB = interview(simulated(choiceForm(), -SEED));
        var form = choiceForm();
        var a = simulated(form, SEED);
        var b = simulated(form, -SEED);
        assertEquals(expectedA.get(0), round(a, 6));
        assertEquals(expectedB.get(0), round(b, 6));
        assertEquals(expectedB.get(1), round(b, 4));
        round(form.newEntryController(), 3);
        assertEquals(expectedA.get(1), round(a, 4));
        assertEquals(expectedA.get(2), round(a, 8));
        assertEquals(expectedB.get(2), round(b, 8));
    }

    @Test
    void randomizingChoicesDoesNotChangePreloadsOrOtherDraws() throws Exception {
        String plain = fixture(FORM);
        for (String items : List.of("instance('pool')/root/item",
                "instance('pool')/root/item[level &lt;= /data/tick]",
                "instance('pool')/root/item[level &lt;= /data/tick and level &lt;= current()/../cap]")) {
            plain = plain.replace("randomize(" + items + ")", items);
        }
        var control = simulated(loadXml(plain), SEED);
        var shuffled = simulated(choiceForm(), SEED);
        assertNotNull(value(control, "meta/instanceID"));
        assertRandom(control, "initial");
        assertEquals(snapshot(control), snapshot(shuffled), "initial instance");
        for (int limit : new int[]{6, 4, 2, 8}) {
            round(control, limit);
            round(shuffled, limit);
            assertRandom(control, "draw");
            assertUuid(value(control, "identifier"));
            assertEquals(snapshot(control), snapshot(shuffled), "after edit to " + limit);
        }
    }

    @Test
    void extraChoiceReadsCannotAdvanceRandomOrUuidExpressions() throws Exception {
        var form = choiceForm();
        var control = simulated(form, SEED);
        var inspected = simulated(form, SEED);
        for (int limit : new int[]{7, 3, 1, 8}) {
            order(inspected, "first");
            order(inspected, "many");
            order(inspected, "filtered");
            rows(inspected);
            tick(control, limit);
            tick(inspected, limit);
            assertEquals(number(control, "draw"), number(inspected, "draw"), "random()");
            assertEquals(value(control, "identifier"), value(inspected, "identifier"), "uuid()");
        }
    }

    private static final String MARKER = "CHOICE_REPLAY=";

    private static String transcript() throws Exception {
        var form = choiceForm();
        List<Round> rounds = new ArrayList<>();
        for (long seed : new long[]{SEED, -SEED, 0}) {
            rounds.addAll(interview(simulated(form, seed)));
        }
        return MARKER + rounds;
    }

    // Separate entry point to exercise process-local sources of nondeterminism.
    public static void main(String[] args) throws Exception {
        System.out.println(transcript());
    }

    @Test
    void choiceOrdersReplayInAFreshJvm() throws Exception {
        String expected = transcript();
        String executable = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        var java = Path.of(System.getProperty("java.home"), "bin", executable);
        String classpath = System.getProperty("surefire.test.class.path",
                System.getProperty("java.class.path"));
        var child = new ProcessBuilder(java.toString(), "-cp", classpath,
                SimulatedChoiceReplayTest.class.getName()).redirectErrorStream(true).start();
        try {
            String output = new String(child.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertEquals(0, child.waitFor(), output);
            var transcripts = output.lines().filter(line -> line.startsWith(MARKER)).toList();
            assertEquals(List.of(expected), transcripts, output);
        } finally {
            child.destroyForcibly();
        }
    }
}
