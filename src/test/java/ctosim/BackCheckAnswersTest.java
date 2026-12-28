package ctosim;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.BackCheckSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.InjectedProblemsTestSupport.key;
import static org.junit.jupiter.api.Assertions.*;

class BackCheckAnswersTest {
    @Test void zeroRateCopiesAllSupportedKinds() throws Exception {
        var form = survey(textField("name"), field("age", "int"), field("weight", "decimal"),
                field("birth", "date"), field("clock", "time"), field("stamp", "dateTime"),
                binary("worked"), choices("items", "select", "", "a", "b", "c"));
        var cfg = settings(8, 1, ALL + "," + NEVER, "");
        var data = fieldwork(form, cfg);
        var result = data.check(new BackCheck(form, form, cfg));
        for (int i = 0; i < 8; i++) {
            for (String name : List.of("name", "age", "weight", "birth", "clock", "stamp", "worked", "items")) {
                String original = value(data.rows().get(i), name);
                assertFalse(original.isEmpty(), name);
                assertEquals(original, value(result.submissions().get(i), name), name);
            }
        }
        assertTrue(result.differences().isEmpty());
    }

    @Test void exactQuestionsBeatProblemsRatesAndOverridesWhileOwnAndNewQuestionsUseOverrides() throws Exception {
        var main = survey(textField("house"), textField("note"), textField("independent"));
        var follow = survey(textField("code"), textField("alias"), textField("independent"), textField("newQ"));
        var cfg = settings(1, 1, ALWAYS + """
                ,"match":{"code":"house","alias":"note"},"same":["alias"],"own":["independent"]
                """, """
                "id":"house","fields":{"house":{"texts":["家-007"]},"note":{"value":"école"},
                "alias":{"value":"override"},"code":{"value":"different"},"independent":{"value":"own"},
                "newQ":{"value":"☀"}}
                """);
        var data = fieldwork(main, cfg);
        var result = new BackCheck(main, follow, cfg).run(data.rows(), data.visits(),
                List.of(data.problem(1, "other", "note", "école")));
        var row = result.submissions().get(0);
        assertEquals("家-007", value(row, "code"));
        assertEquals("école", value(row, "alias"));
        assertEquals("own", value(row, "independent"));
        assertEquals("☀", value(row, "newQ"));
        assertTrue(result.differences().isEmpty());
    }

    @Test void unitRateChangesEveryMutableKindAndRecordsRawValuesInQuestionOrder() throws Exception {
        var form = survey(textField("z"), field("whenDay", "date"), field("whenTime", "time"),
                field("moment", "dateTime"), choices("food", "select", "", "a", "b", "c"), binary("a"));
        var cfg = settings(3, 1, ALL + "," + ALWAYS, "");
        var data = fieldwork(form, cfg);
        var result = data.check(new BackCheck(form, form, cfg));
        var expected = new ArrayList<BackCheck.Difference>();
        for (int i = 0; i < 3; i++) {
            var before = data.rows().get(i);
            var after = result.submissions().get(i);
            for (String name : List.of("z", "whenDay", "whenTime", "moment", "food", "a")) {
                String old = value(before, name), next = value(after, name);
                assertFalse(next.isBlank(), name);
                if (name.equals("food")) {
                    var picked = Set.of(next.split(" "));
                    assertTrue(Set.of("a", "b", "c").containsAll(picked));
                    assertNotEquals(Set.of(old.split(" ")), picked);
                } else assertNotEquals(old, next, name);
                expected.add(new BackCheck.Difference(i + 1, key(after), key(before), "", "enumerator01",
                        "backchecker0" + (1 + i % 2), name, name, 3, old, next, "rate"));
            }
        }
        assertEquals(expected, result.differences());
    }

