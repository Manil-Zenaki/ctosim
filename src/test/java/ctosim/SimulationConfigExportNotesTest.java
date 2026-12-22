package ctosim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class SimulationConfigExportNotesTest {
    private static final String FIXTURES = "/simulation-config/notes/";

    private static Path fixture(String name) throws Exception {
        return Path.of(Objects.requireNonNull(
                SimulationConfigExportNotesTest.class.getResource(FIXTURES + name)).toURI());
    }

    @Test
    void defaultsLeaveNoteExportOff() {
        assertFalse(SimulationConfig.defaults().exportNotes());
    }

    @Test
    void anEmptyObjectLeavesNoteExportOff() throws ConfigException {
        assertFalse(SimulationConfig.parse("{}", "empty.json").exportNotes());
    }

    @ParameterizedTest
    @CsvSource({"enabled.json,true", "only-flag.json,true", "disabled.json,false", "omitted.json,false"})
    void parseReadsOnlyTheTopLevelFlag(String name, boolean expected) throws Exception {
        assertEquals(expected, SimulationConfig.parse(Files.readString(fixture(name)), name).exportNotes());
    }

    @ParameterizedTest
    @CsvSource({"enabled.json,true", "only-flag.json,true", "disabled.json,false", "omitted.json,false"})
    void loadReadsOnlyTheTopLevelFlag(String name, boolean expected) throws Exception {
        assertEquals(expected, SimulationConfig.load(fixture(name)).exportNotes());
    }

    @ParameterizedTest
    @CsvFileSource(resources = FIXTURES + "invalid.csv", delimiter = '|', quoteCharacter = '\'')
    void parseRejectsInvalidValuesDuplicatesAndMisplacedKeys(String path, String json) {
        String source = "enqu\u00eate-04.json";
        ConfigException error = assertThrows(ConfigException.class,
                () -> SimulationConfig.parse(json, source));
        assertDiagnostic(error, source, path);
    }

    @Test
    void loadReportsTheFileAndKeyForAQuotedBoolean() throws Exception {
        Path file = fixture("quoted.json");
        ConfigException error = assertThrows(ConfigException.class, () -> SimulationConfig.load(file));
        assertDiagnostic(error, file.toString(), "exportNotes");
    }

    @Test
    void invalidBooleanSyntaxReportsTheSourceAndFailingLine() throws Exception {
        String source = "bad-token.json";
        String json = Files.readString(fixture(source));
        ConfigException error = assertThrows(ConfigException.class,
                () -> SimulationConfig.parse(json, source));
        String message = error.getMessage();
        assertNotNull(message);
        assertTrue(message.contains(source), message);
        assertTrue(Pattern.compile("\\b2\\b").matcher(message).find(), message);
    }

    private static void assertDiagnostic(ConfigException error, String source, String path) {
        String message = error.getMessage();
        assertNotNull(message);
        assertTrue(message.contains(source), message);
        String detail = message.replace(source, "");
        assertTrue(Pattern.compile("\\b" + Pattern.quote(path) + "\\b")
                .matcher(detail).find(), message);
        assertTrue(detail.replace(path, "").codePoints().anyMatch(Character::isLetter),
                "Expected an explanation alongside the source and path in " + message);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void changingTheFlagLeavesTheReceiverUnchanged(boolean initial) throws Exception {
        SimulationConfig original = SimulationConfig.load(fixture(initial ? "enabled.json" : "disabled.json"));
        SimulationConfig changed = original.withExportNotes(!initial);
        assertNotSame(original, changed);
        assertEquals(!initial, changed.exportNotes());
        assertEquals(initial, original.exportNotes());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void requestingTheCurrentValueStillMakesACopy(boolean flag) throws Exception {
        SimulationConfig original = SimulationConfig.load(fixture(flag ? "enabled.json" : "disabled.json"));
        SimulationConfig copy = original.withExportNotes(flag);
        assertNotSame(original, copy);
        assertEquals(flag, copy.exportNotes());
        assertEquals(flag, original.exportNotes());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void seedCopiesKeepTheFlag(boolean flag) {
        SimulationConfig config = SimulationConfig.defaults().withExportNotes(flag);
        assertEquals(flag, config.withSeed(-7).exportNotes());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void submissionCopiesKeepTheFlag(boolean flag) {
        SimulationConfig config = SimulationConfig.defaults().withExportNotes(flag);
        assertEquals(flag, config.withSubmissions(1).exportNotes());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void addingProblemsKeepsTheFlag(boolean flag) {
        SimulationConfig config = SimulationConfig.defaults().withExportNotes(flag);
        assertEquals(flag, config.withProblems(ProblemRates.defaults()).exportNotes());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void clearingProblemsKeepsTheFlag(boolean flag) throws Exception {
        SimulationConfig config = SimulationConfig.load(fixture("enabled.json")).withExportNotes(flag);
        assertEquals(flag, config.withProblems(null).exportNotes());
    }

    @Test
    void enablingNoteExportAloneLeavesAllOtherSettingsAtTheirDefaults() {
        SimulationConfig original = SimulationConfig.defaults();
        SimulationConfig enabled = original.withExportNotes(true);
        assertTrue(enabled.exportNotes());
        assertFalse(original.exportNotes());
        assertOtherSettings(SimulationConfig.defaults(), enabled);
    }

    @Test
    void togglingOffAndBackOnKeepsEveryOtherSettingInEachGeneration() throws Exception {
        Path file = fixture("enabled.json");
        // Read independently so mutations of the receiver cannot change the expected settings.
        SimulationConfig expected = SimulationConfig.load(file);
        SimulationConfig original = SimulationConfig.load(file);
        SimulationConfig disabled = original.withExportNotes(false);
        SimulationConfig restored = disabled.withExportNotes(true);
        assertTrue(original.exportNotes());
        assertFalse(disabled.exportNotes());
        assertTrue(restored.exportNotes());
        assertOtherSettings(expected, original);
        assertOtherSettings(expected, disabled);
        assertOtherSettings(expected, restored);
    }

    private static void assertOtherSettings(SimulationConfig expected, SimulationConfig actual) {
        assertEquals(expected.seed(), actual.seed(), "seed");
        assertEquals(expected.submissions(), actual.submissions(), "submissions");
        assertEquals(expected.start(), actual.start(), "start");
        assertEquals(expected.fieldworkDays(), actual.fieldworkDays(), "fieldworkDays");
        assertEquals(expected.missingRate(), actual.missingRate(), "missingRate");
        assertEquals(expected.specialRate(), actual.specialRate(), "specialRate");
        assertEquals(expected.specialValues(), actual.specialValues(), "specialValues");
        assertEquals(expected.repeatMin(), actual.repeatMin(), "repeatMin");
        assertEquals(expected.repeatMax(), actual.repeatMax(), "repeatMax");
        assertEquals(expected.integerRange(), actual.integerRange(), "integerRange");
        assertEquals(expected.decimalRange(), actual.decimalRange(), "decimalRange");
        assertEquals(expected.timeZone(), actual.timeZone(), "timeZone");
        assertEquals(expected.enumerators(), actual.enumerators(), "enumerators");
        assertEquals(expected.speedViolationRate(), actual.speedViolationRate(), "speedViolationRate");
        assertEquals(List.copyOf(expected.profiles().entrySet()), List.copyOf(actual.profiles().entrySet()), "profiles");
        assertEquals(expected.area(), actual.area(), "area");
        assertEquals(List.copyOf(expected.textPools().entrySet()), List.copyOf(actual.textPools().entrySet()), "textPools");
        assertEquals(expected.id(), actual.id(), "id");
        assertEquals(expected.interviewsPerDay(), actual.interviewsPerDay(), "interviewsPerDay");
        assertEquals(expected.problems(), actual.problems(), "problems");
        assertEquals(expected.consent(), actual.consent(), "consent");
        assertEquals(expected.villages(), actual.villages(), "villages");
        assertEquals(expected.dontKnowCodes(), actual.dontKnowCodes(), "dontKnowCodes");
        assertEquals(expected.refuseCodes(), actual.refuseCodes(), "refuseCodes");
        assertEquals(expected.otherCodes(), actual.otherCodes(), "otherCodes");
        assertEquals(expected.otherRate(), actual.otherRate(), "otherRate");
        assertEquals(expected.formUpdate(), actual.formUpdate(), "formUpdate");
        assertEquals(expected.visits(), actual.visits(), "visits");
        assertEquals(expected.corrections(), actual.corrections(), "corrections");
        assertEquals(expected.repairs(), actual.repairs(), "repairs");
        assertEquals(List.copyOf(expected.overriddenFields()), List.copyOf(actual.overriddenFields()), "fields");
        for (String name : expected.overriddenFields()) {
            assertOverride(name, expected.field(name).orElseThrow(), actual.field(name).orElseThrow());
        }
    }

    // FieldOverride has no specified value equality, including inside OverrideRule.
    private static void assertOverride(String name, FieldOverride expected, FieldOverride actual) {
        assertEquals(expected.value(), actual.value(), name + ".value");
        assertEquals(expected.range(), actual.range(), name + ".range");
        assertEquals(List.copyOf(expected.weights().entrySet()), List.copyOf(actual.weights().entrySet()),
                name + ".weights");
        assertEquals(expected.texts(), actual.texts(), name + ".texts");
        assertEquals(expected.missingRate(), actual.missingRate(), name + ".missingRate");
        assertEquals(expected.distribution(), actual.distribution(), name + ".distribution");
        assertEquals(expected.expression(), actual.expression(), name + ".expr");
        assertEquals(expected.area(), actual.area(), name + ".area");
        assertEquals(expected.rules().size(), actual.rules().size(), name + ".when");
        for (int i = 0; i < expected.rules().size(); i++) {
            OverrideRule left = expected.rules().get(i);
            OverrideRule right = actual.rules().get(i);
            String rule = name + ".when[" + i + "]";
            assertEquals(left.condition(), right.condition(), rule + ".if");
            assertOverride(rule, left.override(), right.override());
        }
    }
}
