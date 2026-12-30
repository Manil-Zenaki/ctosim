package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment3SearchSupport.attribute;
import static ctosim.FormWalkerAmendment21Support.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 07, Amendment 24. A gate that is always easy to close exposes spurious repairs. */
class FormWalkerConstrainedNoteTest {
    private static final String RANGE = ". >= 1 and . <= 50";
    private static final String A = "/data/a = 'yes'";
    private static final String B = "/data/b = 'yes'";
    private static final String GATE = "/data/gate = 'yes'";
    private static final String STOP = "section/stop";

    private static String toggle(String name) {
        return choice(name, "yes", "no");
    }

    // Both answers and the gate start at yes. Any one can be changed to no.
    // The note stays blank, so changing an answer must remove relevance or requiredness.
    private static LoadedForm section(String constraint, String relevance, String required,
                                      String extraAttributes) throws Exception {
        String note = READ_ONLY + "required=\"" + attribute(required) + "\" "
                + "constraint=\"" + attribute(constraint) + "\" "
                + (relevance.isEmpty() ? "" : "relevant=\"" + attribute(relevance) + "\" ")
                + extraAttributes;
        return form("<gate>yes</gate><a>yes</a><b>yes</b><copy/><indirect/><section><stop/></section>",
                bind("gate", "string", MUST) + bind("a", "string", MUST) + bind("b", "string", MUST)
                + bind("copy", "string", "calculate=\"/data/a\"")
                + bind("indirect", "string", "calculate=\"/data/copy\"")
                + "<bind nodeset=\"/data/section\" relevant=\"" + GATE + "\"/>"
                + bind(STOP, "string", note),
                toggle("gate") + toggle("a") + toggle("b")
                + "<group ref=\"/data/section\"><label>Review</label>" + input(STOP) + "</group>");
    }

    private static LoadedForm section(String constraint, String relevance, String required) throws Exception {
        return section(constraint, relevance, required, "");
    }

    private static void repaired(Submission row, String field) throws Exception {
        change(row, "stop", field, "yes", "no");
        path(STOP, onlyChange(row).blockerPath());
        path(field, onlyChange(row).path());
        clearOfBlocks(row);
        assertEquals("", value(row, STOP));
        for (String other : List.of("gate", "a", "b")) {
            if (!field.equals(other)) assertEquals("yes", value(row, other), other);
        }
    }

    private static BlockingNote stillBlocked(Submission row) throws Exception {
        noIntervention(row);
        for (String name : List.of("gate", "a", "b")) {
            assertEquals("yes", value(row, name), name);
        }
        assertEquals("", value(row, STOP));
        assertEquals(1, row.blockingNotes().size());
        BlockingNote note = row.blockingNotes().get(0);
        assertEquals(row.number(), note.submission());
        assertEquals("stop", note.field());
        path(STOP, note.path());
        return note;
    }

    @Test void missingCalculatedValueWithOnlyADotConstraintCannotCloseTheGroup() throws Exception {
        LoadedForm form = section(RANGE, "", "true()", "calculate=\"''\"");
        FormWalker walker = new FormWalker(form, settings(rules(ANY)));
        BlockingNote note = stillBlocked(walker.walk(17));
        assertEquals("", note.relevance());
        assertEquals(Map.of("gate", "yes"), note.references());
    }

    @Test void aValueOnTheReadOnlyQuestionPreventsBlockingEvenOutsideTheRange() throws Exception {
        Submission row = run(section(RANGE, "", "true()", "calculate=\"'51'\""), rules(ANY));
        noIntervention(row);
        clearOfBlocks(row);
        assertEquals("51", value(row, STOP));
        assertEquals("yes", value(row, "gate"));
    }

    @Test void aFieldAloneInTheConstraintCanMakeTheNoteOptional() throws Exception {
        LoadedForm form = section(A, "", A);
        FormWalker walker = new FormWalker(form, settings(rules(rule("stop"))));
        assertEquals(List.of(), walker.configWarnings());
        Submission row = walker.walk(17);
        repaired(row, "a");
        Submission again = run(section(A, "", A), rules(rule("stop")));
        assertSameSubmission(row, again);
        assertEquals(row.repairs(), again.repairs());
    }

    @Test void anExplicitTrueRelevanceDoesNotMaskTheConstraint() throws Exception {
        repaired(run(section("/data/b = 'no'", "true()", B), rules(ANY)), "b");
    }

    @Test void aSelfReferenceDoesNotHideALaterFieldInTheSameConstraint() throws Exception {
        repaired(run(section(". != '' or /data/b = 'no'", "", B), rules(ANY)), "b");
    }

    @Test void aDirectConstraintFieldTakesPriorityOverADifferentRelevanceField() throws Exception {
        repaired(run(section("/data/b = 'no'", A, B), rules(rule("stop"))), "b");
    }

