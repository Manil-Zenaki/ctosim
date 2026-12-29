package ctosim;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.FormWalkerAmendment16Support.*;
import static ctosim.FormWalkerAmendment3SearchSupport.items;
import static ctosim.FormWalkerAmendment3SearchSupport.selectControl;
import static ctosim.FormWalkerEnumeratorListSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 07, Amendment 16 – the questions that filter the enumerator list. */
class FormWalkerEnumeratorListTest {
    @Test
    void sixEnumeratorsFillBothThreePersonListsWithoutCollisions() throws Exception {
        var walker = assigned(teams("N", "S"), 6, """
                "missingRate":0, "fields":{"team":{"value":"S"}}
                """);
        var people = new HashSet<String>();
        for (int e = 1; e <= 6; e++) {
            Submission row = walker.walk(17, visit(e));
            assertTrue(row.warnings().isEmpty(), row.warnings().toString());
            assertEquals(2, row.answered());
            assertTrue(people.add(assignment(row).person()), "Repeated person for enumerator " + e);
        }
        assertEquals(Set.of("n1", "n2", "n3", "s1", "s2", "س٣"), people);
    }

    @Test
    void aSingleAvailableTeamStillHasThreeDistinctPlaces() throws Exception {
        var walker = assigned(teams("S"), 3, "\"missingRate\":1");
        var names = new HashSet<String>();
        for (int e = 1; e <= 3; e++) {
            names.add(assignment(walker.walk(e, visit(e))).person());
        }
        assertEquals(PEOPLE.get("S"), names);
    }

    @Test
    void onlyEligibleMembersOfTheFilteredListCountTowardsCapacity() throws Exception {
        var walker = assigned(teams("N", "S"), 4, """
                "missingRate":0, "dontKnowCodes":["n1"], "refuseCodes":["s2"]
                """);
        var names = new HashSet<String>();
        for (int e = 1; e <= 4; e++) {
            names.add(assignment(walker.walk(e, visit(e))).person());
        }
        assertEquals(Set.of("n2", "n3", "s1", "س٣"), names);
    }

    @Test
    void anEmptyFilteredListWarnsAboutTheEnumeratorQuestionAndKeepsTheTeam() throws Exception {
        var walker = assigned(teams("vacant"), 1, "\"missingRate\":0");
        Submission row = walker.walk(3, visit(1));
        assertEquals("vacant", value(row, "team"));
        assertEquals("", value(row, "answer"));
        assertWarning(row, "submission 3:", "answer");
    }

