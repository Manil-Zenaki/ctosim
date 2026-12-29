package ctosim;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static ctosim.CliCorrectionSupport.assertCorrectedSection;
import static ctosim.CliTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class CliRepairedBlocksTest {
    @TempDir(factory = WorkspaceTempFactory.class)
    Path temp;

    private record Run(String report, String out) {}

    private Run execute(String name, int count, Map<String, ?> settings, Path output) throws Exception {
        Input input = fixture(temp, "repairs/" + name, name + ".xml");
        Path configFile = config(temp, JSON.writeValueAsString(settings));
        Result result = simulate(input, output, "-c", configFile.toString(), "-s", "7123",
                "-n", Integer.toString(count));
        success(result);
        return new Run(report(output), result.out());
    }

    // Only changing answer to target can hide check_text. For target "mixed" a
    // second check stays blocked whatever value the repair rule tries.
    private Run textRun(int count, String before, String target, boolean enableRepairs) throws Exception {
        Map<String, ?> answer = before == null ? Map.of("missingRate", 1) : Map.of("value", before);
        var rules = List.of(Map.of("blocker", "check_text", "fix", List.of("answer")),
                Map.of("blocker", "unresolved", "fix", List.of("answer")));
        return execute("text", count, Map.of(
                "missingRate", 0, "specialRate", 0,
                "fields", Map.of("target", Map.of("value", target), "answer", answer),
                "repairs", enableRepairs ? rules : List.of()), temp.resolve("out"));
    }

    // These fixtures have no other optional sections. Check both boundaries,
    // including all whitespace and the LF immediately preceding Files.
    private static void assertSections(Run run, String expected) {
        String report = run.report();
        int enumerators = report.indexOf("\nEnumerators: ");
        int files = report.indexOf("\nFiles:\n");
        assertTrue(enumerators >= 0 && files > enumerators, report);
        int start = report.indexOf('\n', enumerators + 1) + 1;
        assertCorrectedSection(expected, report.substring(start, files + 1));
        assertEquals(expected.contains("Repaired blocks:") ? 1L : 0L,
                report.lines().filter(line -> line.startsWith("Repaired blocks:")).count(), report);
    }

    @Test
    void oneRepairUsesTheBlockerRowAndPluralSubmissionsEvenForOne() throws Exception {
        Run run = textRun(1, "before", "after", true);
        assertSections(run, """
                Repaired blocks: 1
                  check_text, row 37
                    submissions (1 of 1): 1
                    answer changed in 1 submissions; in submission 1: before -> after
                    constraint: 1=0
                """);
    }

    @Test
    void aPreviouslyEmptyAnswerIsPrintedAsBlank() throws Exception {
        Run run = textRun(1, null, "filled", true);
        assertSections(run, """
                Repaired blocks: 1
                  check_text, row 37
                    submissions (1 of 1): 1
                    answer changed in 1 submissions; in submission 1: (blank) -> filled
                    constraint: 1=0
                """);
    }

    @Test
    void eachLineBreakInEitherValueBecomesOneSpaceAndOtherTextSurvives() throws Exception {
        Run run = textRun(1, "été\rA\nB\r\nC", "東京\n\nD\rE & F", true);
        assertSections(run, """
                Repaired blocks: 1
                  check_text, row 37
                    submissions (1 of 1): 1
                    answer changed in 1 submissions; in submission 1: été A B C -> 東京  D E & F
                    constraint: 1=0
                """);
    }

    @Test
    void noSectionWhenRulesAreConfiguredButNeverNeeded() throws Exception {
        assertSections(textRun(2, "same", "same", true), "");
    }

    @Test
    void aBlockedQuestionWithoutARuleIsNotARepair() throws Exception {
        Run run = textRun(1, "wrong", "right", false);
        assertSections(run, """
                Unsatisfied constraints: 1
                  check_text, row 37: 1=0
                    submissions (1 of 1): 1
                """);
    }

    @Test
    void anUnsuccessfulRepairAttemptCreatesNoSection() throws Exception {
        Run run = textRun(1, "mixed", "mixed", true);
        assertSections(run, """
                Unsatisfied constraints: 1
                  unresolved, row 41: 1=0
                    submissions (1 of 1): 1
                """);
    }

    @Test
    void successesFollowUnsatisfiedConstraintsAndExcludeFailedAttempts() throws Exception {
        Run run = textRun(2, "old", "mixed", true);
        assertSections(run, """
                Unsatisfied constraints: 1
                  unresolved, row 41: 1=0
                    submissions (2 of 2): 1, 2
                Repaired blocks: 1
                  check_text, row 37
                    submissions (2 of 2): 1, 2
                    answer changed in 2 submissions; in submission 1: old -> mixed
                    constraint: 1=0
                """);
    }

    @Test
    void aRepairLeavesBothOrdinaryOutputLinesUnchanged() throws Exception {
        Run baseline = textRun(1, "right", "right", false);
        Run repaired = textRun(1, "wrong", "right", true);
        assertEquals(2L, repaired.out().lines().count(), repaired.out());
        assertEquals(baseline.out(), repaired.out());
    }

    @Test
    void aRepairLeavesTheUnsatisfiedConstraintAnnouncementUnchanged() throws Exception {
        Run baseline = textRun(1, "mixed", "mixed", false);
        Run repaired = textRun(1, "wrong", "mixed", true);
        assertEquals(3L, repaired.out().lines().count(), repaired.out());
        assertEquals(baseline.out(), repaired.out());
    }

    @Test
    void exactlyTwentySubmissionsHaveNoEllipsis() throws Exception {
        Run run = textRun(20, "bad", "good", true);
        assertSections(run, """
                Repaired blocks: 1
                  check_text, row 37
                    submissions (20 of 20): 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20
                    answer changed in 20 submissions; in submission 1: bad -> good
                    constraint: 1=0
                """);
    }

    @Test
    void theTwentyFirstSubmissionCountsButOnlyTwentyNumbersAreShown() throws Exception {
        Run run = textRun(21, "bad", "good", true);
        assertSections(run, """
                Repaired blocks: 1
                  check_text, row 37
                    submissions (21 of 21): 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, ...
                    answer changed in 21 submissions; in submission 1: bad -> good
                    constraint: 1=0
                """);
    }

    @Test
    void fourNestedRepairsPerSubmissionCountOnceForBothBlockerAndField() throws Exception {
        Run run = execute("nested", 3, Map.of(
                "repeats", Map.of("min", 2, "max", 2),
                "fields", Map.of("quota", Map.of("value", 0)),
                "repairs", List.of(Map.of("blocker", "check_quota", "fix", List.of("quota")))),
                temp.resolve("out"));
        assertSections(run, """
                Repaired blocks: 1
                  check_quota, row 16
                    submissions (3 of 3): 1, 2, 3
                    quota changed in 3 submissions; in submission 1: 0 -> 7
                    constraint: 1=0
                """);
    }

    private Run pathsRun(Path output) throws Exception {
        return execute("paths", 5, Map.of(
                "id", "serial", "fields", Map.of("serial", Map.of("min", 1, "max", 5)),
                "missingRate", 0, "specialRate", 0,
                "repairs", List.of(Map.of("blocker", "*"))), output);
    }

    @Test
    void sameSeedReproducesTheReportWithDifferentRepairsAcrossSubmissions() throws Exception {
        assertEquals(pathsRun(temp.resolve("one")).report(), pathsRun(temp.resolve("two")).report());
    }

    @Test
    void pathsSeparateNamesakesAndFirstRecordsDetermineOrderCountsAndExamples() throws Exception {
        Path output = temp.resolve("out");
        Run run = pathsRun(output);
        // The five ids are a seeded permutation. Each id determines the only
        // possible repairs, independently of the order the plan visits them.
        List<String> ids = column(output.resolve("Repair paths_WIDE.csv"), "serial");
        String firstGate = """
                  gate, row 10
                    submissions (3 of 5): %s
                """.formatted(numbers(ids, "1", "2", "3"))
                + changes(ids, new Change("amount", 10, List.of("1", "2")),
                        new Change("amount", 20, List.of("3")))
                + "    constraint: 1=0\n";
        // /data/second/gate has no catalog entry. Its repair of west/amount
        // must not contribute to the same field's count under first/gate.
        String secondGate = """
                  gate
                    submissions (1 of 5): %s
                """.formatted(numbers(ids, "4"))
                + changes(ids, new Change("amount", 10, List.of("4")))
                + "    constraint: 1=0\n";
        String pair = """
                  check_pair, row 20
                    submissions (4 of 5): %s
                """.formatted(numbers(ids, "1", "2", "3", "4"))
                + changes(ids, new Change("zulu", 30, List.of("1", "2")),
                        new Change("alpha", 40, List.of("3", "4")))
                + "    constraint: 1=0\n";

        // Id 5 has no repair. The first other visit repairs its own gate
        // before check_pair. The other gate first appears on a later visit.
        boolean secondFirst = ids.stream().filter(id -> !id.equals("5")).findFirst().orElseThrow().equals("4");
        assertSections(run, "Repaired blocks: 3\n"
                + (secondFirst ? secondGate + pair + firstGate : firstGate + pair + secondGate));
    }

    private static String numbers(List<String> ids, String... selected) {
        return List.of(selected).stream().map(id -> ids.indexOf(id) + 1).sorted()
                .map(Object::toString).collect(Collectors.joining(", "));
    }

    private record Change(String field, int before, List<String> affectedIds) {}

    private static String changes(List<String> ids, Change... changes) {
        StringBuilder lines = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            for (Change change : changes) {
                if (change.affectedIds().contains(ids.get(i))
                        && ids.subList(0, i).stream().noneMatch(change.affectedIds()::contains)) {
                    lines.append("    %s changed in %d submissions; in submission %d: %d -> %s\n"
                            .formatted(change.field(), change.affectedIds().size(), i + 1, change.before(), ids.get(i)));
                }
            }
        }
        return lines.toString();
    }
}