    @Test void constraintReferencesAreTriedInTextOrderBeforeTheOwnRelevance() throws Exception {
        // Changing a hides the note. Changing b makes it optional.
        repaired(run(section(B + " and " + A, A, B), rules(ANY)), "b");
    }

    @Test void ownRelevanceCanStillUnblockWhenChangingTheConstraintFieldCannot() throws Exception {
        // Making the constraint true alone would still leave a required, unanswered note.
        repaired(run(section("/data/b = 'no'", A, "true()"), rules(ANY)), "a");
    }

    @Test void aSelfReferenceDoesNotDisplaceTheNotesOwnRelevance() throws Exception {
        repaired(run(section(RANGE, B, "true()"), rules(ANY)), "b");
    }

    @Test void aConstraintCanReachAnAnswerThroughTwoCalculations() throws Exception {
        Submission row = run(section("/data/indirect = 'no'", "", A), rules(ANY));
        repaired(row, "a");
        assertEquals("no", value(row, "indirect"));
    }

    @Test void directRelevancePrecedesAnIndirectConstraintReference() throws Exception {
        repaired(run(section("/data/indirect = 'no'", B, A), rules(ANY)), "b");
    }

    @Test void aGateNamedByTheConstraintItselfRemainsEligible() throws Exception {
        repaired(run(section(GATE, "", "true()"), rules(ANY)), "gate");
    }

    @Test void aFieldOnlyInRequiredIsNotARepairTargetAndTheGroupIsNotAFallback() throws Exception {
        BlockingNote note = stillBlocked(run(section("/data/b = 'no'", "", A), rules(ANY)));
        assertEquals("", note.relevance());
        assertEquals(Map.of("gate", "yes"), note.references());
    }

    @Test void aProtectedConstraintReferenceStillRulesOutGroupRepair() throws Exception {
        stillBlocked(run(section(A, "", A), rules(rule("stop")),
                "\"fields\":{\"a\":{\"value\":\"yes\"}}"));
    }

    @Test void noRuleLeavesTheBlockAndReportsOnlyRelevanceReferencesInOrder() throws Exception {
        BlockingNote note = stillBlocked(run(section(B, "/data/a='yes'", B)));
        assertEquals("${a}='yes'", note.relevance());
        assertEquals(List.of("a", "gate"), List.copyOf(note.references().keySet()));
        assertEquals(Map.of("a", "yes", "gate", "yes"), note.references());
    }

    @Test void anExplicitFixCanCloseTheGroupInsteadOfChangingTheConstraintField() throws Exception {
        repaired(run(section(A, "", A), rules(ANY, rule("stop", "gate"))), "gate");
    }

    @Test void anIneffectiveExplicitFixDoesNotFallThroughToConstraintReferences() throws Exception {
        stillBlocked(run(section(A, "", A), rules(rule("stop", "b"))));
    }

    @Test void aConstantConstraintWithoutOwnRelevanceStillAllowsGroupRepair() throws Exception {
        repaired(run(section("1=0", "", "true()"), rules(ANY)), "gate");
    }

    @Test void decimalPointsAndQuotedDotsAndPathsDoNotSuppressGroupRepair() throws Exception {
        String constant = "1.5 < 1 and '.' = '/data/a'";
        repaired(run(section(constant, "", "true()"), rules(ANY)), "gate");
    }

    @Test void constantConstraintDoesNotCancelTheEffectOfAnExplicitTrueRelevance() throws Exception {
        stillBlocked(run(section("1=0", "true()", "true()"), rules(ANY)));
    }

    // The fixed answer after the note switches its requiredness. A repair is possible
    // at exactly one of the two visits, so postponing or skipping a visit is observable.
    private static LoadedForm phasedNote(String when) throws Exception {
        return form("<a>yes</a><stop/><phase/>",
                bind("a", "string", MUST)
                + bind("stop", "string", READ_ONLY + "constraint=\"/data/a = 'no'\" "
                        + "required=\"" + A + " and " + when + "\"")
                + bind("phase", "string", MUST),
                toggle("a") + input("stop") + input("phase"));
    }

    @Test void constraintRepairHappensOnEncounterEvenIfTheNoteWouldStopBlockingLater() throws Exception {
        Submission row = run(phasedNote("not(/data/phase = 'close')"), CLOSE_PHASE, rules(ANY));
        change(row, "stop", "a", "yes", "no");
        clearOfBlocks(row);
        assertEquals("close", value(row, "phase"));
    }

    @Test void finalisationUsesTheConstraintWhenALaterAnswerMakesTheNoteRequired() throws Exception {
        Submission row = run(phasedNote("/data/phase = 'close'"), CLOSE_PHASE, rules(rule("stop")));
        change(row, "stop", "a", "yes", "no");
        clearOfBlocks(row);
        assertEquals("close", value(row, "phase"));
    }
}
