package ctosim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FieldworkAmendment9Support.*;
import static ctosim.FieldworkTestSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FieldworkAmendment9ReportTest {
    @Test
    void emptyAndShortRostersContributeSeparatelyToEachCorrectionsCount() throws Exception {
        String data = """
                "profiles":{"empty":1,"small":1,"full":1},
                "fields":{"size":{"expr":"if(profile() = 'empty', 0, if(profile() = 'small', 1, 2))"},
                          "answer":{"value":"old"},"after":{"value":"end"}}
                """;
        var form = repeat(true, false);
        var run = compare(form, config8(60, 2, data), config8(60, 2, data,
                when("after", "${size} > 0"), at("answer", "2")));
        assertEquals(List.of(), run.plan().configWarnings());
        int[] sizes = new int[3];
        for (int i = 0; i < run.first().size(); i++) {
            var first = run.first().get(i);
            int size = Integer.parseInt(value(first, "size"));
            sizes[size]++;
            if (size == 0) {
                same(first, run.last().get(i));
            } else {
                assertEquals(size == 1 ? List.of("old") : List.of("old", "fixed"),
                        answers(run.last().get(i), "answer"));
                assertEquals("fixed", value(run.last().get(i), "after"));
            }
        }
        assertTrue(sizes[0] > 0 && sizes[1] > 0 && sizes[2] > 0);
        var reports = run.plan().warnings();
        assertEquals(2, reports.size(), reports.toString());
        warning(List.of(reports.get(0)), "after", sizes[0]);
        warning(List.of(reports.get(1)), "answer", sizes[0] + sizes[1]);
    }

    @Test
    void onlyFilteredElementsWithDueMissesGetReportsInConfigurationOrder() throws Exception {
        var plan = new Fieldwork(jobs(), config8(7, 1, JOBS,
                when("region", "false()"),
                rule("size", "2", 0, null, "false()"),
                at("marker", "5"),
                when("job_code", ". = 'c2'")));
        assertTrue(plan.warnings().isEmpty());
        var results = plan.walkAll();
        for (var result : results) {
            assertEquals(List.of("", "fixed", "c3", "c4"), answers(result, "job_code"));
            assertEquals("4", value(result, "size"));
        }
        var reports = plan.warnings();
        assertEquals(2, reports.size(), reports.toString());
        warning(List.of(reports.get(0)), "region", 7);
        warning(List.of(reports.get(1)), "marker", 7);
        assertThrows(UnsupportedOperationException.class, () -> reports.add("x"));
        sameRun(results, plan.walkAll());
        assertEquals(reports, plan.warnings());
        assertEquals(2, plan.warnings().size());
    }

    @Test
    void anUnmatchedConditionLeavesTheLegacySelectionAmongAnsweredCodes() throws Exception {
        var run = jobsWith(change("job_code", "x"), when("region", "false()"));
        // Only the answered codes are candidates for the legacy correction.
        var codes = answers(run.result(), "job_code");
        assertEquals("", codes.get(0));
        assertEquals(1, codes.stream().filter("x"::equals).count());
        oneMissReport(run.plan(), "region", 1);
    }

    @Test
    void anUnfilteredElementWithoutAnAnswerDoesNotAcquireAMissReport() throws Exception {
        var empty = oneRow(repeat(true, false), "\"fields\":{\"size\":{\"value\":0}}",
                change("answer", "x"), when("after", "false()"));
        same(empty.original(), empty.result());
        oneMissReport(empty.plan(), "after", 1);
    }

    @Test
    void qualifyingButAlreadyEqualIsNeitherAMissNorAReasonToReopen() throws Exception {
        var run = jobsWith(rule("job_code", "c3", 1, "3", ". = 'c3'"));
        same(run.original(), run.result());
        noMisses(run.plan());
    }

    @Test
    void aQualifyingAnswerRejectedByTheEngineIsNotAMiss() throws Exception {
        var form = question("int", "constraint=\". &lt; 10\"");
        var run = oneRow(form, "\"fields\":{\"answer\":{\"value\":3}}",
                rule("answer", "12", 1, null, ". = 3"));
        unchangedExceptWarnings(run.original(), run.result());
        assertWarning(run.result(), "answer", "12");
        noMisses(run.plan());
    }

    @Test
    void missesFollowPlanWarningsAndPrecedeTheSameDayFailureCount() throws Exception {
        // Ten hours from a morning start fits once, but cannot fit again that day.
        var form = fixture("<slow/><other/><third/>",
                bind("slow", "string", "ct:minimum-seconds=\"36000\"")
                        + bind("other", "string", "") + bind("third", "string", ""),
                input("slow") + input("other") + input("third"));
        String data = """
                "fieldworkDays":1,"interviewsPerDay":1,"speedViolationRate":0,
                "fields":{"slow":{"value":"original"},"other":{"value":"x"},"third":{"value":"y"}}
                """;
        var run = compare(form, config8(3, 1, data), config8(3, 1, data,
                when("third", "false()"), when("slow", "true()"), when("other", "false()")));
        sameRun(run.first(), run.last());
        var warnings = run.plan().warnings();
        assertEquals(4, warnings.size(), warnings.toString());
        assertEquals(run.baseline().warnings(), warnings.subList(0, 1));
        warning(List.of(warnings.get(1)), "third", 3);
        warning(List.of(warnings.get(2)), "other", 3);
        warning(List.of(warnings.get(3)), null, 3);
    }

    @Test
    void aResentCopyAndItsOriginalAreBothExcludedFromTheMissCount() throws Exception {
        // One target above the two enumerators' first submissions always has an original.
        var config = config8(10, 2, "", when("other", "false()"))
                .withProblems(InjectedProblemsTestSupport.only("resent", .1));
        var plan = new Fieldwork(metadata(), config);
        plan.walkAll();
        assertEquals(1, plan.problems().size());
        assertEquals("resent", plan.problems().get(0).problem());
        oneMissReport(plan, "other", 8);
    }

    @Test
    void zeroEligibleInterviewsDoNotGenerateAReportEvenWhenAllAreDue() throws Exception {
        var config = config8(5, 1, "", when("other", "false()"))
                .withProblems(InjectedProblemsTestSupport.only("short", 1));
        var plan = new Fieldwork(metadata(), config);
        plan.walkAll();
        assertEquals(5, plan.problems().size());
        noMisses(plan);
    }

    @Test
    void onlyInterviewsWithoutAnInjectedProblemContributeToTheCount() throws Exception {
        var config = config8(12, 2, "", when("other", "false()"))
                .withProblems(InjectedProblemsTestSupport.only("short", .25));
        var plan = new Fieldwork(metadata(), config);
        plan.walkAll();
        assertEquals(3, plan.problems().size());
        oneMissReport(plan, "other", 9);
    }
}
