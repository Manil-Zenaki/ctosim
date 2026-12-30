package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static ctosim.LostAnswer.Cause.ERASED;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerLostAnswerBoundaryTest {
    @Test void anUnofferedOverrideIsAConversionFailureNotAnAcceptedAnswer() throws Exception {
        LoadedForm form = survey("<pick/>", bind("pick", "string", ""), one("pick", "zone = 'sud'"));
        Submission s = interview(form, PICK_A);
        assertEquals("", value(s, "pick"));
        assertEquals(0, s.answered());
        assertEquals(1, s.warnings().size());
        assertWarning(s, "pick", "a");
        assertEquals(List.of(), s.lostAnswers());
    }

    @Test void constraintRejectionsAndExhaustedRetriesNeverCountAsErasures() throws Exception {
        LoadedForm form = survey("<pick/><phase/>",
                bind("pick", "string", "constraint=\"1=0\"") + bind("phase", "string", ""),
                one("pick", PHASE) + input("phase"));
        Submission s = interview(form, PICK_A, CLOSE);
        assertEquals("", value(s, "pick"));
        assertEquals(1, s.answered());
        assertWarning(s, "pick", "could not be satisfied");
        assertEquals(List.of(), s.lostAnswers());
    }

    @Test void aDeliberateBlankIsNotAValueLostToTheFilter() throws Exception {
        Submission s = interview(closingForm(), "\"pick\":{\"missingRate\":1}", CLOSE);
        assertEquals("", value(s, "pick"));
        assertEquals(List.of(), s.lostAnswers());
        assertEquals(List.of(), s.warnings());
    }

    @Test void anEndOfFormConstraintClearAloneIsNotAnErasure() throws Exception {
        LoadedForm form = survey("<pick/><phase/>",
                bind("pick", "string", "constraint=\"string(/data/phase) != 'close'\"")
                + bind("phase", "string", ""),
                one("pick", "zone = 'nord'") + input("phase"));
        Submission s = interview(form, PICK_A, CLOSE);
        assertEquals("", value(s, "pick"));
        assertWarning(s, "pick", "does not hold at the end");
        assertEquals(List.of(), s.lostAnswers());
    }

    @Test void aBareItemsetHasNoChoiceFilterEvenWhenTheCalculationHasNoMatchingRow() throws Exception {
        LoadedForm form = survey("<phase/><pick/>",
                bind("phase", "string", "") + calc("pick", "if(/data/phase = 'close','unlisted','')"),
                input("phase") + one("pick", ""));
        Submission s = interview(form, CLOSE);
        assertEquals("unlisted", value(s, "pick"));
        assertEquals(1, s.answered(), "Only phase needed an answer");
        assertEquals(List.of(), s.lostAnswers());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "zone = 'nord'"})
    void aLaterCalculationCannotReplaceTheAnswerToAnInitiallyBlankSelect(String filter) throws Exception {
        LoadedForm form = survey("<pick/><phase/>",
                calc("pick", "if(/data/phase = 'close','missing','')") + bind("phase", "string", ""),
                one("pick", filter) + input("phase"));
        Submission s = interview(form, CLOSE);
        assertEquals("close", value(s, "phase"));
        assertEquals(2, s.answered());
        List<String> offered = filter.isEmpty() ? List.of("a", "b", "café", "d") : List.of("a", "café");
        assertTrue(offered.contains(value(s, "pick")), s::instanceXml);
        assertEquals(List.of(), s.lostAnswers());
    }

    @Test void submissionFactoryDoesNotRecreateDiagnosticsFromTheXml() throws Exception {
        Submission walked = interview(closingForm(), PICK_A, CLOSE);
        only(walked, "pick", ERASED);
        Submission imported = Submission.of(walked.number(), walked.instanceXml(), walked.start(), walked.end());
        assertEquals(List.of(), imported.lostAnswers());
        assertThrows(UnsupportedOperationException.class, () -> imported.lostAnswers().add(walked.lostAnswers().get(0)));
    }

    @Test void lossListIsUnmodifiableAndStableAcrossWalksAndReloads() throws Exception {
        SimulationConfig config = settings(fields(PICK_A, CLOSE));
        FormWalker walker = new FormWalker(closingForm(), config);
        Submission first = walker.walk(8);
        LostAnswer loss = only(first, "pick", ERASED);
        assertThrows(UnsupportedOperationException.class, () -> first.lostAnswers().remove(0));
        assertEquals(3, only(walker.walk(3), "pick", ERASED).submission());
        assertEquals(List.of(loss), first.lostAnswers());
        assertEquals(List.of(loss), walker.walk(8).lostAnswers());
        assertEquals(List.of(loss), new FormWalker(closingForm(), config).walk(8).lostAnswers());
    }

    @Test void finalCheckDoesNotRemoveAnOfferedValueOrReportItAlongsideTheLostOne() throws Exception {
        LoadedForm form = survey("<pick/><kept/><phase/>",
                bind("pick", "string", "") + bind("kept", "string", "") + bind("phase", "string", ""),
                one("pick", PHASE) + one("kept", PHASE) + input("phase"));
        Submission s = interview(form, PICK_A, "\"kept\":{\"value\":\"b\"}", CLOSE);
        only(s, "pick", ERASED);
        assertEquals("", value(s, "pick"));
        assertEquals("b", value(s, "kept"));
        assertEquals(List.of(), s.warnings());
    }
}
