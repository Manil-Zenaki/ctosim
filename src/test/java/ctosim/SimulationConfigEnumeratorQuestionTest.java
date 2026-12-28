package ctosim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SimulationConfigEnumeratorQuestionTest {
    private static final String SOURCE = "roster-input.json";
    private static final String KEY = "enumeratorQuestion";

    private static SimulationConfig parse(String json) throws ConfigException {
        return SimulationConfig.parse(json, SOURCE);
    }

    private static Path fixture(String file) throws URISyntaxException {
        return Path.of(Objects.requireNonNull(SimulationConfigEnumeratorQuestionTest.class
                .getResource("/simulation-config/enumerator-question/" + file)).toURI());
    }

    @Test
    void defaultsHaveNoEnumeratorQuestion() {
        assertEquals(Optional.empty(), SimulationConfig.defaults().enumeratorQuestion());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"id\":\"id02\",\"enumerators\":1}",
            "{\"fields\":{\"enumeratorQuestion\":{\"value\":\"id02\"}}}"
    })
    void onlyTheTopLevelKeySetsTheQuestion(String json) throws ConfigException {
        assertEquals(Optional.empty(), parse(json).enumeratorQuestion());
    }

    @Test
    void theExampleNeedsNeitherAFormNorAnId() throws ConfigException {
        SimulationConfig config = parse("{\"enumeratorQuestion\":\"id02\"}");
        assertEquals(Optional.of("id02"), config.enumeratorQuestion());
        assertEquals(Optional.empty(), config.id());
        assertEquals(5, config.enumerators());
        assertTrue(config.overriddenFields().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"x", "0", "007", "null", "*", "username", "group/a.b [2]", "名😀"})
    void aNameNeedsNoIdentifierSyntaxOrKnownField(String name) throws ConfigException {
        SimulationConfig config = parse("{\"enumeratorQuestion\":\"" + name + "\"}");
        assertEquals(Optional.of(name), config.enumeratorQuestion());
    }

    @Test
    void aLongNameIsKeptInFull() throws ConfigException {
        String name = "interviewer_".repeat(1000) + "end";
        assertEquals(Optional.of(name),
                parse("{\"enumeratorQuestion\":\"" + name + "\"}").enumeratorQuestion());
    }

    @Test
    void escapesAndInternalWhitespaceAreDecodedExactly() throws ConfigException {
        SimulationConfig config = parse("""
                {"enumerator\\u0051uestion":"a  b\\t\\r\\n\\f\\"\\\\\\u00e9"}
                """);
        assertEquals(Optional.of("a  b\t\r\n\f\"\\é"), config.enumeratorQuestion());
    }

    @Test
    void loadReadsTheUtf8NameAfterAByteOrderMark() throws Exception {
        SimulationConfig config = SimulationConfig.load(fixture("utf8-bom.json"));
        assertEquals(Optional.of("enquêteur 姓名"), config.enumeratorQuestion());
    }

    @Test
    void anOverrideForTheSameQuestionRemainsAvailableToTheWalker() throws ConfigException {
        SimulationConfig config = parse("""
                {
                  "fields":{"who":{"value":"42","missingRate":0.25}},
                  "enumerators":7,
                  "enumeratorQuestion":"who"
                }
                """);
        assertEquals(Optional.of("who"), config.enumeratorQuestion());
        assertEquals(7, config.enumerators());
        FieldOverride override = config.field("who").orElseThrow();
        assertEquals(Optional.of("42"), override.value());
        assertEquals(0.25, override.missingRate().orElseThrow());
    }

    @ParameterizedTest
    @CsvSource({"who, WHO", "who2, who", "who, who2"})
    void similarNamesAreIndependent(String id, String question) throws ConfigException {
        SimulationConfig config = parse("""
                {"enumeratorQuestion":"%s","id":"%s"}
                """.formatted(question, id));
        assertEquals(Optional.of(id), config.id());
        assertEquals(Optional.of(question), config.enumeratorQuestion());
    }

    @Test
    void canonicallyEquivalentNamesWithDifferentCodePointsStayDistinct() throws ConfigException {
        SimulationConfig config = parse("""
                {"id":"é","enumeratorQuestion":"e\\u0301"}
                """);
        assertEquals(Optional.of("é"), config.id());
        assertEquals(Optional.of("e\u0301"), config.enumeratorQuestion());
    }

    private static void assertRuleError(ConfigException error, String source, String path) {
        String message = error.getMessage();
        assertNotNull(message);
        assertTrue(message.contains(source), message);
        String diagnostic = message.replace(source, "");
        assertTrue(Pattern.compile("\\b" + Pattern.quote(path) + "\\b").matcher(diagnostic).find(),
                message);
        assertTrue(diagnostic.replace(path, "").codePoints().anyMatch(Character::isLetter),
                () -> "Expected an explanation in " + message);
    }

    private static void assertInvalid(String json, String path) {
        ConfigException error = assertThrows(ConfigException.class, () -> parse(json));
        assertRuleError(error, SOURCE, path);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "null", "true", "false", "0", "2.5", "[]", "[\"id02\"]", "{}", "{\"name\":\"id02\"}"
    })
    void nonStringsCannotBeCoercedOrTreatedAsAbsent(String value) {
        assertInvalid("{\"enumeratorQuestion\":" + value + "}", KEY);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "  ", "\\t\\n", " id02", "id02 ", "\\u0020who", "who\\u0020",
            "\\twho", "who\\t", "\\rwho", "who\\r", "\\nwho", "who\\n", "\\fwho", "who\\f"})
    void emptyNamesAndWhitespaceAtEitherEdgeAreRejectedWithoutTrimming(String encodedName) {
        assertInvalid("{\"enumeratorQuestion\":\"" + encodedName + "\"}", KEY);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"id\":\"unit\",\"enumeratorQuestion\":\"unit\"}",
            "{\"enumeratorQuestion\":\"unit\",\"id\":\"unit\"}",
            "{\"id\":\"unit\",\"enumeratorQuestion\":\"un\\u0069t\"}",
            "{\"enumeratorQuestion\":\"unit\",\"id\":\"\\u0075nit\"}"
    })
    void aDecodedIdCollisionIsReportedAtTheQuestionInEitherOrder(String json) {
        assertInvalid(json, KEY);
    }

    @Test
    void loadReportsTheFilePathAndQuestionForAnIdCollision() throws Exception {
        Path file = fixture("same-as-id.json");
        ConfigException error = assertThrows(ConfigException.class, () -> SimulationConfig.load(file));
        assertRuleError(error, file.toString(), KEY);
    }

    @ParameterizedTest
    @ValueSource(strings = {"EnumeratorQuestion", "enumeratorquestion", "enumeratorQuestions"})
    void misspelledKeysAreReportedByTheirOwnNames(String typo) {
        assertInvalid("{\"" + typo + "\":\"who\"}", typo);
    }

    @Test
    void theKeyIsNotAnOverrideProperty() {
        assertInvalid("""
                {"fields":{"age":{"value":"20","enumeratorQuestion":"who"}}}
                """, "fields.age.enumeratorQuestion");
    }

    private static ConfigException assertSyntaxError(String json, int line) {
        ConfigException error = assertThrows(ConfigException.class, () -> parse(json));
        String message = error.getMessage();
        assertNotNull(message);
        assertTrue(message.contains(SOURCE), message);
        assertTrue(Pattern.compile("\\b" + line + "\\b").matcher(message).find(), message);
        return error;
    }

    @Test
    void aMalformedEscapeReportsItsLineAndKeepsTheParsingCause() {
        ConfigException error = assertSyntaxError("""
                {
                    "enumeratorQuestion": "bad\\q"
                }
                """, 2);
        assertNotNull(error.getCause());
    }

    @ParameterizedTest
    @ValueSource(strings = {"enumeratorQuestion", "enumerator\\u0051uestion"})
    void aRepeatedKeyReportsTheLineOfTheSecondOccurrence(String secondKey) {
        String json = """
                {
                    "enumeratorQuestion": "first",
                    "%s": "second"
                }
                """.formatted(secondKey);
        assertSyntaxError(json, 3);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "[{\"enumeratorQuestion\":\"who\"}]",
            "{\"enumeratorQuestion\":\"who\"} {}",
            "{} {\"enumeratorQuestion\":\"who\"}"
    })
    void theKeyStillRequiresExactlyOneRootObject(String json) {
        ConfigException error = assertThrows(ConfigException.class, () -> parse(json));
        assertNotNull(error.getMessage());
        assertTrue(error.getMessage().contains(SOURCE), error.getMessage());
    }

    private static void assertPreserved(UnaryOperator<SimulationConfig> copy) throws ConfigException {
        SimulationConfig original = parse("""
                {"id":"household","enumeratorQuestion":"Agent 名","problems":{}}
                """);
        SimulationConfig result = copy.apply(original);
        assertEquals(Optional.of("Agent 名"), result.enumeratorQuestion());
        assertEquals(Optional.of("Agent 名"), original.enumeratorQuestion());
        assertEquals(Optional.empty(), copy.apply(parse("{\"id\":\"household\"}")).enumeratorQuestion());
    }

    @Test
    void changingSeedPreservesPresenceAndAbsence() throws ConfigException {
        assertPreserved(config -> config.withSeed(-42L));
    }

    @Test
    void changingSubmissionsPreservesPresenceAndAbsence() throws ConfigException {
        assertPreserved(config -> config.withSubmissions(1));
    }

    @Test
    void settingProblemsPreservesPresenceAndAbsence() throws ConfigException {
        assertPreserved(config -> config.withProblems(ProblemRates.defaults()));
    }

    @Test
    void clearingProblemsPreservesPresenceAndAbsence() throws ConfigException {
        assertPreserved(config -> config.withProblems(null));
    }

    @Test
    void enablingNoteExportPreservesPresenceAndAbsence() throws ConfigException {
        assertPreserved(config -> config.withExportNotes(true));
    }
}
