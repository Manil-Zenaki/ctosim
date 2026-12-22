package ctosim;

import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulationConfigTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulationConfigRepairErrorsTest {
    private static void reject(String json, String path) {
        var error = assertThrows(ConfigException.class, () -> parse(json), json);
        assertDiagnostic(error, SOURCE, path);
        // A child location such as fix[0] must not pass a check for fix.
        var exact = Pattern.compile("(?<!\\w)" + Pattern.quote(path) + "(?!\\w|\\[|\\.\\w)");
        assertTrue(exact.matcher(error.getMessage()).find(),
                () -> "Expected " + path + " in: " + error.getMessage());
    }

    private static void rejectRules(String elements, String suffix) {
        reject("{\"repairs\":[" + elements + "]}", "repairs" + suffix);
    }

    private static void rejectDuplicateKey(String json, int line) {
        var error = assertThrows(ConfigException.class, () -> parse(json), json);
        assertDiagnostic(error, SOURCE, null);
        assertTrue(Pattern.compile("\\b" + line + "\\b").matcher(error.getMessage()).find(),
                () -> "Expected line " + line + " in: " + error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "true", "0", "\"[]\"", "{\"blocker\":\"a\"}"})
    void repairsMustBeAnArray(String value) {
        reject("{\"repairs\":" + value + "}", "repairs");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "false", "4", "\"*\"", "[]"})
    void everyElementMustBeAnObject(String value) {
        rejectRules("{\"blocker\":\"q\"}," + value, "[1]");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"fix\":[\"n\"]}"})
    void missingBlockerPointsToTheObject(String rule) {
        rejectRules(rule, "[0]");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "true", "3", "[]", "{}"})
    void blockerMustBeAString(String value) {
        rejectRules("{\"blocker\":" + value + "}", "[0].blocker");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "false", "2", "\"field\"", "{}", "[]"})
    void explicitFixMustBeANonemptyArray(String value) {
        rejectRules("{\"blocker\":\"a\",\"fix\":" + value + "}", "[0].fix");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "false", "12", "[\"nested\"]", "{}"})
    void evenLaterPreferencesMustBeStrings(String value) {
        rejectRules("{\"blocker\":\"q\",\"fix\":[\"x\",\"y\"," + value + "]}", "[0].fix[2]");
    }

    private static Stream<String> invalidNames() {
        return Stream.of("", "   ", " x", "x ", "\tx", "x\t", "\rx", "x\r",
                "\nx", "x\n", "\fx", "x\f", " *", "* ")
                .map(name -> quote(name).replace("\f", "\\f"));
    }

    @ParameterizedTest
    @MethodSource("invalidNames")
    void blockerRejectsEmptyAndUntrimmedNames(String name) {
        rejectRules("{\"blocker\":" + name + "}", "[0].blocker");
    }

    @ParameterizedTest
    @MethodSource("invalidNames")
    void fixRejectsEmptyAndUntrimmedNamesAtTheirIndex(String name) {
        rejectRules("{\"blocker\":\"q\",\"fix\":[\"first\"," + name + "]}", "[0].fix[1]");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"blocker\":\"*\",\"fix\":[\"n\"]}",
            "{\"fix\":[\"n\"],\"blocker\":\"\\u002a\"}"
    })
    void wildcardForbidsFixRegardlessOfKeyOrder(String rule) {
        rejectRules(rule, "[0].fix");
    }

    @Test
    void repeatedWildcardPointsToTheLaterBlocker() {
        rejectRules("""
                {"blocker":"*"},{"blocker":"q"},{"blocker":"*"}
                """, "[2].blocker");
    }

    @Test
    void repeatedNamedBlockerIsInvalidEvenWithDifferentPreferences() {
        rejectRules("""
                {"blocker":"check","fix":["a"]},{"blocker":"check","fix":["b"]}
                """, "[1].blocker");
    }

    @Test
    void blockerUniquenessUsesDecodedNamesAcrossNonadjacentRules() {
        rejectRules("""
                {"blocker":"café"},{"blocker":"*"},{"blocker":"caf\\u00e9"}
                """, "[2].blocker");
    }

    @Test
    void duplicatePreferencePointsToItsLaterDecodedOccurrence() {
        rejectRules("""
                {"blocker":"q","fix":["a","b","\\u0061"]}
                """, "[0].fix[2]");
    }

    @Test
    void aBlockerCannotBeItsOnlyFix() {
        rejectRules("""
                {"blocker":"total","fix":["total"]}
                """, "[0].fix[0]");
    }

    @Test
    void selfReferenceIsCheckedEvenWhenFixComesFirst() {
        rejectRules("""
                {"blocker":"other"},{"fix":["a","\\u0071"],"blocker":"q"}
                """, "[1].fix[1]");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Fix", "blockers", "seed", "repairs"})
    void onlyTheTwoExactKeysAreAllowedInsideARule(String key) {
        rejectRules("{\"blocker\":\"q\"," + quote(key) + ":1}", "[0]." + key);
    }

    @Test
    void theTopLevelRepairsKeyCannotBeRepeated() {
        rejectDuplicateKey("""
                {"repairs":[],
                 "repairs":[{"blocker":"q"}]}
                """, 2);
    }

    @Test
    void twoBlockerKeysAreInvalidEvenWithDistinctNames() {
        rejectDuplicateKey("""
                {"repairs":[
                  {"blocker":"a",
                   "blocker":"b"}
                ]}
                """, 3);
    }

    @Test
    void twoFixKeysAreInvalidEvenWithDisjointPreferences() {
        rejectDuplicateKey("""
                {"repairs":[
                  {"blocker":"q",
                   "fix":["a"],
                   "fix":["b"]}
                ]}
                """, 4);
    }

    @Test
    void aCompleteRepairsObjectCannotBeFollowedByAnotherObject() {
        var error = assertThrows(ConfigException.class, () -> parse("""
                {"repairs":[{"blocker":"q"}]} {}
                """));
        assertDiagnostic(error, SOURCE, null);
    }

    @Test
    void invalidJsonInsideFixReportsItsLineAndKeepsTheCause() {
        var error = assertThrows(ConfigException.class, () -> parse("""
                {"repairs":[
                  {"blocker":"q","fix":[
                    "a", @
                  ]}
                ]}
                """));
        assertDiagnostic(error, SOURCE, null);
        assertTrue(Pattern.compile("\\b3\\b").matcher(error.getMessage()).find(), error::getMessage);
        assertNotNull(error.getCause());
    }
}
