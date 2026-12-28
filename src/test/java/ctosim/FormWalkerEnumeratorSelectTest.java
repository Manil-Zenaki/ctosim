package ctosim;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment3SearchSupport.items;
import static ctosim.FormWalkerAmendment3SearchSupport.selectControl;
import static ctosim.FormWalkerAmendment16Support.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerEnumeratorSelectTest {
    private static LoadedForm roster(String control, String type, String attrs, String... values)
            throws Exception {
        return form("<answer/>", bind("answer", type, attrs), selectControl(control, "answer", "", items(values)));
    }

    private static final String CODES = """
            "specialValues":["void","absent"], "dontKnowCodes":["?","DK"],
            "refuseCodes":["no","RF"], "specialRate":1, "missingRate":0,
            "fields":{"answer":{"value":"void"}}
            """;

    private static LoadedForm team() throws Exception {
        return roster("select1", "string", "", "void", "DK", "no", "Léa", "?", "T7", "RF", "absent", "dk");
    }

    @Test void exactCapacityAfterAllExclusionsGivesEachEnumeratorADifferentEligibleValue() throws Exception {
        var walker = assigned(team(), 3, CODES);
        assertTrue(walker.configWarnings().isEmpty());
        var answers = new HashSet<String>();
        for (int e = 1; e <= 3; e++) {
            Submission row = walker.walk(1, visit(e));
            assertEquals(1, row.answered());
            assertTrue(row.warnings().isEmpty(), row.warnings().toString());
            answers.add(value(row, "answer"));
        }
        assertEquals(Set.of("Léa", "T7", "dk"), answers);
    }

    @Test void assignmentIsIndependentOfVisitOrderAndConsistentAcrossFreshLoads() throws Exception {
        var first = assigned(team(), 3, CODES);
        var second = assigned(team(), 3, CODES);
        var expected = new HashMap<Integer, String>();
        for (int e : new int[]{3, 1, 2}) {
            expected.put(e, value(first.walk(70 + e, visit(e)), "answer"));
        }
        assertEquals(3, new HashSet<>(expected.values()).size());
        for (int e : new int[]{2, 1, 3}) {
            var later = new Visit(e, visit(e).start().plusDays(15), 2.8, 11.9, null);
            Submission row = second.walk(e, later);
            assertEquals(expected.get(e), value(row, "answer"));
            assertSameSubmission(row, first.walk(e, later));
        }
    }

    @Test void standaloneDrawsUseOneStableChoicePerUsernameEvenWithSurplusChoices() throws Exception {
        var form = form("<user/><answer/>",
                bind("user", "string", "calculate=\"username()\"") + bind("answer", "string", ""),
                selectControl("select1", "answer", "", items("A", "B", "C", "D", "E")));
        var walker = assigned(form, 3, "\"missingRate\":0");
        var byUser = new HashMap<String, String>();
        for (int n = 1; n <= 64; n++) {
            Submission row = walker.walk(n);
            String user = value(row, "user");
            String answer = value(row, "answer");
            assertTrue(Set.of("A", "B", "C", "D", "E").contains(answer));
            byUser.putIfAbsent(user, answer);
            assertEquals(byUser.get(user), answer, user);
        }
        assertEquals(3, new HashSet<>(byUser.values()).size());
        for (int e = 1; e <= 3; e++) {
            assertEquals(byUser.get("enumerator0" + e), value(walker.walk(80, visit(e)), "answer"));
        }
    }

    @Test void selectMultipleStoresExactlyOneValueEvenWhenTheOverrideListsSeveral() throws Exception {
        var walker = assigned(roster("select", "string", "", "99", "B", "A", "-98"), 2, """
                "missingRate":0, "specialRate":1, "fields":{"answer":{"value":"B A"}}
                """);
        var answers = new HashSet<String>();
        for (int e = 1; e <= 2; e++) {
            String answer = value(walker.walk(1, visit(e)), "answer");
            answers.add(answer);
            assertEquals(answer, value(walker.walk(77, visit(e)), "answer"));
        }
        assertEquals(Set.of("B", "A"), answers);
    }

    @Test void numericSelectUsesOfferedCodesAndTheConfiguredSpecialListInPlaceOfDefaults() throws Exception {
        var walker = assigned(roster("select1", "int", "", "42", "99", "11", "98"), 2, """
                "missingRate":1, "specialValues":["42"], "refuseCodes":["11"]
                """);
        var answers = new HashSet<String>();
        for (int e = 1; e <= 2; e++) answers.add(value(walker.walk(1, visit(e)), "answer"));
        assertEquals(Set.of("98", "99"), answers);
    }

    @Test void aSingleUsableChoiceIsSharedWhenThereAreMoreEnumeratorsThanChoices() throws Exception {
        var walker = assigned(roster("select1", "string", "", "-99", "crew", "98"), 4,
                "\"missingRate\":1");
        for (int e = 1; e <= 4; e++) {
            assertEquals("crew", value(walker.walk(e, visit(e)), "answer"));
        }
    }

    @Test void withTooFewChoicesTheAnswerStillDependsOnlyOnTheEnumerator() throws Exception {
        var walker = assigned(roster("select1", "string", "", "B", "99", "A"), 5,
                "\"missingRate\":0, \"specialRate\":1");
        for (int e = 1; e <= 5; e++) {
            String answer = value(walker.walk(e, visit(e)), "answer");
            assertTrue(Set.of("A", "B").contains(answer));
            assertEquals(answer, value(walker.walk(e + 7, visit(e)), "answer"));
        }
    }

    @Test void noEligibleChoiceRestoresTheOrdinaryOverrideAndWarnsOnEachWalk() throws Exception {
        var walker = assigned(roster("select1", "string", "", "RF", "void", "DK"), 2, CODES);
        assertTrue(walker.configWarnings().isEmpty());
        assertFallback(walker.walk(12, visit(1)), "void");
        assertFallback(walker.walk(18, visit(2)), "void");
    }

    @Test void noEligibleChoiceCanStillBeAnsweredByTheOrdinarySpecialDraw() throws Exception {
        var form = form("<staffList/>", bind("staffList", "string", ""),
                selectControl("select", "staffList", "", items("-99", "unknown")));
        var row = walk(form, """
                "enumeratorQuestion":"staffList", "enumerators":1, "dontKnowCodes":["unknown"],
                "missingRate":0, "specialRate":1
                """);
        assertEquals("-99", value(row, "staffList"));
        assertWarning(row, "submission 1:", "staffList");
    }

    @Test void rejectedSelectValueRestoresTheNormalAnswerAndNamesTheActualField() throws Exception {
        var form = form("<staffBadge/>", bind("staffBadge", "string", "constraint=\". = '99'\""),
                selectControl("select1", "staffBadge", "", items("A", "99")));
        var row = walk(form, """
                "enumeratorQuestion":"staffBadge", "enumerators":1, "missingRate":0,
                "fields":{"staffBadge":{"value":"99"}}
                """);
        assertEquals("99", value(row, "staffBadge"));
        assertEquals(1, row.answered());
        assertWarning(row, "submission 1:", "staffBadge");
    }

    @Test void aSelectWithoutTheSettingStillHonorsItsSpecialOverride() throws Exception {
        Submission row = walk(team(), CODES);
        assertEquals("void", value(row, "answer"));
        assertTrue(row.warnings().isEmpty());
    }

    @Test void aMultiSelectThatRequiresTwoChoicesFallsBackToItsOrdinaryPair() throws Exception {
        var form = roster("select", "string", "constraint=\"count-selected(.) = 2\"", "A", "B", "C");
        var walker = assigned(form, 2, """
                "missingRate":0, "fields":{"answer":{"value":"B C"}}
                """);
        assertFallback(walker.walk(19, visit(1)), "B C");
    }

    @Test void aChoiceFilterLimitsTheRosterAndWeightsCannotCollapseItToOneValue() throws Exception {
        var form = form("<district/><answer/>",
                bind("district", "string", "") + bind("answer", "string", ""),
                input("district") + """
                <select1 ref="/data/answer"><label>Staff</label>
                  <itemset nodeset="instance('roster')/root/item[area = /data/district]">
                    <label ref="label"/><value ref="code"/>
                  </itemset>
                </select1>
                """, "", """
                <instance id="roster"><root>
                  <item><area>S</area><code>X</code><label>South</label></item>
                  <item><area>N</area><code>Y</code><label>North one</label></item>
                  <item><area>N</area><code>Z</code><label>North two</label></item>
                </root></instance>
                """);
        var walker = assigned(form, 2, """
                "missingRate":0, "fields":{"district":{"value":"N"},"answer":{"weights":{"Y":1,"Z":0}}}
                """);
        var answers = new HashSet<String>();
        for (int e = 1; e <= 2; e++) answers.add(value(walker.walk(e, visit(e)), "answer"));
        assertEquals(Set.of("Y", "Z"), answers);
    }

    @Nested class LoadedChoices extends FormWalkerAmendment3SearchSupport {
        @Test void onlyValuesOfferedByTheSearchCanIdentifyEnumerators() throws Exception {
            var form = search("select1", "search('search','matches','region','2')", "code", "99");
            var walker = assigned(form, 2, "\"missingRate\":1");
            var values = new HashSet<String>();
            for (int e = 1; e <= 2; e++) values.add(value(walker.walk(4, visit(e)), "answer"));
            assertEquals(Set.of("V02", "V05"), values);
        }

        @Test void aValidButEmptyListFallsBackToBlankWithAFieldWarning() throws Exception {
            var form = search("select1", "search('search','matches','region','absent')", "code");
            var walker = assigned(form, 1, "\"missingRate\":0");
            assertFallback(walker.walk(13), "");
        }
    }
}
