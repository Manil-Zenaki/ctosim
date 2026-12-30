package ctosim;

import org.javarosa.form.api.FormEntryController;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerAmendment19Support.silent;
import static ctosim.FormWalkerLostAnswerSupport.calc;
import static ctosim.FormWalkerLostAnswerSupport.fields;
import static ctosim.FormWalkerRepairSupport.run;
import static ctosim.FormWalkerRepairSupport.settings;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Each repeat path, submission and entry session has its own calculation behaviour. */
class FormWalkerAmendment25IsolationTest {
    @Test void eachRowTracksItsOwnEarlierAnswerAndIgnoresBothLocalAndSharedLaterEdits() throws Exception {
        var form = form("<row jr:template=\"\"><early/><answer/><late/><copy/></row><shared>start</shared>",
                bind("row/early", "string", "") + bind("row/late", "string", "")
                + bind("shared", "string", "")
                + calc("row/answer", "concat(../early, '-', ../late, '-', /data/shared)")
                + calc("row/copy", "concat(../answer, '/', ../late, '/', /data/shared)"),
                "<repeat nodeset=\"/data/row\">" + input("row/early") + input("row/answer")
                + input("row/late") + "</repeat>" + input("shared"));
        var s = run(form, fields("\"row\":{\"min\":3,\"max\":3}",
                "\"early\":{\"expr\":\"concat('R', position(..))\"}",
                "\"late\":{\"value\":\"end\"}", "\"shared\":{\"value\":\"done\"}"));
        assertEquals(3, count(s, "row"));
        for (int i = 1; i <= 3; i++) {
            String row = "row[" + i + "]/";
            assertEquals("R" + i + "--start", value(s, row + "answer"), row);
            assertEquals("R" + i + "--start/end/done", value(s, row + "copy"), row);
        }
        assertEquals(7, s.answered());
        silent(s);
    }

    @Test void nestedRowsWithTheSameInnerIndexHaveIndependentEditableVisits() throws Exception {
        var form = form("<outer jr:template=\"\"><seed/><inner jr:template=\"\"><answer/><late/></inner></outer>",
                bind("outer/seed", "string", "") + bind("outer/inner/late", "string", "")
                + calc("outer/inner/answer", "concat(../../seed, '-', ../late)"),
                "<repeat nodeset=\"/data/outer\">" + input("outer/seed")
                + "<repeat nodeset=\"/data/outer/inner\">" + input("outer/inner/answer")
                + input("outer/inner/late") + "</repeat></repeat>");
        var s = run(form, fields("\"outer\":{\"min\":2,\"max\":2}", "\"inner\":{\"min\":1,\"max\":1}",
                "\"seed\":{\"expr\":\"concat('outer', position(..))\"}", "\"late\":{\"value\":\"changed\"}"));
        assertEquals("outer1-", value(s, "outer[1]/inner[1]/answer"));
        assertEquals("outer2-", value(s, "outer[2]/inner[1]/answer"));
        assertEquals(4, s.answered());
        silent(s);
    }

    private static LoadedForm sharedForm() throws Exception {
        return form("<tick/><answer/><copy/>",
                bind("tick", "int", "") + calc("answer", "concat('tick-', /data/tick)")
                + calc("copy", "concat('=', /data/answer)"),
                input("answer") + input("tick"));
    }

    private static void verifyContinuousUpdates(FormEntryController session) {
        SimulatedSessionTestSupport.question(session, "answer");
        SimulatedSessionTestSupport.tick(session, 7);
        assertEquals("tick-7", SimulatedSessionTestSupport.value(session, "answer"));
        SimulatedSessionTestSupport.answer(session, "manual");
        assertEquals("=manual", SimulatedSessionTestSupport.value(session, "copy"));
        SimulatedSessionTestSupport.tick(session, 9);
        assertEquals("tick-9", SimulatedSessionTestSupport.value(session, "answer"));
        assertEquals("=tick-9", SimulatedSessionTestSupport.value(session, "copy"));
    }

    @Test void ordinarySessionOnAnAlreadyWalkedFormStillRecalculatesEvenAfterAManualEdit() throws Exception {
        var form = sharedForm();
        var s = run(form, fields("\"tick\":{\"value\":7}"));
        assertEquals("tick-", value(s, "answer"));
        verifyContinuousUpdates(form.newEntryController());
    }

    @Test void aSimulatedSessionOpenDuringAWalkDoesNotAcquireTheWalkersVisitRules() throws Exception {
        var form = sharedForm();
        var session = form.newSimulatedSession(new SimulatedClock(SimulatedSessionTestSupport.START), 17L);
        var s = run(form, fields("\"tick\":{\"value\":9}", "\"answer\":{\"value\":\"walked\"}"));
        assertEquals("walked", value(s, "answer"));
        verifyContinuousUpdates(session);
    }

    @Test void visitsAreLocalToOneSubmissionEvenWhenWalkersReuseTheLoadedForm() throws Exception {
        var form = form("<source/><answer/><later/>",
                bind("source", "string", "") + calc("answer", "concat(/data/source, '-', /data/later)")
                + bind("later", "string", ""), input("source") + input("answer") + input("later"));
        var config = settings(fields("\"later\":{\"value\":\"end\"}"));
        var walker = new FormWalker(form, config);
        var first = walker.walk(1);
        var second = walker.walk(2);
        for (var s : java.util.List.of(first, second)) {
            assertFalse(value(s, "source").isEmpty());
            assertEquals(value(s, "source") + "-", value(s, "answer"));
            assertEquals("end", value(s, "later"));
            silent(s);
        }
        var other = run(form, fields("\"source\":{\"value\":\"another\"}", "\"later\":{\"value\":\"last\"}"));
        assertEquals("another-", value(other, "answer"));
        assertSameSubmission(first, walker.walk(1));
        assertSameSubmission(second, new FormWalker(form, config).walk(2));
    }
}
