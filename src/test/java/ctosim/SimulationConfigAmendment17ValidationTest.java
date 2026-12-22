package ctosim;

import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulationConfigAmendment15Support.*;
import static ctosim.SimulationConfigTestSupport.assertDiagnostic;
import static org.junit.jupiter.api.Assertions.*;

class SimulationConfigAmendment17ValidationTest {
    private static String corrections(String elements) {
        return "{\"corrections\":[" + elements + "]}";
    }

    static Stream<Arguments> nonArrays() {
        return bothReaders(Stream.of("null", "false", "0", "\"x\"", "{}", "{\"field\":\"x\"}")
                .map(Arguments::of));
    }

    @ParameterizedTest
    @MethodSource("nonArrays")
    void correctionsMustBeAnArray(String token, boolean load) throws Exception {
        assertInvalid("{\"corrections\":" + token + "}", "corrections", load);
    }

    static Stream<Arguments> nonObjects() {
        return bothReaders(Stream.of("null", "true", "1.2", "\"x\"", "[]", "[{\"field\":\"x\"}]")
                .map(Arguments::of));
    }

    @ParameterizedTest
    @MethodSource("nonObjects")
    void aNonObjectIsReportedAtItsArrayIndex(String token, boolean load) throws Exception {
        assertInvalid(corrections("{\"field\":\"a\"}," + token + ",{\"field\":\"b\"}"), "corrections[1]", load);
    }

    static Stream<Arguments> missingFields() {
        return bothReaders(Stream.of("{}", "{\"value\":\"answer\"}", "{\"rate\":0}",
                "{\"value\":\"answer\",\"rate\":1}").flatMap(object -> Stream.of(
                        Arguments.of(object, 0), Arguments.of("{\"field\":\"x\"}," + object, 1))));
    }

    @ParameterizedTest
    @MethodSource("missingFields")
    void everyObjectRequiresItsOwnField(String elements, int index, boolean load) throws Exception {
        assertInvalid(corrections(elements), "corrections[" + index + "]", load);
    }

    static Stream<Arguments> invalidStrings() {
        return bothReaders(Stream.of("null", "\"\"", "true", "0", "2.5", "[]", "{}")
                .flatMap(token -> Stream.of(Arguments.of("field", token), Arguments.of("value", token))));
    }

    @ParameterizedTest
    @MethodSource("invalidStrings")
    void fieldAndExplicitValueMustBeNonemptyStringsEvenAtZeroRate(String member, String token, boolean load)
            throws Exception {
        String other = member.equals("field") ? "\"value\":\"a\"" : "\"field\":\"x\"";
        String object = "{\"rate\":0," + other + "," + quote(member) + ":" + token + "}";
        assertInvalid(corrections("{\"field\":\"first\"}," + object), "corrections[1]." + member, load);
    }

    static Stream<Arguments> edgeWhitespace() {
        return bothReaders(Stream.of(" ", "\t", "\r", "\n", "\f")
                .flatMap(space -> Stream.of(space, space + "x", "x" + space)).map(Arguments::of));
    }

    @ParameterizedTest
    @MethodSource("edgeWhitespace")
    void theIdNameRuleRejectsWhitespaceAtEitherEdge(String field, boolean load) throws Exception {
        assertInvalid(corrections("{\"field\":" + quote(field) + "}"), "corrections[0].field", load);
    }

    static Stream<Arguments> invalidRates() {
        return bothReaders(Stream.of("null", "\"0.05\"", "\"NaN\"", "false", "[]", "{}", "-1e-12",
                "-1", "1.0000000000000002", "2", "1e400").map(Arguments::of));
    }

    @ParameterizedTest
    @MethodSource("invalidRates")
    void rateMustBeANumberInTheClosedUnitInterval(String token, boolean load) throws Exception {
        String elements = "{\"field\":\"a\"},{\"field\":\"b\",\"rate\":" + token + "}";
        assertInvalid(corrections(elements), "corrections[1].rate", load);
    }