    @Test void numericRateChangesAreCloseNonnegativeWhenRequiredAndAccepted() throws Exception {
        var follow = survey(field("zero", "int"), field("small", "decimal"),
                field("big", "int", "constraint=\". &gt;= 200 and . &lt;= 210\""),
                field("fraction", "decimal"), field("negative", "int"));
        // Defaults in the main instance leave the follow-up generator free to change the values.
        var main = survey(number("zero", "int", "0"), number("small", "decimal", "0.5"),
                number("big", "int", "200"), number("fraction", "decimal", "20.5"),
                number("negative", "int", "-40"));
        var cfg = settings(16, 1, ALL + "," + ALWAYS, """
                "integerRange":{"min":-500,"max":500},"decimalRange":{"min":-500,"max":500}
                """);
        var data = fieldwork(main, cfg);
        var result = data.check(new BackCheck(main, follow, cfg));
        for (int i = 0; i < 16; i++) {
            for (String name : List.of("zero", "small", "big", "fraction", "negative")) {
                double original = Double.parseDouble(value(data.rows().get(i), name));
                double next = Double.parseDouble(value(result.submissions().get(i), name));
                assertNotEquals(original, next, name);
                assertTrue(Math.abs(original - next) <= Math.max(1, Math.abs(original) * .25), name + "=" + next);
                if (original >= 0) assertTrue(next >= 0, name);
                if (name.equals("big")) assertTrue(next >= 200 && next <= 210);
                if (name.equals("zero")) assertEquals(1.0, next);
            }
        }
        assertEquals(16 * 5, result.differences().size());
    }

    private static Part number(String name, String type, String initial) {
        return new Part("<" + name + ">" + initial + "</" + name + ">", bind(name, type, ""), input(name));
    }

    @Test void decimalWithOnlyOneAcceptedNumberCannotDifferByChangingItsSpelling() throws Exception {
        var main = survey(number("weight", "decimal", "2.500"));
        var follow = survey(field("amount", "decimal", "constraint=\". = 2.5\""));
        var cfg = settings(1, 1, ALWAYS + ",\"match\":{\"amount\":\"weight\"}",
                "\"fields\":{\"amount\":{\"value\":\"2.50\"}}");
        var result = check(main, follow, cfg);
        assertEquals(2.5, Double.parseDouble(value(result.submissions().get(0), "amount")));
        assertTrue(result.differences().isEmpty());
    }

    @Test void changingMultipleSelectionsNeverAddsAnyConfiguredNonresponseCode() throws Exception {
        var main = survey(choices("foods", "select", "", "a"));
        var follow = survey(choices("foods", "select", "", "a", "b", "S", "D", "R"));
        var cfg = settings(20, 1, ALL + "," + ALWAYS, """
                "specialValues":["S"],"dontKnowCodes":["D"],"refuseCodes":["R"]
                """);
        var result = check(main, follow, cfg);
        assertEquals(20, result.differences().size());
        for (var row : result.submissions()) {
            var selected = Set.of(value(row, "foods").split(" "));
            assertTrue(selected.contains("b"));
            assertTrue(Set.of("a", "b").containsAll(selected));
        }
    }

    @Test void onlyPossibleDistantAlternativeIsAllowedWhenNoCloseValueIsAccepted() throws Exception {
        var main = survey(number("n", "int", "10"));
        var follow = survey(field("n", "int", "constraint=\". = 10 or . = 50\""));
        var cfg = settings(1, 1, ALWAYS, "\"integerRange\":{\"min\":50,\"max\":50}");
        var result = check(main, follow, cfg);
        assertEquals("50", value(result.submissions().get(0), "n"));
        assertEquals("rate", result.differences().get(0).reason());
    }

    @Test void changingANumericCodeDoesNotRequireStayingNearIt() throws Exception {
        var main = survey(number("n", "int", "-77"));
        var follow = survey(field("n", "int", "constraint=\". = -77 or . = 5\""));
        var cfg = settings(1, 1, ALWAYS, "\"dontKnowCodes\":[\"-77\"],\"integerRange\":{\"min\":5,\"max\":5}");
        var result = check(main, follow, cfg);
        assertEquals("5", value(result.submissions().get(0), "n"));
    }

