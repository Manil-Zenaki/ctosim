package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerLostAnswerFieldworkTest {
    @Test void correctingTheFilterSourceDoesNotRewriteTheOriginalReturnSnapshot() throws Exception {
        var pair = FieldworkAmendment8Support.oneRow(closingForm(), fields(PICK_A, CLOSE),
                FieldworkAmendment8Support.change("phase", "open"));
        assertEquals("open", value(pair.result(), "phase"));
        LostAnswer original = only(pair.original(), "pick", RETURN);
        assertEquals(Map.of("phase", "close"), original.references());
        assertEquals(List.of(original), pair.result().lostAnswers());
    }

    @Test void correctingTheLostAnswerItselfLeavesTheOriginalRecordIntact() throws Exception {
        var pair = FieldworkAmendment8Support.oneRow(closingForm(), fields(PICK_A, CLOSE),
                FieldworkAmendment8Support.change("pick", "b"));
        assertEquals("b", value(pair.result(), "pick"));
        LostAnswer loss = only(pair.result(), "pick", RETURN);
        assertEquals("a", loss.answer());
        assertEquals(List.of("a"), loss.lost());
    }

    @Test void aResentCopyDoesNotDuplicateItsOriginalsRecord() throws Exception {
        SimulationConfig config = InjectedProblemsTestSupport.config(2, 1, fields(PICK_A, CLOSE))
                .withProblems(InjectedProblemsTestSupport.only("resent", 0.5));
        Fieldwork plan = new Fieldwork(closingForm(), config);
        List<Submission> visits = plan.walkAll();
        assertEquals(2, visits.size());
        assertTrue(plan.problems().stream().anyMatch(p -> p.submission() == 2 && p.problem().equals("resent")));
        assertEquals(1, only(visits.get(0), "pick", RETURN).submission());
        assertEquals("a", value(visits.get(1), "pick"));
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

    @Test void successfulRepairSuppressesReturnAcrossTheSubmissionButNotErasure() throws Exception {
        Submission s = withRule("/data/flag = 'bad'");
        change(s, "stopper", "flag", "bad", "good");
        assertEquals("a", value(s, "pick"));
        assertEquals("", value(s, "erased"));
        only(s, "erased", ERASED);
    }

    @Test void configuringARepairWithoutMakingOneDoesNotSuppressReturn() throws Exception {
        Submission s = withRule("/data/flag = 'good'");
        assertEquals(List.of(), s.repairs());
        assertEquals(List.of(RETURN, ERASED), s.lostAnswers().stream().map(LostAnswer::cause).toList());
    }

    @Test void aFailedRepairDoesNotSuppressReturnEither() throws Exception {
        Submission s = withRule("true()");
        assertEquals(List.of(), s.repairs());
        assertWarning(s, "stopper", "could not be satisfied");
        assertEquals(List.of(RETURN, ERASED), s.lostAnswers().stream().map(LostAnswer::cause).toList());
    }
}
