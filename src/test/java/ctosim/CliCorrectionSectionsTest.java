package ctosim;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static ctosim.CliTestSupport.column;
import static org.junit.jupiter.api.Assertions.*;

class CliCorrectionSectionsTest extends CliCorrectionSupport {
    @Test
    void formErrorsListOnlyPresentExpressionsInSheetSyntaxAndPrescribedOrder() throws Exception {
        var run = simulateForm("expressions", 1, "problems");
        Lines lines = run.problems();
        lines.expect(ERRORS + ": 2");
        assertFalse(lines.starting("  broken, row 3: ").isBlank());
        lines.expect("    submissions (1 of 1): 1",
                "    calculation: if(${flag} = 'open', 'valid', '')",
                "    relevance: string-length(${flag}) > 0",
                "    constraint: regex(concat(., ${flag}), '[')",
                "    required: ${flag} != 'closed'",
                "    read only: ${flag} = 'locked'",
                "    choice filter: state = ${flag}");
        lines.advice("broken");
        assertFalse(lines.starting("  plain, row 4: ").isBlank());
        lines.expect("    submissions (1 of 1): 1", "    constraint: regex(., '[')");
        lines.advice("plain");
        lines.expect("Files:");
    }

    @Test
    void repeatNavigationErrorsShowExpressionsForTheFieldNamedByTheEngine() throws Exception {
        Lines lines = simulateForm("counts", 1, null).problems();
        // A navigation failure can also be attributed to the preceding control.
        var config = SimulationConfig.defaults().withSeed(4711).withSubmissions(1);
        var plan = new Fieldwork(FormLoader.load(dir.resolve("counts.xml")), config);
        var errors = new LinkedHashMap<String, String>();
        for (var error : plan.walkAll().get(0).formErrors()) {
            errors.putIfAbsent(error.field(), error.message());
        }
        assertFalse(errors.isEmpty(), "Repeat relevance refers to two phone values");
        var rows = Map.of("two", 2, "source", 3, "phone", 4, "before", 6, "blocked", 7, "inside", 8);
        lines.expect(ERRORS + ": " + errors.size());
        errors.forEach((field, message) -> {
            lines.expect("  " + field + ", row " + rows.get(field) + ": " + message,
                    "    submissions (1 of 1): 1");
            if (field.equals("blocked")) lines.expect("    relevance: string(${phone}) != ''");
            if (field.equals("blocked") || field.equals("source")) lines.expect("    repeat count: ${two}");
            lines.advice(field);
        });
        lines.expect("Files:");
    }

    @Test
    void allFiveSurveySectionsAreConsecutiveWithAdviceAfterTheOriginalEvidence() throws Exception {
        var run = simulateForm("problems", 20, "problems");
        verifySections(run.problems(), "", output());
    }

    @Test
    void choiceNoticesFollowTheConstraintNoticeAndImmediatelyPrecedeTheLastErrorLine() throws Exception {
        var out = simulateForm("problems", 20, "problems").out();
        assertEquals(6, out.size(), out.toString());
        assertTrue(out.get(2).contains("wrong"), out.toString());
        summary(out.get(3), EMPTY, "desert", "fruit");
        summary(out.get(4), LOST, "fruit");
        summary(out.get(5), "FORM ERRORS", "bad_code");
    }

    @Test
    void checkUsesItsOwnRowsAndSubmissionNumbersEvenForIdenticallyNamedSurveyQuestions() throws Exception {
        var run = simulateForm("survey", 50, "own", "--backcheck", form("problems").form().toString());
        Lines survey = run.problems();
        String fifty = " (50 of 50): " + TWENTY + ", ...";
        survey.expect(EMPTY + ": 1", "  desert, row 2: " + OPTIONAL, "    submissions" + fifty,
                "    choice filter: name = 'purple'");
        survey.advice("desert");
        survey.expect(LOST + ": 1", "  fruit, row 3: red is not always offered", ERASED + fifty,
                "    choice filter: name != ${gate}",
                "    in submission 1, answer red: gate = red", "    choice red: name = red");
        survey.advice("fruit");
        survey.expect("    protection, required: yes");
        survey.starting("Back-check: 20 of 50 interviews checked, ");
        verifySections(run.after("  differences: "), CHECK, output().resolve("backcheck"));

        var out = run.out();
        assertEquals(6, out.size(), out.toString());
        assertTrue(out.get(2).startsWith("Back-check: 20 interviews checked, "), out.toString());
        checkNotice(out.get(3));
        summary(out.get(4), EMPTY, "desert");
        summary(out.get(5), LOST, "fruit");
    }

