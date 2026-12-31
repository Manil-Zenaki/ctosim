package ctosim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliInterviewLanguageTest extends CliCorrectionSupport {
    @Test void helpNamesTheLanguageOption() {
        Result help = run("--help");
        success(help);
        usage(help.out());
        assertTrue(help.out().contains("--language"), help.out());
    }

    private void usageError(String... options) {
        Input missing = new Input(dir.resolve("absent.xml"), dir.resolve("absent.fields.json"));
        Result result = simulate(missing, output(), options);
        failure(result, 2);
        var start = Pattern.compile("(?i)ctosim\\s+FORM").matcher(result.err());
        assertTrue(start.find(), result.err());
        assertTrue(result.err().substring(0, start.start()).toLowerCase(java.util.Locale.ROOT)
                .contains("language"), result.err());
        assertTrue(result.err().substring(start.start()).contains("--language"), result.err());
        assertFalse(Files.exists(output()), "Usage errors precede file access");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", " English", "English ", "\tEnglish", "English\t",
            "\rFrench", "French\n", "\fFrench", "Français local "})
    void invalidLanguageIsAUsageErrorBeforeReadingTheForm(String name) {
        usageError("--language", name);
    }

    @Test void missingLanguageIsAUsageError() {
        usageError("--language");
    }

    @ParameterizedTest
    @ValueSource(strings = {"English", "Français local"})
    void aSecondLanguageIsRejectedEvenIfIdentical(String second) {
        usageError("--language", "English", "-n", "1", "--language", second);
    }

    private void languageHeader(String seed, String name, int n) throws Exception {
        List<String> lines = report(output()).lines().toList();
        int index = lines.indexOf("Seed: " + seed);
        assertTrue(index >= 0, lines.toString());
        assertEquals(List.of("Language: " + name, "Submissions: " + n),
                lines.subList(index + 1, index + 3));
        assertEquals(1, lines.stream().filter(s -> s.startsWith("Language:")).count());
    }

    private void labels(Path folder, String title, int n, String expected) throws Exception {
        for (String suffix : List.of("_WIDE.csv", ".csv")) {
            Path file = folder.resolve(title + suffix);
            assertEquals(Collections.nCopies(n, "grain"), column(file, "crop"));
            for (String field : List.of("translated", "native_label")) {
                assertEquals(Collections.nCopies(n, expected), column(file, field), file + " " + field);
            }
        }
    }

    private List<String> languageWarnings() throws Exception {
        return warnings(output()).stream()
                .filter(w -> w.contains("configuration: language")).toList();
    }

    @Test void noLanguageKeepsTheDefaultLabelsAndOmitsTheHeader() throws Exception {
        Run result = simulateForm("interview", 2, null);
        assertFalse(result.report().stream().anyMatch(s -> s.startsWith("Language:")));
        assertTrue(languageWarnings().isEmpty());
        labels(output(), "Interview", 2, "Wheat");
    }

    @Test void configurationAloneSelectsTheTranslationAndAddsTheHeader() throws Exception {
        Path settings = config(dir, resource("corrections/language.json"));
        success(simulate(form("interview"), output(), "-c", settings.toString()));
        languageHeader("43", "Français local", 2);
        labels(output(), "Interview", 2, "Blé");
        assertTrue(languageWarnings().isEmpty());
    }

    @Test void aNameWithSpacesMatchesIgnoringCaseAndSurvivesOtherOptions() throws Exception {
        success(run("--language", "FRANÇAIS local", form("interview").form().toString(),
                "-o", output().toString(), "-n", "3", "-s", "-11"));
        languageHeader("-11", "FRANÇAIS local", 3);
        labels(output(), "Interview", 3, "Blé");
        assertTrue(languageWarnings().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void languageOverridesTheFileInEitherArgumentOrderAndPreservesItsOtherSettings(boolean first)
            throws Exception {
        String path = config(dir, resource("corrections/language.json")).toString();
        String[] options = first ? new String[]{"--language", "English", "-c", path}
                : new String[]{"--config", path, "--language", "English"};
        success(simulate(form("interview"), output(), options));
        languageHeader("43", "English", 2);
        labels(output(), "Interview", 2, "Wheat");
    }

    @Test void anUnknownLanguageReplacesTheConfiguredOneAndFallsBackOncePerRun() throws Exception {
        simulateForm("interview", 3, "language", "--language", "Kiswahili (KE)");
        languageHeader("4711", "Kiswahili (KE)", 3);
        labels(output(), "Interview", 3, "Wheat");
        assertWarning("", "Kiswahili (KE)", "English", "Français local");
    }

    private void assertWarning(String prefix, String requested, String original, String other) throws Exception {
        var messages = languageWarnings();
        assertEquals(1, messages.size(), messages.toString());
        checkWarning(messages.get(0), prefix, requested, original, other);
    }

    private static void checkWarning(String line, String prefix, String requested, String original, String other) {
        assertTrue(line.startsWith(prefix + "configuration: language"), line);
        for (String name : List.of(requested, original, other)) assertTrue(line.contains(name), line);
    }

    private void checkIn(String name) throws Exception {
        simulateForm("interview", 2, "check-all", "--language", name,
                "--backcheck", form("revisit").form().toString());
        languageHeader("4711", name, 2);
    }

    @Test void theBackCheckUsesItsOwnTranslationEvenWhenTheSurveyHasToFallBack() throws Exception {
        checkIn("Español");
        labels(output(), "Interview", 2, "Wheat");
        labels(output().resolve("backcheck"), "Revisit", 2, "Trigo");
        assertWarning("", "Español", "English", "Français local");
    }

    @Test void onlyTheBackCheckFallsBackWhenTheRequestedLanguageBelongsToTheSurvey() throws Exception {
        checkIn("Français local");
        labels(output(), "Interview", 2, "Blé");
        labels(output().resolve("backcheck"), "Revisit", 2, "Weizen");
        assertWarning("back-check: ", "Français local", "Deutsch", "Español");
    }

    @Test void twoFallbacksGiveSeparateWarningsWithEachFormsOwnLanguages() throws Exception {
        checkIn("Swahili");
        labels(output(), "Interview", 2, "Wheat");
        labels(output().resolve("backcheck"), "Revisit", 2, "Weizen");
        var messages = languageWarnings();
        assertEquals(2, messages.size(), messages.toString());
        checkWarning(messages.get(0), "", "Swahili", "English", "Français local");
        checkWarning(messages.get(1), "back-check: ", "Swahili", "Deutsch", "Español");
    }
}
