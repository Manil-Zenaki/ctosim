package ctosim;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class SimulationConfigBackCheckValidationTest {
    private static final String SOURCE = "survey-checks.json";
    private static final List<String> ARRAYS = List.of("type1", "type2", "type3", "same", "own");
    private static final List<String> TYPES = List.of("type1", "type2", "type3");

    private static String member(String key, String value) {
        return "\"" + key + "\":" + value;
    }

    private static void assertDiagnostic(ConfigException error, String source, String path) {
        String message = error.getMessage();
        assertNotNull(message);
        assertTrue(message.contains(source), message);
        String detail = message.replace(source, "");
        assertTrue(Pattern.compile("(?<!\\w)" + Pattern.quote(path) + "(?!\\w)")
                .matcher(detail).find(), () -> "Expected " + path + " in " + message);
        assertTrue(detail.replace(path, "").matches("(?s).*[\\p{L}<>=≤≥].*"),
                () -> "Expected an explanation in " + message);
    }

    private static void rejectRoot(String members, String path) {
        var error = assertThrows(ConfigException.class,
                () -> SimulationConfig.parse("{" + members + "}", SOURCE), members);
        assertDiagnostic(error, SOURCE, path);
    }

    private static void reject(String members, String relativePath) {
        rejectRoot("\"backcheck\":{" + members + "}", "backcheck." + relativePath);
    }

    @Test
    void loadIdentifiesFileAndOffendingMatchEntry() throws URISyntaxException {
        var path = Path.of(getClass().getResource("/simulation-config/backcheck/bad-match.json").toURI());
        var error = assertThrows(ConfigException.class, () -> SimulationConfig.load(path));
        assertDiagnostic(error, path.toString(), "backcheck.match.a11");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "false", "0", "\"yes\"", "[]"})
    void backcheckMustBeAnObject(String value) {
        rejectRoot(member("backcheck", value), "backcheck");
    }

    @ParameterizedTest
    @ValueSource(strings = {"backCheck", "backchecks", "backchecker", "type1", "minDays"})
    void onlyTheSpecifiedTopLevelSpellingIsAdded(String key) {
        rejectRoot(member(key, "{}"), key);
    }

    @ParameterizedTest
    @ValueSource(strings = {"sharee", "minDay", "Type1", "rate1", "backCheckers", "seed"})
    void unknownPlanMembersAreErrors(String key) {
        reject(member(key, "1"), key);
    }

    @ParameterizedTest
    @ValueSource(strings = {"type0", "type4", "Type2", "rate1", "share"})
    void ratesHasAClosedSetOfKeys(String key) {
        reject("\"rates\":{\"type1\":0.5," + member(key, "0.1") + "}", "rates." + key);
    }

    static Stream<Arguments> wrongMemberTypes() {
        var cases = Stream.<Arguments>builder();
        for (String key : List.of("share", "minDays", "maxDays", "backcheckers")) {
            for (String value : List.of("null", "\"1\"", "true", "[]", "{}")) {
                cases.add(arguments(key, value));
            }
        }
        for (String key : ARRAYS) {
            for (String value : List.of("null", "\"q\"", "true", "1", "{}")) {
                cases.add(arguments(key, value));
            }
        }
        for (String key : List.of("match", "rates")) {
            for (String value : List.of("null", "\"q\"", "false", "1", "[]")) {
                cases.add(arguments(key, value));
            }
        }
        return cases.build();
    }

    @ParameterizedTest
    @MethodSource("wrongMemberTypes")
    void optionalMembersStillRequireTheirDeclaredJsonType(String key, String value) {
        reject(member(key, value), key);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "-0.001", "0", "-0.0", "1.000001", "2", "1e400"})
    void shareExcludesZeroAndValuesOutsideTheUnitInterval(String value) {
        reject(member("share", value), "share");
    }

    static Stream<Arguments> badRates() {
        return TYPES.stream().flatMap(key ->
                Stream.of("null", "\"0.1\"", "true", "[]", "{}", "-0.00001", "1.00001", "1e400")
                        .map(value -> arguments(key, value)));
    }

    @ParameterizedTest
    @MethodSource("badRates")
    void eachRateMustBeANumberBetweenZeroAndOne(String key, String value) {
        reject("\"rates\":{" + member(key, value) + "}", "rates." + key);
    }

    @ParameterizedTest
    @CsvSource({"minDays,-1", "minDays,366", "maxDays,-1", "maxDays,366",
                "backcheckers,-1", "backcheckers,0", "backcheckers,10001"})
    void integerBoundsAreEnforced(String key, String value) {
        reject(member(key, value), key);
    }

    static Stream<Arguments> invalidIntegers() {
        return Stream.of("minDays", "maxDays", "backcheckers").flatMap(key ->
                Stream.of("1.5", "15e-1", "1.00000000000000000001", "4294967297", "1e30")
                        .map(value -> arguments(key, value)));
    }

    @ParameterizedTest
    @MethodSource("invalidIntegers")
    void integerChecksPrecedeRoundingAndNarrowing(String key, String value) {
        reject(member(key, value), key);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"minDays\":8", "\"minDays\":5,\"maxDays\":4",
                            "\"maxDays\":0,\"minDays\":1"})
    void invertedRangeIsReportedAtExplicitMinimumRegardlessOfFileOrder(String members) {
        reject(members, "minDays");
    }

    @Test
    void maximumBelowImplicitMinimumIsReportedAtMaximum() {
        reject("\"maxDays\":0", "maxDays");
    }

    static Stream<String> invalidStrings() {
        return Stream.of("\"\"", "\" \"", "\" q\"", "\"q \"", "\"\\tq\"", "\"q\\t\"",
                "\"\\rq\"", "\"q\\r\"", "\"\\nq\"", "\"q\\n\"", "\"\\fq\"", "\"q\\f\"",
                "\"\\u0020q\"");
    }

    static Stream<String> invalidNames() {
        return Stream.concat(invalidStrings(), Stream.of("null", "1", "false", "[]", "{}"));
    }

    static Stream<Arguments> badArrayItems() {
        return ARRAYS.stream().flatMap(key -> invalidNames().map(value -> arguments(key, value)));
    }

    @ParameterizedTest
    @MethodSource("badArrayItems")
    void everyQuestionListReportsTheBadItemsZeroBasedIndex(String key, String value) {
        reject(member(key, "[\"a\",\"b\"," + value + "]"), key + "[2]");
    }

    @ParameterizedTest
    @MethodSource("invalidNames")
    void backcheckerMustBeAValidName(String value) {
        reject(member("backchecker", value), "backchecker");
    }

    @ParameterizedTest
    @MethodSource("invalidNames")
    void matchValuesMustBeValidMainFormNames(String value) {
        reject("\"match\":{\"x\":\"y\",\"a11\":" + value + "}", "match.a11");
    }

    @ParameterizedTest
    @MethodSource("invalidStrings")
    void matchKeysMustBeValidBackCheckNames(String key) {
        reject("\"match\":{" + key + ":\"main\"}", "match");
    }

    @ParameterizedTest
    @ValueSource(strings = {"type1", "type2", "type3", "same", "own"})
    void nonAdjacentDecodedDuplicatesAreReportedAtTheSecondOccurrence(String key) {
        reject(member(key, "[\"q\",\"other\",\"\\u0071\"]"), key + "[2]");
    }

    @ParameterizedTest
    @CsvSource({"type1,type2", "type1,type3", "type2,type3"})
    void classificationConflictsAreReportedInTableOrder(String earlier, String later) {
        String first = member(earlier, "[\"q\"]");
        String second = member(later, "[\"other\",\"\\u0071\"]");
        reject(second + "," + first, later + "[1]");
        reject(first + "," + second, later + "[1]");
    }

    private static String namingQuestion(String key) {
        return member(key, key.equals("match") ? "{\"q\":\"main\"}" : "[\"q\"]");
    }

    @ParameterizedTest
    @ValueSource(strings = {"type1", "type2", "type3", "match", "same"})
    void ownCannotAlsoNameAClassifiedMappedOrExactQuestion(String earlier) {
        String own = "\"own\":[\"independent\",\"\\u0071\"]";
        reject(own + "," + namingQuestion(earlier), "own[1]");
        reject(namingQuestion(earlier) + "," + own, "own[1]");
    }

    @ParameterizedTest
    @ValueSource(strings = {"type1", "type2", "type3", "match", "same", "own"})
    void backcheckerIsExclusiveAndAlwaysLastInTableOrder(String earlier) {
        String checker = "\"backchecker\":\"\\u0071\"";
        reject(checker + "," + namingQuestion(earlier), "backchecker");
        reject(namingQuestion(earlier) + "," + checker, "backchecker");
    }

    private static ConfigException syntaxFailure(String json, int line) {
        var error = assertThrows(ConfigException.class, () -> SimulationConfig.parse(json, SOURCE));
        String message = error.getMessage();
        assertNotNull(message);
        assertTrue(message.contains(SOURCE), message);
        assertTrue(Pattern.compile("\\b" + line + "\\b").matcher(message).find(), message);
        return error;
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"backcheck\":{},\n\"backcheck\":{\"share\":1}",
            "\"backcheck\":{\"share\":0.3,\n\"share\":0.5}",
            "\"backcheck\":{\"type1\":[\"q\"],\n\"type1\":[\"r\"]}",
            "\"backcheck\":{\"rates\":{\"type2\":0.3,\n\"type2\":0.4}}",
            "\"backcheck\":{\"match\":{\"a\":\"q\",\n\"\\u0061\":\"r\"}}"
    })
    void repeatedObjectKeysAreSyntaxErrorsAtTheLineOfRepetition(String members) {
        syntaxFailure("{\n\n\n\n" + members + "\n}", 6);
    }

    @Test
    void syntaxErrorInsidePlanIncludesLineAndUnderlyingCause() {
        var error = syntaxFailure("{\n\"backcheck\":{\n\"type1\":[\n\"a\",\n@\n]}}", 5);
        assertNotNull(error.getCause());
    }
}
