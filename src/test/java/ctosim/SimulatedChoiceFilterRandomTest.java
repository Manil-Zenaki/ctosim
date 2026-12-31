package ctosim;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulatedChoiceSupport.order;
import static ctosim.SimulatedChoiceSupport.simulated;
import static ctosim.SimulatedSessionTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulatedChoiceFilterRandomTest {
    // Each offered list records many random decisions without exposing any generator internals.
    private static final List<String> POOL = IntStream.range(0, 96).mapToObj(i -> "v" + i).toList();
    private static final List<String> QUESTIONS = List.of("coin", "token", "code");
    private static final String TOKEN = "[contains('01234567', substr(uuid(), 0, 1))]";
    private static final String CODE = "[contains('0123456789ABCDEFGH', substr(uuid(/data/tick), 0, 1))]";

    private static LoadedForm form(String coin, String token, String code) throws Exception {
        String items = POOL.stream().map(v -> "<item><name>" + v + "</name><label>" + v + "</label></item>")
                .collect(Collectors.joining());
        return loadXml(fixture("filter-randomness.xml").replace("__ITEMS__", items)
                .replace("__COIN__", attribute(coin)).replace("__TOKEN__", attribute(token))
                .replace("__CODE__", attribute(code)));
    }

    private static LoadedForm randomFilters() throws Exception {
        return form("[random() < 0.5]", TOKEN, CODE);
    }

    private static List<List<String>> trace(FormEntryController session) {
        List<List<String>> lists = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            if (i > 1) tick(session, i);
            for (String question : QUESTIONS) lists.add(order(session, question));
        }
        return lists;
    }

    @Test
    void eachFilterReplaysOnTheSameFormAndOnAnIndependentLoad() throws Exception {
        var form = randomFilters();
        var expected = trace(simulated(form, SEED));
        assertEquals(expected, trace(simulated(form, SEED)));
        assertEquals(expected, trace(simulated(randomFilters(), SEED)));
        assertTrue(form.stubbedFunctions().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"coin", "token", "code"})
    void repeatedRequestsKeepTheOriginalSubsetInBothSessions(String path) throws Exception {
        var form = randomFilters();
        var first = simulated(form, SEED);
        var replay = simulated(form, SEED);
        var initial = order(first, path);
        assertEquals(initial, order(first, path), "Repeat request");
        assertEquals(initial, order(replay, path), "First request in replay");
        assertEquals(initial, order(replay, path), "Repeat request in replay");
    }

    @Test
    void removingOneRandomFilterLeavesTheOtherFiltersDrawsIntact() throws Exception {
        var full = simulated(randomFilters(), SEED);
        var fewer = simulated(form("", TOKEN, CODE), SEED);
        for (int i = 0; i < 3; i++) {
            order(full, "coin");
            order(fewer, "coin");
            assertEquals(order(fewer, "token"), order(full, "token"));
            assertEquals(order(fewer, "code"), order(full, "code"));
        }
    }

    @Test
    void aPlainFilterKeepsTheOriginalNonLexicographicOrder() throws Exception {
        var form = form("[name != 'v1']", "", "");
        var expected = POOL.stream().filter(v -> !v.equals("v1")).toList();
        assertEquals(expected, order(form.newEntryController(), "coin"));
        assertEquals(expected, order(simulated(form, SEED), "coin"));
    }

    @Test
    void interleavedOrdinaryAndSimulatedRequestsCannotAdvanceAnotherSessionsFilters() throws Exception {
        var form = randomFilters();
        var expected = trace(simulated(form, SEED));
        var session = simulated(form, SEED);
        var other = simulated(form, SEED + 1);
        var ordinary = form.newEntryController();
        int index = 0;
        for (int i = 1; i <= 3; i++) {
            if (i > 1) tick(session, i);
            for (String question : QUESTIONS) {
                order(other, question);
                order(ordinary, question);
                assertEquals(expected.get(index++), order(session, question), question);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"coin", "token", "code"})
    void eachFunctionMakesSeedDependentDecisionsAcrossItems(String path) throws Exception {
        var form = randomFilters();
        int included = 0;
        var samples = new ArrayList<List<String>>();
        for (long seed = 0; seed < 16; seed++) {
            var offered = order(simulated(form, seed), path);
            assertEquals(POOL.stream().filter(offered::contains).toList(), offered);
            included += offered.size();
            samples.add(offered);
        }
        assertTrue(samples.stream().distinct().count() >= 14, "Too few distinct subsets for " + path);
        double fraction = included / (16.0 * POOL.size());
        assertTrue(fraction > 0.3 && fraction < 0.7, path + " accepted fraction " + fraction);
    }

    @ParameterizedTest
    @ValueSource(strings = {"coin", "token", "code"})
    void openingSimulationsWithTheSameSeedDoesNotReseedOrdinaryFilters(String path) throws Exception {
        var form = randomFilters();
        order(simulated(form, SEED), path);
        var first = order(form.newEntryController(), path);
        order(simulated(form, SEED), path);
        assertNotEquals(first, order(form.newEntryController(), path));
    }

    @Test
    void filtersSeeInRangeNumbersAndBothUuidFormatsIncludingZeroLength() throws Exception {
        var form = form("[random() >= 0 and random() < 1]",
                "[regex(uuid(), '" + UUID_PATTERN + "')]",
                "[regex(uuid(/data/tick), '[A-Z0-9]{12}') and string-length(uuid(0)) = 0]");
        var session = simulated(form, Long.MIN_VALUE);
        tick(session, 12);
        for (String path : QUESTIONS) assertEquals(POOL, order(session, path), path);
    }

    @Test
    void separateCallsWithinOnePredicateCanProduceDifferentValues() throws Exception {
        var form = form("[random() != random()]", "[uuid() != uuid()]", "[uuid(12) != uuid(12)]");
        var session = simulated(form, SEED);
        for (String path : QUESTIONS) assertFalse(order(session, path).isEmpty(), path);
    }

    @Test
    void removingTheFiltersLeavesAllOtherDrawsAndTheIndependentShuffleIntact() throws Exception {
        var filtered = simulated(randomFilters(), SEED);
        var control = simulated(form("", "", ""), SEED);
        assertEquals(snapshot(control), snapshot(filtered));
        for (int i = 2; i <= 4; i++) {
            for (String path : QUESTIONS) {
                order(filtered, path);
                order(control, path);
            }
            assertEquals(order(control, "shuffled"), order(filtered, "shuffled"));
            tick(filtered, i);
            tick(control, i);
            assertEquals(snapshot(control), snapshot(filtered), "After tick " + i);
        }
    }

    private static final String MARKER = "FILTER_CHOICES=";

    public static void main(String[] args) throws Exception {
        System.out.println(MARKER + trace(simulated(randomFilters(), SEED)));
    }

    @Test
    void aFreshJvmMakesTheSameChoices() throws Exception {
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        var process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", classpath, getClass().getName()).redirectErrorStream(true).start();
        try {
            var output = CompletableFuture.supplyAsync(() -> {
                try (var stream = process.getInputStream()) {
                    return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            });
            assertTrue(process.waitFor(60, TimeUnit.SECONDS), "Child JVM timed out");
            String text = output.get(10, TimeUnit.SECONDS);
            assertEquals(0, process.exitValue(), text);
            assertEquals(MARKER + trace(simulated(randomFilters(), SEED)),
                    text.lines().filter(line -> line.startsWith(MARKER)).findFirst().orElseThrow(() ->
                            new AssertionError("Missing child choices: " + text)));
        } finally {
            process.destroyForcibly();
        }
    }
}
