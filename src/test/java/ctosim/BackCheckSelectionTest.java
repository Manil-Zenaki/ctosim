package ctosim;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.BackCheckSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class BackCheckSelectionTest {
    @Test void halfUpAndMinimumApplyToEachEnumeratorsEligibleCountOnly() throws Exception {
        var form = survey(binary("item"));
        // 0, 1, 5, 6, 7 eligible. Excluded visits would change both the zero and even quotas.
        int[] eligible = {0, 1, 5, 6, 7};
        var visits = new ArrayList<Visit>();
        var cfg = settings(24, 5, "\"share\":0.5", "");
        for (int round = 0; round <= 7; round++) {
            for (int e = 1; e <= 5; e++) {
                if (round <= eligible[e - 1])
                    visits.add(new Visit(e, cfg.start().plusDays(round), 0, 0, null, 1, round != 0));
            }
        }
        var result = walkVisits(form, cfg, visits).check(new BackCheck(form, form, cfg));
        int[] counts = new int[5];
        int previous = 0;
        for (int i : result.interviews()) {
            assertTrue(i > previous);
            previous = i;
            var v = visits.get(i - 1);
            assertTrue(v.found());
            counts[v.enumerator() - 1]++;
        }
        assertArrayEquals(new int[]{0, 1, 3, 3, 4}, counts);
    }

    @Test void aTinyShareStillChecksOnePerNonemptyEnumerator() throws Exception {
        var form = survey(binary("item"));
        var cfg = settings(12, 3, "\"share\":0.000001", "");
        var data = fieldwork(form, cfg);
        var result = data.check(new BackCheck(form, form, cfg));
        assertEquals(List.of(1, 2, 3), result.interviews().stream()
                .map(i -> data.visits().get(i - 1).enumerator()).sorted().toList());
    }

    @Test void selectionIsUniformWithinTeamsWithoutReplacementAndSeedSensitive() throws Exception {
        var form = survey(binary("item"));
        int teams = 180;
        List<List<Integer>> samples = new ArrayList<>();
        for (long seed : new long[]{34, 91253}) {
            var cfg = seeded(seed, teams * 4, teams, "\"share\":0.5", "");
            var visits = new ArrayList<Visit>();
            for (int e = 1; e <= teams; e++)
                for (int day = 0; day < 4; day++) visits.add(at(e, cfg.start().plusDays(day), null));
            var selected = walkVisits(form, cfg, visits).check(new BackCheck(form, form, cfg)).interviews();
            assertEquals(teams * 2, selected.size());
            int[] positions = new int[4];
            int[][] pairs = new int[4][4];
            for (int e = 0; e < teams; e++) {
                int first = selected.get(2 * e) - 1, second = selected.get(2 * e + 1) - 1;
                assertEquals(e, first / 4);
                assertEquals(e, second / 4);
                assertTrue(first < second);
                positions[first % 4]++;
                positions[second % 4]++;
                pairs[first % 4][second % 4]++;
            }
            for (int observed : positions) assertUniformBin(observed, teams, 0.5, "position in team");
            for (int i = 0; i < 4; i++) {
                for (int j = i + 1; j < 4; j++) {
                    assertEquals(teams / 6.0, pairs[i][j], 5.5 * Math.sqrt(teams * 5.0 / 36),
                            "pair " + i + "," + j);
                }
            }
            samples.add(selected);
        }
        assertNotEquals(samples.get(0), samples.get(1));
    }

    @Test void blankIdsAndAllButTheFirstOccurrenceAcrossEnumeratorsAreExcluded() throws Exception {
        var form = survey(textField("code"));
        var cfg = settings(6, 2, ALL + "," + ALWAYS, "\"id\":\"code\",\"fields\":{\"code\":{\"missingRate\":1}}");
        var start = cfg.start();
        List<Visit> visits = List.of(
                at(2, start, "北-01"), at(1, start, "北-01"),
                at(1, start.plusDays(1), "B"), at(2, start.plusDays(1), "C"),
                at(1, start.plusDays(2), null), at(2, start.plusDays(2), "B"));
        var data = walkVisits(form, cfg, visits);
        var result = data.check(new BackCheck(form, form, cfg));
        assertEquals(List.of(1, 3, 4), result.interviews());
        assertEquals(List.of("北-01", "B", "C"), result.visits().stream().map(Visit::id).toList());
        for (int i = 0; i < 3; i++)
            assertEquals(result.visits().get(i).id(), value(result.submissions().get(i), "code"));
        assertTrue(result.differences().isEmpty());
    }

    @Test void lowerNumberWithSameIdBlocksLaterFoundInterviewEvenIfFirstWasNotFound() throws Exception {
        var form = survey(textField("code"));
        var cfg = settings(3, 1, ALL, "\"id\":\"code\"");
        var visits = List.of(new Visit(1, cfg.start(), 1, 2, "A", 1, false),
                new Visit(1, cfg.start().plusDays(1), 1, 2, "A", 2, true),
                at(1, cfg.start().plusDays(2), "B"));
        var data = walkVisits(form, cfg, visits);
        assertEquals(List.of(3), data.check(new BackCheck(form, form, cfg)).interviews());
    }

    @Test void idComesFromTheFinishedInterviewEvenWhenNoVisitIdWasAssigned() throws Exception {
        var main = survey(new Part("<code>HH-001</code>", bind("code", "string", ""), input("code")));
        var follow = survey(textField("code"), binary("newQ"));
        var cfg = settings(2, 1, ALL + "," + ALWAYS, "\"id\":\"code\"");
        var result = check(main, follow, cfg);
        assertEquals(List.of(1), result.interviews());
        assertEquals("HH-001", result.visits().get(0).id());
        assertEquals("HH-001", value(result.submissions().get(0), "code"));
    }

    @Test void withNoIdQuestionIdenticalAnswersDoNotSuppressInterviews() throws Exception {
        var form = survey(textField("code"));
        var cfg = settings(5, 1, ALL, "\"fields\":{\"code\":{\"value\":\"same\"}}");
        var result = check(form, form, cfg);
        assertEquals(numbers(5), result.interviews());
        result.visits().forEach(v -> assertNull(v.id()));
    }

    @Test void genuineRefusalsLeaveNoEligibleInterviews() throws Exception {
        var form = survey(one("agree", "1", "0"));
        var cfg = settings(6, 2, ALL, "\"consent\":{\"fields\":[\"agree\"],\"rate\":0}");
        var result = check(form, form, cfg);
        assertTrue(result.interviews().isEmpty());
        assertTrue(result.submissions().isEmpty());
        assertTrue(result.visits().isEmpty());
        assertTrue(result.differences().isEmpty());
    }

    @Test void fakeRefusalsRemainEligibleAndEveryFollowUpGivesConsent() throws Exception {
        var form = survey(binary("read"), binary("agree"));
        var cfg = settings(60, 2, ALL + "," + ALWAYS, """
                "consent":{"fields":["read","agree"],"yes":"yes","no":"no","rate":0.5},
                "problems":{
                """ + NO_ACCIDENTS + ",\"faults\":[\"fakeRefusal\"]}");
        var data = fieldwork(form, cfg);
        var fake = new HashSet<Integer>();
        for (var problem : data.problems())
            if (problem.problem().equals("fakeRefusal")) fake.add(problem.submission());
        assertFalse(fake.isEmpty(), "fixed-seed fixture must exercise injected refusals");
        var expected = new ArrayList<Integer>();
        for (var row : data.rows())
            if (fake.contains(row.number()) || value(row, "agree").equals("yes")) expected.add(row.number());
        var result = data.check(new BackCheck(form, form, cfg));
        assertEquals(expected, result.interviews());
        for (var row : result.submissions()) {
            assertEquals("yes", value(row, "read"));
            assertEquals("yes", value(row, "agree"));
        }
        assertEquals(fake.size(), result.differences().size());
        for (var d : result.differences()) {
            assertTrue(fake.contains(expected.get(d.backCheck() - 1)));
            assertEquals("agree", d.variable());
            assertEquals("no", d.value());
            assertEquals("yes", d.backCheckValue());
        }
    }

    @Test void aSuccessfulLaterAttemptBecomesAnAvailableFirstVisitAtTheOriginalLocation() throws Exception {
        var form = survey(one("home", "in", "out"), field("attempt", "int"));
        var cfg = settings(2, 1, ALL + "," + NEVER, """
                "visits":{"field":"home","available":"in","number":"attempt"}
                """);
        var visits = List.of(new Visit(1, cfg.start(), -1.2, 4.3, null, 1, false),
                new Visit(1, cfg.start().plusDays(1), -1.2, 4.3, null, 2, true));
        var result = walkVisits(form, cfg, visits).check(new BackCheck(form, form, cfg));
        assertEquals(List.of(2), result.interviews());
        var v = result.visits().get(0);
        assertEquals(1, v.attempt());
        assertTrue(v.found());
        assertEquals(-1.2, v.latitude());
        assertEquals(4.3, v.longitude());
        assertNull(v.id());
        assertEquals("in", value(result.submissions().get(0), "home"));
        assertEquals("1", value(result.submissions().get(0), "attempt"));
    }
}