    @Test void noAlternativeKeepsOriginalIncludingWhenAllOtherChoicesAreCodes() throws Exception {
        var main = survey(one("single", "sole"), one("codes", "ordinary"), number("n", "int", "7"));
        var follow = survey(one("single", "sole"), one("codes", "ordinary", "S", "D", "R"),
                field("n", "int", "constraint=\". = 7\""));
        var cfg = settings(1, 1, ALWAYS, """
                "specialValues":["S"],"dontKnowCodes":["D"],"refuseCodes":["R"],"integerRange":{"min":7,"max":7}
                """);
        var result = check(main, follow, cfg);
        var row = result.submissions().get(0);
        assertEquals("sole", value(row, "single"));
        assertEquals("ordinary", value(row, "codes"));
        assertEquals("7", value(row, "n"));
        assertTrue(result.differences().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"outlier", "skipModules", "dontKnow", "refuse", "other"})
    void eachMatchingProblemForcesAnOrdinaryAlternativeEvenAtZeroRate(String problem) throws Exception {
        var main = survey(one("source", "original"));
        var follow = survey(one("target", "original", "S", "D", "R", "ok"));
        var cfg = settings(1, 1, NEVER + ",\"match\":{\"target\":\"source\"},\"type2\":[\"target\"]", """
                "specialValues":["S"],"dontKnowCodes":["D"],"refuseCodes":["R"]
                """);
        var data = fieldwork(main, cfg);
        var result = new BackCheck(main, follow, cfg).run(data.rows(), data.visits(),
                List.of(data.problem(1, problem, "source", "original")));
        var row = result.submissions().get(0);
        assertEquals("ok", value(row, "target"));
        assertEquals(List.of(new BackCheck.Difference(1, key(row), key(data.rows().get(0)), "",
                "enumerator01", "backchecker01", "target", "source", 2, "original", "ok", problem)),
                result.differences());
    }

    @Test void problemMatchingUsesInterviewNumberMainFieldAndCurrentValueAndPrecedesRate() throws Exception {
        var main = survey(one("source", "yes"), textField("id"));
        var follow = survey(binary("target"), textField("id"));
        var dataPlan = ALL + ",\"match\":{\"target\":\"source\"},\"type1\":[\"target\"]";
        for (String rates : List.of(NEVER, ALWAYS)) {
            var cfg = settings(4, 2, dataPlan + "," + rates, "\"id\":\"id\"");
            var visits = List.of(at(1, cfg.start(), "a"), at(2, cfg.start(), "a"),
                    at(2, cfg.start().plusDays(1), "c"), at(1, cfg.start().plusDays(1), "d"));
            var data = walkVisits(main, cfg, visits);
            var result = new BackCheck(main, follow, cfg).run(data.rows(), visits, List.of(
                    data.problem(1, "tooFast", "source", "yes"), data.problem(1, "other", "target", "yes"),
                    data.problem(2, "dontKnow", "source", "yes"), data.problem(3, "refuse", "source", "no"),
                    data.problem(3, "outlier", "source", "yes"), data.problem(4, "other", "source", "no")));
            assertEquals(List.of(1, 3, 4), result.interviews());
            assertEquals(rates.equals(NEVER) ? List.of("outlier") : List.of("rate", "outlier", "rate"),
                    result.differences().stream().map(BackCheck.Difference::reason).toList());
            var expected = new BackCheck.Difference(2, key(result.submissions().get(1)), key(data.rows().get(2)),
                    "c", "enumerator02", "backchecker02", "target", "source", 1, "yes", "no", "outlier");
            assertTrue(result.differences().contains(expected), result.differences().toString());
        }
    }

    @Test void anOwnAnswerIsNeitherCorrectedNorSubjectToInjectedFieldworkProblems() throws Exception {
        var form = survey(textField("memo"), field("slow", "string", "ct:minimum-seconds=\"180\""));
        var cfg = settings(6, 2, ALL + ",\"own\":[\"memo\",\"slow\"]", """
                "fields":{"memo":{"value":"initial"}},"speedViolationRate":0,
                "corrections":[{"field":"memo","value":"edited","rate":1}],
                "problems":{"shortDuration":1,"longDuration":0,"offHours":0,"overlap":0,"travel":0,
                "resent":0,"reinterview":0,"outliers":0,"faults":[]}
                """);
        var result = check(form, form, cfg);
        assertEquals(6, result.submissions().size());
        for (var row : result.submissions()) {
            assertEquals("initial", value(row, "memo"));
            assertTrue(seconds(row) >= 180);
        }
    }
}
