package ctosim;

import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CliCorrectionRiskTest extends CliCorrectionSupport {
    private static final String TITLE = "ANSWERS THAT DO NOT FOLLOW A CORRECTION: ";
    private static final String NOTES = "NOTES THAT BLOCK THE FORM: ";
    private static final String AFTER_COMPARISONS = "  differences: ";

    private Run survey(String name, int submissions) throws Exception {
        return simulateForm("follow-" + name, submissions, null);
    }

    private Run checked(String main, String check) throws Exception {
        return simulateForm("follow-" + main, 1, null,
                "--backcheck", form("follow-" + check).form().toString());
    }

    private static void advice(Lines lines, String name) {
        String text = lines.starting("    to correct: ");
        containsWord(text, name);
        // Allow any wording, but the field name alone is not advice.
        assertTrue(Pattern.compile("[a-zA-Z]{2,}").matcher(text.replace(name, "")).find(), text);
    }

    private static void question(Lines lines, String field, String calculation, String dependencies) {
        lines.expect("  " + field + ": filled in once from other answers, and can be changed",
                "    calculation: " + calculation,
                "    depends on: " + dependencies,
                "    protection, read only: yes");
        advice(lines, field.split(",")[0]);
    }

    private static void repeat(Lines lines, String field, String count, String dependencies,
                               String guard) {
        lines.expect("  " + field + ": its extra instances stay when the count goes down",
                "    repeat count: " + count,
                "    depends on: " + dependencies,
                "    protection, inside the repeat: a group around all its questions with relevance "
                        + guard + " (not yet tried on SurveyCTO)");
        advice(lines, field.split(",")[0]);
    }

    @Test
    void questionsAndRepeatsInterleaveOncePerFormRowAcrossInstancesAndSubmissions() throws Exception {
        Lines lines = survey("order", 4).problems();
        lines.expect(TITLE + "5");
        question(lines, "badge, row 10", "concat(${family}, ' – café ', ${size})",
                "size, row 4; family, row 7");
        repeat(lines, "visits, row 15", "${size}", "size, row 4", "index() <= ${size}");
        question(lines, "copy, row 22", "(${amount}) + ${size}", "size, row 4; amount, row 17");
        repeat(lines, "costs, row 29", "${size} + 1", "size, row 4", "index() <= (${size} + 1)");
        question(lines, "tail, row 34", "${badge}", "badge, row 10");
        lines.expect("Files:");
    }

    @Test
    void bothKindsFollowCalculationsThroughReadOnlyFieldsButStopAtEditablePrefills() throws Exception {
        // hidden -> onsite (calculate_here) -> locked. The toggle makes draft
        // read-only in this run, but an enumerator could change it in another.
        Lines lines = survey("chain", 1).problems();
        lines.expect(TITLE + "4");
        question(lines, "draft, row 15", "${locked} + ${alpha}", "zulu, row 3; alpha, row 8");
        question(lines, "next_answer, row 18", "${mirror} + ${draft}", "draft, row 15");
        repeat(lines, "plots, row 21", "if(${mirror} > 0, 2, 1)", "draft, row 15",
                "index() <= (if(${mirror} > 0, 2, 1))");
        // limit is a real survey row. Expand it only for the dependencies.
        repeat(lines, "stock, row 26", "${limit}", "zulu, row 3; alpha, row 8",
                "index() <= ${limit}");
        lines.expect("Files:");
    }

    private static void skippedEntries(Lines lines) {
        lines.expect(TITLE + "3");
        question(lines, "unseen, row 8", "concat('ID-', ${size})", "size, row 5");
        repeat(lines, "people, row 11", "${size}", "size, row 5", "index() <= ${size}");
        question(lines, "initial, row 14", "${size}", "size, row 5");
    }

    @Test
    void anIrrelevantGroupAndARepeatWithZeroInstancesStillContributeRisks() throws Exception {
        Lines lines = survey("skipped", 1).problems();
        skippedEntries(lines);
        lines.expect("Files:");
    }

    @Test
    void equalNamesInDifferentGroupsAreResolvedAndDeduplicatedByPath() throws Exception {
        // second/units has an editable constant prefill. It is a dependency
        // even though it cannot itself go stale. The final literal is not a path.
        Lines lines = survey("paths", 1).problems();
        lines.expect(TITLE + "4");
        question(lines, "quote, row 9", "${units}", "units, row 6");
        question(lines, "quote, row 16", "${units}", "units, row 14");
        repeat(lines, "fees, row 19", "${units} + ${units} + ${units}", "units, row 6; units, row 14",
                "index() <= (${units} + ${units} + ${units})");
        question(lines, "description, row 23", "concat('/data/first/units: ', ${quote})", "quote, row 16");
        lines.expect("Files:");
    }

    @Test
    void missingCatalogRowsOmitOnlyTheCorrespondingRowSuffixes() throws Exception {
        Lines lines = survey("missing", 1).problems();
        lines.expect(TITLE + "3");
        question(lines, "subtotal", "${extra} + ${amount}", "amount; extra, row 8");
        repeat(lines, "rows", "${amount}", "amount", "index() <= ${amount}");
        question(lines, "grand, row 31", "${subtotal}", "subtotal");
        lines.expect("Files:");
    }

    @Test
    void constantsAndUncountedRepeatsGiveNoSectionEvenWithReferencesElsewhere() throws Exception {
        // size occurs in relevance, required, readonly, a constraint, a
        // read-only calculation and quoted text, never as a mutable input to a risk.
        Run run = survey("safe", 2);
        run.problems().expect("Files:");
        assertTrue(run.report().stream().noneMatch(line -> line.contains(TITLE)), run.report()::toString);
    }

    @Test
    void protectionMustReachEveryEditableQuestionInsideTheRepeat() throws Exception {
        // covered mixes direct guards, inherited guards across groups and unguarded
        // read-only fields. The guard on guarded_copy does not protect a prefill.
        Lines lines = survey("guards", 1).problems();
        lines.expect(TITLE + "4");
        repeat(lines, "partial, row 20", "${size}", "size, row 3", "index() <= ${size}");
        repeat(lines, "literal, row 28", "${size}", "size, row 3", "index() <= ${size}");
        repeat(lines, "exposed, row 33", "${size}", "size, row 3", "index() <= ${size}");
        question(lines, "prefill, row 39", "${size}", "size, row 3");
        lines.expect("Files:");
    }

    @Test
    void countsDependingOnTheirOwnQuestionsAreExcludedEvenWithOutsideInputs() throws Exception {
        // roster refers directly to person, jobs indirectly to hours via total.
        // The same total is an external dependency for other.
        Lines lines = survey("inside", 2).problems();
        lines.expect(TITLE + "1");
        repeat(lines, "other, row 16", "if(${total} > 0, 1, 2)", "hours, row 13",
                "index() <= (if(${total} > 0, 1, 2))");
        lines.expect("Files:");
    }

    private static void betweenNoteAndConstraint(Lines lines, String prefix) {
        lines.expect(prefix + NOTES + "1",
                "  stop_here, row 63: required and still shown at the end, the form cannot be finalised",
                "    submissions (1 of 1): 1");
        lines.starting("    to correct: ");
        lines.expect(prefix + TITLE + "1");
        question(lines, "estimate, row 65", "${size}", "size, row 61");
        lines.expect(prefix + "Unsatisfied constraints: 1");
    }

    @Test
    void theSectionImmediatelyFollowsBlockingNotesAndPrecedesUnsatisfiedConstraints() throws Exception {
        betweenNoteAndConstraint(survey("blocked", 1).problems(), "");
    }

    @Test
    void risksAloneAddNoConsoleLine() throws Exception {
        List<String> out = survey("order", 3).out();
        assertEquals(2, out.size(), out::toString);
        assertTrue(out.stream().noneMatch(line -> line.contains(TITLE)), out::toString);
    }

    private static void checkEntries(Lines lines, String prefix) {
        lines.expect(prefix + TITLE + "2");
        question(lines, "revision, row 44", "${size}", "size, row 42");
        repeat(lines, "guests, row 49", "${visitors}", "visitors, row 48", "index() <= ${visitors}");
    }

    @Test
    void theBackCheckUsesItsOwnCatalogAndPrefixesOnlyItsSectionHeading() throws Exception {
        Run run = checked("skipped", "check");
        Lines main = run.problems();
        skippedEntries(main);
        main.starting("Back-check: ");
        Lines check = run.after(AFTER_COMPARISONS);
        checkEntries(check, CHECK);
        check.expect("Files:");
    }

    @Test
    void aRiskOnlyInTheBackCheckAddsNeitherASurveySectionNorAProblemNotice() throws Exception {
        Run run = checked("plain", "check");
        run.problems().starting("Back-check: ");
        Lines check = run.after(AFTER_COMPARISONS);
        checkEntries(check, CHECK);
        check.expect("Files:");
        assertEquals(3, run.out().size(), run.out()::toString);
        assertTrue(run.out().get(2).startsWith("Back-check: "), run.out()::toString);
        assertTrue(run.out().stream().noneMatch(line -> line.startsWith(CHECK)), run.out()::toString);
    }

    @Test
    void aRiskOnlyInTheSurveyDoesNotLeakIntoTheBackCheck() throws Exception {
        Run run = checked("check", "plain");
        Lines main = run.problems();
        checkEntries(main, "");
        main.starting("Back-check: ");
        run.after(AFTER_COMPARISONS).expect("Files:");
        assertEquals(3, run.out().size(), run.out()::toString);
    }

    @Test
    void realBackCheckProblemsStillGetOneNoticeAlongsideTheRiskSection() throws Exception {
        Run run = checked("plain", "blocked");
        betweenNoteAndConstraint(run.after(AFTER_COMPARISONS), CHECK);
        assertEquals(4, run.out().size(), run.out()::toString);
        assertEquals(1, run.out().stream().filter(line -> line.startsWith(CHECK)).count(),
                run.out()::toString);
        assertTrue(run.out().stream().noneMatch(line -> line.contains(TITLE)), run.out()::toString);
    }

    @Test
    void repeatingTheSameSeedReproducesTheWholeSectionIncludingAdvice() throws Exception {
        Run first = survey("order", 2);
        first.problems().expect(TITLE + "5");
        assertEquals(first.report(), survey("order", 2).report());
    }
}
