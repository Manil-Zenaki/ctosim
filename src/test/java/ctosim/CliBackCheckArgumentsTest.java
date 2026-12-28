package ctosim;

import java.nio.file.Files;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliBackCheckArgumentsTest extends CliBackCheckSupport {
    @Test void helpNamesTheOptionEvenWhenRepeatedWithoutAValue() {
        var help = run("--backcheck", "bad.xls", "--help", "--backcheck");
        success(help);
        usage(help.out());
        assertTrue(help.out().contains("--backcheck"), help.out());
    }

    static Stream<List<String>> invalid() {
        return Stream.of(List.of("--backcheck"), List.of("--backcheck", ""),
                List.of("--backcheck", "visit.xls"), List.of("--backcheck", "visit.xml.bak"),
                List.of("--backcheck", "visit"), List.of("--backcheck", "a.xml", "--backcheck", "a.xml"),
                List.of("--backcheck", "a.xlsx", "--backcheck", "b.xml"));
    }

    @ParameterizedTest @MethodSource("invalid")
    void badOptionBeatsMissingSurveyAndCreatesNothing(List<String> options) {
        var args = new java.util.ArrayList<>(List.of("absent.xml", "-o", output.toString()));
        args.addAll(options);
        var result = run(args.toArray(String[]::new));
        failure(result, 2, "--backcheck");
        String beforeUsage = result.err().split("(?i)ctosim\\s+FORM", 2)[0];
        assertTrue(beforeUsage.toLowerCase(Locale.ROOT).matches("(?s).*(back.?check|extension|twice|duplicate|value|xml|xlsx|visit).*"),
                result.err());
        assertFalse(Files.exists(output));
    }

    @Test void optionValueCannotReplaceRequiredSurvey() {
        failure(run("-o", output.toString(), "--backcheck", follow.form().toString()), 2);
        assertFalse(Files.exists(output));
    }

    @ParameterizedTest @ValueSource(strings = {"missing", "malformed", "no catalog", "invalid catalog", "wrong id"})
    void reportsFollowUpInputFailureWithoutWritingReport(String fault) throws Exception {
        switch (fault) {
            case "missing" -> Files.delete(follow.form());
            case "malformed" -> write(follow.form(), "<broken");
            case "no catalog" -> Files.delete(follow.catalog());
            case "invalid catalog" -> write(follow.catalog(), "{");
            case "wrong id" -> write(follow.catalog(), Files.readString(follow.catalog()).replace("followup", "other"));
        }
        var result = simulate(main, output, "-n", "1", "--backcheck", follow.form().toString());
        failureAt(result, "visite", "back-check", "backcheck", "catalog", "load", "export", "xform", "form id");
        assertFalse(Files.exists(output.resolve("run-report.txt")));
    }

    @ParameterizedTest @ValueSource(strings = {"", "Visite été_WIDE.csv", "Visite été-member.csv",
            "differences.csv", "ipabcstats.do"})
    void blockedBackCheckDestinationIsAnOutputFailure(String blocked) throws Exception {
        if (blocked.isEmpty()) write(bc, "occupied");
        else Files.createDirectories(bc.resolve(blocked));
        var result = simulate(main, output, "-c", config(dir, settings.toString()).toString(),
                "--backcheck", follow.form().toString());
        failureAt(result, "backcheck", "back-check", "write", "writing", "export", "output", "directory",
                blocked.isEmpty() ? "backcheck" : blocked.toLowerCase(Locale.ROOT));
        assertFalse(Files.exists(output.resolve("run-report.txt")));
    }

    @Test void noPlanAndNoOptionLeavesTheOrdinaryRunAlone() throws Exception {
        var result = simulate(main, output, "-n", "1");
        success(result);
        assertEquals(2, result.out().lines().count());
        assertTrue(warnings(output).isEmpty(), report(output));
        assertFalse(report(output).contains("Back-check:"));
        assertFalse(Files.exists(bc));
    }

    @ParameterizedTest @ValueSource(strings = {"{}", "{\"type1\":[\"absent\"],\"share\":1}"})
    void evenAnEmptyPlanWithoutItsFormAddsJustOneWarning(String value) throws Exception {
        settings.set("backcheck", JSON.readTree(value));
        var result = simulate(main, output, "-c", config(dir, settings.toString()).toString());
        success(result);
        var messages = warnings(output);
        assertEquals(1, messages.size(), messages.toString());
        assertTrue(messages.get(0).contains("--backcheck"), messages.toString());
        assertTrue(messages.get(0).matches("(?i).*(form|missing|need|requir|specif|provid|without|supply|give|option).*"),
                messages.toString());
        assertEquals(2, result.out().lines().count());
        assertTrue(result.out().lines().toList().get(1).matches(".*\\b1\\b.*"), result.out());
        assertFalse(report(output).contains("\nBack-check:"));
        assertFalse(Files.exists(bc));
    }

    @Test void optionWithoutPlanUsesDefaultsAndHonoursCommandLineId() throws Exception {
        settings.remove("backcheck");
        settings.remove("id");
        follow = main;
        checkedRun("--id", "quantity", "-n", "10");
        assertTrue(Files.isRegularFile(bc.resolve(DO)));
        assertEquals(3, csv(bc.resolve(MAIN + "_WIDE.csv")).size());
        assertTrue(section().startsWith("Back-check: 2 of 10 interviews checked,"), section());
    }
}
