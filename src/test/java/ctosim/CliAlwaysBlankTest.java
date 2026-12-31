package ctosim;

import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CliAlwaysBlankTest extends CliCorrectionSupport {
    private static final String BLANK = "WHAT ALWAYS STAYS BLANK: ";
    private static final String CORRECTION = "ANSWERS THAT DO NOT FOLLOW A CORRECTION: ";
    private static final String NEVER = ": never displayed, so the enumerator never answers it";
    private static final String BRACKETS = ": refers to one instance with brackets, which gives a blank";
    private static final String SETTINGS = "blank-run";

    private Run checked(String survey, String check) throws Exception {
        return simulateForm("blank-" + survey, 3, SETTINGS,
                "--backcheck", form("blank-" + check).form().toString());
    }

    private static String guidance(Lines lines) {
        String advice = lines.starting("    to correct: ");
        assertFalse(advice.isBlank(), "Expected advice on the same line");
        return advice;
    }

    private static void background(Lines lines, String location, String appearance) {
        lines.expect("  " + location + NEVER, "    appearance: " + appearance);
        guidance(lines);
    }

    private static void brackets(Lines lines, String location, String... expressions) {
        lines.expect("  " + location + BRACKETS);
        for (String expression : expressions) lines.expect("    " + expression);
        String advice = guidance(lines);
        assertTrue(advice.contains("indexed-repeat()"), advice);
    }

    private static Lines section(Run run, int count) {
        String title = BLANK + count;
        assertEquals(List.of(title), run.report().stream().filter(s -> s.startsWith(BLANK)).toList());
        return run.after(title);
    }

    @Test
    void defaultsAndSkippedDatesStillCountAndRepeatInstancesShareOneEntry() throws Exception {
        Run run = simulateForm("blank-calendar", 4, SETTINGS);
        Lines lines = run.problems();
        lines.expect(BLANK + "3");
        background(lines, "stamp, row 5", "background");
        background(lines, "stamp, row 12", "background year");
        // The clock is absent from the catalog. Its two isolated line breaks become spaces.
        background(lines, "clock", "compact background précis");
        lines.expect("Files:");
        assertEquals(2, run.out().size(), run.out().toString());
    }

    @Test
    void ordinaryPredicatesQuotedReferencesAndOtherAppearancesGiveNoSection() throws Exception {
        Run run = simulateForm("blank-ordinary", 2, SETTINGS);
        run.problems().expect("Files:");
        assertTrue(run.report().stream().noneMatch(s -> s.contains(BLANK)), run.report().toString());
    }

    @Test
    void aNameInBracketsCountsEvenWhenThereAreNoInstancesAndTheConstraintIsSkipped() throws Exception {
        Run run = simulateForm("blank-index", 1, "blank-empty");
        Lines lines = run.problems();
        lines.expect(BLANK + "1");
        brackets(lines, "unseen, row 8", "constraint: . = ${age}[position]");
        lines.expect("Files:");
        assertEquals(2, run.out().size(), run.out().toString());
    }

    @Test
    void evenWithoutInstancesEveryOffendingColumnAppearsOnceInReportOrder() throws Exception {
        Lines lines = section(simulateForm("blank-columns", 2, "blank-empty"), 6);
        brackets(lines, "pick, row 6",
                "calculation: string(${age}[1])",
                "relevance: ${age}[2] > 0",
                "constraint: . = ${age}[3]",
                "required: ${age}[4] = 1",
                "read only: ${age}[5] = 0",
                "choice filter: rank = ${age}[6]");
        background(lines, "visit, row 7", "background");
        brackets(lines, "visit, row 7", "relevance: ${age}[12] > 0");
        brackets(lines, "result, row 10", "calculation: concat(${age}[2], 'été', ${age}[3])");
        brackets(lines, "section, row 13", "relevance: ${age} [ member_2 ] > 0");
        brackets(lines, "remark, row 14", "constraint: . = ${age}[0]");
        lines.expect("Files:");
    }

    @Test
    void repeatingTheSameRunPreservesTheEntireSectionIncludingFreeAdvice() throws Exception {
        List<String> first = simulateForm("blank-columns", 2, "blank-empty").report();
        List<String> second = simulateForm("blank-columns", 2, "blank-empty").report();
        int start = first.indexOf(BLANK + "6");
        int end = first.indexOf("Files:");
        assertTrue(start >= 0 && end > start, first.toString());
        assertEquals(start, second.indexOf(BLANK + "6"));
        assertEquals(first.subList(start, end), second.subList(start, second.indexOf("Files:")));
    }

    @Test
    void theRepeatOwnsBothItsRelevanceAndItsConverterGeneratedCount() throws Exception {
        Lines lines = section(simulateForm("blank-counts", 2, "blank-empty"), 1);
        brackets(lines, "visits, row 6",
                "relevance: ${age}[person] > 0",
                "repeat count: if(${age}[2] = 1, 2, 0)");
        lines.expect("Files:");
    }

    @Test
    void withoutCorrectionRisksTheSectionImmediatelyFollowsBlockingNotes() throws Exception {
        Lines lines = simulateForm("blank-note", 1, SETTINGS).problems();
        lines.expect("NOTES THAT BLOCK THE FORM: 1",
                "  notice, row 2: required and still shown at the end, the form cannot be finalised",
                "    submissions (1 of 1): 1");
        guidance(lines);
        lines.expect(BLANK + "1");
        background(lines, "day, row 3", "year background");
        lines.expect("Files:");
    }

    private static void betweenCorrectionAndConstraints(Lines lines, String prefix) {
        lines.expect(prefix + CORRECTION + "1");
        lines.starting("  copy, row 4: ");
        lines.starting("    calculation: ");
        lines.starting("    depends on: ");
        lines.expect("    protection, read only: yes");
        guidance(lines);
        lines.expect(prefix + BLANK + "1");
        background(lines, "stamp, row 7", "background");
        lines.expect(prefix + "Unsatisfied constraints: 2");
    }

    @Test
    void theSectionSeparatesCorrectionRisksFromUnsatisfiedConstraints() throws Exception {
        Run run = simulateForm("blank-limits", 1, SETTINGS);
        betweenCorrectionAndConstraints(run.problems(), "");
        assertEquals(3, run.out().size(), run.out().toString());
    }

    private static void integerAdvice(Lines lines, String field) {
        String advice = guidance(lines);
        containsWord(advice, field);
        for (String term : List.of("9|nine", "digits?", "text")) {
            assertTrue(Pattern.compile("(?i)\\b(?:" + term + ")\\b").matcher(advice).find(),
                    () -> "Expected the nine-digit limit and text alternative in: " + advice);
        }
    }

    @Test
    void anIntegerRequiringTenDigitsGetsTheLimitAndTheLongerNumberAlternative() throws Exception {
        Lines lines = simulateForm("blank-limits", 1, SETTINGS).after("Unsatisfied constraints: 2");
        lines.expect("  code, row 9: . >= 1000000000", "    submissions (1 of 1): 1");
        integerAdvice(lines, "code");
    }

    @Test
    void theIntegerAdviceAlsoAppliesWhenOnlySmallNumbersAppearInTheConstraint() throws Exception {
        Lines lines = simulateForm("blank-limits", 1, SETTINGS).after("  small, row 10: . = 1 and . = 2");
        lines.expect("    submissions (1 of 1): 1");
        integerAdvice(lines, "small");
        lines.expect("Files:");
    }

    @Test
    void bothFormsHaveIndependentSectionsAndNeitherAddsAConsoleLine() throws Exception {
        Run run = checked("calendar", "index");
        Lines main = run.problems();
        main.expect(BLANK + "3");
        background(main, "stamp, row 5", "background");
        background(main, "stamp, row 12", "background year");
        background(main, "clock", "compact background précis");
        main.starting("Back-check: ");

        Lines check = run.after("  differences: ");
        check.expect(CHECK + BLANK + "1");
        brackets(check, "unseen, row 8", "constraint: . = ${age}[position]");
        check.expect("Files:");
        assertEquals(3, run.out().size(), run.out().toString());
        assertTrue(run.out().get(2).startsWith("Back-check: "), run.out().toString());
        assertTrue(run.out().stream().noneMatch(s -> s.startsWith(CHECK) || s.contains(BLANK)));
    }

    @Test
    void onlyTheBackCheckHasFindingsAndUsesItsOwnCatalogAndPrefix() throws Exception {
        Run run = checked("ordinary", "calendar");
        run.problems().starting("Back-check: ");
        Lines check = run.after("  differences: ");
        check.expect(CHECK + BLANK + "3");
        background(check, "stamp, row 5", "background");
        background(check, "stamp, row 12", "background year");
        background(check, "clock", "compact background précis");
        check.expect("Files:");
        assertEquals(3, run.out().size(), run.out().toString());
        assertTrue(run.out().stream().noneMatch(s -> s.startsWith(CHECK)), run.out().toString());
    }

    @Test
    void aCleanBackCheckDoesNotInheritTheMainFormsSection() throws Exception {
        Run run = checked("index", "ordinary");
        Lines main = run.problems();
        main.expect(BLANK + "1");
        brackets(main, "unseen, row 8", "constraint: . = ${age}[position]");
        main.starting("Back-check: ");
        run.after("  differences: ").expect("Files:");
    }

    @Test
    void aBackCheckWithActualConstraintProblemsStillGetsJustOneConsoleNotice() throws Exception {
        Run run = checked("index", "limits");
        Lines check = run.after("  differences: ");
        betweenCorrectionAndConstraints(check, CHECK);
        check.starting("  code, row 9: ");
        check.starting("    submissions (");
        integerAdvice(check, "code");
        check.starting("  small, row 10: ");
        check.starting("    submissions (");
        integerAdvice(check, "small");
        check.expect("Files:");
        assertEquals(4, run.out().size(), run.out().toString());
        assertEquals(1, run.out().stream().filter(s -> s.startsWith(CHECK)).count());
        assertTrue(run.out().stream().noneMatch(s -> s.contains(BLANK)));
    }
}
