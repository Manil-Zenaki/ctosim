package ctosim;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class SimulationConfigInterviewLanguageTest {
    private static final String SOURCE = "interview.json";

    private static SimulationConfig parse(String json) throws ConfigException {
        return SimulationConfig.parse(json, SOURCE);
    }

    private static String setting(String jsonValue) {
        return "{\"language\":" + jsonValue + "}";
    }

    @Test
    void defaultsAndAnEmptyObjectLeaveTheChoiceToTheForm() throws ConfigException {
        assertEquals(Optional.empty(), SimulationConfig.defaults().language());
        assertEquals(Optional.empty(), parse("{}").language());
    }

    @Test
    void aFieldNamedLanguageDoesNotSelectAnInterviewLanguage() throws ConfigException {
        var config = parse("""
                {"fields":{"language":{"value":"French"}}}
                """);
        assertEquals(Optional.empty(), config.language());
        assertEquals(Optional.of("French"), config.field("language").orElseThrow().value());
    }

    @Test
    void aLanguageMayMatchAQuestionNameWithoutResolvingItAgainstAForm() throws ConfigException {
        var config = parse("""
                {"id":"French","language":"French","enumeratorQuestion":"agent"}
                """);
        assertEquals(Optional.of("French"), config.language());
        assertEquals(Optional.of("French"), config.id());
        assertEquals(Optional.of("agent"), config.withLanguage("agent").language());
    }

    private static Stream<String> validNames() {
        return Stream.of("a", "語", "French", "fReNcH", "New  Language (X-7)",
                "العربية المغربية", "Cafe\u0301", "label:en/US", "null", "123", "true",
                "x".repeat(4096) + "語");
    }

    @ParameterizedTest(name = "Valid name {index}")
    @MethodSource("validNames")
    void parsingAndCopyingKeepNamesExactlyWithoutALanguageRegistry(String name)
            throws ConfigException {
        assertEquals(Optional.of(name), parse(setting("\"" + name + "\"")).language());
        var original = SimulationConfig.defaults();
        var copy = original.withLanguage(name);
        assertEquals(Optional.of(name), copy.language());
        assertEquals(Optional.empty(), original.language());
    }

    @Test
    void parseDecodesEscapedKeySpacesQuotesAndSupplementaryCharacters() throws ConfigException {
        var config = parse("\uFEFF{\"lang\\u0075age\":\"A\\u0020\\\"B\\\" \\uD801\\uDC00\"}");
        assertEquals(Optional.of("A \"B\" \uD801\uDC00"), config.language());
    }

    @Test
    void loadReadsUtf8WithABomAndKeepsInteriorSpaces(@TempDir Path dir) throws Exception {
        var file = Files.writeString(dir.resolve(SOURCE), "\uFEFF{\"language\":\"中文  繁體\"}");
        assertEquals(Optional.of("中文  繁體"), SimulationConfig.load(file).language());
    }

    private static Stream<String> invalidNames() {
        return Stream.of("", " ", "   ", " French", "French ", "\tFrench", "French\t",
                "\rFrench", "French\r", "\nFrench", "French\n", "\fFrench", "French\f");
    }

    @ParameterizedTest
    @MethodSource("invalidNames")
    void validationAppliesToDecodedNamesAndNeverTrimsThem(String name, @TempDir Path dir)
            throws Exception {
        String escaped = name.replace("\t", "\\t")
                .replace("\r", "\\r").replace("\n", "\\n").replace("\f", "\\f");
        assertRuleError(setting("\"" + escaped + "\""), "language", dir);
    }

    @ParameterizedTest
    @MethodSource("invalidNames")
    void withLanguageRejectsInvalidNamesWithoutChangingTheReceiver(String name)
            throws ConfigException {
        var config = parse(setting("\"French\""));
        assertThrows(IllegalArgumentException.class, () -> config.withLanguage(name));
        assertEquals(Optional.of("French"), config.language());
    }

    @Test
    void nullCannotClearTheLanguage() throws ConfigException {
        var config = parse(setting("\"French\""));
        assertThrows(NullPointerException.class, () -> config.withLanguage(null));
        assertEquals(Optional.of("French"), config.language());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "true", "false", "0", "1.5", "[]", "[\"French\"]",
            "{}", "{\"name\":\"French\"}"})
    void onlyAJsonStringCanSelectALanguage(String value, @TempDir Path dir) throws Exception {
        assertRuleError(setting(value), "language", dir);
    }

    @Test
    void escapedEdgeSpacesAreRejectedAfterDecoding(@TempDir Path dir) throws Exception {
        assertRuleError(setting("\"\\u0020French\""), "language", dir);
        assertRuleError(setting("\"French\\u0020\""), "language", dir);
    }

    @Test
    void theKeyIsCaseSensitive(@TempDir Path dir) throws Exception {
        assertRuleError("{\"Language\":\"French\"}", "Language", dir);
    }

    @Test
    void languageIsNotAnOverrideOption(@TempDir Path dir) throws Exception {
        assertRuleError("""
                {"language":"French","fields":{"age":{"value":20,"language":"English"}}}
                """, "fields.age.language", dir);
    }

    private static void assertRuleError(String json, String path, Path dir) throws Exception {
        var parsed = assertThrows(ConfigException.class, () -> parse(json));
        assertDiagnostic(parsed, SOURCE, path);
        Path file = Files.writeString(dir.resolve(SOURCE), json);
        var loaded = assertThrows(ConfigException.class, () -> SimulationConfig.load(file));
        assertDiagnostic(loaded, file.toString(), path);
    }

    private static void assertDiagnostic(ConfigException error, String source, String path) {
        String message = error.getMessage();
        assertNotNull(message);
        assertTrue(message.contains(source), message);
        String detail = message.replace(source, "");
        assertTrue(detail.contains(path), message);
        assertTrue(detail.replace(path, "").codePoints().anyMatch(Character::isLetter),
                "Expected an explanation of the error in " + message);
    }

    @ParameterizedTest
    @ValueSource(strings = {"[{\"language\":\"French\"}]", "{\"language\":\"French\"} {}"})
    void selectingALanguageStillRequiresExactlyOneRootObject(String json, @TempDir Path dir)
            throws Exception {
        assertThrows(ConfigException.class, () -> parse(json));
        Path file = Files.writeString(dir.resolve(SOURCE), json);
        assertThrows(ConfigException.class, () -> SimulationConfig.load(file));
    }

    @ParameterizedTest
    @ValueSource(strings = {"language", "lang\\u0075age"})
    void aRepeatedKeyIsASyntaxErrorOnTheSecondOccurrence(String secondKey, @TempDir Path dir)
            throws Exception {
        String json = """
                {
                    "language": "French",
                    "%s": "English"
                }
                """.formatted(secondKey);
        assertLineThreeError(assertThrows(ConfigException.class, () -> parse(json)), SOURCE);
        Path file = Files.writeString(dir.resolve(SOURCE), json);
        assertLineThreeError(assertThrows(ConfigException.class, () -> SimulationConfig.load(file)),
                file.toString());
    }

    private static void assertLineThreeError(ConfigException error, String source) {
        String message = error.getMessage();
        assertNotNull(message);
        assertTrue(message.contains(source), message);
        assertTrue(message.replace(source, "").matches("(?s).*(?<!\\d)3(?!\\d).*"), message);
    }

    @Test
    void malformedLanguageValueRetainsTheJsonFailure() {
        var error = assertThrows(ConfigException.class, () -> parse("{\n\n\"language\": @}"));
        assertLineThreeError(error, SOURCE);
        assertNotNull(error.getCause());
    }

    @Test
    void settingTheCurrentLanguageStillReturnsACopy() throws ConfigException {
        var config = parse(setting("\"French\""));
        var copy = config.withLanguage("French");
        assertNotSame(config, copy);
        assertEquals(Optional.of("French"), copy.language());
    }

    @Test
    void everyOtherCopyKeepsBothAbsentAndExplicitLanguage() throws ConfigException {
        var original = parse(setting("\"New  Language\""));
        assertCopiesKeepLanguage(original, Optional.of("New  Language"));
        assertCopiesKeepLanguage(original.withLanguage("日本語"), Optional.of("日本語"));
        assertCopiesKeepLanguage(SimulationConfig.defaults(), Optional.empty());
    }

    private static void assertCopiesKeepLanguage(SimulationConfig config, Optional<String> expected) {
        var withProblems = config.withProblems(ProblemRates.defaults());
        assertAll(
                () -> assertEquals(expected, config.withSeed(-18).language(), "withSeed"),
                () -> assertEquals(expected, config.withSubmissions(33).language(), "withSubmissions"),
                () -> assertEquals(expected, withProblems.language(), "withProblems"),
                () -> assertEquals(expected, withProblems.withProblems(null).language(), "clear problems"),
                () -> assertEquals(expected, config.withExportNotes(true).language(), "withExportNotes"),
                () -> assertEquals(expected, config.language(), "original"));
    }

    @Test
    void replacingLanguagePreservesAllOtherSettingsAndTheOriginal() throws Exception {
        Path file = Path.of(getClass().getResource("/simulation-config/interview-language-copy.json").toURI());
        var baseline = SimulationConfig.load(file);
        var original = SimulationConfig.load(file);
        var copy = original.withLanguage("English");

        assertNotSame(original, copy);
        assertEquals(Optional.of("Français (Canada)"), original.language());
        assertEquals(Optional.of("English"), copy.language());
        assertOtherSettings(baseline, copy);
        assertOtherSettings(baseline, original);
    }

    private static void assertOtherSettings(SimulationConfig before, SimulationConfig after) {
        assertAll(
                () -> assertEquals(before.seed(), after.seed(), "seed"),
                () -> assertEquals(before.submissions(), after.submissions(), "submissions"),
                () -> assertEquals(before.start(), after.start(), "start"),
                () -> assertEquals(before.fieldworkDays(), after.fieldworkDays(), "fieldworkDays"),
                () -> assertEquals(before.timeZone(), after.timeZone(), "timeZone"),
                () -> assertEquals(before.enumerators(), after.enumerators(), "enumerators"),
                () -> assertEquals(before.interviewsPerDay(), after.interviewsPerDay(), "interviewsPerDay"),
                () -> assertEquals(before.missingRate(), after.missingRate(), "missingRate"),
                () -> assertEquals(before.specialRate(), after.specialRate(), "specialRate"),
                () -> assertEquals(before.specialValues(), after.specialValues(), "specialValues"),
                () -> assertEquals(before.speedViolationRate(), after.speedViolationRate(), "speedViolationRate"),
                () -> assertEquals(before.repeatMin(), after.repeatMin(), "repeatMin"),
                () -> assertEquals(before.repeatMax(), after.repeatMax(), "repeatMax"),
                () -> assertEquals(before.integerRange(), after.integerRange(), "integerRange"),
                () -> assertEquals(before.decimalRange(), after.decimalRange(), "decimalRange"),
                () -> assertEquals(before.overriddenFields(), after.overriddenFields(), "overriddenFields"),
                () -> assertEquals(Optional.of("survey answer"), after.field("language").orElseThrow().value()),
                () -> assertEquals(before.profiles(), after.profiles(), "profiles"),
                () -> assertEquals(before.area(), after.area(), "area"),
                () -> assertEquals(before.textPools(), after.textPools(), "textPools"),
                () -> assertEquals(before.id(), after.id(), "id"),
                () -> assertEquals(before.enumeratorQuestion(), after.enumeratorQuestion(), "enumeratorQuestion"),
                () -> assertEquals(before.problems(), after.problems(), "problems"),
                () -> assertEquals(before.consent(), after.consent(), "consent"),
                () -> assertEquals(before.villages(), after.villages(), "villages"),
                () -> assertEquals(before.dontKnowCodes(), after.dontKnowCodes(), "dontKnowCodes"),
                () -> assertEquals(before.refuseCodes(), after.refuseCodes(), "refuseCodes"),
                () -> assertEquals(before.otherCodes(), after.otherCodes(), "otherCodes"),
                () -> assertEquals(before.otherRate(), after.otherRate(), "otherRate"),
                () -> assertEquals(before.formUpdate(), after.formUpdate(), "formUpdate"),
                () -> assertEquals(before.visits(), after.visits(), "visits"),
                () -> assertEquals(before.corrections(), after.corrections(), "corrections"),
                () -> assertEquals(before.repairs(), after.repairs(), "repairs"),
                () -> assertEquals(before.exportNotes(), after.exportNotes(), "exportNotes"),
                () -> assertEquals(before.backCheck(), after.backCheck(), "backcheck"));
    }
}
