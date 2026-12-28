package ctosim;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SimulationConfigBackCheckTest {
    private static Path fixture(String file) throws URISyntaxException {
        return Path.of(SimulationConfigBackCheckTest.class
                .getResource("/simulation-config/backcheck/" + file).toURI());
    }

    private static BackCheckPlan plan(String members) throws ConfigException {
        return SimulationConfig.parse("{\"backcheck\":{" + members + "}}", "survey.json")
                .backCheck().orElseThrow();
    }

    @Test
    void omissionDoesNotInstallADefaultPlan() throws ConfigException {
        assertEquals(Optional.empty(), SimulationConfig.defaults().backCheck());
        assertEquals(Optional.empty(), SimulationConfig.parse("{}", "empty").backCheck());
        assertEquals(Optional.empty(), SimulationConfig.parse("{\"id\":\"hh\"}", "other").backCheck());
    }

    @Test
    void emptyObjectInstallsTheDocumentedDefaults() throws ConfigException {
        var expected = new BackCheckPlan(0.15, 1, 7, 2, List.of(), List.of(), List.of(),
                0.05, 0.10, 0.20, Map.of(), List.of(), List.of(), Optional.empty());
        assertEquals(expected, BackCheckPlan.defaults());
        assertEquals(expected, plan(""));
    }

    @Test
    void explicitEmptyArraysAndObjectsAreAllowed() throws ConfigException {
        assertEquals(BackCheckPlan.defaults(), plan("""
                "type1":[], "type2":[], "type3":[], "rates":{}, "match":{}, "same":[], "own":[]
                """));
    }

    @Test
    void parseAndLoadKeepAllSettingsAndFileOrder() throws Exception {
        Path path = fixture("full.json");
        var expected = new BackCheckPlan(0.37, 14, 28, 17,
                List.of("第2問", "A"), List.of("plots", "a11"), List.of("zone", "age"),
                0.91, 0.42, 0.13,
                Map.of("z_id", "survey id", "a11", "s3q1_plots", "type1", "original"),
                List.of("z_id", "a_id"), List.of("visit_time", "agent_notes"), Optional.of("Agent № 7"));
        for (var config : List.of(SimulationConfig.load(path),
                SimulationConfig.parse(Files.readString(path), "in-memory"))) {
            var actual = config.backCheck().orElseThrow();
            assertEquals(expected, actual);
            assertEquals(List.of("z_id", "a11", "type1"), List.copyOf(actual.match().keySet()));
        }
    }

    @Test
    void everyListAndMapIsUnmodifiableIncludingEmptyDefaults() throws Exception {
        for (var p : List.of(BackCheckPlan.defaults(), plan(""),
                SimulationConfig.load(fixture("full.json")).backCheck().orElseThrow())) {
            for (var names : List.of(p.type1(), p.type2(), p.type3(), p.same(), p.own())) {
                assertThrows(UnsupportedOperationException.class, () -> names.add("extra"));
                if (!names.isEmpty()) {
                    assertThrows(UnsupportedOperationException.class, () -> names.set(0, "replacement"));
                }
            }
            assertThrows(UnsupportedOperationException.class, () -> p.match().put("extra", "field"));
            if (!p.match().isEmpty()) {
                var entry = p.match().entrySet().iterator().next();
                assertThrows(UnsupportedOperationException.class, () -> entry.setValue("replacement"));
                assertThrows(UnsupportedOperationException.class, () -> p.match().keySet().remove("a11"));
            }
        }
    }

    @Test
    void everyCopyPreservesPresenceSettingsAndMatchOrder() throws Exception {
        for (var original : List.of(SimulationConfig.defaults(), SimulationConfig.parse(
                "{\"backcheck\":{}}", "empty-plan"), SimulationConfig.load(fixture("full.json")))) {
            var before = original.backCheck();
            var keys = before.map(p -> List.copyOf(p.match().keySet()));
            for (var copy : List.of(original.withSeed(73), original.withSubmissions(83),
                    original.withProblems(ProblemRates.defaults()), original.withProblems(null),
                    original.withExportNotes(true), original.withExportNotes(false))) {
                assertEquals(before, copy.backCheck());
                assertEquals(keys, copy.backCheck().map(p -> List.copyOf(p.match().keySet())));
            }
            assertEquals(before, original.backCheck());
        }
    }

    @ParameterizedTest
    @CsvSource({"type1, 0, 0, 0.10, 0.20", "type2, 0, 0.05, 0, 0.20", "type3, 0, 0.05, 0.10, 0",
                "type1, 1, 1, 0.10, 0.20", "type2, 1, 0.05, 1, 0.20", "type3, 1, 0.05, 0.10, 1"})
    void oneRateCanBeSetToEitherEndpointWithoutAnyClassifiedQuestions(
            String key, int value, double r1, double r2, double r3) throws ConfigException {
        var p = plan("\"rates\":{\"" + key + "\":" + value + "}");
        assertEquals(r1, p.rate1());
        assertEquals(r2, p.rate2());
        assertEquals(r3, p.rate3());
    }

    @Test
    void rateUsesOneBasedTypeNumbersAndThePlansOwnRates() throws ConfigException {
        var p = plan("\"rates\":{\"type3\":0.7,\"type2\":0.8,\"type1\":0.9}");
        assertEquals(0.9, p.rate(1));
        assertEquals(0.8, p.rate(2));
        assertEquals(0.7, p.rate(3));
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 0, 4, Integer.MAX_VALUE})
    void invalidRateTypeIsAnArgumentError(int type) {
        assertThrows(IllegalArgumentException.class, () -> BackCheckPlan.defaults().rate(type));
    }

    @Test
    void directConstructionDoesNotValidateOrNormalizeConfigurationValues() {
        var names = List.of(" invalid", " invalid");
        var p = new BackCheckPlan(-1, 366, -1, 0, names, names, names,
                -2, 3, 4, Map.of("", ""), names, names, Optional.of(""));
        assertEquals(-1.0, p.share());
        assertEquals(366, p.minDays());
        assertEquals(-1, p.maxDays());
        assertEquals(0, p.backcheckers());
        assertEquals(-2.0, p.rate(1));
        assertEquals(3.0, p.rate(2));
        assertEquals(4.0, p.rate(3));
        assertEquals(names, p.type1());
        assertEquals(names, p.type2());
        assertEquals(names, p.type3());
        assertEquals(names, p.same());
        assertEquals(names, p.own());
        assertEquals(Map.of("", ""), p.match());
        assertEquals(Optional.of(""), p.backchecker());
    }

    @ParameterizedTest
    @CsvSource({"0,0", "0,365", "365,365", "7.0,7e0", "12e1,120.00"})
    void dayRangeIsInclusiveAndAcceptsIntegralJsonNumbers(String min, String max) throws ConfigException {
        var p = plan("\"maxDays\":" + max + ",\"minDays\":" + min);
        assertEquals((int) Double.parseDouble(min), p.minDays());
        assertEquals((int) Double.parseDouble(max), p.maxDays());
    }

    @Test
    void eitherDayLimitCanEqualTheOtherLimitsDefault() throws ConfigException {
        var minOnly = plan("\"minDays\":7");
        assertEquals(7, minOnly.minDays());
        assertEquals(7, minOnly.maxDays());
        var maxOnly = plan("\"maxDays\":1");
        assertEquals(1, maxOnly.minDays());
        assertEquals(1, maxOnly.maxDays());
    }

    @ParameterizedTest
    @CsvSource({"1,1", "10000,10000", "1.0,1", "1e4,10000"})
    void checkerCountIncludesBothLimits(String json, int count) throws ConfigException {
        assertEquals(count, plan("\"backcheckers\":" + json).backcheckers());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "1e-12", "0.0003", "0.999999999"})
    void shareMayBeOneOrArbitrarilySmallAndPositive(String json) throws ConfigException {
        assertEquals(Double.parseDouble(json), plan("\"share\":" + json).share());
    }

    @Test
    void backcheckerAloneDoesNotChangeTheCheckerCount() throws ConfigException {
        var p = plan("\"backchecker\":\"who\"");
        assertEquals(Optional.of("who"), p.backchecker());
        assertEquals(2, p.backcheckers());
    }

    @Test
    void namesAreDecodedExactlyWithoutFormLookupOrIdentifierGrammar() throws ConfigException {
        var p = plan("""
                "type1":["A", "a", "a\\tb", "x.y", "é", "e\\u0301"],
                "type2":["a b"], "type3":["*"], "same":["未知"],
                "match":{"\\u00e9":"main / سؤال"}, "own":["? #1"], "backchecker":"9/人"
                """);
        assertEquals(List.of("A", "a", "a\tb", "x.y", "é", "e\u0301"), p.type1());
        assertEquals(List.of("a b"), p.type2());
        assertEquals(List.of("*"), p.type3());
        assertEquals(List.of("未知"), p.same());
        assertEquals(Map.of("é", "main / سؤال"), p.match());
        assertEquals(List.of("? #1"), p.own());
        assertEquals(Optional.of("9/人"), p.backchecker());
    }

    @Test
    void questionNamesHaveNoIdentifierLengthLimit() throws ConfigException {
        String name = "q".repeat(4096);
        assertEquals(List.of(name), plan("\"own\":[\"" + name + "\"]").own());
    }

    @Test
    void classifiedQuestionsMayAlsoBeExactAndMapped() throws ConfigException {
        var p = plan("""
                "type1":["x"], "type2":["y"], "type3":["z"],
                "same":["z","x","y"], "match":{"x":"a","y":"b","z":"c"}
                """);
        assertEquals(List.of("x"), p.type1());
        assertEquals(List.of("y"), p.type2());
        assertEquals(List.of("z"), p.type3());
        assertEquals(List.of("z", "x", "y"), p.same());
        assertEquals(Map.of("x", "a", "y", "b", "z", "c"), p.match());
    }

    @Test
    void mainFormNamesDoNotConflictWithOwnOrBackchecker() throws ConfigException {
        var p = plan("""
                "own":["date"], "backchecker":"agent",
                "match":{"when":"date", "who":"agent", "another":"date"}
                """);
        assertEquals(Map.of("when", "date", "who", "agent", "another", "date"), p.match());
        assertEquals(List.of("date"), p.own());
        assertEquals(Optional.of("agent"), p.backchecker());
    }
}