    @Test
    void evenWithSparePlacesTwoEnumeratorsUseDifferentTeams() throws Exception {
        var walker = assigned(teams("N", "S"), 2, "\"missingRate\":1");
        var first = assignment(walker.walk(1, visit(1)));
        var second = assignment(walker.walk(2, visit(2)));
        assertNotEquals(first.team(), second.team());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 6, 7})
    void teamAndPersonSurviveDifferentWalkOrdersEvenWhenPlacesRunOut(int count) throws Exception {
        var forward = assigned(teams("N", "S"), count, "\"missingRate\":0");
        var reverse = assigned(teams("N", "S"), count, "\"missingRate\":0");
        Map<Integer, Assignment> expected = new HashMap<>();
        for (int e = 1; e <= count; e++) {
            expected.put(e, assignment(forward.walk(e, visit(e))));
        }
        for (int e = count; e >= 1; e--) {
            assertEquals(expected.get(e), assignment(reverse.walk(30 + e, visit(e))));
            assertEquals(expected.get(e), assignment(forward.walk(60 + e, visit(e))));
        }
    }

    @Test
    void standaloneWalksUseTheSameTeamAndPersonAsTheCorrespondingVisit() throws Exception {
        var walker = assigned(teams("N", "S"), 4, "\"missingRate\":0");
        Map<String, Assignment> byUser = new HashMap<>();
        for (int e = 1; e <= 4; e++) {
            byUser.put("enumerator0" + e, assignment(walker.walk(e, visit(e))));
        }
        for (int n = 5; n <= 36; n++) {
            Submission row = walker.walk(n);
            assertEquals(byUser.get(value(row, "who")), assignment(row), "submission " + n);
        }
    }

    @Test
    void selectMultipleParentTakesExactlyOneTeamEvenWithAMultiTeamOverride() throws Exception {
        var form = roster("<team/>", bind("team", "string", ""),
                selectControl("select", "team", "", items("N", "S")),
                "selected(current()/../team, leader)");
        var walker = assigned(form, 2, """
                "missingRate":0, "fields":{"team":{"value":"N S"}}
                """);
        assertNotEquals(assignment(walker.walk(4, visit(1))).team(),
                assignment(walker.walk(5, visit(2))).team());
    }

    @Test
    void everyDirectSelectInACompoundFilterHasItsOwnStableAssignment() throws Exception {
        var form = roster("<team/><slot/>", bind("team", "string", "") + bind("slot", "string", ""),
                choice("team", "N", "S") + choice("slot", "am", "pm"),
                BY_TEAM + " and shift = current()/../slot");
        var walker = assigned(form, 2, """
                "missingRate":0, "fields":{"slot":{"value":"pm"},"team":{"value":"N"}}
                """);
        var leaders = new HashSet<String>();
        var slots = new HashSet<String>();
        for (int e = 1; e <= 2; e++) {
            Submission row = walker.walk(1, visit(e));
            Assignment pair = assignment(row);
            String slot = value(row, "slot");
            leaders.add(pair.team());
            slots.add(slot);
            assertEquals(Set.of("n1", "s1", "n3").contains(pair.person()) ? "am" : "pm", slot);
            Submission later = walker.walk(20, visit(e));
            assertEquals(pair, assignment(later));
            assertEquals(slot, value(later, "slot"));
        }
        assertEquals(Set.of("N", "S"), leaders);
        assertEquals(Set.of("am", "pm"), slots);
    }

    @Test
    void aNonSelectReferenceKeepsItsOrdinaryAnswer() throws Exception {
        var form = roster("<team/>", bind("team", "string", ""), input("team"), BY_TEAM);
        var walker = assigned(form, 2, """
                "missingRate":0, "fields":{"team":{"value":"S"}}
                """);
        for (int e = 1; e <= 2; e++) {
            assertEquals("S", assignment(walker.walk(e, visit(e))).team());
        }
    }

    @Test
    void withoutAnEnumeratorQuestionTheChoiceFilterLeavesTheTeamOverrideAlone() throws Exception {
        var walker = new FormWalker(teams("N", "S"), config("""
                "seed":79231, "enumerators":2, "missingRate":0,
                "fields":{"team":{"value":"N"},"answer":{"value":"n2"}}
                """));
        for (int e = 1; e <= 2; e++) {
            assertEquals(new Assignment("N", "n2"), assignment(walker.walk(e, visit(e))));
        }
    }

    @Test
    void specialUnknownAndRefusedTeamCodesDoNotConsumePlaces() throws Exception {
        var walker = assigned(teams("skip", "dk", "N", "ref", "S"), 2, """
                "specialValues":["skip"], "dontKnowCodes":["dk"], "refuseCodes":["ref"],
                "specialRate":1, "missingRate":0, "fields":{"team":{"value":"ref"}}
                """);
        assertNotEquals(assignment(walker.walk(1, visit(1))).team(),
                assignment(walker.walk(2, visit(2))).team());
    }

    @Test
    void noEligibleTeamFallsBackToTheUsualAnswerAndNamesTheParent() throws Exception {
        var walker = assigned(teams("N", "S"), 1, """
                "dontKnowCodes":["N"], "refuseCodes":["S"], "missingRate":0,
                "fields":{"team":{"value":"N"}}
                """);
        Submission row = walker.walk(8, visit(1));
        assertWarning(row, "submission 8:", "team");
        assertEquals("N", assignment(row).team());
    }

    @Test
    void rejectedTeamFallsBackBeforeThePersonIsSelected() throws Exception {
        var form = roster("<team/>", bind("team", "string", "constraint=\". = 'S'\""),
                choice("team", "N", "S"), BY_TEAM);
        var walker = assigned(form, 1, """
                "specialValues":["S"], "missingRate":0, "fields":{"team":{"value":"S"}}
                """);
        Submission row = walker.walk(9, visit(1));
        assertWarning(row, "submission 9:", "team");
        assertEquals("S", assignment(row).team());
        assertTrue(row.unsatisfiedConstraints().isEmpty());
    }

    @Test
    void aFaultyEnumeratorCannotReplaceTheTeamWithADontKnowCode() throws Exception {
        var template = resource("amendment16/problems.json.template").replace("\"staff\"", "\"answer\"");
        var settings = String.format(Locale.ROOT, template, 160, 0, "\"dontKnow\"");
        var fieldwork = new Fieldwork(teams("N", "-31", "S"),
                SimulationConfig.parse(settings, "problems.json"));
        for (Submission row : fieldwork.walkAll()) {
            assertTrue(PEOPLE.containsKey(value(row, "team")), "submission " + row.number());
        }
        assertFalse(fieldwork.problems().stream().anyMatch(problem -> problem.field().equals("team")));
    }
}
