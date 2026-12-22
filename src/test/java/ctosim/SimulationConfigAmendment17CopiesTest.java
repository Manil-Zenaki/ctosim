package ctosim;

import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulationConfigAmendment15Support.input;
import static ctosim.SimulationConfigTestSupport.parse;
import static org.junit.jupiter.api.Assertions.*;

class SimulationConfigAmendment17CopiesTest {
    private static final String JSON = """
            {"corrections":[{"field":"z","value":" 01 ","rate":0},
                            {"field":"a"},{"field":"b","rate":0.875}]}
            """;
    private static final List<Correction> EXPECTED = List.of(
            new Correction("z", " 01 ", 0), new Correction("a", null, 0.05), new Correction("b", null, 0.875));
    private static final Correction EXTRA = new Correction("extra", "new", 1);

    private static void assertKept(SimulationConfig config, List<Correction> expected) {
        List<Correction> list = config.corrections();
        assertEquals(expected, list);
        assertThrows(UnsupportedOperationException.class, () -> list.add(EXTRA));
        assertEquals(expected, config.corrections());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void seedAndSubmissionCopiesKeepEveryCorrectionIncludingWhenTheSettingIsUnchanged(boolean load)
            throws Exception {
        try (var source = input(JSON, load)) {
            SimulationConfig original = source.read();
            assertKept(original.withSeed(Long.MIN_VALUE), EXPECTED);
            assertKept(original.withSeed(original.seed()), EXPECTED);
            assertKept(original.withSubmissions(1_000_000), EXPECTED);
            assertKept(original.withSubmissions(original.submissions()), EXPECTED);
            assertKept(original, EXPECTED);
        }
    }

    @Test
    void addingReplacingAndClearingProblemsKeepsCorrectionsOnEachCopyAndReceiver() throws Exception {
        SimulationConfig original = parse(JSON);
        SimulationConfig added = original.withProblems(ProblemRates.defaults());
        SimulationConfig replaced = added.withProblems(new ProblemRates(0, 0, 0, 0, 0, 0, 1));
        SimulationConfig cleared = replaced.withProblems(null);
        assertKept(original, EXPECTED);
        assertKept(added, EXPECTED);
        assertKept(added.withProblems(added.problems().orElseThrow()), EXPECTED);
        assertKept(replaced, EXPECTED);
        assertKept(cleared, EXPECTED);
        assertKept(cleared.withSeed(17).withSubmissions(2), EXPECTED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"corrections\":[]}"})
    void copiesKeepEmptyListsUnmodifiable(String json) throws Exception {
        SimulationConfig original = parse(json);
        assertKept(original.withSeed(12), List.of());
        assertKept(original.withSubmissions(3), List.of());
        assertKept(original.withProblems(ProblemRates.defaults()), List.of());
    }

    @Test
    void laterParsesCannotChangePreviouslyReturnedCorrections() throws Exception {
        SimulationConfig first = parse(JSON);
        List<Correction> held = first.corrections();
        SimulationConfig second = parse("{\"corrections\":[{\"field\":\"z\",\"value\":\"other\"}]}");
        assertKept(parse("{}"), List.of());
        assertKept(second, List.of(new Correction("z", "other", 0.05)));
        assertEquals(EXPECTED, held);
        assertKept(first, EXPECTED);
    }

    private static Arguments mutation(String name, Consumer<List<Correction>> operation) {
        return Arguments.of(name, operation);
    }

    static Stream<Arguments> mutations() {
        return Stream.of(
                mutation("insert", list -> list.add(1, EXTRA)),
                mutation("replace", list -> list.set(0, EXTRA)),
                mutation("remove", list -> list.remove(0)),
                mutation("clear", List::clear),
                mutation("removeIf", list -> list.removeIf(c -> c.rate() == 0)),
                mutation("replaceAll", list -> list.replaceAll(c -> EXTRA)),
                mutation("sort", list -> list.sort(Comparator.comparing(Correction::field))),
                mutation("sublist clear", list -> list.subList(0, 1).clear()),
                mutation("iterator remove", list -> {
                    var iterator = list.iterator();
                    iterator.next();
                    iterator.remove();
                }),
                mutation("list iterator add", list -> list.listIterator().add(EXTRA)));
    }

    @ParameterizedTest(name = "corrections reject {0}")
    @MethodSource("mutations")
    void correctionsRejectChangesThroughListsViewsAndIterators(String name, Consumer<List<Correction>> operation)
            throws Exception {
        SimulationConfig config = parse(JSON);
        List<Correction> list = config.corrections();
        assertThrows(UnsupportedOperationException.class, () -> operation.accept(list));
        assertEquals(EXPECTED, list);
        assertEquals(EXPECTED, config.corrections());
    }
}
