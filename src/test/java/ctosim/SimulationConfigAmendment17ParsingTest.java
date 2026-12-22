package ctosim;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulationConfigAmendment15Support.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulationConfigAmendment17ParsingTest {
    @Test
    void defaultsHaveNoCorrections() {
        assertNoCorrections(SimulationConfig.defaults());
    }

    private static void assertNoCorrections(SimulationConfig config) {
        List<Correction> list = config.corrections();
        assertEquals(List.of(), list);
        assertThrows(UnsupportedOperationException.class, () -> list.add(new Correction("x", null, 1)));
    }

    static Stream<Arguments> emptyLists() {
        return bothReaders(Stream.of("{}", "{\"corrections\":[]}").map(Arguments::of));
    }

    @ParameterizedTest
    @MethodSource("emptyLists")
    void omittedAndExplicitlyEmptyListsAreEmptyAndUnmodifiable(String json, boolean load) throws Exception {
        try (Input input = input(json, load)) {
            assertNoCorrections(input.read());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aFieldAloneNeedsNoFormOrOtherSettings(boolean load) throws Exception {
        try (Input input = input("{\"corrections\":[{\"field\":\"unknown.question [7]\"}]}", load)) {
            SimulationConfig config = input.read();
            assertEquals(1, config.corrections().size());
            Correction correction = config.corrections().get(0);
            assertEquals("unknown.question [7]", correction.field());
            assertNull(correction.value());
            assertEquals(0.05, correction.rate());
            assertTrue(config.overriddenFields().isEmpty());
            assertTrue(config.id().isEmpty());
            assertTrue(config.problems().isEmpty());
            assertTrue(config.visits().isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void utf8FileKeepsOrderAndDefaultsEachOmittedMemberIndependently(boolean load) throws Exception {
        String json;
        try (var stream = getClass().getResourceAsStream("/ctosim/simulation-config/amendment-17-corrections.json")) {
            assertNotNull(stream);
            json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        try (Input input = input(json, load)) {
            assertEquals(List.of(
                    new Correction("zone préférée", "  東京 📝  ", 1),
                    new Correction("age", null, 0.05),
                    new Correction("code", "001.00", 0.05),
                    new Correction("note", null, 0.625)), input.read().corrections());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void namesAreComparedExactlyAndDistinctFieldsMayShareAnswersAndRates(boolean load) throws Exception {
        String json = """
                {"corrections":[
                  {"field":"Age","value":"same","rate":1},
                  {"field":"age","value":"same","rate":1},
                  {"field":"é"}, {"field":"e\\u0301"},
                  {"field":"a\\tb"}, {"field":"a b"}
                ]}
                """;
        try (Input input = input(json, load)) {
            assertEquals(List.of("Age", "age", "é", "e\u0301", "a\tb", "a b"),
                    input.read().corrections().stream().map(Correction::field).toList());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void leadingBomAndEscapedMemberNamesAndStringsAreDecoded(boolean load) throws Exception {
        String json = "\ufeff" + """
                {"correct\\u0069ons":[{"fi\\u0065ld":"a\\"b\\\\c","v\\u0061lue":"\\u00e9\\n\\t","r\\u0061te":0.25}]}
                """;
        try (Input input = input(json, load)) {
            assertEquals(List.of(new Correction("a\"b\\c", "é\n\t", 0.25)), input.read().corrections());
        }
    }

    static Stream<Arguments> values() {
        return bothReaders(Stream.of(" ", "\t\r\n\f", " 0 ", "null", "false", "01", "1e0", "a\"b\\c")
                .map(Arguments::of));
    }

    @ParameterizedTest
    @MethodSource("values")
    void nonemptyAnswersAreKeptVerbatimEvenAtRateZero(String value, boolean load) throws Exception {
        String json = "{\"corrections\":[{\"field\":\"x\",\"rate\":0,\"value\":" + quote(value) + "}]}";
        try (Input input = input(json, load)) {
            assertEquals(value, input.read().corrections().get(0).value());
        }
    }

    static Stream<Arguments> rates() {
        return bothReaders(Stream.of("0", "-0.0", "1e-12", "0.1234567890123456", "0.9999999999999999",
                "1", "1.0", "10e-1").map(Arguments::of));
    }

    @ParameterizedTest
    @MethodSource("rates")
    void ratesIncludeBothEndpointsAndAreIndependentOfGlobalRates(String number, boolean load) throws Exception {
        String json = """
                {"missingRate":1,"specialRate":1,"corrections":[{"field":"x","rate":%s},{"field":"y"}]}
                """.formatted(number);
        try (Input input = input(json, load)) {
            List<Correction> list = input.read().corrections();
            assertEquals(Double.parseDouble(number), list.get(0).rate(), 0.0);
            assertEquals(0.05, list.get(1).rate());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void correctionNamesCanAlsoNameOverridesAndTheSurveyId(boolean load) throws Exception {
        String json = """
                {"id":"corrections","fields":{"corrections":{"value":"original"}},
                 "corrections":[{"field":"corrections","value":"changed"}]}
                """;
        try (Input input = input(json, load)) {
            SimulationConfig config = input.read();
            assertEquals(List.of(new Correction("corrections", "changed", 0.05)), config.corrections());
            assertEquals("original", config.field("corrections").orElseThrow().value().orElseThrow());
            assertEquals("corrections", config.id().orElseThrow());
        }
    }
}
