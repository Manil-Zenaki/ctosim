package ctosim;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.*;
import static ctosim.FieldworkAmendment9Support.*;
import static ctosim.FieldworkTestSupport.*;
import static ctosim.FormWalkerTestSupport.repeat;
import static org.junit.jupiter.api.Assertions.*;

class FieldworkAmendment9RandomnessTest {
    @Test
    void exactlyOneOfTheNoncontiguousQualifyingAnswersIsSelectedUniformly() throws Exception {
        int n = 600;
        var plan = new Fieldwork(jobs(), config8(n, 6, JOBS, when("marker", "${marker} != 'm2'")));
        int[] hits = new int[4];
        for (var submission : plan.walkAll()) {
            var actual = answers(submission, "marker");
            int selected = actual.indexOf("fixed");
            assertTrue(selected >= 0 && selected < 4 && selected != 1, actual.toString());
            var expected = new ArrayList<>(List.of("m1", "m2", "m3", "m4"));
            expected.set(selected, "fixed");
            assertEquals(expected, actual, "submission " + submission.number());
            hits[selected]++;
        }
        // Each marginal is Binomial(600, 1/3); 65 is over 5.6 standard deviations.
        for (int position : List.of(1, 3, 4)) {
            assertEquals(200.0, hits[position - 1], 65.0, "position " + position);
        }
        noMisses(plan);
    }

    @Test
    void aFilterUsesTheSameDueDrawAndCountsOnlyDueNonmatches() throws Exception {
        int n = 512;
        String data = """
                "profiles":{"eligible":1,"excluded":1},
                "fields":{"answer":{"expr":"profile()"}}
                """;
        var form = question("string", "");
        var plain = config8(n, 5, data);
        var unfiltered = new Fieldwork(form, config8(n, 5, data, edit("answer", "fixed", .4)));
        var due = unfiltered.walkAll();
        var run = compare(form, plain, config8(n, 5, data,
                rule("answer", "fixed", .4, null, ". = 'eligible'")));
        assertEquals(run.baseline().visits(), run.plan().visits());
        int eligible = 0;
        int corrected = 0;
        int missed = 0;
        for (int i = 0; i < n; i++) {
            var first = run.first().get(i);
            var last = run.last().get(i);
            boolean matches = answers(first, "answer").equals(List.of("eligible"));
            boolean isDue = answers(due.get(i), "answer").equals(List.of("fixed"));
            if (matches) eligible++;
            if (matches && isDue) {
                assertEquals(List.of("fixed"), answers(last, "answer"), "submission " + (i + 1));
                corrected++;
            } else {
                same(first, last);
                if (isDue) missed++;
            }
        }
        assertTrue(eligible > 150 && eligible < 362);
        assertEquals(.4 * eligible, corrected, 5.5 * Math.sqrt(.24 * eligible));
        assertTrue(missed > 0);
        oneMissReport(run.plan(), "answer", missed);
    }

    @Test
    void namingAPositionDoesNotRedrawWhichInterviewsAreDue() throws Exception {
        var form = repeat(true, false);
        String data = """
                "fields":{"size":{"value":3},"answer":{"value":"old"}}
                """;
        var legacy = new Fieldwork(form, config8(48, 1, data, edit("answer", "fixed", .5)));
        var targeted = new Fieldwork(form, config8(48, 1, data,
                rule("answer", "fixed", .5, "2", null)));
        var absent = new Fieldwork(form, config8(48, 1, data,
                rule("answer", "fixed", .5, "4", null)));
        var originalDraws = legacy.walkAll();
        var results = targeted.walkAll();
        absent.walkAll();
        int due = 0;
        for (int i = 0; i < results.size(); i++) {
            boolean selected = answers(originalDraws.get(i), "answer").contains("fixed");
            if (selected) due++;
            assertEquals(List.of("old", selected ? "fixed" : "old", "old"),
                    answers(results.get(i), "answer"));
        }
        assertTrue(due > 0 && due < 48);
        noMisses(targeted);
        oneMissReport(absent, "answer", due);
    }

    @Test
    void anUnmatchedRuleLeavesAnUnfilteredCorrectionsDrawsAndTimingIntact() throws Exception {
        var form = repeat(true, false);
        String data = """
                "fields":{"size":{"value":3},"answer":{"texts":["a","b","c"]}}
                """;
        String legacy = edit("answer", null, .65);
        var alone = new Fieldwork(form, config8(40, 2, data, legacy));
        var mixed = new Fieldwork(form, config8(40, 2, data, when("after", "false()"), legacy));
        sameRun(alone.walkAll(), mixed.walkAll());
        assertEquals(alone.visits(), mixed.visits());
        oneMissReport(mixed, "after", 40);
    }

    @Test
    void anOmittedValueRedrawsOnlyTheSelectedAnswerWithinItsOverride() throws Exception {
        var form = repeat(true, false);
        String data = """
                "fields":{"size":{"value":3},"answer":{"texts":["a","b"]}}
                """;
        var run = compare(form, config8(12, 1, data),
                config8(12, 1, data, rule("answer", null, 1, "2", "true()")));
        for (int i = 0; i < run.first().size(); i++) {
            var expected = answers(run.first().get(i), "answer");
            expected.set(1, expected.get(1).equals("a") ? "b" : "a");
            assertEquals(expected, answers(run.last().get(i), "answer"));
        }
        noMisses(run.plan());
    }

    @Test
    void qualifiedInstanceDrawsReproduceAcrossLoadsAndVaryWithSeed() throws Exception {
        var config = config8(24, 2, JOBS, when("job_code", "${job_code} != 'c3'"));
        var plan = new Fieldwork(jobs(), config);
        var first = plan.walkAll();
        sameRun(first, plan.walkAll());
        sameRun(first, new Fieldwork(jobs(), config).walkAll());
        var other = new Fieldwork(jobs(), config.withSeed(SEED + 1)).walkAll();
        boolean different = false;
        for (int i = 0; i < first.size(); i++) {
            int a = answers(first.get(i), "job_code").indexOf("fixed");
            int b = answers(other.get(i), "job_code").indexOf("fixed");
            assertTrue(a == 1 || a == 3);
            assertTrue(b == 1 || b == 3);
            if (a != b) different = true;
        }
        assertTrue(different, "changing seed should change which qualifying jobs are drawn");
        noMisses(plan);
    }
}
