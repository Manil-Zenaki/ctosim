package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment15Support.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 07, Amendment 15. */
class FormWalkerNoteDisplayTest {
    @Test
    void recordingRequiresAnOptInAndTheDisabledListCannotBeExtended() throws Exception {
        LoadedForm f = single("string", "readonly=\"true()\"");
        for (SimulationConfig config : List.of(settings(), settings("\"exportNotes\":false"))) {
            Submission s = new FormWalker(f, config).walk(1);
            assertEquals(List.of(), s.notes());
            assertThrows(UnsupportedOperationException.class, () -> s.notes().add(visible("answer")));
        }
    }

    @Test
    void aSingleNoteTakesNoTimeAndItsRecordCannotBeReplacedRemovedOrAppended() throws Exception {
        Submission s = recordNotes(single("string", "readonly=\"true()\""));
        assertNotes(s, visible("answer"));
        assertEquals(0, s.answered());
        assertEquals(s.start(), s.end());
        assertEquals("", value(s, "answer"));
        List<NoteDisplay> notes = s.notes();
        assertThrows(UnsupportedOperationException.class, () -> notes.set(0, display("answer", false, false)));
        assertThrows(UnsupportedOperationException.class, () -> notes.remove(0));
        assertThrows(UnsupportedOperationException.class, () -> notes.add(visible("extra")));
    }

    @Test
    void neitherSubmissionFactoryInfersHistoryFromTheSameFinalXml() throws Exception {
        Submission s = recordNotes(notesForm("timeline"), FieldworkAmendment8Support.ORIGINAL);
        assertFalse(s.notes().isEmpty());
        assertNotes(Submission.of(1, s.instanceXml(), s.start(), s.end()));
        assertNotes(Submission.of(1, s.instanceXml(), s.start(), s.end(), s.submitted()));
    }

    @Test
    void anUnansweredEditableQuestionIsNotANote() throws Exception {
        Submission s = recordNotes(single("string", ""),
                "\"fields\":{\"answer\":{\"missingRate\":1}}");
        assertEquals(0, s.answered());
        assertNotes(s);
    }

    @Test
    void onlyReadOnlyControlsAreIncludedInBodyOrderEvenWhenTheyHoldValues() throws Exception {
        LoadedForm f = form("<flag>yes</flag><alpha/><locked>42</locked><zulu/>"
                        + "<kept>café</kept><orphan/><computed/><editable/>",
                note("alpha") + bind("locked", "int", "readonly=\"true()\"")
                        + bind("flag", "string", "") + bind("kept", "string", "")
                        + bind("zulu", "string", "readonly=\"/data/flag = 'yes'\"")
                        + note("orphan") + bind("computed", "int", "calculate=\"2+3\" readonly=\"true()\"")
                        + bind("editable", "string", "readonly=\"/data/flag = 'no'\""),
                input("flag") + input("zulu") + input("editable") + input("kept")
                        + input("locked") + choice("alpha", "yes", "no"));
        Submission s = recordNotes(f, "\"fields\":{\"locked\":{\"value\":17}}");
        assertEquals("42", value(s, "locked"));
        assertEquals("café", value(s, "kept"));
        assertEquals(1, s.answered());
        assertNotes(s, visible("zulu"), visible("locked"), visible("alpha"));
    }

    @Test
    void calculateHereIsHandledBeforeRuleOneEvenWithAReadOnlyBind() throws Exception {
        LoadedForm f = FormWalkerAmendment12Support.fixture("<clock/><notice/>",
                FormWalkerAmendment12Support.screenBind("clock") + note("notice"),
                input("clock") + input("notice"));
        assertNotes(recordNotes(f), visible("notice"));
    }

    @Test
    void aLaterAnswerChangesFinalRelevanceWithoutRewritingEarlierDisplays() throws Exception {
        Submission s = recordNotes(notesForm("timeline"), FieldworkAmendment8Support.ORIGINAL);
        assertEquals("old", value(s, "answer"));
        assertOriginalTimeline(s);
    }

    @Test
    void aGroupActivatedAfterPassingItContributesEvenItsIndividuallyHiddenNote() throws Exception {
        Submission s = recordNotes(notesForm("timeline"), "\"fields\":{\"answer\":{\"value\":\"new\"}}");
        assertNotes(s, display("early", true, false), display("late", false, true),
                display("never", false, false), display("outer/leaving/seen", true, false),
                display("outer/arriving/lateGroup", false, true),
                display("outer/arriving/hiddenToo", false, false),
                display("oldOnly", false, false), visible("newOnly"), visible("always"));
    }

    @Test
    void nestedRepeatsRestartIndicesAndPreserveTheOrderWithinEachParent() throws Exception {
        Submission s = recordNotes(notesForm("roster"), "\"fields\":{\"size\":{\"value\":2}}",
                "\"repeats\":{\"min\":2,\"max\":2}");
        assertNotes(s, visible("intro"),
                visible("home[1]/welcome"), visible("home[1]/person[1]/first"),
                display("home[1]/person[2]/first", false, false),
                visible("home[1]/person[2]/details/notice"), visible("home[1]/bye"),
                visible("home[2]/welcome"), visible("home[2]/person[1]/first"),
                display("home[2]/person[2]/first", false, false),
                visible("home[2]/person[2]/details/notice"), visible("home[2]/bye"),
                visible("finish"));
    }

    @Test
    void noRecordsAreMadeForTemplatesOrDeclinedChildrenOfAnExistingParent() throws Exception {
        Submission s = recordNotes(notesForm("roster"), "\"fields\":{\"size\":{\"value\":1}}",
                "\"repeats\":{\"min\":0,\"max\":0}");
        assertNotes(s, visible("intro"), visible("home[1]/welcome"), visible("home[1]/bye"), visible("finish"));
    }

    private LoadedForm repeatedControl(String attributes) throws Exception {
        return form("<row jr:template=\"\"><section><alert/></section></row>",
                bind("row/section/alert", "string", attributes),
                "<repeat nodeset=\"/data/row\"><group ref=\"/data/row/section\">"
                        + choice("row/section/alert", "ok") + "</group></repeat>");
    }

    @Test
    void instanceTenFollowsNineEvenWhenItsPathSortsBeforeTwo() throws Exception {
        Submission s = recordNotes(repeatedControl("readonly=\"true()\""), "\"repeats\":{\"min\":10,\"max\":10}");
        NoteDisplay[] expected = new NoteDisplay[10];
        for (int i = 0; i < expected.length; i++) {
            expected[i] = visible("row[" + (i + 1) + "]/section/alert");
        }
        assertNotes(s, expected);
    }

    @Test
    void pathsExactlyMatchWarningPathsForTheSameRepeatedControl() throws Exception {
        String two = "\"repeats\":{\"min\":2,\"max\":2}";
        Submission blocked = recordNotes(repeatedControl("required=\"true()\" constraint=\"1=0\""), two);
        Submission locked = recordNotes(repeatedControl("readonly=\"true()\""), two);
        assertNotes(blocked);
        assertNotes(locked, visible("row[1]/section/alert"), visible("row[2]/section/alert"));
        assertEquals(blocked.unsatisfiedConstraints().stream().map(UnsatisfiedConstraint::path).toList(),
                locked.notes().stream().map(NoteDisplay::path).toList());
    }
}
