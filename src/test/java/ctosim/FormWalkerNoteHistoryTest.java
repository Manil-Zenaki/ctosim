package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment15Support.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerNoteHistoryTest {
    @Test
    void successiveRepairsAccumulateOnlyActualVisitsAndKeepEachNoteOnceInBodyOrder() throws Exception {
        LoadedForm f = notesForm("repairs");
        SimulationConfig plain = settings(rules(rule("checkLeft", "left"), rule("checkRight", "right")));
        Submission baseline = new FormWalker(f, plain).walk(1);
        Submission result = new FormWalker(f, plain.withExportNotes(true)).walk(1);
        assertEquals(List.of("left", "right"), result.repairs().stream().map(Repair::field).toList());
        assertNotes(result, visible("lastPass"), display("middle", true, false),
                display("initial/firstPass", true, false), visible("stable"),
                display("between", false, false), display("tail", false, false));
        assertNotes(baseline);
        assertUnchanged(baseline, result);
    }

    @Test
    void repairDuringFinalChecksRevisitsNotesBeyondTheBlocker() throws Exception {
        LoadedForm f = form("<mode>off</mode><block/><before/><after/><later/>",
                bind("mode", "string", "")
                        + bind("block", "string", "required=\"true()\" constraint=\""
                                + "string-length(/data/later) = 0 or /data/mode = 'on'\"")
                        + note("before", "/data/mode = 'off'") + note("after", "/data/mode = 'on'")
                        + bind("later", "string", "required=\"true()\""),
                choice("mode", "off", "on") + check("block") + input("before")
                        + input("after") + choice("later", "done"));
        Submission s = recordNotes(f, rules(rule("block", "mode")));
        assertEquals("on", onlyChange(s).after());
        assertNotes(s, display("before", true, false), visible("after"));
    }

    @Test
    void aFailedRepairSearchDoesNotDisplayNotesForTentativeAnswers() throws Exception {
        LoadedForm f = form("<mode>off</mode><candidate/><stop/>",
                bind("mode", "string", "") + note("candidate", "/data/mode = 'on'")
                        + gate("stop", "true()"),
                choice("mode", "off", "on") + input("candidate") + check("stop"));
        Submission s = recordNotes(f, rules(rule("stop", "mode")));
        assertTrue(s.repairs().isEmpty());
        assertEquals(1, s.unsatisfiedConstraints().size());
        assertNotes(s, display("candidate", false, false));
    }

    @Test
    void finalConstraintClearingChangesRelevanceWithoutAnInterviewReplay() throws Exception {
        LoadedForm f = form("<first/><wasFull/><nowBlank/><later/>",
                bind("first", "string", "required=\"true()\" constraint=\"string-length(/data/later) = 0\"")
                        + note("wasFull", "/data/first = 'ok'") + note("nowBlank", "string-length(/data/first) = 0")
                        + bind("later", "string", "required=\"true()\""),
                check("first") + input("wasFull") + input("nowBlank") + choice("later", "done"));
        Submission s = recordNotes(f);
        assertTrue(s.unsatisfiedConstraints().get(0).atEndOfForm());
        assertNotes(s, display("wasFull", true, false), display("nowBlank", false, true));
    }

    @Test
    void finalRelevanceIncludesTheLastDurationRecalculation() throws Exception {
        LoadedForm f = FormWalkerAmendment12Support.fixture("<startNote/><elapsedNote/><answer/>",
                note("startNote", "/data/elapsed = 0") + note("elapsedNote", "/data/elapsed > 0")
                        + bind("answer", "int", "required=\"true()\""),
                input("startNote") + input("elapsedNote") + input("answer"));
        Submission s = recordNotes(f);
        assertNotes(s, display("startNote", true, false), display("elapsedNote", false, true));
    }

    @Test
    void hidingAnEntireRepeatRetainsOnlyTheNotesActuallyShownInEachInstance() throws Exception {
        LoadedForm f = form("<row jr:template=\"\"><shown/><hidden/></row><later/>",
                "<bind nodeset=\"/data/row\" relevant=\"string-length(/data/later) = 0\"/>"
                        + note("row/shown") + note("row/hidden", "false()")
                        + bind("later", "string", "required=\"true()\""),
                "<repeat nodeset=\"/data/row\">" + input("row/shown") + input("row/hidden")
                        + "</repeat>" + choice("later", "done"));
        Submission s = recordNotes(f, "\"repeats\":{\"min\":2,\"max\":2}");
        assertNotes(s, display("row[1]/shown", true, false), display("row[2]/shown", true, false));
    }

    @Test
    void recordingLeavesDrawsTimingWarningsDiagnosticsAndEarlierSubmissionsIntact() throws Exception {
        LoadedForm f = FormWalkerAmendment12Support.fixture(
                "<pick/><alert/><row jr:template=\"\"><number/><reminder/></row><stop/><last/>",
                bind("pick", "string", "required=\"true()\"") + note("alert", "/data/pick = 'yes'")
                        + bind("row/number", "int", "") + note("row/reminder")
                        + gate("stop", "true()") + bind("last", "int", ""),
                choice("pick", "yes", "no") + input("alert") + "<repeat nodeset=\"/data/row\">"
                        + input("row/number") + input("row/reminder") + "</repeat>" + check("stop") + input("last"));
        SimulationConfig plain = settings("\"fields\":{\"unknown\":{\"value\":1}}");
        FormWalker off = new FormWalker(f, plain);
        FormWalker on = new FormWalker(f, plain.withExportNotes(true));
        assertEquals(off.configWarnings(), on.configWarnings());
        Submission first = on.walk(7);
        List<NoteDisplay> saved = List.copyOf(first.notes());
        for (int n : List.of(3, 11, 1, 5, 2, 7)) {
            Submission expected = off.walk(n);
            Submission actual = on.walk(n);
            assertNotes(expected);
            assertUnchanged(expected, actual);
            assertFalse(actual.warnings().isEmpty());
            boolean yes = value(expected, "pick").equals("yes");
            int rows = count(expected, "row");
            NoteDisplay[] notes = new NoteDisplay[rows + 1];
            notes[0] = display("alert", yes, yes);
            for (int i = 1; i <= rows; i++) notes[i] = visible("row[" + i + "]/reminder");
            assertNotes(actual, notes);
            if (n == 7) assertEquals(saved, actual.notes());
        }
        assertEquals(saved, first.notes());
    }
}
