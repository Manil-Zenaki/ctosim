package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FieldworkAmendment8Support.ORIGINAL;
import static ctosim.FieldworkAmendment8Support.change;
import static ctosim.FieldworkAmendment8Support.corrections;
import static ctosim.FormWalkerAmendment15Support.*;
import static ctosim.FormWalkerRepairSupport.check;
import static ctosim.FormWalkerRepairSupport.choice;
import static ctosim.FormWalkerRepairSupport.gate;
import static ctosim.FormWalkerRepairSupport.rule;
import static ctosim.FormWalkerRepairSupport.rules;
import static ctosim.FormWalkerRepairSupport.settings;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerNoteFieldworkTest {
    private static final String ONE = "\"submissions\":1,\"enumerators\":1";
    private static final String EDIT = corrections(change("answer", "new"));

    @Test
    void reopeningUpdatesOnlyFinalRelevanceIncludingNewlyRelevantAncestors() throws Exception {
        LoadedForm f = notesForm("timeline");
        SimulationConfig plain = settings(ONE, ORIGINAL, EDIT);
        Fieldwork plan = new Fieldwork(f, plain.withExportNotes(true));
        Submission edited = plan.walkAll().get(0);
        Submission first = new FormWalker(f, plain.withExportNotes(true)).walk(1, plan.visits().get(0));
        assertOriginalTimeline(first);
        assertEquals("new", value(edited, "answer"));
        assertNotes(edited, display("early", true, false), display("late", false, true),
                display("never", false, false), display("outer/leaving/seen", true, false),
                display("outer/arriving/lateGroup", false, true),
                display("outer/arriving/hiddenToo", false, false),
                display("oldOnly", true, false), display("newOnly", false, true), visible("always"));
        Submission off = new Fieldwork(f, plain).walkAll().get(0);
        assertNotes(off);
        assertUnchanged(off, edited);
    }

    @Test
    void aGroupHiddenByCorrectionKeepsShownNotesButDropsNeverShownOnes() throws Exception {
        LoadedForm f = form("<answer/><section><seen/><hidden/></section>",
                bind("answer", "string", "")
                        + "<bind nodeset=\"/data/section\" relevant=\"/data/answer = 'old'\"/>"
                        + note("section/seen") + note("section/hidden", "false()"),
                input("answer") + "<group ref=\"/data/section\">" + input("section/seen")
                        + input("section/hidden") + "</group>");
        Submission edited = new Fieldwork(f, settings(ONE, ORIGINAL, EDIT, "\"exportNotes\":true"))
                .walkAll().get(0);
        assertEquals("new", value(edited, "answer"));
        assertNotes(edited, display("section/seen", true, false));
    }

    @Test
    void instancesAddedOnReopeningHaveFinalRecordsButNoInterviewDisplays() throws Exception {
        LoadedForm f = form("<size/><row jr:template=\"\"><intro/><hidden/></row><endNote/>",
                bind("size", "int", "required=\"true()\"") + note("row/intro")
                        + note("row/hidden", "false()") + note("endNote"),
                input("size") + "<repeat nodeset=\"/data/row\" jr:count=\"/data/size\">"
                        + input("row/intro") + input("row/hidden") + "</repeat>" + input("endNote"));
        SimulationConfig config = settings(ONE, "\"fields\":{\"size\":{\"value\":1}}",
                corrections(change("size", "2"))).withExportNotes(true);
        Submission s = new Fieldwork(f, config).walkAll().get(0);
        assertEquals(2, count(s, "row"));
        assertNotes(s, visible("row[1]/intro"), display("row[1]/hidden", false, false),
                display("row[2]/intro", false, true), display("row[2]/hidden", false, false), visible("endNote"));
    }

    @Test
    void aRepairDuringReopeningDoesNotCountAsAnotherInterviewVisit() throws Exception {
        LoadedForm f = form("<answer/><switcher>off</switcher><initial/><replacement/><stop/>",
                bind("answer", "string", "") + bind("switcher", "string", "")
                        + note("initial", "/data/switcher = 'off'") + note("replacement", "/data/switcher = 'on'")
                        + gate("stop", "/data/answer = 'new' and /data/switcher = 'off'"),
                input("answer") + choice("switcher", "off", "on") + input("initial")
                        + input("replacement") + check("stop"));
        SimulationConfig config = settings(ONE, ORIGINAL, EDIT, rules(rule("stop", "switcher")))
                .withExportNotes(true);
        Submission s = new Fieldwork(f, config).walkAll().get(0);
        assertEquals("new", value(s, "answer"));
        assertEquals("on", value(s, "switcher"));
        assertNotes(s, display("initial", true, false), display("replacement", false, true));
    }

    @Test
    void resendingPreservesEvenDisplaysMissingFromTheSentXmlAndLeavesThePlanUnchanged() throws Exception {
        LoadedForm f = notesForm("timeline");
        SimulationConfig config = settings("\"submissions\":2,\"enumerators\":1", ORIGINAL)
                .withProblems(InjectedProblemsTestSupport.only("resent", 0.5));
        Fieldwork plain = new Fieldwork(f, config);
        Fieldwork plan = new Fieldwork(f, config.withExportNotes(true));
        List<Submission> off = plain.walkAll();
        List<Submission> sent = plan.walkAll();
        assertEquals(2, sent.size());
        assertEquals(List.of("resent"), plan.problems().stream().map(InjectedProblem::problem).toList());
        assertEquals(2, plan.problems().get(0).submission());
        assertOriginalTimeline(sent.get(0));
        assertEquals(sent.get(0).notes(), sent.get(1).notes());
        assertThrows(UnsupportedOperationException.class, () -> sent.get(1).notes().clear());
        for (int i = 0; i < 2; i++) {
            assertNotes(off.get(i));
            assertUnchanged(off.get(i), sent.get(i));
        }
        assertEquals(plain.problems(), plan.problems());
        assertEquals(plain.visits(), plan.visits());
        assertEquals(plain.warnings(), plan.warnings());
    }
}