    @Test
    void problemsInTheCheckAloneProduceOneNoticeAndNoSurveyProblemSections() throws Exception {
        var run = simulateForm("clean", 50, "check", "--backcheck", form("problems").form().toString());
        run.problems().starting("Back-check: 20 of 50 interviews checked, ");
        verifySections(run.after("  differences: "), CHECK, output().resolve("backcheck"));
        assertEquals(4, run.out().size(), run.out().toString());
        checkNotice(run.out().get(3));
    }

    @Test
    void evenAnUnsatisfiedConstraintAloneInTheCheckGetsOneNoticeBeforeSurveyErrors() throws Exception {
        var run = simulateForm("problems", 20, "check", "--backcheck", form("unsatisfied").form().toString());
        Lines lines = run.after("  differences: ");
        lines.expect(CHECK + "Unsatisfied constraints: 1", "  impossible, row 27: 1=0",
                "    submissions (8 of 8): 1, 2, 3, 4, 5, 6, 7, 8");
        lines.advice("impossible");
        lines.expect("Files:");
        var out = run.out();
        assertEquals(8, out.size(), out.toString());
        checkNotice(out.subList(2, 5).stream().filter(line -> line.startsWith(CHECK)).findFirst().orElseThrow());
        summary(out.get(5), EMPTY, "desert", "fruit");
        summary(out.get(6), LOST, "fruit");
        summary(out.get(7), "FORM ERRORS", "bad_code");
    }

    @Test
    void cleanCheckDoesNotAcquireTheSurveysProblemsOrPrintANotice() throws Exception {
        var run = simulateForm("survey", 5, "check", "--backcheck", form("clean").form().toString());
        run.after("  differences: ").expect("Files:");
        assertEquals(5, run.out().size(), run.out().toString());
        summary(run.out().get(3), EMPTY, "desert");
        summary(run.out().get(4), LOST, "fruit");
    }

    private static final String TWENTY = "1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20";

    private static List<Integer> positions(List<String> values, String value) {
        return IntStream.range(0, 20).filter(i -> values.get(i).equals(value)).map(i -> i + 1).boxed().toList();
    }

    private static String list(List<Integer> ids) {
        return " (" + ids.size() + " of 20): " + String.join(", ", ids.stream().map(Object::toString).toList());
    }

    private static void verifySections(Lines lines, String prefix, Path directory) throws Exception {
        // Spec 07 excludes repaired submissions from ERASED. The switch is drawn
        // independently in each interview and is never itself repaired.
        var switches = column(directory.resolve("Check details_WIDE.csv"), "switcher");
        var repaired = positions(switches, "on");
        var erased = positions(switches, "off");
        String all = "    submissions (20 of 20): " + TWENTY;
        lines.expect(prefix + ERRORS + ": 1");
        assertFalse(lines.starting("  bad_code, row 13: ").isBlank());
        lines.expect(all, "    constraint: regex(., '[')");
        lines.advice("bad_code");
        lines.expect(prefix + EMPTY + ": 2", "  desert, row 14: " + REQUIRED, all,
                "    choice filter: area = ${target}", "    in submission 1: target = 7");
        lines.advice("desert");
        lines.expect("    protection, choices sheet: at least one choice for every value of target");
        // A repaired interview still records the empty list at finalisation (spec 07, Amendment 20).
        lines.expect("  fruit, row 15: " + REQUIRED, all,
                "    choice filter: name != ${finish}", "    in submission 1: finish = apple");
        lines.advice("fruit");
        lines.expect("    protection, choices sheet: at least one choice for every value of finish");
        lines.expect(prefix + LOST + ": 1", "  fruit, row 15: apple is not always offered", ERASED + list(erased),
                "    choice filter: name != ${finish}",
                "    in submission " + erased.get(0) + ", answer apple: finish = apple",
                "    choice apple: name = apple");
        lines.advice("fruit");
        lines.expect(prefix + "Unsatisfied constraints: 1", "  wrong, row 17: . = ${target}", all,
                "    in submission 1: target = 7");
        lines.advice("wrong");
        lines.expect(prefix + "Repaired blocks: 1", "  balance, row 12", "    submissions" + list(repaired),
                "    amount changed in " + repaired.size() + " submissions; in submission "
                        + repaired.get(0) + ": 9 -> 7",
                "    constraint: ${amount} = ${target}");
        lines.advice("balance");
        lines.expect("Files:");
    }
}
