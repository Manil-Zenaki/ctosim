package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.ERASED;
import static ctosim.LostAnswer.Cause.RETURN;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerLostAnswerFieldworkTest {
    @Test void correctingTheFilterSourcePreservesTheFirstFinalisationErasure() throws Exception {
        var pair = FieldworkAmendment8Support.oneRow(closingForm(), fields(PICK_A, CLOSE),
                FieldworkAmendment8Support.change("phase", "open"));
        assertEquals("open", value(pair.result(), "phase"));
        assertEquals("", value(pair.result(), "pick"));
        LostAnswer original = only(pair.original(), "pick", ERASED);
        assertEquals(Map.of("phase", "close"), original.references());
        assertEquals(List.of(original), pair.result().lostAnswers());
    }

    @Test void aFullyErasedAnswerIsIneligibleForCorrection() throws Exception {
        var pair = FieldworkAmendment8Support.oneRow(closingForm(), fields(PICK_A, CLOSE),
                FieldworkAmendment8Support.change("pick", "b"));
        assertEquals("", value(pair.original(), "pick"));
        assertEquals("", value(pair.result(), "pick"));
        LostAnswer loss = only(pair.result(), "pick", ERASED);
        assertEquals("a", loss.answer());
        assertEquals(List.of("a"), loss.lost());
    }

    @Test void correctingTheSurvivingSelectionKeepsTheOriginalErasure() throws Exception {
        LoadedForm form = survey(METADATA + "<pick/><phase/>",
                METADATA_BINDS + bind("pick", "string", "") + bind("phase", "string", ""),
                many("pick", PHASE) + input("phase"));
        var pair = FieldworkAmendment8Support.oneRow(form, fields("\"pick\":{\"value\":\"a b\"}", CLOSE),
                FieldworkAmendment8Support.change("pick", "d"));
        assertEquals("b", value(pair.original(), "pick"));
        assertEquals("d", value(pair.result(), "pick"));
        LostAnswer loss = only(pair.original(), "pick", ERASED);
        assertEquals("a b", loss.answer());
        assertEquals(List.of("a"), loss.lost());
        assertEquals(List.of(loss), pair.result().lostAnswers());
    }

    @Test void aResentCopyDoesNotDuplicateItsOriginalsRecord() throws Exception {
        SimulationConfig config = InjectedProblemsTestSupport.config(2, 1, fields(PICK_A, CLOSE))
                .withProblems(InjectedProblemsTestSupport.only("resent", 0.5));
        Fieldwork plan = new Fieldwork(closingForm(), config);
        List<Submission> visits = plan.walkAll();
        assertEquals(2, visits.size());
        assertTrue(plan.problems().stream().anyMatch(p -> p.submission() == 2 && p.problem().equals("resent")));
        assertEquals(1, only(visits.get(0), "pick", ERASED).submission());
        assertEquals("", value(visits.get(0), "pick"));
        assertEquals("", value(visits.get(1), "pick"));
        assertEquals(List.of(), visits.get(1).lostAnswers());
    }

    private static LoadedForm withBlock(String condition) throws Exception {
        return survey("<flag>bad</flag><stopper/><pick/><erased/><caption/><phase/>",
                bind("flag", "string", "") + gate("stopper", condition)
                + bind("pick", "string", "") + bind("erased", "string", "")
                + calc("caption", "jr:choice-name(/data/erased, '/data/erased')")
                + bind("phase", "string", ""),
                choice("flag", "bad", "good") + check("stopper")
                + one("pick", PHASE) + one("erased", "not(name =  current()/../erased )") + input("phase"));
    }

    private static Submission withRule(String condition) throws Exception {
        return run(withBlock(condition), rules(rule("stopper", "flag")),
                fields(PICK_A, "\"erased\":{\"value\":\"a\"}", CLOSE));
    }

    @Test void successfulRepairSuppressesErasureRecordsButStillRemovesUnavailableValues() throws Exception {
        Submission s = withRule("/data/flag = 'bad'");
        change(s, "stopper", "flag", "bad", "good");
        assertEquals("", value(s, "pick"));
        assertEquals("", value(s, "erased"));
        assertTrue(s.lostAnswers().stream().noneMatch(r -> r.cause() == ERASED || r.cause() == RETURN),
                () -> s.lostAnswers().toString());
    }

    private static void assertBothErasures(Submission s) {
        assertEquals(List.of("pick", "erased"), s.lostAnswers().stream().map(LostAnswer::field).toList());
        assertEquals(List.of(ERASED, ERASED), s.lostAnswers().stream().map(LostAnswer::cause).toList());
    }

    @Test void configuringARepairWithoutMakingOneDoesNotSuppressErasures() throws Exception {
        Submission s = withRule("/data/flag = 'good'");
        assertEquals(List.of(), s.repairs());
        assertBothErasures(s);
    }

    @Test void aFailedRepairDoesNotSuppressErasuresEither() throws Exception {
        Submission s = withRule("true()");
        assertEquals(List.of(), s.repairs());
        assertWarning(s, "stopper", "could not be satisfied");
        assertBothErasures(s);
    }
}
