package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment21Support.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment22Test {
    private static final String STOP = "interview/stop";
    private static final String WRONG = "/data/interview/wrong = 'yes'";

    private static LoadedForm interview(String binding, String control) throws Exception {
        return loadXml(resource("amendment22/interview.xml")
                .replace("__STOP_BIND__", binding).replace("__STOP_CONTROL__", control));
    }

    private static LoadedForm note(String relevance) throws Exception {
        return interview(alert(STOP, relevance), input(STOP));
    }

    private static void correctedTotal(Submission row) throws Exception {
        Repair repair = onlyChange(row);
        assertEquals(row.number(), repair.submission());
        assertEquals("stop", repair.blocker());
        path(STOP, repair.blockerPath());
        assertEquals("total", repair.field());
        path("interview/total", repair.path());
        assertEquals("6", repair.before());
        assertEquals("5", repair.after());
        assertEquals("1", value(row, "consent"));
        assertEquals("5", value(row, "interview/total"));
        assertEquals("2", value(row, "interview/a"));
        assertEquals("3", value(row, "interview/b"));
        assertEquals("5", value(row, "interview/reported"));
        assertEquals("no", value(row, "interview/wrong"));
        assertEquals("close", value(row, "phase"));
        clearOfBlocks(row);
        clean(row);
    }

    private static BlockingNote stillBlocked(Submission row) throws Exception {
        noIntervention(row);
        assertEquals("1", value(row, "consent"));
        assertEquals("6", value(row, "interview/total"));
        assertEquals("2", value(row, "interview/a"));
        assertEquals("3", value(row, "interview/b"));
        assertEquals(1, count(row, STOP));
        assertEquals("", value(row, STOP));
        assertEquals("close", value(row, "phase"));
        assertEquals(1, row.blockingNotes().size());
        BlockingNote block = row.blockingNotes().get(0);
        assertEquals(row.number(), block.submission());
        assertEquals("stop", block.field());
        path(STOP, block.path());
        return block;
    }

    @Test void wildcardCorrectsTheTotalAndKeepsTheInterview() throws Exception {
        LoadedForm form = note("/data/interview/total != /data/interview/a + /data/interview/b");
        correctedTotal(run(form, CLOSE_PHASE, rules(ANY)));
    }

    @Test void aCalculatedSubjectTakesPrecedenceOverTheDirectGroupReferenceOnArrival() throws Exception {
        // This note only blocks before the last screen. Deferring the repair loses it.
        LoadedForm form = note(WRONG + " and not(/data/phase = 'close')");
        correctedTotal(run(form, CLOSE_PHASE, rules(ANY)));
    }

    @Test void namedRuleFollowsTwoCalculationsWhenTheNoteFirstBlocksAtFinalisation() throws Exception {
        LoadedForm form = note(WRONG + " and /data/phase = 'close'");
        correctedTotal(run(form, CLOSE_PHASE, rules(rule("stop"))));
    }

    @Test void correctingTheCalculatedSubjectCanLeaveTheNoteVisibleButOptional() throws Exception {
        String binding = bind(STOP, "string", READ_ONLY + "required=\"" + WRONG + "\" "
                + "relevant=\"string-length(/data/interview/wrong) > 0\"");
        Submission row = run(interview(binding, input(STOP)), CLOSE_PHASE, rules(ANY));
        correctedTotal(row);
        assertEquals(1, count(row, STOP));
    }

    @Test void anAnswerOutsideItsConstraintCannotRepairTheNoteOrJustifyChangingConsent() throws Exception {
        LoadedForm form = note("/data/interview/total>0");
        BlockingNote block = stillBlocked(run(form, CLOSE_PHASE, rules(ANY)));
        assertEquals("${total}>0", block.relevance());
        assertEquals(List.of(Map.entry("total", "6"), Map.entry("consent", "1")),
                List.copyOf(block.references().entrySet()));
    }

    @Test void aConstantOwnRelevanceIsDifferentFromNoRelevance() throws Exception {
        BlockingNote block = stillBlocked(run(note("true()"), CLOSE_PHASE, rules(rule("stop"))));
        assertEquals("true()", block.relevance());
        assertEquals(Map.of("consent", "1"), block.references());
    }

    @Test void protectedCalculationInputDoesNotMakeTheGroupAnAlternativeAtFinalisation() throws Exception {
        LoadedForm form = note(WRONG + " and /data/phase = 'close'");
        String fixed = """
                "fields":{"phase":{"value":"close"},"total":{"value":"6"}}
                """;
        BlockingNote block = stillBlocked(run(form, fixed, rules(ANY)));
        assertEquals(List.of(Map.entry("wrong", "yes"), Map.entry("phase", "close"),
                        Map.entry("consent", "1")), List.copyOf(block.references().entrySet()));
    }

    @Test void aReferenceSharedWithTheGroupIsEligibleInItsOwnRight() throws Exception {
        Submission row = run(note("/data/consent = '1'"), CLOSE_PHASE, rules(ANY));
        change(row, "stop", "consent", "1", "2");
        clearOfBlocks(row);
        assertEquals(0, count(row, "interview"));
    }

    @Test void withoutOwnRelevanceTheGroupStillSuppliesTheAnswer() throws Exception {
        Submission row = run(note(""), CLOSE_PHASE, rules(ANY));
        change(row, "stop", "consent", "1", "2");
        clearOfBlocks(row);
        assertEquals(0, count(row, "interview"));
        assertEquals("close", value(row, "phase"));
    }

    @Test void explicitFixCanTargetOnlyTheGroupEvenWithARepairableOwnRelevance() throws Exception {
        Submission row = run(note(WRONG), CLOSE_PHASE, rules(ANY, rule("stop", "consent")));
        change(row, "stop", "consent", "1", "2");
        clearOfBlocks(row);
        assertEquals(0, count(row, "interview"));
    }

    @Test void aBlockedEditableQuestionCannotUseTheGroupWhenItsOwnRelevanceNamesTotal() throws Exception {
        LoadedForm form = interview(gate(STOP, "/data/interview/total>0"), check(STOP));
        Submission row = run(form, CLOSE_PHASE, rules(ANY));
        assertTrue(row.repairs().isEmpty());
        assertEquals("1", value(row, "consent"));
        assertEquals("6", value(row, "interview/total"));
        assertEquals(1, count(row, STOP));
        assertEquals("", value(row, STOP));
        assertTrue(row.blockingNotes().isEmpty());
        UnsatisfiedConstraint failure = FormWalkerAmendment8Support.onlyRecord(row);
        assertEquals("stop", failure.field());
        assertFalse(failure.atEndOfForm());
        assertWarning(row, "stop", "could not be satisfied");
        assertWarning(row, "stop", "required");
    }
}