    static Stream<Arguments> repeatedFields() {
        return bothReaders(Stream.of(
                Arguments.of("{\"field\":\"x\"},{\"field\":\"x\"}", 1),
                Arguments.of("{\"field\":\"age\",\"rate\":0},{\"field\":\"b\"},"
                        + "{\"value\":\"changed\",\"field\":\"ag\\u0065\",\"rate\":1}", 2),
                Arguments.of("{\"field\":\"a\"},{\"field\":\"\\u00e9\"},{\"field\":\"b\"},"
                        + "{\"rate\":0,\"field\":\"é\"}", 3)));
    }

    @ParameterizedTest
    @MethodSource("repeatedFields")
    void repeatedDecodedNameIsReportedAtTheLaterField(String elements, int index, boolean load) throws Exception {
        assertInvalid(corrections(elements), "corrections[" + index + "].field", load);
    }

    static Stream<Arguments> unknownKeys() {
        return bothReaders(Stream.of(
                Arguments.of("{\"Corrections\":[]}", "Corrections"),
                Arguments.of("{\"correction\":[]}", "correction"),
                Arguments.of("{\"problems\":{\"corrections\":[]}}", "problems.corrections"),
                Arguments.of("{\"visits\":{\"field\":\"x\",\"corrections\":[]}}", "visits.corrections"),
                Arguments.of("{\"fields\":{\"x\":{\"corrections\":[]}}}", "fields.x.corrections"),
                Arguments.of("{\"rate\":0.1}", "rate"),
                Arguments.of(corrections("{\"field\":\"a\",\"Rate\":1}"), "corrections[0].Rate"),
                Arguments.of(corrections("{\"field\":\"a\"},{\"field\":\"b\",\"valeu\":\"x\"}"),
                        "corrections[1].valeu"),
                Arguments.of(corrections("{\"field\":\"a\",\"missingRate\":0}"), "corrections[0].missingRate"),
                Arguments.of(corrections("{\"field\":\"a\",\"corrections\":[]}"), "corrections[0].corrections")));
    }

    @ParameterizedTest
    @MethodSource("unknownKeys")
    void onlyTheSpecifiedKeysAreAcceptedAtTheirOwnLevel(String json, String path, boolean load) throws Exception {
        assertInvalid(json, path, load);
    }

    static Stream<Arguments> duplicateKeys() {
        return bothReaders(Stream.of(
                "{\"corrections\":[],\"corrections\":[]}",
                "{\"corrections\":[],\"correct\\u0069ons\":[{\"field\":\"x\"}]}",
                corrections("{\"field\":\"x\",\"field\":\"y\"}"),
                corrections("{\"field\":\"x\",\"value\":\"a\",\"v\\u0061lue\":\"b\"}"),
                corrections("{\"field\":\"x\",\"rate\":0,\"rate\":0}")).map(Arguments::of));
    }

    @ParameterizedTest
    @MethodSource("duplicateKeys")
    void duplicateObjectKeysFailEvenWithEscapesOrIdenticalValues(String json, boolean load) throws Exception {
        assertInvalid(json, null, load);
    }

    static Stream<Arguments> malformedTokens() {
        return bothReaders(Stream.of("@", "NaN", "Infinity", "-Infinity").map(Arguments::of));
    }

    @ParameterizedTest
    @MethodSource("malformedTokens")
    void malformedRateReportsTheFailingLineAndRetainsTheSyntaxCause(String token, boolean load) throws Exception {
        String json = """
                {
                  "corrections": [
                    {"field":"x",
                     "rate": %s}
                  ]
                }
                """.formatted(token);
        try (Input input = input(json, load)) {
            ConfigException error = assertThrows(ConfigException.class, input::read);
            assertDiagnostic(error, input.source(), null);
            String detail = error.getMessage().replace(input.source(), "");
            assertTrue(detail.matches("(?s).*\\b4\\b.*"), detail);
            assertNotNull(error.getCause());
        }
    }
}
