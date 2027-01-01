package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliBlockingNotesTest extends CliProtectionSupport {
    private static final String NOTES = "NOTES THAT BLOCK THE FORM";
    private static final String REASON =
            ": required and still shown at the end, the form cannot be finalised";
    private static final String TWENTY =
            "1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20";

    @Test
    void finalVisibilityOwnRelevanceAndInheritedReferencesDetermineTheDetails() throws Exception {
        Run run = simulateForm("blocking-details", 1, null);
        Lines lines = run.problems();
        details(lines, "", "    submissions (1 of 1): 1");
        lines.expect("Files:");
        assertFalse(report(output()).contains("\r"), "Even embedded CRs must be flattened");
        assertEquals(3, run.out().size(), run.out().toString());
        summary(run.out().get(2), NOTES, "alert", "inherited", "constant", "unlisted");
        for (String excluded : List.of("temporary", "optional", "filled")) {
            assertFalse(run.out().get(2).contains(excluded), run.out().get(2));
        }
    }

    private static void details(Lines lines, String prefix, String submissions) {
        String alertRelevance = "${district} = 'Côte' and ${empty} = '' and ${finish} = 'yes'";
        lines.expect(prefix + NOTES + ": 4");
        lines.expect("  alert, row 8" + REASON, submissions,
                "    relevance: " + alertRelevance,
                "    in submission 1: district = Côte; empty = (blank); finish = yes; open = yes; origin = Île de Ré");
        lines.advice("alert");
        lines.expect("  inherited, row 9" + REASON, submissions,
                "    in submission 1: open = yes; origin = Île de Ré");
        lines.advice("inherited");
        lines.expect("  constant, row 12" + REASON, submissions, "    relevance: 1 = 1");
        lines.advice("constant");
        lines.expect("  unlisted" + REASON, submissions);
        lines.advice("unlisted");

        lines.expect(prefix + CliConditionSupport.LATER + "2");
        CliConditionSupport.later(lines, "alert, row 8", alertRelevance, "finish, row 17");
        CliConditionSupport.later(lines, "temporary, row 14", "${finish} != 'yes'", "finish, row 17");
    }

    @Test
    void firstOccurrenceOrdersPathsAndOnlyTheFirstRepeatSuppliesValues() throws Exception {
        Run run = simulateForm("blocking-roster", 6, "blocking-roster");
        // Two possible ids cycle. Their initial permutation is deliberately unspecified.
        String first = column(output().resolve("Roster_WIDE.csv"), "serial").get(0);
        String next = first.equals("1") ? "2" : "1";
        Lines lines = run.problems();
        lines.expect(NOTES + ": 4");
        serialNote(lines, first, 1, "1, 3, 5");
        lines.expect("  review, row 8" + REASON,
                "    submissions (6 of 6): 1, 2, 3, 4, 5, 6",
                "    relevance: ${ordinal} > 0 and ${serial} > 0",
                "    in submission 1: ordinal = 1; serial = " + first);
        lines.advice("review");
        lines.expect("  review, row 11" + REASON, "    submissions (6 of 6): 1, 2, 3, 4, 5, 6");
        lines.advice("review");
        serialNote(lines, next, 2, "2, 4, 6");
        lines.expect("Files:");
        assertEquals(3, run.out().size());
        summary(run.out().get(2), NOTES, serialField(first), "review", "review", serialField(next));
    }

    private static String serialField(String value) {
        return value.equals("1") ? "one" : "two";
    }

    private static void serialNote(Lines lines, String value, int first, String numbers) {
        String field = serialField(value);
        lines.expect("  " + field + ", row " + (value.equals("1") ? 3 : 4) + REASON,
                "    submissions (3 of 6): " + numbers,
                "    relevance: ${serial} = " + value,
                "    in submission " + first + ": serial = " + value);
        lines.advice(field);
    }

    @Test
    void twentySubmissionsAreListedInFull() throws Exception {
        singleNote(20, TWENTY);
    }

    @Test
    void twentyFirstSubmissionAffectsTheCountButNotTheDisplayedNumbers() throws Exception {
        singleNote(21, TWENTY + ", ...");
    }

    private void singleNote(int n, String numbers) throws Exception {
        attach("outlets.csv");
        Run run = simulateForm("blocking-order", n, "blocking-plain");
        Lines lines = run.problems();
        lines.expect(NOTES + ": 1", "  stop_here, row 7" + REASON,
                "    submissions (" + n + " of " + n + "): " + numbers);
        lines.advice("stop_here");
        lines.expect("Files:");
        assertEquals(3, run.out().size());
        summary(run.out().get(2), NOTES, "stop_here");
    }

    @Test
    void nonRequiredNoteAddsNeitherASectionNorASummary() throws Exception {
        attach("outlets.csv");
        Run run = simulateForm("blocking-order", 1, "blocking-skip");
        assertTrue(run.report().stream().noneMatch(line -> line.contains(NOTES)));
        assertEquals(3, run.out().size());
        summary(run.out().get(2), EMPTY, "vacancy");
    }

    @Test
    void notesFollowEmptyListsDirectlyWhenThereAreNoLostAnswers() throws Exception {
        attach("outlets.csv");
        Run run = simulateForm("blocking-order", 1, "blocking-stay");
        Lines lines = afterSection(run, EMPTY + ": 1");
        lines.expect(NOTES + ": 1", "  stop_here, row 7" + REASON, "    submissions (1 of 1): 1");
        lines.advice("stop_here");
        lines.expect("Files:");
        assertEquals(4, run.out().size());
        summary(run.out().get(2), EMPTY, "vacancy");
        summary(run.out().get(3), NOTES, "stop_here");
    }

    @Test
    void notesFollowLostAnswersBeforeUnsatisfiedConstraintsAndBeforeTheLastErrorSummary() throws Exception {
        attach("outlets.csv");
        Run run = simulateForm("blocking-order", 1, null);
        mixedSection(run, "", "    submissions (1 of 1): 1");
        List<String> out = run.out();
        int end = out.size();
        summary(out.get(end - 3), LOST, "market");
        summary(out.get(end - 2), NOTES, "stop_here");
        assertTrue(out.get(end - 1).startsWith("FORM ERRORS:"), out.toString());
        assertEquals(1, out.stream().filter(line -> line.startsWith(NOTES + ":")).count());
    }

    private static Lines afterSection(Run run, String title) {
        List<String> lines = run.report();
        int heading = lines.indexOf(title);
        assertTrue(heading >= 0, () -> "Missing " + title + " in " + lines);
        int i = heading + 1;
        while (i < lines.size() && lines.get(i).startsWith("  ")) i++;
        return new Lines(lines, i);
    }

    private static void mixedSection(Run run, String prefix, String submissions) {
        Lines lines = afterSection(run, prefix + LOST + ": 1");
        lines.expect(prefix + NOTES + ": 1", "  stop_here, row 7" + REASON, submissions);
        lines.advice("stop_here");
        lines.starting(prefix + "Unsatisfied constraints: ");
    }

    @Test
    void notesAloneOnTheBackCheckTriggerExactlyOneNoticeAndUseItsOwnCountsAndRows() throws Exception {
        Run run = simulateForm("clean", 5, "blocking-check", "--backcheck",
                form("blocking-details").form().toString());
        Lines lines = run.after("  differences: ");
        details(lines, CHECK, "    submissions (2 of 2): 1, 2");
        lines.expect("Files:");
        assertFalse(run.report().stream().anyMatch(line -> line.startsWith(NOTES)));
        assertEquals(4, run.out().size(), run.out().toString());
        assertTrue(run.out().get(2).startsWith("Back-check: "));
        checkNotice(run.out().get(3));
    }

    @Test
    void mainNotesDoNotTriggerAProblemNoticeForACleanBackCheck() throws Exception {
        Run run = simulateForm("blocking-details", 5, "blocking-check", "--backcheck",
                form("clean").form().toString());
        run.after("  differences: ").expect("Files:");
        assertEquals(4, run.out().size(), run.out().toString());
        assertTrue(run.out().get(2).startsWith("Back-check: "));
        summary(run.out().get(3), NOTES, "alert", "inherited", "constant", "unlisted");
    }

    @Test
    void mainAndBackCheckHaveIndependentSectionsAndTheCheckNoticePrecedesMainNotes() throws Exception {
        attach("outlets.csv");
        Run run = simulateForm("blocking-details", 5, "blocking-check", "--backcheck",
                form("blocking-order").form().toString());
        Lines lines = run.problems();
        details(lines, "", "    submissions (5 of 5): 1, 2, 3, 4, 5");
        lines.starting("Back-check: 2 of 5 ");
        mixedSection(run, CHECK, "    submissions (2 of 2): 1, 2");
        assertEquals(5, run.out().size(), run.out().toString());
        checkNotice(run.out().get(3));
        summary(run.out().get(4), NOTES, "alert", "inherited", "constant", "unlisted");
    }
}
