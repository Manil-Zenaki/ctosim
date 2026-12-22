package ctosim;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulationConfigTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulationConfigRepairsTest {
    private static final String PLAN = """
            {"repairs":[
              {"blocker":"z","fix":["third","first","second"]},
              {"blocker":"*"},
              {"blocker":"a"}
            ]}
            """;
    private static final List<RepairRule> RULES = List.of(
            new RepairRule("z", List.of("third", "first", "second")),
            new RepairRule("*", List.of()),
            new RepairRule("a", List.of()));

    @Test
    void defaultsHaveNoRepairs() {
        assertEmptyAndUnmodifiable(SimulationConfig.defaults());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"repairs\":[]}"})
    void omittedAndExplicitlyEmptyRepairsGiveAnUnmodifiableEmptyList(String json) throws ConfigException {
        assertEmptyAndUnmodifiable(parse(json));
    }

    private static void assertEmptyAndUnmodifiable(SimulationConfig config) {
        List<RepairRule> rules = config.repairs();
        assertEquals(List.of(), rules);
        assertThrows(UnsupportedOperationException.class, () -> rules.add(RULES.get(0)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"*", "unlisted_question"})
    void aSingleBlockerWithoutFixHasAnUnmodifiableEmptyPreferenceList(String name) throws ConfigException {
        var rules = parse("{\"repairs\":[{\"blocker\":" + quote(name) + "}]}").repairs();
        assertEquals(List.of(new RepairRule(name, List.of())), rules);
        assertThrows(UnsupportedOperationException.class, () -> rules.get(0).fix().add("extra"));
    }

    @Test
    void parseKeepsBothOrdersIncludingNamedBlockersAfterTheWildcard() throws ConfigException {
        assertEquals(RULES, parse("\uFEFF" + PLAN).repairs());
    }

    private static Path fixture(String file) throws URISyntaxException {
        return Path.of(SimulationConfigRepairsTest.class
                .getResource("/ctosim/simulation-config/" + file).toURI());
    }

    @Test
    void loadReadsUtf8NamesAndAllowsFixBeforeBlocker() throws Exception {
        var config = SimulationConfig.load(fixture("repairs-ordered.json"));
        assertEquals(List.of(
                new RepairRule("check_total", List.of("n_total")),
                new RepairRule("*", List.of()),
                new RepairRule("balance", List.of("zéro", "人数", "a")),
                new RepairRule("age", List.of())), config.repairs());
    }

    @Test
    void loadReportsTheFileAndTheLaterRepeatedPreference() throws URISyntaxException {
        var path = fixture("repairs-invalid.json");
        var error = assertThrows(ConfigException.class, () -> SimulationConfig.load(path));
        assertDiagnostic(error, path.toString(), "repairs[1].fix[2]");
    }

    @Test
    void namesKeepInternalWhitespacePunctuationAndDecodedUnicodeWithoutFormLookup() throws ConfigException {
        var config = parse("""
                {"repairs":[{"blocker":"9.\\u00e9 /村\\t?", "fix":["a\\nb", "x [2]", "🚲"]}]}
                """);
        RepairRule rule = config.repairs().get(0);
        assertEquals("9.é /村\t?", rule.blocker());
        assertEquals(List.of("a\nb", "x [2]", "🚲"), rule.fix());
    }

    @Test
    void neitherNameHasAnIdentifierLengthLimit() throws ConfigException {
        String prefix = "x".repeat(4096);
        String json = "{\"repairs\":[{\"blocker\":" + quote(prefix + "1")
                + ",\"fix\":[" + quote(prefix + "2") + "]}]}";
        assertEquals(List.of(new RepairRule(prefix + "1", List.of(prefix + "2"))), parse(json).repairs());
    }

    @Test
    void comparisonsUseExactDecodedStrings() throws ConfigException {
        var config = parse("""
                {"repairs":[
                  {"blocker":"Age","fix":["age","AGE","é","e\\u0301"]},
                  {"blocker":"aGe"}
                ]}
                """);
        assertEquals(List.of(
                new RepairRule("Age", List.of("age", "AGE", "é", "e\u0301")),
                new RepairRule("aGe", List.of())), config.repairs());
    }

    @Test
    void differentBlockersCanShareAFix() throws ConfigException {
        var config = parse("""
                {"repairs":[{"blocker":"low","fix":["age"]},{"blocker":"high","fix":["age"]}]}
                """);
        assertEquals(List.of(new RepairRule("low", List.of("age")),
                new RepairRule("high", List.of("age"))), config.repairs());
    }

    @Test
    void namedBlockerAllowsLiteralStarAsAFix() throws ConfigException {
        var config = parse("""
                {"repairs":[{"blocker":"a*", "fix":["*"]}]}
                """);
        assertEquals(List.of(new RepairRule("a*", List.of("*"))), config.repairs());
    }

    private static void assertPlanPreserved(SimulationConfig config) {
        List<RepairRule> rules = config.repairs();
        assertEquals(RULES, rules);
        assertAll(
                () -> assertThrows(UnsupportedOperationException.class, () -> rules.add(RULES.get(0))),
                () -> assertThrows(UnsupportedOperationException.class, () -> rules.set(0, RULES.get(1))),
                () -> assertThrows(UnsupportedOperationException.class, () -> rules.remove(0)));
        for (RepairRule rule : rules) {
            List<String> fix = rule.fix();
            assertThrows(UnsupportedOperationException.class, () -> fix.add("extra"));
            if (!fix.isEmpty()) {
                assertThrows(UnsupportedOperationException.class, () -> fix.set(0, "replacement"));
                assertThrows(UnsupportedOperationException.class, () -> fix.remove(0));
            }
        }
    }

    @Test
    void parsedRulesAndEveryPreferenceListAreUnmodifiable() throws ConfigException {
        assertPlanPreserved(parse(PLAN));
    }

    @Test
    void seedCopyPreservesRepairs() throws ConfigException {
        assertPlanPreserved(parse(PLAN).withSeed(723));
    }

    @Test
    void submissionsCopyPreservesRepairs() throws ConfigException {
        assertPlanPreserved(parse(PLAN).withSubmissions(839));
    }

    @Test
    void addingAndClearingProblemsPreservesRepairs() throws ConfigException {
        var withProblems = parse(PLAN).withProblems(ProblemRates.defaults());
        assertPlanPreserved(withProblems);
        assertPlanPreserved(withProblems.withProblems(null));
    }

    @Test
    void directConstructionDoesNotValidateOrDeduplicatePreferences() {
        var invalid = List.of("*", " bad", "*");
        var rule = new RepairRule("*", invalid);
        assertEquals("*", rule.blocker());
        assertEquals(invalid, rule.fix());
    }

    @Test
    void directConstructionKeepsNullComponents() {
        var rule = new RepairRule(null, null);
        assertNull(rule.blocker());
        assertNull(rule.fix());
    }
}
