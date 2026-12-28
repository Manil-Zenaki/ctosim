package ctosim;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment7Support.choices;
import static ctosim.FieldworkAmendment7Support.form7;
import static ctosim.FormWalkerAmendment16Support.visit;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerEnumeratorFieldworkTest {
    private static SimulationConfig revisits() throws Exception {
        return SimulationConfig.parse(resource("amendment16/revisits.json"), "revisits.json");
    }

    @Test void explicitSecondAttemptUsesTheVisitingEnumeratorForTheSameHousehold() throws Exception {
        var form = form7("<staff/>", bind("staff", "int", ""), input("staff"), "");
        var walker = new FormWalker(form, revisits());
        var start = visit(1).start();
        var first = new Visit(1, start, 9, 38, "41", 1, false);
        var next = new Visit(3, start.plusDays(1), 9, 38, "41", 2, true);
        assertEquals("1", value(walker.walk(1, first), "staff"));
        assertEquals("3", value(walker.walk(2, next), "staff"));
    }

    @Test void identificationBeforeAvailabilityUsesThePlannedEnumeratorOnFailedVisitsAndRevisits()
            throws Exception {
        var form = form7("<staff/>", bind("staff", "int", ""), input("staff"), "");
        var fieldwork = new Fieldwork(form, revisits());
        var rows = fieldwork.walkAll();
        assertEquals(6, rows.size());
        int revisited = 0;
        for (Submission row : rows) {
            Visit planned = fieldwork.visits().get(row.number() - 1);
            if (planned.attempt() == 2) revisited++;
            assertEquals(Integer.toString(planned.enumerator()), value(row, "staff"),
                    "submission " + row.number());
        }
        assertEquals(3, revisited);
    }

    @Test void aRevisitUsesTheEnumeratorInsteadOfReplayingAnEarlierFallback() throws Exception {
        // Each first visit must use 88. On attempt two both 88 and the enumerator are legal.
        var form = form7("<staff/>",
                bind("staff", "int", "constraint=\"/data/attempt > 1 or . = 88\""), input("staff"), "");
        var fieldwork = new Fieldwork(form, revisits());
        var rows = fieldwork.walkAll();
        int revisited = 0;
        for (Submission row : rows) {
            Visit planned = fieldwork.visits().get(row.number() - 1);
            if (planned.attempt() == 1) {
                assertEquals("88", value(row, "staff"));
                assertWarning(row, "staff");
            } else {
                revisited++;
                assertEquals(Integer.toString(planned.enumerator()), value(row, "staff"));
            }
        }
        assertEquals(3, revisited);
    }

    @Test void aSelectAfterAvailabilityUsesTheSameAssignmentOnEveryAttempt() throws Exception {
        var form = form7("<staff/>", bind("staff", "string", ""), "",
                choices("staff", false, "A", "B", "C", "88"));
        var fieldwork = new Fieldwork(form, revisits());
        var rows = fieldwork.walkAll();
        var assignments = new HashMap<Integer, String>();
        int revisited = 0;
        for (Submission row : rows) {
            Visit planned = fieldwork.visits().get(row.number() - 1);
            String code = value(row, "staff");
            if (planned.attempt() == 1) assignments.put(planned.enumerator(), code);
            else {
                revisited++;
                assertEquals(assignments.get(planned.enumerator()), code);
            }
        }
        assertEquals(3, revisited);
        assertEquals(3, new HashSet<>(assignments.values()).size());
    }

    private static Fieldwork problems(LoadedForm form, int count, int outliers, String faults) throws Exception {
        String settings = String.format(Locale.ROOT, resource("amendment16/problems.json.template"),
                count, outliers, faults);
        return new Fieldwork(form, SimulationConfig.parse(settings, "problems.json"));
    }

    @Test void outliersAffectOnlyTheOtherEligibleNumber() throws Exception {
        var form = form(METADATA + "<staff/><amount/>",
                METADATA_BINDS + bind("staff", "int", "") + bind("amount", "int", ""),
                input("staff") + input("amount"));
        var fieldwork = problems(form, 20, 1, "");
        var rows = fieldwork.walkAll();
        for (Submission row : rows) {
            Visit planned = fieldwork.visits().get(row.number() - 1);
            assertEquals(Integer.toString(planned.enumerator()), value(row, "staff"));
        }
        assertEquals(20, fieldwork.problems().stream()
                .filter(p -> p.problem().equals("outlier") && p.field().equals("amount")).count());
    }

    @Test void dontKnowAndRefuseCanChangeAnOrdinaryTextAnswerButNotTheEnumeratorNumber() throws Exception {
        var form = form(METADATA + "<staff/><response/>",
                METADATA_BINDS + bind("staff", "string", "") + bind("response", "string", ""),
                input("staff") + input("response"));
        var fieldwork = problems(form, 192, 0, "\"dontKnow\",\"refuse\"");
        var rows = fieldwork.walkAll();
        assertEquals(192, rows.size());
        for (Submission row : rows) {
            Visit planned = fieldwork.visits().get(row.number() - 1);
            assertEquals(Integer.toString(planned.enumerator()), value(row, "staff"));
        }
        for (String fault : Set.of("dontKnow", "refuse")) {
            assertTrue(fieldwork.problems().stream().anyMatch(p ->
                    p.problem().equals(fault) && p.field().equals("response")), fault);
        }
        assertFalse(fieldwork.problems().stream().anyMatch(p -> p.field().equals("staff")));
    }

    private static void assertProtectedChoices(Fieldwork fieldwork, Set<String> allowed) throws Exception {
        var rows = fieldwork.walkAll();
        var assignments = new HashMap<Integer, String>();
        for (Submission row : rows) {
            int e = fieldwork.visits().get(row.number() - 1).enumerator();
            String code = value(row, "staff");
            assertTrue(allowed.contains(code), "submission " + row.number() + " got " + code);
            assignments.putIfAbsent(e, code);
            assertEquals(assignments.get(e), code, "submission " + row.number());
        }
        assertEquals(2, new HashSet<>(assignments.values()).size());
        assertFalse(fieldwork.problems().stream().anyMatch(p -> p.field().equals("staff")));
    }

    @Test void teamCodeFaultsCannotReplaceAnEnumeratorsChoiceEvenWhenTheirCodesAreOffered()
            throws Exception {
        var form = form(METADATA + "<staff/>", METADATA_BINDS + bind("staff", "string", ""),
                choices("staff", false, "-31", "X", "-32", "Y"));
        assertProtectedChoices(problems(form, 144, 0, "\"dontKnow\",\"refuse\""), Set.of("X", "Y"));
    }

    @Test void otherFaultCannotReplaceTheEnumeratorWithAnOtherChoice() throws Exception {
        var form = form(METADATA + "<staff/><specify/>", METADATA_BINDS + bind("staff", "string", "")
                        + bind("specify", "string", "relevant=\"/data/staff = 'other'\""),
                choices("staff", false, "X", "Y", "other") + input("specify"));
        assertProtectedChoices(problems(form, 144, 0, "\"other\""), Set.of("X", "Y", "other"));
    }

    @Test void skipModulesCannotSwitchTheEnumeratorToHideARelevantGroup() throws Exception {
        // Whichever choice identifies the faulty enumerator, switching hides an open module.
        String nodes = METADATA + "<staff/>";
        String binds = METADATA_BINDS + bind("staff", "string", "");
        String body = choices("staff", false, "X", "Y");
        for (String code : new String[]{"X", "Y"}) {
            nodes += "<" + code + "><a/><b/><c/></" + code + ">";
            binds += "<bind nodeset=\"/data/" + code + "\" relevant=\"/data/staff = '" + code + "'\"/>";
            body += "<group ref=\"/data/" + code + "\"><label>Module " + code + "</label>";
            for (String name : new String[]{"a", "b", "c"}) {
                binds += bind(code + "/" + name, "string", "");
                body += input(code + "/" + name);
            }
            body += "</group>";
        }
        assertProtectedChoices(problems(form(nodes, binds, body), 64, 0, "\"skipModules\""), Set.of("X", "Y"));
    }
}
